package it.vercruysse.lemmyapi.exception

/**
 * Replaces a request failure whose message contained the auth token.
 *
 * Lemmy 0.18 sends the token in the query of GET requests, and Ktor's exceptions (non-Lemmy error statuses, timeouts)
 * name the full address. The original exception is dropped, not kept as the cause, so the token can't reach a log
 * through it. [message] is the original type and message with the token replaced.
 */
class TokenRedactedException(
    message: String,
    override val statusCode: Int?,
    override val isNetworkFailure: Boolean,
    override val errorId: String? = null,
) : LemmyApiException(message)
