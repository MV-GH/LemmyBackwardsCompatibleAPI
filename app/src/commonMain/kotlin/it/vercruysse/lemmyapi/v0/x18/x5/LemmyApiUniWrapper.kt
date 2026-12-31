package it.vercruysse.lemmyapi.v0.x18.x5

import io.ktor.client.HttpClient
import it.vercruysse.lemmyapi.AuthRejectedListener
import it.vercruysse.lemmyapi.BannedListener
import it.vercruysse.lemmyapi.LemmyApiBaseController
import it.vercruysse.lemmyapi.LemmyInstance
import it.vercruysse.lemmyapi.LemmyRequestClient
import it.vercruysse.lemmyapi.LemmyVersion
import it.vercruysse.lemmyapi.datatypes.ListCustomEmojis
import it.vercruysse.lemmyapi.datatypes.ListCustomEmojisResponse
import it.vercruysse.lemmyapi.datatypes.ListLoginsResponse
import it.vercruysse.lemmyapi.datatypes.ListNotifications
import it.vercruysse.lemmyapi.datatypes.MarkNotificationAsRead
import it.vercruysse.lemmyapi.datatypes.MyUserInfo
import it.vercruysse.lemmyapi.datatypes.PagedResponse
import it.vercruysse.lemmyapi.datatypes.UnreadCountsResponse
import it.vercruysse.lemmyapi.dto.ExportUserSettingsResponse
import it.vercruysse.lemmyapi.dto.ImportUserSettings
import it.vercruysse.lemmyapi.enums.NotificationDataType
import it.vercruysse.lemmyapi.enums.NotificationType
import it.vercruysse.lemmyapi.exception.LemmyBadRequestException
import it.vercruysse.lemmyapi.pictrs.PictrsService
import it.vercruysse.lemmyapi.utils.LegacyPaging
import it.vercruysse.lemmyapi.utils.hasUnsupportedLegacyFilters
import it.vercruysse.lemmyapi.utils.legacySearchTerm
import it.vercruysse.lemmyapi.utils.matchesLegacyFilters
import it.vercruysse.lemmyapi.utils.runCatchingPreservingCancellation
import it.vercruysse.lemmyapi.utils.toSlim
import it.vercruysse.lemmyapi.v0.LegacyFederatedInstances
import it.vercruysse.lemmyapi.v0.LegacyModlog
import it.vercruysse.lemmyapi.v0.enums.SearchType
import it.vercruysse.lemmyapi.v0.enums.SortType
import it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetCaptcha
import it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetPersonDetails
import it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetReportCount
import it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetUnreadCount
import it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetUnreadRegistrationApplicationCount
import it.vercruysse.lemmyapi.v0.x18.x5.datatypes.MarkPostAsRead
import it.vercruysse.lemmyapi.v0.x18.x5.datatypes.Search
import kotlin.map

