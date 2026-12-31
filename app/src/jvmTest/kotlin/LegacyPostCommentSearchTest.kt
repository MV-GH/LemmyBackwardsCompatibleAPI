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
import it.vercruysse.lemmyapi.datatypes.GetComments
import it.vercruysse.lemmyapi.datatypes.GetPosts
import it.vercruysse.lemmyapi.datatypes.PagedResponse
import it.vercruysse.lemmyapi.datatypes.PaginationCursor
import it.vercruysse.lemmyapi.enums.CommentSortType
import it.vercruysse.lemmyapi.enums.ListingType
import it.vercruysse.lemmyapi.enums.SortType
import it.vercruysse.lemmyapi.exception.LemmyBadRequestException
import it.vercruysse.lemmyapi.exception.NotSupportedException
import it.vercruysse.lemmyapi.utils.LegacyPaging
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.JsonArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import it.vercruysse.lemmyapi.v0.x18.x5.datatypes.SearchResponse as Search18
import it.vercruysse.lemmyapi.v0.x19.x0.datatypes.SearchResponse as Search0
import it.vercruysse.lemmyapi.v0.x19.x11.datatypes.SearchResponse as Search11
import it.vercruysse.lemmyapi.v0.x19.x3.datatypes.SearchResponse as Search3
import it.vercruysse.lemmyapi.v0.x19.x4.datatypes.SearchResponse as Search4
import it.vercruysse.lemmyapi.v0.x19.x6.datatypes.SearchResponse as Search6

/** Before 1.0 the post and comment lists have no search term or creator, so `getPosts` and `getComments` with one go through `/search`. */
class LegacyPostCommentSearchTest {
    private val versions = mapOf(
        "0.18.5" to Search18.serializer().descriptor,
        "0.19.0" to Search0.serializer().descriptor,
        "0.19.3" to Search3.serializer().descriptor,
        "0.19.4" to Search4.serializer().descriptor,
        "0.19.6" to Search6.serializer().descriptor,
        "0.19.11" to Search11.serializer().descriptor,
    )

    /** Runs [block] on every legacy version against a server with two pages of one post and one comment each. */
    private fun onEveryVersion(block: suspend (version: String, api: LemmyApiBaseController, requests: MutableList<Url>) -> Unit) = runBlocking {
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
        *listOf("posts", "comments").map { name ->
            name to JsonArray(List(count) { sample(descriptor.element(name).getElementDescriptor(0)) })
        }.toTypedArray(),
    )

    private fun assertSearch(url: Url, version: String, vararg expected: Pair<String, String>) {
        assertEquals("/api/v3/search", url.encodedPath, version)
        val auth = if (version == "0.18.5") mapOf("auth" to "test-token") else emptyMap()
        assertEquals(expected.toMap() + auth, url.parameters.entries().associate { it.key to it.value.single() }, version)
    }

    @Test
    fun `a search term searches posts with the same filters`() = onEveryVersion { version, api, requests ->
        val form = GetPosts(
            type_ = ListingType.Local,
            sort = SortType.TopWeek,
            community_id = 2,
            community_name = "pets",
            creator_id = 3,
            search_term = "cats & dogs",
            limit = 5,
        )
        assertEquals(1, api.getPosts(form).getOrThrow().items.size, version)

        assertSearch(
            requests.single(),
            version,
            "q" to "cats & dogs",
            "type_" to "Posts",
            "listing_type" to "Local",
            "sort" to "TopWeek",
            "community_id" to "2",
            "community_name" to "pets",
            "creator_id" to "3",
            "page" to "1",
            "limit" to "5",
        )
    }

    @Test
    fun `a search term searches comments with the same filters`() = onEveryVersion { version, api, requests ->
        val form = GetComments(
            type_ = ListingType.Local,
            sort = CommentSortType.Top,
            community_id = 2,
            community_name = "pets",
            creator_id = 3,
            search_term = "cats & dogs",
            limit = 5,
        )
        assertEquals(1, api.getComments(form).getOrThrow().items.size, version)

        assertSearch(
            requests.single(),
            version,
            "q" to "cats & dogs",
            "type_" to "Comments",
            "listing_type" to "Local",
            "sort" to "TopAll",
            "community_id" to "2",
            "community_name" to "pets",
            "creator_id" to "3",
            "page" to "1",
            "limit" to "5",
        )
    }

    @Test
    fun `a creator without a search term is searched with an empty text`() = onEveryVersion { version, api, requests ->
        val posts = api.getPosts(GetPosts(creator_id = 3, sort = SortType.New, community_id = 2, page_cursor = LegacyPaging.encode(2))).getOrThrow()
        val comments = api.getComments(GetComments(creator_id = 3, sort = CommentSortType.New, community_id = 2, page_cursor = LegacyPaging.encode(2))).getOrThrow()

        for (page in listOf(posts, comments)) {
            assertEquals(1, page.items.size, version)
            assertEquals(LegacyPaging.encode(1), page.prev_page, version)
            assertEquals(LegacyPaging.encode(3), page.next_page, version)
        }
        assertEquals(2, requests.size, version)
        for ((url, type) in requests.zip(listOf("Posts", "Comments"))) {
            assertSearch(url, version, "q" to "", "type_" to type, "sort" to "New", "community_id" to "2", "creator_id" to "3", "page" to "2")
        }
    }

