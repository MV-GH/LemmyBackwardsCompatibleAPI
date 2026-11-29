package it.vercruysse.lemmyapi.utils

import it.vercruysse.lemmyapi.datatypes.CommentReportView
import it.vercruysse.lemmyapi.datatypes.CommentView
import it.vercruysse.lemmyapi.datatypes.CommunityReportView
import it.vercruysse.lemmyapi.datatypes.NotificationView
import it.vercruysse.lemmyapi.datatypes.PostCommentCombinedView
import it.vercruysse.lemmyapi.datatypes.PostReportView
import it.vercruysse.lemmyapi.datatypes.PostView
import it.vercruysse.lemmyapi.datatypes.PrivateMessageReportView
import it.vercruysse.lemmyapi.datatypes.ReportCombinedView

/**
 * Pre 1.0 Lemmy returns posts and comments as two separate lists, this weaves them into one list,
 * newest published first, like the combined endpoints of 1.0.
 */
internal fun weaveNewestFirst(
    comments: List<CommentView>,
    posts: List<PostView>,
): List<PostCommentCombinedView> = (comments + posts).sortedByDescending { sortableTimestamp(it.publishedAt()) }

/**
 * Pre 1.0 Lemmy returns replies, mentions and private messages from separate endpoints, this weaves them
 * into one list, newest published first, like the notifications endpoint of 1.0.
 */
internal fun weaveNotificationsNewestFirst(
    vararg notifications: List<NotificationView>,
): List<NotificationView> = notifications.toList().flatten().sortedByDescending { sortableTimestamp(it.notification.published_at) }

/**
 * Pre 1.0 Lemmy returns post, comment and private message reports from separate endpoints, this weaves them
 * into one list in the order each endpoint uses: oldest first if [oldestFirst], otherwise newest first.
 */
internal fun weaveReports(
    oldestFirst: Boolean,
    vararg reports: List<ReportCombinedView>,
): List<ReportCombinedView> {
    val all = reports.toList().flatten()
    return if (oldestFirst) all.sortedBy { sortableTimestamp(it.publishedAt()) } else all.sortedByDescending { sortableTimestamp(it.publishedAt()) }
}

private fun ReportCombinedView.publishedAt(): String = when (this) {
    is PostReportView -> post_report.published_at
    is CommentReportView -> comment_report.published_at
    is PrivateMessageReportView -> private_message_report.published_at
    is CommunityReportView -> community_report.published_at
}

private fun PostCommentCombinedView.publishedAt(): String = when (this) {
    is PostView -> post.published_at
    is CommentView -> comment.published_at
}

/**
 * Turns a Lemmy timestamp (`2024-01-02T03:04:05.123456Z`, `2023-01-02T03:04:05.123456`, `...+00:00`)
 * into a string that sorts chronologically: the date and time up to seconds, followed by
 * the fractional seconds padded to nanoseconds. The time zone is ignored, Lemmy always uses UTC.
 */
internal fun sortableTimestamp(timestamp: String): String {
    val seconds = timestamp.take(19)
    val fraction = timestamp.drop(19).takeIf { it.startsWith('.') }?.drop(1)?.takeWhile { it.isDigit() }.orEmpty()
    return seconds + fraction.take(9).padEnd(9, '0')
}
