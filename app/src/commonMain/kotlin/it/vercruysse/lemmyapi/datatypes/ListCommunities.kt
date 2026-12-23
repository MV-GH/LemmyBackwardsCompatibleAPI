package it.vercruysse.lemmyapi.datatypes

import it.vercruysse.lemmyapi.CommonParcelize
import it.vercruysse.lemmyapi.DatatypeRoot
import it.vercruysse.lemmyapi.enums.CommunitySortType
import it.vercruysse.lemmyapi.enums.ListingType
import kotlinx.serialization.Serializable

@CommonParcelize
@Serializable
data class ListCommunities(
    val type_: ListingType? /* "all" | "local" | "subscribed" | "moderator_view" | "suggested" */ = null,
    val sort: CommunitySortType? /* "active_six_months" | "active_monthly" | "active_weekly" | "active_daily" | "hot" | "new" | "old" | "name_asc" | "name_desc" | "comments" | "posts" | "subscribers" | "subscribers_local" */ = null,
    val time_range_seconds: Long? = null,
    val show_nsfw: Boolean? = null,
    /** Added in 1.0.0 */
    val multi_community_id: MultiCommunityId? = null,
    /** Before 1.0, this goes through the `search` endpoint, and [show_nsfw] has no effect. */
    val search_term: String? = null,
    /** Added in 1.0.0 */
    val search_title_only: Boolean? = null,
    val page_cursor: PaginationCursor? = null,
    val limit: Long? = null,
) : DatatypeRoot
