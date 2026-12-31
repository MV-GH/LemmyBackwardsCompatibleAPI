package it.vercruysse.lemmyapi.datatypes

import it.vercruysse.lemmyapi.CommonParcelize
import it.vercruysse.lemmyapi.DatatypeRoot
import it.vercruysse.lemmyapi.enums.CommentSortType
import it.vercruysse.lemmyapi.enums.ListingType
import kotlinx.serialization.Serializable

@CommonParcelize
@Serializable
data class GetComments(
    val type_: ListingType? /* "All" | "Local" | "Subscribed" | "ModeratorView" | "Suggested" */ = null,
    val sort: CommentSortType? /* "Hot" | "Top" | "New" | "Old" | "Controversial" */ = null,
    /** Added in 1.0.0 */
    val time_range_seconds: Long? = null,
    val max_depth: Long? = null,
    val page_cursor: PaginationCursor? = null,
    val limit: Long? = null,
    val community_id: CommunityId? = null,
    val community_name: String? = null,
    /** Before 1.0, this goes through the `search` endpoint, with the same limitations as [search_term]. */
    val creator_id: PersonId? = null,
    /** Added in 1.0.0, not supported before. */
    val creator_username: String? = null,
    val post_id: PostId? = null,
    val parent_id: CommentId? = null,
    /**
     * Before 1.0, this goes through the `search` endpoint, and [max_depth] has no effect.
     * It is not supported there together with [post_id], [parent_id], [saved_only], [liked_only] or [disliked_only].
     */
    val search_term: String? = null,
    /** Removed in 1.0.0 */
    val saved_only: Boolean? = null,
    /** Removed in 1.0.0 */
    val liked_only: Boolean? = null,
    /** Removed in 1.0.0 */
    val disliked_only: Boolean? = null,
) : DatatypeRoot
