package it.vercruysse.lemmyapi.utils

import it.vercruysse.lemmyapi.datatypes.GetComments
import it.vercruysse.lemmyapi.datatypes.GetPosts

/**
 * The text to pass to the search endpoint of pre 1.0 Lemmy, or null if the normal list can be used.
 * Only the search endpoint can filter by creator, an empty text matches everything.
 */
internal fun GetPosts.legacySearchTerm(): String? = search_term ?: if (creator_id != null) "" else null

/** Like [GetPosts.legacySearchTerm]. */
internal fun GetComments.legacySearchTerm(): String? = search_term ?: if (creator_id != null) "" else null

/** Whether the form has a filter that pre 1.0 Lemmy would silently ignore: it can only filter by creator id, not by username. */
internal fun GetPosts.hasUnsupportedLegacyFilters(): Boolean = creator_username != null

/**
 * Like [GetPosts.hasUnsupportedLegacyFilters]. The search endpoint also can't filter by post, parent, saved or votes.
 */
internal fun GetComments.hasUnsupportedLegacyFilters(): Boolean = creator_username != null ||
    (
        legacySearchTerm() != null &&
            (post_id != null || parent_id != null || saved_only == true || liked_only == true || disliked_only == true)
        )
