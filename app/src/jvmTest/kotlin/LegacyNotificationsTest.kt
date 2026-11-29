import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import it.vercruysse.lemmyapi.LemmyApiClient
import it.vercruysse.lemmyapi.LemmyAuth
import it.vercruysse.lemmyapi.LemmyInstance
import it.vercruysse.lemmyapi.LemmyVersion
import it.vercruysse.lemmyapi.datatypes.ListNotifications
import it.vercruysse.lemmyapi.enums.NotificationDataType
import it.vercruysse.lemmyapi.enums.NotificationType
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetPersonMentionsResponse as Mentions18
import it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetRepliesResponse as Replies18
import it.vercruysse.lemmyapi.v0.x18.x5.datatypes.PrivateMessagesResponse as Messages18
import it.vercruysse.lemmyapi.v0.x19.x0.datatypes.GetPersonMentionsResponse as Mentions0
import it.vercruysse.lemmyapi.v0.x19.x0.datatypes.GetRepliesResponse as Replies0
import it.vercruysse.lemmyapi.v0.x19.x0.datatypes.PrivateMessagesResponse as Messages0
import it.vercruysse.lemmyapi.v0.x19.x11.datatypes.GetPersonMentionsResponse as Mentions11
import it.vercruysse.lemmyapi.v0.x19.x11.datatypes.GetRepliesResponse as Replies11
import it.vercruysse.lemmyapi.v0.x19.x11.datatypes.PrivateMessagesResponse as Messages11
import it.vercruysse.lemmyapi.v0.x19.x3.datatypes.GetPersonMentionsResponse as Mentions3
import it.vercruysse.lemmyapi.v0.x19.x3.datatypes.GetRepliesResponse as Replies3
import it.vercruysse.lemmyapi.v0.x19.x3.datatypes.PrivateMessagesResponse as Messages3
import it.vercruysse.lemmyapi.v0.x19.x4.datatypes.GetPersonMentionsResponse as Mentions4
import it.vercruysse.lemmyapi.v0.x19.x4.datatypes.GetRepliesResponse as Replies4
import it.vercruysse.lemmyapi.v0.x19.x4.datatypes.PrivateMessagesResponse as Messages4
import it.vercruysse.lemmyapi.v0.x19.x6.datatypes.GetPersonMentionsResponse as Mentions6
import it.vercruysse.lemmyapi.v0.x19.x6.datatypes.GetRepliesResponse as Replies6
import it.vercruysse.lemmyapi.v0.x19.x6.datatypes.PrivateMessagesResponse as Messages6

class LegacyNotificationsTest {
    private data class Descriptors(val replies: SerialDescriptor, val mentions: SerialDescriptor, val messages: SerialDescriptor)

    @Test
    fun `legacy wrappers weave all notifications newest first`() = runBlocking {
        val versions = listOf(
            "0.18.5" to Descriptors(Replies18.serializer().descriptor, Mentions18.serializer().descriptor, Messages18.serializer().descriptor),
            "0.19.0" to Descriptors(Replies0.serializer().descriptor, Mentions0.serializer().descriptor, Messages0.serializer().descriptor),
            "0.19.3" to Descriptors(Replies3.serializer().descriptor, Mentions3.serializer().descriptor, Messages3.serializer().descriptor),
            "0.19.4" to Descriptors(Replies4.serializer().descriptor, Mentions4.serializer().descriptor, Messages4.serializer().descriptor),
            "0.19.6" to Descriptors(Replies6.serializer().descriptor, Mentions6.serializer().descriptor, Messages6.serializer().descriptor),
            "0.19.11" to Descriptors(Replies11.serializer().descriptor, Mentions11.serializer().descriptor, Messages11.serializer().descriptor),
        )
        for ((version, d) in versions) {
            val reply = sample(d.replies.element("replies").getElementDescriptor(0)) as JsonObject
            val mention = sample(d.mentions.element("mentions").getElementDescriptor(0)) as JsonObject
            val message = sample(d.messages.element("private_messages").getElementDescriptor(0)) as JsonObject
            // Each endpoint is newest first on its own; mixed fraction lengths and zones check chronological comparison
            val replies = objectWith(
                d.replies,
                "replies" to JsonArray(
                    listOf(
                        reply.withPublished("comment_reply", "2024-01-01T00:00:05Z"),
                        reply.withPublished("comment_reply", "2024-01-01T00:00:01.5"),
                    ),
                ),
            )
            val mentions = objectWith(d.mentions, "mentions" to JsonArray(listOf(mention.withPublished("person_mention", "2024-01-01T00:00:03.75+00:00"))))
            val messages = objectWith(
                d.messages,
                "private_messages" to JsonArray(
                    listOf(
                        message.withPublished("private_message", "2024-01-01T00:00:06.123456Z"),
                        message.withPublished("private_message", "2024-01-01T00:00:02Z"),
                    ),
                ),
            )
            val client = HttpClient(
                MockEngine { request ->
                    val response = when (request.url.encodedPath) {
                        "/api/v3/user/replies" -> replies
                        "/api/v3/user/mention" -> mentions
                        "/api/v3/private_message/list" -> messages
                        else -> error("Unexpected request: ${request.url}")
                    }
                    respond(response.toString(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                },
            )
            val apiClient = LemmyApiClient(client)
            try {
                val api = apiClient.connectForVersion(LemmyInstance("lemmy.ml"), LemmyAuth.Bearer("test-token"), LemmyVersion(version)).getOrThrow()
                val result = api.listNotifications(ListNotifications(type_ = NotificationDataType.All)).getOrThrow()
                assertEquals(
                    listOf(
                        NotificationType.PrivateMessage,
                        NotificationType.Reply,
                        NotificationType.Mention,
                        NotificationType.PrivateMessage,
                        NotificationType.Reply,
                    ),
                    result.items.map { it.notification.kind },
                    version,
                )
            } finally {
                apiClient.close()
                client.close()
            }
        }
    }
}

private fun JsonObject.withPublished(key: String, published: String): JsonObject {
    val inner = this.getValue(key) as JsonObject
    return JsonObject(this + (key to JsonObject(inner + ("published" to JsonPrimitive(published)))))
}
