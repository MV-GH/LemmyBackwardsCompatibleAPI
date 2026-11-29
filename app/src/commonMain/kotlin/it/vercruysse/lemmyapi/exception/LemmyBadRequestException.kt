package it.vercruysse.lemmyapi.exception

data class LemmyBadRequestException(
    override val statusCode: Int,
    override val errorId: String,
    val additionalMessage: String? = null,
) : LemmyApiException(errorId) {
    override val isNetworkFailure: Boolean get() = false
}
