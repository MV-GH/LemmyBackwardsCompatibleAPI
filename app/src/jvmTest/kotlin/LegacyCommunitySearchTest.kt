import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import it.vercruysse.lemmyapi.LemmyApiBaseController
import it.vercruysse.lemmyapi.LemmyApiClient
import it.vercruysse.lemmyapi.LemmyAuth
import it.vercruysse.lemmyapi.LemmyInstance
import it.vercruysse.lemmyapi.LemmyVersion
import it.vercruysse.lemmyapi.datatypes.ListCommunities
import it.vercruysse.lemmyapi.enums.CommunitySortType
import it.vercruysse.lemmyapi.enums.ListingType
import it.vercruysse.lemmyapi.utils.LegacyPaging
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.JsonArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import it.vercruysse.lemmyapi.v0.x18.x5.datatypes.SearchResponse as Search18
import it.vercruysse.lemmyapi.v0.x19.x0.datatypes.SearchResponse as Search0
import it.vercruysse.lemmyapi.v0.x19.x11.datatypes.SearchResponse as Search11
import it.vercruysse.lemmyapi.v0.x19.x3.datatypes.SearchResponse as Search3
import it.vercruysse.lemmyapi.v0.x19.x4.datatypes.SearchResponse as Search4
import it.vercruysse.lemmyapi.v0.x19.x6.datatypes.SearchResponse as Search6

/** Before 1.0 the community list has no search term, so `listCommunities` with one goes through `/search`. */
class LegacyCommunitySearchTest {
    private val versions = mapOf(
        "0.18.5" to Search18.serializer().descriptor,
        "0.19.0" to Search0.serializer().descriptor,
        "0.19.3" to Search3.serializer().descriptor,
        "0.19.4" to Search4.serializer().descriptor,
        "0.19.6" to Search6.serializer().descriptor,
        "0.19.11" to Search11.serializer().descriptor,
    )

    /** Runs [block] on every legacy version against a server with two pages of one community each. */
    private fun onEveryVersion(block: suspend (version: String, api: LemmyApiBaseController, requests: List<Url>) -> Unit) = runBlocking {
        for ((version, descriptor) in versions) {
            val requests = mutableListOf<Url>()
            val client = HttpClient(
                MockEngine { request ->
                    requests += request.url
                    val count = if (request.url.parameters["page"] == "3") 0 else 1
                    respond(found(descriptor, count).toString(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                },
            )
            val apiClient = LemmyApiClient(client)
            try {
                block(version, apiClient.connectForVersion(LemmyInstance("lemmy.ml"), LemmyAuth.Bearer("test-token"), LemmyVersion(version)).getOrThrow(), requests)
            } finally {
                apiClient.close()
                client.close()
            }
        }
    }

    private fun found(descriptor: SerialDescriptor, count: Int) = objectWith(
        descriptor,
        "communities" to JsonArray(List(count) { sample(descriptor.element("communities").getElementDescriptor(0)) }),
    )

    @Test
    fun `a search term searches communities with the same filters`() = onEveryVersion { version, api, requests ->
        val form = ListCommunities(type_ = ListingType.Local, sort = CommunitySortType.ActiveMonthly, search_term = "cats & dogs", limit = 5)
        assertEquals(1, api.listCommunities(form).getOrThrow().items.size, version)

        val url = requests.single()
        assertEquals("/api/v3/search", url.encodedPath, version)
        assertEquals("cats & dogs", url.parameters["q"], version)
        assertEquals("Communities", url.parameters["type_"], version)
        assertEquals("Local", url.parameters["listing_type"], version)
        assertEquals("TopMonth", url.parameters["sort"], version)
        assertEquals("5", url.parameters["limit"], version)
        assertEquals("1", url.parameters["page"], version)
        assertEquals(if (version == "0.18.5") "test-token" else null, url.parameters["auth"], version)
    }

    @Test
    fun `a search pages in both directions`() = onEveryVersion { version, api, requests ->
        val first = api.listCommunities(ListCommunities(search_term = "cats")).getOrThrow()
        assertNull(first.prev_page, version)
        val second = api.listCommunities(ListCommunities(search_term = "cats", page_cursor = first.next_page)).getOrThrow()
        assertEquals(LegacyPaging.encode(1), second.prev_page, version)
        val third = api.listCommunities(ListCommunities(search_term = "cats", page_cursor = second.next_page)).getOrThrow()
        assertEquals(emptyList(), third.items, version)
        assertNull(third.next_page, version)
        assertEquals(LegacyPaging.encode(2), third.prev_page, version)
        assertEquals(listOf<String?>("1", "2", "3"), requests.map { it.parameters["page"] }, version)
        assertEquals(setOf("/api/v3/search"), requests.map { it.encodedPath }.toSet(), version)
    }

    @Test
    fun `the community list is used without a search term`() = onEveryVersion { version, api, requests ->
        api.listCommunities(ListCommunities(type_ = ListingType.Local, sort = CommunitySortType.ActiveMonthly)).getOrThrow()

        val url = requests.single()
        assertEquals("/api/v3/community/list", url.encodedPath, version)
        assertEquals("Local", url.parameters["type_"], version)
        assertEquals("TopMonth", url.parameters["sort"], version)
        assertNull(url.parameters["q"], version)
    }
}
