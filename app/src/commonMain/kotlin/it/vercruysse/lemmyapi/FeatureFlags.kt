package it.vercruysse.lemmyapi

import io.github.z4kn4fein.semver.toVersion

/**
 * Use these flags to check if a certain feature is available on this version of Lemmy.
 */
@Suppress("unused")
class FeatureFlags(val version: LemmyVersion) {
    private val semanticVersion = version.semVersionNoSuffix

    private val v0x19Plus = semanticVersion >= "0.19.0".toVersion()
    private val v0x19x2Plus = semanticVersion >= "0.19.2".toVersion()
    private val v0x19x4Plus = semanticVersion >= "0.19.4".toVersion()
    private val v0x19x6Plus = semanticVersion >= "0.19.6".toVersion()
    private val v0x19x11Plus = semanticVersion >= "0.19.11".toVersion()

    /**
     * V1 Feature added in 1.0
     */
    val v1 = semanticVersion >= "1.0.0".toVersion()

    /**
     * InstanceBlock Feature added in 0.19
     *
     * Endpoint `userBlockInstanceCommunities`, see [instanceBlockPersons] for `userBlockInstancePersons`
     */
    fun instanceBlock(): Boolean = v0x19Plus

    /**
     * Block the persons of an instance, feature added in 1.0
     *
     * Endpoint `userBlockInstancePersons`
     */
    fun instanceBlockPersons(): Boolean = v1

    /**
     * Read, hidden and liked content lists, feature added in 1.0
     *
     * Endpoint `listPersonRead` + `listPersonHidden` + `listPersonLiked`
     */
    fun listPersonReadHiddenLiked(): Boolean = v1

    /**
     * Community reports, feature added in 1.0
     *
     * Endpoint `createCommunityReport` + `resolveCommunityReport` and [it.vercruysse.lemmyapi.enums.ReportType.Communities]
     */
    fun communityReports(): Boolean = v1

    /**
     * TOTP Rework Feature added in 0.19
     *
     * Endpoint `generateTotpSecret` + `updateTotpSecret`
     */
    fun totpRework(): Boolean = v0x19Plus

    /**
     * User Import/Export Settings Feature added in 0.19
     *
     * Endpoint `exportUserSettings` + `importUserSettings`
     */
    fun userImportExportSettings(): Boolean = v0x19Plus

    /**
     * List LoginTokens Feature added in 0.19
     */
    fun listLoginTokens(): Boolean = v0x19Plus

    /**
     * Logout, invalidate current token Feature added in 0.19
     */
    fun logout(): Boolean = v0x19Plus

    /**
     * List comment/post votes, feature added in 0.19.2
     *
     * Endpoint `listPostLikes` + `listCommentLikes`
     */
    fun listVotes(): Boolean = v0x19x2Plus

    /**
     * List media for admin and user, feature added in 0.19.4
     */
    fun listMedia(): Boolean = v0x19x4Plus

    /**
     * List blocked urls, feature added in 0.19.4
     */
    fun listBlockedUrls(): Boolean = v0x19x4Plus

    /**
     * Hide posts, feature added in 0.19.4
     *
     * Endpoint `hidePost` + `hidePosts`
     */
    fun hidePost(): Boolean = v0x19x4Plus

    /**
     * Voting types reworked, changed in 0.19.4
     */
    fun votingTypeRework(): Boolean = v0x19x4Plus

    /**
     * Alt text field for images, feature added in 0.19.4
     */
    fun altText(): Boolean = v0x19x4Plus

    /**
     * Image details, feature added in 0.19.6
     */
    fun imageDetails(): Boolean = v0x19x6Plus

    /**
     * Get Registration application endpoint, feature added in 0.19.6
     */
    fun getRegistrationApplication(): Boolean = v0x19x6Plus

    /**
     * List Posts using query show_read, feature added in 0.19.6
     */
    fun postListQueryShowRead(): Boolean = v0x19x6Plus

    /**
     * List Posts using query show_nsfw feature added in 0.19.6
     */
    fun postListQueryShowNsfw(): Boolean = v0x19x6Plus

    /**
     * Search posts on title, feature added in 0.19.6
     */
    fun searchPostsOnTitle(): Boolean = v0x19x6Plus

    /**
     * Mark donation dialog as shown, feature added in 0.19.11
     */
    fun markDonationDialogShown(): Boolean = v0x19x11Plus
}
