package it.vercruysse.lemmyapi.exception

import io.ktor.client.plugins.ResponseException
import kotlinx.io.IOException

/**
 * A failed request to the Lemmy (or pict-rs) server: an error the server returned, or a network failure.
 *
 * Failures that are not about the request (an endpoint the version doesn't support, an invalid argument, a response
 * that couldn't be read) are other exception types.
 *
 * @property statusCode the HTTP status when the server answered, or null when it didn't.
 * @property errorId the Lemmy error id (such as `not_logged_in`) when the server sent one, or null otherwise.
 * @property isNetworkFailure whether the request failed on I/O (timeout, unreachable host, ...) instead of a response.
 */
sealed class LemmyApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    abstract val statusCode: Int?
    abstract val errorId: String?
    abstract val isNetworkFailure: Boolean
}

/**
 * A request failure without a Lemmy error: an error status whose body is not a Lemmy error, or a network failure.
 * [cause] holds the original Ktor or I/O exception.
 */
class LemmyHttpException(
    message: String,
    override val statusCode: Int?,
    override val isNetworkFailure: Boolean,
    cause: Throwable? = null,
) : LemmyApiException(message, cause) {
    override val errorId: String? get() = null
}

/** Wraps a Ktor response or I/O failure in a [LemmyHttpException]; other failures are returned as they are. */
internal fun Throwable.toLemmyApiFailure(): Throwable = when (this) {
    is LemmyApiException -> this
    is ResponseException -> LemmyHttpException(describe(), response.status.value, isNetworkFailure = false, cause = this)
    is IOException -> LemmyHttpException(describe(), statusCode = null, isNetworkFailure = true, cause = this)
    else -> this
}

internal fun <T> Result<T>.withLemmyApiFailure(): Result<T> {
    val failure = exceptionOrNull() ?: return this
    return Result.failure(failure.toLemmyApiFailure())
}

private fun Throwable.describe(): String = listOfNotNull(this::class.simpleName, message).joinToString(": ")