internal class LemmyApiUniWrapper(client: HttpClient, apiBaseUrl: String, instance: LemmyInstance, actualVersion: LemmyVersion, baseUrl: String, auth: String?, onAuthRejected: AuthRejectedListener? = null, onBanned: BannedListener? = null) :
    LemmyApiBaseController(instance, actualVersion, auth) {
    private val api = LemmyApiController(LemmyRequestClient(client, apiBaseUrl, { this.auth }, sendAuthHeader = false, onAuthRejected = onAuthRejected, onBanned = onBanned, redactToken = true))
    private val pictrsApi = PictrsService(client, baseUrl) { this.auth }
    private val transformer = Transformer(auth ?: "")

    override var auth: String?
        get() = super.auth
        set(value) {
            super.auth = value
            transformer.auth = value ?: ""
        }

    // START

    /**
     * Gets the site, and your user data.
     *
     * @GET("site")
     */
    override suspend fun getSite(): Result<it.vercruysse.lemmyapi.datatypes.GetSiteResponse> = api.getSite(
        it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetSite(auth),
    ).map {
        transformer.toUni(it)
    }

    /**
     * Create your site.
     *
     * @POST("site")
     */
    override suspend fun createSite(
        form: it.vercruysse.lemmyapi.datatypes.CreateSite,
    ): Result<it.vercruysse.lemmyapi.datatypes.SiteResponse> = api.createSite(transformer.fromUni(form)).map { transformer.toUni(it) }

    /**
     * Edit your site.
     *
     * @PUT("site")
     */
    override suspend fun editSite(form: it.vercruysse.lemmyapi.datatypes.EditSite): Result<it.vercruysse.lemmyapi.datatypes.SiteResponse> =
        api.editSite(transformer.fromUni(form)).map { transformer.toUni(it) }

    /**
     * Get the modlog.
     *
     * @GET("modlog")
     */
    override suspend fun getModlog(
        form: it.vercruysse.lemmyapi.datatypes.GetModlog,
    ): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.ModlogView>> = LegacyPaging.pagedResponse(
        form.page_cursor,
        filter = { view -> LegacyModlog.matches(view, form) },
    ) { page ->
        if (LegacyModlog.hasNoLegacyType(form)) {
            Result.success(PagedResponse(emptyList()))
        } else {
            api.getModlog(transformer.fromUni(form).copy(page = page)).map { PagedResponse(LegacyModlog.sort(transformer.toUni(it))) }
        }
    }

    /**
     * Search lemmy.
     *
     * @GET("search")
     */
    override suspend fun search(form: it.vercruysse.lemmyapi.datatypes.Search): Result<it.vercruysse.lemmyapi.datatypes.SearchResponse> =
        LegacyPaging.withPage(form.page_cursor) { page ->
            api.search(transformer.fromUni(form).copy(page = page)).map(transformer::toUni).map {
                val hasItems = it.comments.isNotEmpty() || it.posts.isNotEmpty() || it.communities.isNotEmpty() || it.persons.isNotEmpty()
                it.copy(next_page = LegacyPaging.next(page, hasItems), prev_page = LegacyPaging.prev(page))
            }
        }

    /**
     * Fetch a non-local / federated object.
     *
     * @GET("resolve_object")
     */
    override suspend fun resolveObject(
        form: it.vercruysse.lemmyapi.datatypes.ResolveObject,
    ): Result<it.vercruysse.lemmyapi.datatypes.ResolveObjectView> =
        api.resolveObject(transformer.fromUni(form)).mapCatching(transformer::toUni)

    /**
     * Get / fetch a community.
     *
     * @GET("community")
     */
    override suspend fun getCommunity(
        form: it.vercruysse.lemmyapi.datatypes.GetCommunity,
    ): Result<it.vercruysse.lemmyapi.datatypes.GetCommunityResponse> =
        api.getCommunity(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Create a new community.
     *
     * @POST("community")
     */
    override suspend fun createCommunity(
        form: it.vercruysse.lemmyapi.datatypes.CreateCommunity,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommunityResponse> = runCatchingPreservingCancellation {
        val hide = legacyHidden(form.visibility) == true
        if (hide) checkCanChangeHidden()
        val response = api.createCommunity(transformer.fromUni(form)).getOrThrow()
        transformer.toUni(if (hide) runCatchingPreservingCancellation { setHidden(response, true) }.getOrDefault(response) else response)
    }

    /**
     * Edit a community.
     *
     * @PUT("community")
     */
    override suspend fun editCommunity(
        form: it.vercruysse.lemmyapi.datatypes.EditCommunity,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommunityResponse> = runCatchingPreservingCancellation {
        val hide = legacyHidden(form.visibility)
        val change = hide != null && isHidden(form.community_id) != hide
        if (change) checkCanChangeHidden()
        val response = api.editCommunity(transformer.fromUni(form)).getOrThrow()
        transformer.toUni(if (change) setHidden(response, hide) else response)
    }

    private suspend fun setHidden(
        response: it.vercruysse.lemmyapi.v0.x18.x5.datatypes.CommunityResponse,
        hidden: Boolean,
    ): it.vercruysse.lemmyapi.v0.x18.x5.datatypes.CommunityResponse {
        val community = response.community_view.community
        api.hideCommunity(it.vercruysse.lemmyapi.v0.x18.x5.datatypes.HideCommunity(community_id = community.id, hidden = hidden, auth = auth ?: "")).getOrThrow()
        return response.copy(community_view = response.community_view.copy(community = community.copy(hidden = hidden)))
    }

    /**
     * List communities, with various filters.
     *
     * @GET("community/list")
     */
    override suspend fun listCommunities(
        form: it.vercruysse.lemmyapi.datatypes.ListCommunities,
    ): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.CommunityView>> =
        LegacyPaging.paged(form.page_cursor) { page ->
            val request = transformer.fromUni(form).copy(page = page)
            val searchTerm = form.search_term
            if (searchTerm == null) {
                api.listCommunities(request).map { it.communities.map(transformer::toUni) }
            } else {
                // The community list has no search term before 1.0
                api.search(
                    Search(
                        q = searchTerm,
                        type_ = SearchType.Communities,
                        sort = request.sort,
                        listing_type = request.type_,
                        page = request.page,
                        limit = request.limit,
                        auth = request.auth,
                    ),
                ).map { it.communities.map(transformer::toUni) }
            }
        }

    /**
     * Follow / subscribe to a community.
     *
     * @POST("community/follow")
     */
    override suspend fun followCommunity(
        form: it.vercruysse.lemmyapi.datatypes.FollowCommunity,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommunityResponse> =
        api.followCommunity(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Block a community.
     *
     * @POST("community/block")
     */
    override suspend fun blockCommunity(
        form: it.vercruysse.lemmyapi.datatypes.BlockCommunity,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommunityResponse> =
        api.blockCommunity(transformer.fromUni(form)).map { resp ->
            it.vercruysse.lemmyapi.datatypes.CommunityResponse(
                transformer.toUni(resp.community_view),
                emptyList(),
            )
        }

    /**
     * Delete a community.
     *
     * @POST("community/delete")
     */
    override suspend fun deleteCommunity(
        form: it.vercruysse.lemmyapi.datatypes.DeleteCommunity,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommunityResponse> =
        api.deleteCommunity(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * A moderator remove for a community.
     *
     * @POST("community/remove")
     */
    override suspend fun removeCommunity(
        form: it.vercruysse.lemmyapi.datatypes.RemoveCommunity,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommunityResponse> =
        api.removeCommunity(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Transfer your community to an existing moderator.
     *
     * @POST("community/transfer")
     */
    override suspend fun transferCommunity(
        form: it.vercruysse.lemmyapi.datatypes.TransferCommunity,
    ): Result<it.vercruysse.lemmyapi.datatypes.GetCommunityResponse> =
        api.transferCommunity(transformer.fromUni(form)).map { communityResponse ->
            val uniCommunityResponse = transformer.toUni(communityResponse)
            it.vercruysse.lemmyapi.datatypes.GetCommunityResponse(
                community_view = uniCommunityResponse.community_view,
                site = null,
                moderators = emptyList(),
                discussion_languages = uniCommunityResponse.discussion_languages,
            )
        }

    /**
     * Ban a user from a community.
     *
     * @POST("community/ban_user")
     */
    override suspend fun banFromCommunity(
        form: it.vercruysse.lemmyapi.datatypes.BanFromCommunity,
    ): Result<it.vercruysse.lemmyapi.datatypes.PersonResponse> =
        api.banFromCommunity(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Add a moderator to your community.
     *
     * @POST("community/mod")
     */
    override suspend fun addModToCommunity(
        form: it.vercruysse.lemmyapi.datatypes.AddModToCommunity,
    ): Result<it.vercruysse.lemmyapi.datatypes.AddModToCommunityResponse> =
        api.addModToCommunity(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Fetch federated instances.
     *
     * @GET("federated_instances")
     */
    override suspend fun getFederatedInstances(form: it.vercruysse.lemmyapi.datatypes.GetFederatedInstances): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.FederatedInstanceView>> =
        LegacyPaging.withPage(form.page_cursor) { page ->
            api.getFederatedInstances(it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetFederatedInstances(auth)).map { resp ->
                val instances = resp.federated_instances
                LegacyFederatedInstances.page(
                    form,
                    page,
                    instances?.linked.orEmpty().map(transformer::toUniFederated),
                    instances?.allowed.orEmpty().map(transformer::toUniFederated),
                    instances?.blocked.orEmpty().map(transformer::toUniFederated),
                )
            }
        }

    /**
     * Get / fetch a post.
     *
     * @GET("post")
     */
    override suspend fun getPost(form: it.vercruysse.lemmyapi.datatypes.GetPost): Result<it.vercruysse.lemmyapi.datatypes.GetPostResponse> =
        api.getPost(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Edit a post.
     *
     * @PUT("post")
     */
    override suspend fun editPost(form: it.vercruysse.lemmyapi.datatypes.EditPost): Result<it.vercruysse.lemmyapi.datatypes.PostResponse> =
        api.editPost(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Create a post.
     *
     * @POST("post")
     */
    override suspend fun createPost(
        form: it.vercruysse.lemmyapi.datatypes.CreatePost,
    ): Result<it.vercruysse.lemmyapi.datatypes.PostResponse> =
        api.createPost(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Get / fetch posts, with various filters.
     *
     * @GET("post/list")
     */
    override suspend fun getPosts(
        form: it.vercruysse.lemmyapi.datatypes.GetPosts,
    ): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.PostView>> {
        if (form.hasUnsupportedLegacyFilters()) return notSupported()
        val searchTerm = form.legacySearchTerm()
        if (searchTerm == null) {
            return LegacyPaging.paged(form.page_cursor) { page ->
                api.getPosts(transformer.fromUni(form).copy(page = page)).map { it.posts.map(transformer::toUni) }
            }
        }

        // The post list has no search term or creator before 1.0
        return LegacyPaging.paged(form.page_cursor) { page ->
            val request = transformer.fromUni(form)
            api.search(
                Search(
                    q = searchTerm,
                    community_id = request.community_id,
                    community_name = request.community_name,
                    creator_id = form.creator_id,
                    type_ = SearchType.Posts,
                    sort = request.sort,
                    listing_type = request.type_,
                    page = page,
                    limit = request.limit,
                    auth = request.auth,
                ),
            ).map { it.posts.map(transformer::toUni) }
        }
    }

    /**
     * Delete a post.
     *
     * @POST("post/delete")
     */
    override suspend fun deletePost(
        form: it.vercruysse.lemmyapi.datatypes.DeletePost,
    ): Result<it.vercruysse.lemmyapi.datatypes.PostResponse> =
        api.deletePost(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * A moderator remove for a post.
     *
     * @POST("post/remove")
     */
    override suspend fun removePost(
        form: it.vercruysse.lemmyapi.datatypes.RemovePost,
    ): Result<it.vercruysse.lemmyapi.datatypes.PostResponse> =
        api.removePost(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Mark a post as read.
     *
     * @POST("post/mark_as_read")
     */
    override suspend fun markPostAsRead(form: it.vercruysse.lemmyapi.datatypes.MarkPostAsRead): Result<it.vercruysse.lemmyapi.datatypes.PostResponse> =
        api.markPostAsRead(
            MarkPostAsRead(
                post_id = form.post_id,
                read = form.read,
                auth = auth ?: "",
            ),
        ).map(transformer::toUni)

    /**
     * Mark multiple posts as read.
     *
     * Maps v19 logic
     *
     * @POST("post/mark_as_read")
     */
    override suspend fun markManyPostsAsRead(form: it.vercruysse.lemmyapi.datatypes.MarkManyPostsAsRead): Result<Unit> = runCatchingPreservingCancellation {
        form.post_ids.forEach { postId -> api.markPostAsRead(MarkPostAsRead(post_id = postId, read = form.read, auth = auth ?: "")).getOrThrow() }
    }

    /**
     * A moderator can lock a post ( IE disable new comments ).
     *
     * @POST("post/lock")
     */
    override suspend fun lockPost(form: it.vercruysse.lemmyapi.datatypes.LockPost): Result<it.vercruysse.lemmyapi.datatypes.PostResponse> =
        api.lockPost(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * A moderator can feature a community post ( IE stick it to the top of a community ).
     *
     * @POST("post/feature")
     */
    override suspend fun featurePost(
        form: it.vercruysse.lemmyapi.datatypes.FeaturePost,
    ): Result<it.vercruysse.lemmyapi.datatypes.PostResponse> =
        api.featurePost(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Like / vote on a post.
     *
     * @POST("post/like")
     */
    override suspend fun createPostLike(
        form: it.vercruysse.lemmyapi.datatypes.CreatePostLike,
    ): Result<it.vercruysse.lemmyapi.datatypes.PostResponse> =
        api.createPostLike(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Save a post.
     *
     * @PUT("post/save")
     */
    override suspend fun savePost(form: it.vercruysse.lemmyapi.datatypes.SavePost): Result<it.vercruysse.lemmyapi.datatypes.PostResponse> =
        api.savePost(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Report a post.
     *
     * @POST("post/report")
     */
    override suspend fun createPostReport(
        form: it.vercruysse.lemmyapi.datatypes.CreatePostReport,
    ): Result<it.vercruysse.lemmyapi.datatypes.PostReportResponse> =
        api.createPostReport(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Resolve a post report. Only a mod can do this.
     *
     * @PUT("post/report/resolve")
     */
    override suspend fun resolvePostReport(
        form: it.vercruysse.lemmyapi.datatypes.ResolvePostReport,
    ): Result<it.vercruysse.lemmyapi.datatypes.PostReportResponse> =
        api.resolvePostReport(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * List reports.
     */
    override suspend fun listReports(
        form: it.vercruysse.lemmyapi.datatypes.ListReports,
    ): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.ReportCombinedView>> = LegacyPaging.pagedResponse(
        form.page_cursor,
        filter = { report -> report.matchesLegacyFilters(form) },
    ) { page ->
        when (form.type_) {
            it.vercruysse.lemmyapi.enums.ReportType.Communities -> notSupported()

            it.vercruysse.lemmyapi.enums.ReportType.Posts -> {
                api.listPostReports(transformer.fromUniP(form).copy(page = page)).map { resp ->
                    PagedResponse(resp.post_reports.map(transformer::toUni))
                }
            }

            it.vercruysse.lemmyapi.enums.ReportType.Comments -> {
                api.listCommentReports(transformer.fromUniC(form).copy(page = page)).map { resp ->
                    PagedResponse(resp.comment_reports.map(transformer::toUni))
                }
            }

            it.vercruysse.lemmyapi.enums.ReportType.PrivateMessages -> if (form.post_id != null || form.community_id != null) {
                Result.success(PagedResponse(emptyList()))
            } else {
                api.listPrivateMessageReports(transformer.fromUniPm(form).copy(page = page)).map { resp ->
                    PagedResponse(resp.private_message_reports.map(transformer::toUni))
                }
            }

            it.vercruysse.lemmyapi.enums.ReportType.All -> {
                runCatchingPreservingCancellation {
                    val postsResp = api.listPostReports(transformer.fromUniP(form).copy(page = page)).getOrThrow()
                    val commentsResp = api.listCommentReports(transformer.fromUniC(form).copy(page = page)).getOrThrow()
                    val privateMessagesResp = api.listPrivateMessageReports(transformer.fromUniPm(form).copy(page = page)).getOrThrow()

                    PagedResponse(
                        it.vercruysse.lemmyapi.utils.weaveReports(
                            oldestFirst = false,
                            postsResp.post_reports.map(transformer::toUni),
                            commentsResp.comment_reports.map(transformer::toUni),
                            privateMessagesResp.private_message_reports.map(transformer::toUni),
                        ),
                    )
                }
            }
        }
    }

    /**
     * Fetch metadata for any given site.
     *
     * @GET("post/site_metadata")
     */
    override suspend fun getSiteMetadata(
        form: it.vercruysse.lemmyapi.datatypes.GetSiteMetadata,
    ): Result<it.vercruysse.lemmyapi.datatypes.GetSiteMetadataResponse> =
        api.getSiteMetadata(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Get / fetch comment.
     *
     * @GET("comment")
     */
    override suspend fun getComment(
        form: it.vercruysse.lemmyapi.datatypes.GetComment,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommentResponse> =
        api.getComment(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Create a comment.
     *
     * @POST("comment")
     */
    override suspend fun createComment(
        form: it.vercruysse.lemmyapi.datatypes.CreateComment,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommentResponse> =
        api.createComment(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Edit a comment.
     *
     * @PUT("comment")
     */
    override suspend fun editComment(
        form: it.vercruysse.lemmyapi.datatypes.EditComment,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommentResponse> =
        api.editComment(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Get / fetch comments.
     *
     * @GET("comment/list")
     */
    override suspend fun getComments(
        form: it.vercruysse.lemmyapi.datatypes.GetComments,
    ): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.CommentView>> {
        if (form.hasUnsupportedLegacyFilters()) return notSupported()
        val searchTerm = form.legacySearchTerm()
        if (searchTerm == null) {
            return LegacyPaging.paged(form.page_cursor) { page ->
                if (form.max_depth != null && page > 1) {
                    Result.success(emptyList())
                } else {
                    api.getComments(transformer.fromUni(form).copy(page = page)).map { it.comments.map(transformer::toUni) }
                }
            }.map { if (form.max_depth != null) it.copy(next_page = null, prev_page = null) else it } // Tree fetches ignore page
        }

        // The comment list has no search term or creator before 1.0
        return LegacyPaging.paged(form.page_cursor) { page ->
            val request = transformer.fromUni(form)
            api.search(
                Search(
                    q = searchTerm,
                    community_id = request.community_id,
                    community_name = request.community_name,
                    creator_id = form.creator_id,
                    type_ = SearchType.Comments,
                    sort = SortType.fromUniCommentSort(form.sort),
                    listing_type = request.type_,
                    page = page,
                    limit = request.limit,
                    auth = request.auth,
                ),
            ).map { it.comments.map(transformer::toUni) }
        }
    }

    /**
     * Delete a comment.
     *
     * @POST("comment/delete")
     */
    override suspend fun deleteComment(
        form: it.vercruysse.lemmyapi.datatypes.DeleteComment,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommentResponse> =
        api.deleteComment(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * A moderator remove for a comment.
     *
     * @POST("comment/remove")
     */
    override suspend fun removeComment(
        form: it.vercruysse.lemmyapi.datatypes.RemoveComment,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommentResponse> =
        api.removeComment(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Distinguishes a comment (speak as moderator)
     *
     * @POST("comment/distinguish")
     */
    override suspend fun distinguishComment(
        form: it.vercruysse.lemmyapi.datatypes.DistinguishComment,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommentResponse> =
        api.distinguishComment(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Like / vote on a comment.
     *
     * @POST("comment/like")
     */
    override suspend fun createCommentLike(
        form: it.vercruysse.lemmyapi.datatypes.CreateCommentLike,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommentResponse> =
        api.createCommentLike(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Save a comment.
     *
     * @PUT("comment/save")
     */
    override suspend fun saveComment(
        form: it.vercruysse.lemmyapi.datatypes.SaveComment,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommentResponse> =
        api.saveComment(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Report a comment.
     *
     * @POST("comment/report")
     */
    override suspend fun createCommentReport(
        form: it.vercruysse.lemmyapi.datatypes.CreateCommentReport,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommentReportResponse> =
        api.createCommentReport(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Resolve a comment report. Only a mod can do this.
     *
     * @PUT("comment/report/resolve")
     */
    override suspend fun resolveCommentReport(
        form: it.vercruysse.lemmyapi.datatypes.ResolveCommentReport,
    ): Result<it.vercruysse.lemmyapi.datatypes.CommentReportResponse> =
        api.resolveCommentReport(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Edit a private message.
     *
     * @PUT("private_message")
     */
    override suspend fun editPrivateMessage(
        form: it.vercruysse.lemmyapi.datatypes.EditPrivateMessage,
    ): Result<it.vercruysse.lemmyapi.datatypes.PrivateMessageResponse> =
        api.editPrivateMessage(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Create a private message.
     *
     * @POST("private_message")
     */
    override suspend fun createPrivateMessage(
        form: it.vercruysse.lemmyapi.datatypes.CreatePrivateMessage,
    ): Result<it.vercruysse.lemmyapi.datatypes.PrivateMessageResponse> =
        api.createPrivateMessage(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Delete a private message.
     *
     * @POST("private_message/delete")
     */
    override suspend fun deletePrivateMessage(
        form: it.vercruysse.lemmyapi.datatypes.DeletePrivateMessage,
    ): Result<it.vercruysse.lemmyapi.datatypes.PrivateMessageResponse> =
        api.deletePrivateMessage(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Create a report for a private message.
     *
     * @POST("private_message/report")
     */
    override suspend fun createPrivateMessageReport(
        form: it.vercruysse.lemmyapi.datatypes.CreatePrivateMessageReport,
    ): Result<it.vercruysse.lemmyapi.datatypes.PrivateMessageReportResponse> =
        api.createPrivateMessageReport(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Resolve a report for a private message.
     *
     * @PUT("private_message/report/resolve")
     */
    override suspend fun resolvePrivateMessageReport(
        form: it.vercruysse.lemmyapi.datatypes.ResolvePrivateMessageReport,
    ): Result<it.vercruysse.lemmyapi.datatypes.PrivateMessageReportResponse> =
        api.resolvePrivateMessageReport(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Get the details for a person.
     *
     * @GET("user")
     */
    override suspend fun getPersonDetails(
        form: it.vercruysse.lemmyapi.datatypes.GetPersonDetails,
    ): Result<it.vercruysse.lemmyapi.datatypes.GetPersonDetailsResponse> =
        api.getPersonDetails(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Register a new user.
     *
     * @POST("user/register")
     */
    override suspend fun register(form: it.vercruysse.lemmyapi.datatypes.Register): Result<it.vercruysse.lemmyapi.datatypes.LoginResponse> =
        api.register(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Fetch a Captcha.
     *
     * @GET("user/get_captcha")
     */
    override suspend fun getCaptcha(): Result<it.vercruysse.lemmyapi.datatypes.GetCaptchaResponse> =
        api.getCaptcha(GetCaptcha(auth)).map(transformer::toUni)

    /**
     * Mark a notification as read
     */
    override suspend fun markNotificationAsRead(form: MarkNotificationAsRead): Result<Unit> =
        when (form._kind) {
            NotificationType.Mention -> api.markPersonMentionAsRead(transformer.fromUniM(form)).map { }
            NotificationType.Reply -> api.markCommentReplyAsRead(transformer.fromUniR(form)).map { }
            NotificationType.PrivateMessage -> api.markPrivateMessageAsRead(transformer.fromUniP(form)).map { }
            NotificationType.Subscribed, NotificationType.ModAction -> notSupported()
            null -> notSupported()
        }

    /**
     * List notifications.
     */
    override suspend fun listNotifications(form: ListNotifications): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.NotificationView>> = LegacyPaging.pagedResponse(form.page_cursor) { page ->
        when (form.type_) {
            NotificationDataType.All ->
                runCatchingPreservingCancellation {
                    val replies = api.getReplies(transformer.fromUniR(form).copy(page = page)).getOrThrow().replies.map(transformer::toUni)
                    val mentionReplies = api.getPersonMentions(transformer.fromUniM(form).copy(page = page)).getOrThrow().mentions.map(transformer::toUni)
                    val privateMessages = api.getPrivateMessages(transformer.fromUniP(form).copy(page = page)).getOrThrow().private_messages.map(transformer::toUniPMV)

                    PagedResponse(it.vercruysse.lemmyapi.utils.weaveNotificationsNewestFirst(replies, mentionReplies, privateMessages))
                }

            NotificationDataType.Reply ->
                api.getReplies(transformer.fromUniR(form).copy(page = page)).map { resp ->
                    PagedResponse(resp.replies.map(transformer::toUni))
                }

            NotificationDataType.Mention ->
                api.getPersonMentions(transformer.fromUniM(form).copy(page = page)).map { resp ->
                    PagedResponse(resp.mentions.map(transformer::toUni))
                }

            NotificationDataType.PrivateMessage ->
                api.getPrivateMessages(transformer.fromUniP(form).copy(page = page)).map { resp ->
                    PagedResponse(resp.private_messages.map(transformer::toUniPMV))
                }

            NotificationDataType.Subscribed, NotificationDataType.ModAction -> Result.success(PagedResponse(emptyList()))
        }
    }

    /**
     * Ban a person from your site.
     *
     * @POST("user/ban")
     */
    override suspend fun banPerson(
        form: it.vercruysse.lemmyapi.datatypes.BanPerson,
    ): Result<it.vercruysse.lemmyapi.datatypes.PersonResponse> =
        api.banPerson(transformer.fromUni(form)).map { resp ->
            it.vercruysse.lemmyapi.datatypes.PersonResponse(transformer.toUni(resp.person_view))
        }

    /**
     * Get a list of banned users
     *
     * @GET("user/banned")
     */
    override suspend fun getBannedPersons(): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.PersonView>> =
        api.getBannedPersons(it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetBannedPersons(auth ?: "")).map { resp ->
            PagedResponse(resp.banned.map(transformer::toUni))
        }

    /**
     * Block a person.
     *
     * @POST("user/block")
     */
    override suspend fun blockPerson(
        form: it.vercruysse.lemmyapi.datatypes.BlockPerson,
    ): Result<it.vercruysse.lemmyapi.datatypes.PersonResponse> =
        api.blockPerson(transformer.fromUni(form)).map { resp ->
            it.vercruysse.lemmyapi.datatypes.PersonResponse(transformer.toUni(resp.person_view))
        }

    /**
     * Log into lemmy.
     *
     * @POST("user/login")
     */
    override suspend fun login(form: it.vercruysse.lemmyapi.datatypes.Login): Result<it.vercruysse.lemmyapi.datatypes.LoginResponse> =
        api.login(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Delete your account.
     *
     * @POST("user/delete_account")
     */
    override suspend fun deleteAccount(form: it.vercruysse.lemmyapi.datatypes.DeleteAccount): Result<Unit> =
        api.deleteAccount(transformer.fromUni(form))

    /**
     * Reset your password.
     *
     * @POST("user/password_reset")
     */
    override suspend fun resetPassword(form: it.vercruysse.lemmyapi.datatypes.ResetPassword): Result<Unit> =
        api.passwordReset(transformer.fromUni(form))

    /**
     * Change your password from an email / token based reset.
     *
     * @POST("user/password_change")
     */
    override suspend fun changePasswordAfterReset(form: it.vercruysse.lemmyapi.datatypes.ChangePasswordAfterReset): Result<Unit> =
        api.passwordChangeAfterReset(transformer.fromUni(form))

    /**
     * Mark all replies as read.
     *
     * @POST("user/mark_all_as_read")
     */
    override suspend fun markAllNotificationsAsRead(): Result<Unit> =
        api.markAllAsRead(it.vercruysse.lemmyapi.v0.x18.x5.datatypes.MarkAllAsRead(auth ?: "")).map {}

    /**
     * Save your user settings.
     *
     * @PUT("user/save_user_settings")
     */
    override suspend fun saveUserSettings(
        form: it.vercruysse.lemmyapi.datatypes.SaveUserSettings,
    ): Result<Unit> = api.saveUserSettings(transformer.fromUni(form))

    /**
     * Change your user password.
     *
     * @PUT("user/change_password")
     */
    override suspend fun changePassword(
        form: it.vercruysse.lemmyapi.datatypes.ChangePassword,
    ): Result<it.vercruysse.lemmyapi.datatypes.LoginResponse> =
        api.changePassword(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Get your unread counts
     *
     */
    override suspend fun getUnreadCounts(): Result<UnreadCountsResponse> = runCatchingPreservingCancellation {
        val d = api.getUnreadCount(GetUnreadCount(auth ?: "")).getOrThrow()
        val reportCount = api.getReportCount(GetReportCount(null, auth ?: "")).getOrNull()
        val applicationCount = api.getUnreadRegistrationApplicationCount(GetUnreadRegistrationApplicationCount(auth ?: "")).getOrNull()

        UnreadCountsResponse(
            notification_count = d.replies + d.mentions + d.private_messages,
            report_count = reportCount?.let { it.post_reports + it.comment_reports + (it.private_message_reports ?: 0L) },
            registration_application_count = applicationCount?.registration_applications,
        )
    }

    /**
     * Verify your email
     *
     * @POST("user/verify_email")
     */
    override suspend fun verifyEmail(form: it.vercruysse.lemmyapi.datatypes.VerifyEmail): Result<Unit> =
        api.verifyEmail(transformer.fromUni(form))

    /**
     * Mark donation dialog as shown.
     *
     * @POST("user/donation_dialog_shown")
     */
    override suspend fun markDonationDialogShown(): Result<Unit> = notSupported()

    /**
     * Add an admin to your site.
     *
     * @POST("admin/add")
     */
    override suspend fun addAdmin(
        form: it.vercruysse.lemmyapi.datatypes.AddAdmin,
    ): Result<it.vercruysse.lemmyapi.datatypes.AddAdminResponse> =
        api.addAdmin(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * List the registration applications.
     *
     * @GET("admin/registration_application/list")
     */
    override suspend fun listRegistrationApplications(
        form: it.vercruysse.lemmyapi.datatypes.ListRegistrationApplications,
    ): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.RegistrationApplicationView>> =
        LegacyPaging.paged(form.page_cursor) { page ->
            api.listRegistrationApplications(transformer.fromUni(form).copy(page = page)).map { it.registration_applications.map(transformer::toUni) }
        }

    /**
     * Approve a registration application
     *
     * @PUT("admin/registration_application/approve")
     */
    override suspend fun approveRegistrationApplication(
        form: it.vercruysse.lemmyapi.datatypes.ApproveRegistrationApplication,
    ): Result<it.vercruysse.lemmyapi.datatypes.RegistrationApplicationResponse> =
        api.approveRegistrationApplication(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Purge / Delete a person from the database.
     *
     * @POST("admin/purge/person")
     */
    override suspend fun purgePerson(form: it.vercruysse.lemmyapi.datatypes.PurgePerson): Result<Unit> =
        api.purgePerson(transformer.fromUni(form))

    /**
     * Purge / Delete a community from the database.
     *
     * @POST("admin/purge/community")
     */
    override suspend fun purgeCommunity(form: it.vercruysse.lemmyapi.datatypes.PurgeCommunity): Result<Unit> =
        api.purgeCommunity(transformer.fromUni(form))

    /**
     * Purge / Delete a post from the database.
     *
     * @POST("admin/purge/post")
     */
    override suspend fun purgePost(form: it.vercruysse.lemmyapi.datatypes.PurgePost): Result<Unit> =
        api.purgePost(transformer.fromUni(form))

    /**
     * Purge / Delete a comment from the database.
     *
     * @POST("admin/purge/comment")
     */
    override suspend fun purgeComment(form: it.vercruysse.lemmyapi.datatypes.PurgeComment): Result<Unit> =
        api.purgeComment(transformer.fromUni(form))

    /**
     * Edit an existing custom emoji
     *
     * @PUT("custom_emoji")
     */
    override suspend fun editCustomEmoji(
        form: it.vercruysse.lemmyapi.datatypes.EditCustomEmoji,
    ): Result<it.vercruysse.lemmyapi.datatypes.CustomEmojiResponse> =
        runCatchingPreservingCancellation {
            transformer.toUni(api.editCustomEmoji(transformer.fromUni(withCurrentCustomEmoji(form))).getOrThrow())
        }

    /**
     * Create a new custom emoji
     *
     * @POST("custom_emoji")
     */
    override suspend fun createCustomEmoji(
        form: it.vercruysse.lemmyapi.datatypes.CreateCustomEmoji,
    ): Result<it.vercruysse.lemmyapi.datatypes.CustomEmojiResponse> =
        api.createCustomEmoji(transformer.fromUni(form)).map(transformer::toUni)

    /**
     * Delete a custom emoji
     *
     * @POST("custom_emoji/delete")
     */
    override suspend fun deleteCustomEmoji(
        form: it.vercruysse.lemmyapi.datatypes.DeleteCustomEmoji,
    ): Result<Unit> = api.deleteCustomEmoji(transformer.fromUni(form))

    /**
     * List custom emojis
     *
     * @GET("custom_emoji/list")
     */
    override suspend fun listCustomEmojis(form: ListCustomEmojis): Result<ListCustomEmojisResponse> =
        api.getSite(it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetSite(auth)).map {
            ListCustomEmojisResponse(it.custom_emojis.map(transformer::toUni))
        }

    /**
     * Block an instance.
     *
     * @POST("site/block")
     */
    override suspend fun userBlockInstanceCommunities(
        form: it.vercruysse.lemmyapi.datatypes.UserBlockInstanceCommunitiesParams,
    ): Result<Unit> = notSupported()

    // possible supported by using old logic, but not be worth the effort

    /**
     * Generate a TOTP / two-factor secret.
     *
     * Afterwards you need to call `/user/totp/update` with a valid token to enable it.
     *
     * @POST("user/totp/generate")
     */
    override suspend fun generateTotpSecret(): Result<it.vercruysse.lemmyapi.datatypes.GenerateTotpSecretResponse> = notSupported()

    /**
     * Enable / Disable TOTP / two-factor authentication.
     *
     * To enable, you need to first call `/user/totp/generate` and then pass a valid token to this.
     *
     * Disabling is only possible if 2FA was previously enabled. Again it is necessary to pass a valid token.
     *
     * @POST("user/totp/update")
     */
    override suspend fun editTotp(
        form: it.vercruysse.lemmyapi.datatypes.EditTotp,
    ): Result<it.vercruysse.lemmyapi.datatypes.EditTotpResponse> = notSupported()

    /**
     * Export a backup of your user settings, including your saved content,
     * followed communities, and blocks.
     *
     * @GET("user/export_settings")
     */
    override suspend fun exportUserSettings(): Result<ExportUserSettingsResponse> = notSupported()

    /**
     * Import a backup of your user settings.
     *
     * @POST("user/import_settings")
     */
    override suspend fun importUserSettings(form: ImportUserSettings): Result<Unit> = notSupported()

    /**
     * List login tokens for your user
     *
     * @GET("user/list_logins")
     */
    override suspend fun listLogins(): Result<ListLoginsResponse> = notSupported()

    /**
     * Returns an error message if your auth token is invalid
     *
     * @GET("user/validate_auth")
     */
    override suspend fun validateAuth(): Result<Unit> =
        // This request can only fail if the auth token is invalid
        api.getPersonMentions(it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetPersonMentions(auth = auth ?: "")).map { }

    /**
     * Get data of current user
     *
     * @GET("/account")
     */
    override suspend fun getMyUser(): Result<MyUserInfo> =
        api.getSite(it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetSite(auth))
            .mapCatching { it.my_user ?: throw LemmyBadRequestException(401, "not_logged_in") }
            .map { transformer.toUni(it) }

    /**
     * Logout your user
     *
     * @POST("user/logout")
     */
    override suspend fun logout(): Result<Unit> = notSupported()

    /**
     * List a post's likes. Admin-only.
     *
     * @GET("post/like/list")
     */
    override suspend fun listPostLikes(
        form: it.vercruysse.lemmyapi.datatypes.ListPostLikes,
    ): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.VoteView>> = notSupported()

    /**
     * List a comment's likes. Admin-only.
     *
     * @GET("comment/like/list")
     */
    override suspend fun listCommentLikes(
        form: it.vercruysse.lemmyapi.datatypes.ListCommentLikes,
    ): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.VoteView>> = notSupported()

    /**
     * List all the media for your user
     *
     * @GET("account/list_media")
     */
    override suspend fun listMedia(
        form: it.vercruysse.lemmyapi.datatypes.ListMedia,
    ): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.LocalImageView>> = notSupported()

    /**
     * List all the media known to your instance.
     *
     * @GET("admin/list_all_media")
     */
    override suspend fun listMediaAdmin(
        form: it.vercruysse.lemmyapi.datatypes.ListMedia,
    ): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.LocalImageView>> = notSupported()

    /**
     * Hide a post from list views.
     *
     * @POST("post/hide")
     */
    override suspend fun hidePost(form: it.vercruysse.lemmyapi.datatypes.HidePost): Result<it.vercruysse.lemmyapi.datatypes.PostResponse> = notSupported()

    override suspend fun hidePosts(form: it.vercruysse.lemmyapi.datatypes.HidePosts): Result<Unit> = notSupported()

    /**
     * Get the application a user submitted when they first registered their account
     *
     * @GET("admin/registration_application")
     */
    override suspend fun getRegistrationApplication(
        form: it.vercruysse.lemmyapi.datatypes.GetRegistrationApplication,
    ): Result<it.vercruysse.lemmyapi.datatypes.RegistrationApplicationResponse> = notSupported()

    /**
     * List the content for a person.
     *
     * @GET("person/content")
     */
    override suspend fun listPersonContent(
        form: it.vercruysse.lemmyapi.datatypes.ListPersonContent,
    ): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.PostCommentCombinedView>> = LegacyPaging.pagedResponse(form.page_cursor) { page ->
        val getPersonDetailsForm = GetPersonDetails(
            username = form.username,
            person_id = form.person_id,
            community_id = form.community_id,
            page = page,
            limit = form.limit,
            auth = auth,
        )
        api.getPersonDetails(getPersonDetailsForm).map { response ->
            val comments = when (form.type_) {
                it.vercruysse.lemmyapi.enums.PersonContentType.Posts -> emptyList()
                else -> response.comments.map { transformer.toUni(it) }
            }
            val posts = when (form.type_) {
                it.vercruysse.lemmyapi.enums.PersonContentType.Comments -> emptyList()
                else -> response.posts.map { transformer.toUni(it) }
            }
            PagedResponse(items = it.vercruysse.lemmyapi.utils.weaveNewestFirst(comments, posts))
        }
    }

    override suspend fun uploadImage(image: ByteArray): Result<it.vercruysse.lemmyapi.datatypes.UploadImageResponse> =
        pictrsApi.uploadImage(image)

    override suspend fun uploadCommunityBanner(
        image: ByteArray,
        form: it.vercruysse.lemmyapi.datatypes.CommunityIdQuery,
    ): Result<it.vercruysse.lemmyapi.datatypes.UploadImageResponse> =
        uploadAndApplyImage(image) { imageUrl ->
            api.editCommunity(
                it.vercruysse.lemmyapi.v0.x18.x5.datatypes.EditCommunity(
                    community_id = form.id,
                    banner = imageUrl,
                    auth = auth ?: "",
                ),
            ).map {}
        }

    override suspend fun uploadCommunityIcon(
        image: ByteArray,
        form: it.vercruysse.lemmyapi.datatypes.CommunityIdQuery,
    ): Result<it.vercruysse.lemmyapi.datatypes.UploadImageResponse> =
        uploadAndApplyImage(image) { imageUrl ->
            api.editCommunity(
                it.vercruysse.lemmyapi.v0.x18.x5.datatypes.EditCommunity(
                    community_id = form.id,
                    icon = imageUrl,
                    auth = auth ?: "",
                ),
            ).map {}
        }

    override suspend fun uploadSiteBanner(image: ByteArray): Result<it.vercruysse.lemmyapi.datatypes.UploadImageResponse> =
        uploadAndApplyImage(image) { imageUrl ->
            api.editSite(
                it.vercruysse.lemmyapi.v0.x18.x5.datatypes.EditSite(
                    banner = imageUrl,
                    auth = auth ?: "",
                ),
            ).map {}
        }

    override suspend fun uploadSiteIcon(image: ByteArray): Result<it.vercruysse.lemmyapi.datatypes.UploadImageResponse> =
        uploadAndApplyImage(image) { imageUrl ->
            api.editSite(
                it.vercruysse.lemmyapi.v0.x18.x5.datatypes.EditSite(
                    icon = imageUrl,
                    auth = auth ?: "",
                ),
            ).map {}
        }

    override suspend fun uploadUserAvatar(image: ByteArray): Result<it.vercruysse.lemmyapi.datatypes.UploadImageResponse> =
        uploadAndApplyImage(image) { imageUrl ->
            api.saveUserSettings(
                it.vercruysse.lemmyapi.v0.x18.x5.datatypes.SaveUserSettings(
                    avatar = imageUrl,
                    auth = auth ?: "",
                ),
            )
        }

    override suspend fun uploadUserBanner(image: ByteArray): Result<it.vercruysse.lemmyapi.datatypes.UploadImageResponse> =
        uploadAndApplyImage(image) { imageUrl ->
            api.saveUserSettings(
                it.vercruysse.lemmyapi.v0.x18.x5.datatypes.SaveUserSettings(
                    banner = imageUrl,
                    auth = auth ?: "",
                ),
            )
        }

    override suspend fun deleteUserAvatar(): Result<Unit> =
        api.saveUserSettings(it.vercruysse.lemmyapi.v0.x18.x5.datatypes.SaveUserSettings(avatar = "", auth = auth ?: ""))

    override suspend fun deleteUserBanner(): Result<Unit> =
        api.saveUserSettings(it.vercruysse.lemmyapi.v0.x18.x5.datatypes.SaveUserSettings(banner = "", auth = auth ?: ""))

    override suspend fun deleteCommunityBanner(form: it.vercruysse.lemmyapi.datatypes.CommunityIdQuery): Result<Unit> =
        api.editCommunity(
            it.vercruysse.lemmyapi.v0.x18.x5.datatypes.EditCommunity(
                community_id = form.id,
                banner = "",
                auth = auth ?: "",
            ),
        ).map {}

    override suspend fun deleteCommunityIcon(form: it.vercruysse.lemmyapi.datatypes.CommunityIdQuery): Result<Unit> =
        api.editCommunity(
            it.vercruysse.lemmyapi.v0.x18.x5.datatypes.EditCommunity(
                community_id = form.id,
                icon = "",
                auth = auth ?: "",
            ),
        ).map {}

    override suspend fun deleteSiteBanner(): Result<Unit> =
        api.editSite(
            it.vercruysse.lemmyapi.v0.x18.x5.datatypes.EditSite(
                banner = "",
                auth = auth ?: "",
            ),
        ).map {}

    override suspend fun deleteSiteIcon(): Result<Unit> =
        api.editSite(
            it.vercruysse.lemmyapi.v0.x18.x5.datatypes.EditSite(
                icon = "",
                auth = auth ?: "",
            ),
        ).map {}

    override suspend fun deleteMedia(form: it.vercruysse.lemmyapi.datatypes.DeleteImageParams): Result<Unit> =
        pictrsApi.deleteMedia(form)

    override suspend fun adminListUsers(form: it.vercruysse.lemmyapi.datatypes.AdminListUsers): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.LocalUserView>> = notSupported()

    override suspend fun getRandomCommunity(form: it.vercruysse.lemmyapi.datatypes.GetRandomCommunity): Result<it.vercruysse.lemmyapi.datatypes.CommunityResponse> = notSupported()

    override suspend fun createCommunityReport(form: it.vercruysse.lemmyapi.datatypes.CreateCommunityReport): Result<it.vercruysse.lemmyapi.datatypes.CommunityReportResponse> = notSupported()

    override suspend fun resolveCommunityReport(form: it.vercruysse.lemmyapi.datatypes.ResolveCommunityReport): Result<it.vercruysse.lemmyapi.datatypes.CommunityReportResponse> = notSupported()

    override suspend fun createCommunityTag(form: it.vercruysse.lemmyapi.datatypes.CreateCommunityTag): Result<it.vercruysse.lemmyapi.datatypes.CommunityTag> = notSupported()

    override suspend fun editCommunityTag(form: it.vercruysse.lemmyapi.datatypes.EditCommunityTag): Result<it.vercruysse.lemmyapi.datatypes.CommunityTag> = notSupported()

    override suspend fun deleteCommunityTag(form: it.vercruysse.lemmyapi.datatypes.DeleteCommunityTag): Result<it.vercruysse.lemmyapi.datatypes.CommunityTag> = notSupported()

    override suspend fun editCommunityNotifications(form: it.vercruysse.lemmyapi.datatypes.EditCommunityNotifications): Result<Unit> = notSupported()

    override suspend fun approveCommunityPendingFollow(form: it.vercruysse.lemmyapi.datatypes.ApproveCommunityPendingFollower): Result<Unit> = notSupported()

    override suspend fun listCommunityPendingFollows(form: it.vercruysse.lemmyapi.datatypes.ListCommunityPendingFollows): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.PendingFollowerView>> = notSupported()

    override suspend fun modEditPost(form: it.vercruysse.lemmyapi.datatypes.ModEditPost): Result<it.vercruysse.lemmyapi.datatypes.PostResponse> = notSupported()

    override suspend fun editPostNotifications(form: it.vercruysse.lemmyapi.datatypes.EditPostNotifications): Result<Unit> = notSupported()

    override suspend fun warnPost(form: it.vercruysse.lemmyapi.datatypes.CreatePostWarning): Result<it.vercruysse.lemmyapi.datatypes.PostResponse> = notSupported()

    override suspend fun getCommentsSlim(form: it.vercruysse.lemmyapi.datatypes.GetComments): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.CommentSlimView>> = getComments(form).map { it.toSlim() }

    override suspend fun lockComment(form: it.vercruysse.lemmyapi.datatypes.LockComment): Result<it.vercruysse.lemmyapi.datatypes.CommentResponse> = notSupported()

    override suspend fun warnComment(form: it.vercruysse.lemmyapi.datatypes.CreateCommentWarning): Result<it.vercruysse.lemmyapi.datatypes.CommentResponse> = notSupported()

    override suspend fun notePerson(form: it.vercruysse.lemmyapi.datatypes.NotePerson): Result<Unit> = notSupported()

    override suspend fun listPersonSaved(form: it.vercruysse.lemmyapi.datatypes.ListPersonSaved): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.PostCommentCombinedView>> {
        if (form.search_term != null) return notSupported()
        return LegacyPaging.pagedResponse(form.page_cursor) { page ->
            getMyUser().fold(
                onSuccess = { user ->
                    api.getPersonDetails(GetPersonDetails(person_id = user.local_user_view.person.id, saved_only = true, page = page, limit = form.limit, auth = auth))
                        .map { response ->
                            val comments = if (form.type_ == it.vercruysse.lemmyapi.enums.PersonContentType.Posts) emptyList() else response.comments.map { transformer.toUni(it) }
                            val posts = if (form.type_ == it.vercruysse.lemmyapi.enums.PersonContentType.Comments) emptyList() else response.posts.map { transformer.toUni(it) }
                            PagedResponse(items = it.vercruysse.lemmyapi.utils.weaveNewestFirst(comments, posts))
                        }
                },
                onFailure = { Result.failure(it) },
            )
        }
    }

    override suspend fun listPersonRead(form: it.vercruysse.lemmyapi.datatypes.ListPersonRead): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.PostView>> = notSupported()

    override suspend fun listPersonHidden(form: it.vercruysse.lemmyapi.datatypes.ListPersonHidden): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.PostView>> = notSupported()

    override suspend fun listPersonLiked(form: it.vercruysse.lemmyapi.datatypes.ListPersonLiked): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.PostCommentCombinedView>> = notSupported()

    override suspend fun resendVerificationEmail(form: it.vercruysse.lemmyapi.datatypes.ResendVerificationEmail): Result<Unit> = notSupported()

    override suspend fun authenticateWithOAuth(form: it.vercruysse.lemmyapi.datatypes.AuthenticateWithOauth): Result<it.vercruysse.lemmyapi.datatypes.LoginResponse> = notSupported()

    override suspend fun userBlockInstancePersons(form: it.vercruysse.lemmyapi.datatypes.UserBlockInstancePersonsParams): Result<Unit> = notSupported()

    override suspend fun adminAllowInstance(form: it.vercruysse.lemmyapi.datatypes.AdminAllowInstanceParams): Result<Unit> = notSupported()

    override suspend fun adminBlockInstance(form: it.vercruysse.lemmyapi.datatypes.AdminBlockInstanceParams): Result<Unit> = notSupported()

    override suspend fun createTagline(form: it.vercruysse.lemmyapi.datatypes.CreateTagline): Result<it.vercruysse.lemmyapi.datatypes.TaglineResponse> = notSupported()

    override suspend fun editTagline(form: it.vercruysse.lemmyapi.datatypes.EditTagline): Result<it.vercruysse.lemmyapi.datatypes.TaglineResponse> = notSupported()

    override suspend fun deleteTagline(form: it.vercruysse.lemmyapi.datatypes.DeleteTagline): Result<Unit> = notSupported()

    override suspend fun listTaglines(form: it.vercruysse.lemmyapi.datatypes.ListTaglines): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.Tagline>> = LegacyPaging.withPage(form.page_cursor) { page ->
        api.getSite(it.vercruysse.lemmyapi.v0.x18.x5.datatypes.GetSite(auth)).map { site -> LegacyPaging.slice(site.taglines.map { transformer.toUni(it) }, page, form.limit) }
    }

    override suspend fun createOAuthProvider(form: it.vercruysse.lemmyapi.datatypes.CreateOAuthProvider): Result<it.vercruysse.lemmyapi.datatypes.AdminOAuthProvider> = notSupported()

    override suspend fun editOAuthProvider(form: it.vercruysse.lemmyapi.datatypes.EditOAuthProvider): Result<it.vercruysse.lemmyapi.datatypes.AdminOAuthProvider> = notSupported()

    override suspend fun deleteOAuthProvider(form: it.vercruysse.lemmyapi.datatypes.DeleteOAuthProvider): Result<Unit> = notSupported()

    override suspend fun getMultiCommunity(form: it.vercruysse.lemmyapi.datatypes.GetMultiCommunity): Result<it.vercruysse.lemmyapi.datatypes.GetMultiCommunityResponse> = notSupported()

    override suspend fun createMultiCommunity(form: it.vercruysse.lemmyapi.datatypes.CreateMultiCommunity): Result<it.vercruysse.lemmyapi.datatypes.MultiCommunityResponse> = notSupported()

    override suspend fun editMultiCommunity(form: it.vercruysse.lemmyapi.datatypes.EditMultiCommunity): Result<it.vercruysse.lemmyapi.datatypes.MultiCommunityResponse> = notSupported()

    override suspend fun createMultiCommunityEntry(form: it.vercruysse.lemmyapi.datatypes.CreateOrDeleteMultiCommunityEntry): Result<it.vercruysse.lemmyapi.datatypes.CommunityResponse> = notSupported()

    override suspend fun deleteMultiCommunityEntry(form: it.vercruysse.lemmyapi.datatypes.CreateOrDeleteMultiCommunityEntry): Result<Unit> = notSupported()

    override suspend fun followMultiCommunity(form: it.vercruysse.lemmyapi.datatypes.FollowMultiCommunity): Result<it.vercruysse.lemmyapi.datatypes.MultiCommunityResponse> = notSupported()

    override suspend fun listMultiCommunities(form: it.vercruysse.lemmyapi.datatypes.ListMultiCommunities): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.MultiCommunityView>> = notSupported()

    override suspend fun deleteMediaAdmin(form: it.vercruysse.lemmyapi.datatypes.DeleteImageParams): Result<Unit> = notSupported()

    override suspend fun imageHealth(): Result<Unit> = notSupported()

    override suspend fun listPersons(form: it.vercruysse.lemmyapi.datatypes.ListPersons): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.PersonView>> = notSupported()

    override suspend fun createRegistrationInvitation(form: it.vercruysse.lemmyapi.datatypes.CreateInvitation): Result<it.vercruysse.lemmyapi.datatypes.CreateInvitationResponse> = notSupported()

    override suspend fun revokeRegistrationInvitation(form: it.vercruysse.lemmyapi.datatypes.RevokeInvitation): Result<Unit> = notSupported()

    override suspend fun listRegistrationInvitations(form: it.vercruysse.lemmyapi.datatypes.ListInvitations): Result<PagedResponse<it.vercruysse.lemmyapi.datatypes.LocalUserInvite>> = notSupported()
}