    /** 0.18 has no `Controversial`. It is still sent, so the server refuses it like it does on the comment list. */
    @Test
    fun `a comment search sends the matching post sort`() = onEveryVersion { version, api, requests ->
        val sorts = mapOf(
            null to null,
            CommentSortType.Hot to "Hot",
            CommentSortType.Top to "TopAll",
            CommentSortType.New to "New",
            CommentSortType.Old to "Old",
            CommentSortType.Controversial to "Controversial",
        )
        assertEquals(CommentSortType.entries.toSet(), sorts.keys.filterNotNull().toSet())
        for ((sort, expected) in sorts) {
            requests.clear()
            api.getComments(GetComments(search_term = "cats", sort = sort)).getOrThrow()
            assertEquals(expected, requests.single().parameters["sort"], "$version $sort")
        }
    }

    @Test
    fun `a post search pages in both directions`() = onEveryVersion { version, api, requests ->
        assertPagesInBothDirections(version, requests) { api.getPosts(GetPosts(search_term = "cats", page_cursor = it)) }
    }

    @Test
    fun `a comment search pages in both directions`() = onEveryVersion { version, api, requests ->
        assertPagesInBothDirections(version, requests) { api.getComments(GetComments(search_term = "cats", page_cursor = it)) }
    }

    private suspend fun assertPagesInBothDirections(
        version: String,
        requests: List<Url>,
        fetch: suspend (PaginationCursor?) -> Result<PagedResponse<*>>,
    ) {
        val first = fetch(null).getOrThrow()
        assertNull(first.prev_page, version)
        val second = fetch(first.next_page).getOrThrow()
        assertEquals(LegacyPaging.encode(1), second.prev_page, version)
        val third = fetch(second.next_page).getOrThrow()
        assertEquals(emptyList<Any>(), third.items, version)
        assertNull(third.next_page, version)
        assertEquals(LegacyPaging.encode(2), third.prev_page, version)
        fetch(third.prev_page).getOrThrow()
        assertEquals(listOf<String?>("1", "2", "3", "2"), requests.map { it.parameters["page"] }, version)
        assertEquals(setOf("/api/v3/search"), requests.map { it.encodedPath }.toSet(), version)

        assertIs<LemmyBadRequestException>(fetch("server-cursor").exceptionOrNull(), version)
        assertEquals(4, requests.size, version)
    }

    @Test
    fun `slim comments are searched too`() = onEveryVersion { version, api, requests ->
        assertEquals(1, api.getCommentsSlim(GetComments(search_term = "cats")).getOrThrow().items.size, version)
        assertEquals("/api/v3/search", requests.single().encodedPath, version)
    }

    @Test
    fun `the normal lists are used without a search term`() = onEveryVersion { version, api, requests ->
        // Only the request matters here, the server doesn't answer with a valid list
        api.getPosts(GetPosts(type_ = ListingType.Local, sort = SortType.TopWeek, community_id = 2))
        api.getComments(GetComments(sort = CommentSortType.Top, post_id = 4, parent_id = 5, max_depth = 8, saved_only = true))

        val (posts, comments) = requests
        assertEquals(2, requests.size, version)
        assertEquals("/api/v3/post/list", posts.encodedPath, version)
        assertEquals("Local", posts.parameters["type_"], version)
        assertEquals("TopWeek", posts.parameters["sort"], version)
        assertEquals("2", posts.parameters["community_id"], version)
        assertEquals(if (version == "0.18.5") "1" else null, posts.parameters["page"], version)
        assertEquals("/api/v3/comment/list", comments.encodedPath, version)
        assertEquals("Top", comments.parameters["sort"], version)
        assertEquals("4", comments.parameters["post_id"], version)
        assertEquals("5", comments.parameters["parent_id"], version)
        assertEquals("8", comments.parameters["max_depth"], version)
        assertEquals("true", comments.parameters["saved_only"], version)
    }

    @Test
    fun `filters the server would ignore are not supported`() = onEveryVersion { version, api, requests ->
        val posts = listOf(
            GetPosts(creator_username = "cat", creator_id = 3),
            GetPosts(creator_username = "cat"),
            GetPosts(creator_username = "cat", search_term = "cats"),
        )
        for (form in posts) assertIs<NotSupportedException>(api.getPosts(form).exceptionOrNull(), "$version $form")

        val comments = listOf(
            GetComments(creator_username = "cat", creator_id = 3),
            GetComments(post_id = 4, creator_id = 3),
            GetComments(parent_id = 5, creator_id = 3),
            GetComments(saved_only = true, creator_id = 3),
            GetComments(liked_only = true, creator_id = 3),
            GetComments(disliked_only = true, creator_id = 3),
            GetComments(creator_username = "cat"),
            GetComments(creator_username = "cat", search_term = "cats"),
            GetComments(post_id = 4, search_term = "cats"),
            GetComments(parent_id = 5, search_term = "cats"),
            GetComments(saved_only = true, search_term = "cats"),
            GetComments(liked_only = true, search_term = "cats"),
            GetComments(disliked_only = true, search_term = "cats"),
        )
        for (form in comments) assertIs<NotSupportedException>(api.getComments(form).exceptionOrNull(), "$version $form")

        assertEquals(emptyList(), requests, version)
    }

    @Test
    fun `filters that are off do not block a comment search`() = onEveryVersion { version, api, requests ->
        api.getComments(GetComments(search_term = "cats", saved_only = false, liked_only = false, disliked_only = false)).getOrThrow()
        assertEquals("/api/v3/search", requests.single().encodedPath, version)
    }
}
