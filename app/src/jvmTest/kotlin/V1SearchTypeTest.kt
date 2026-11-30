import it.vercruysse.lemmyapi.datatypes.Search
import it.vercruysse.lemmyapi.enums.SearchType
import it.vercruysse.lemmyapi.v1.x0.x0.Transformer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class V1SearchTypeTest {
    private val transformer = Transformer()

    @Test
    fun `url search is sent as a posts search with post_url_only on 1_0`() {
        val form = transformer.fromUni(Search(search_term = "https://example.com", type_ = SearchType.Url))
        assertEquals(SearchType.Posts, form.type_)
        assertEquals(true, form.post_url_only)
    }

    @Test
    fun `other search types are sent unchanged on 1_0`() {
        SearchType.entries.filter { it != SearchType.Url }.forEach { type ->
            val form = transformer.fromUni(Search(search_term = "x", type_ = type))
            assertEquals(type, form.type_, "$type")
            assertNull(form.post_url_only, "$type")
        }
        val form = transformer.fromUni(Search(search_term = "x", type_ = SearchType.Posts, post_url_only = true))
        assertEquals(true, form.post_url_only)
    }
}
