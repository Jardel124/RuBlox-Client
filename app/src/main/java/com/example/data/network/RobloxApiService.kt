package com.example.data.network

import com.example.data.model.AuthenticatedUserDto
import com.example.data.model.Avatar3DEndpointResponse
import com.example.data.model.AvatarStateResponse
import com.example.data.model.CatalogSearchResponse
import com.example.data.model.CountResponse
import com.example.data.model.ExploreSortContentResponse
import com.example.data.model.ExploreSortsResponse
import com.example.data.model.FriendRequestsResponse
import com.example.data.model.FriendStatusesResponse
import com.example.data.model.FriendsListResponse
import com.example.data.model.GameRecommendationsResponse
import com.example.data.model.GameVotesResponse
import com.example.data.model.GamesDetailsResponse
import com.example.data.model.InventoryResponse
import com.example.data.model.MultiThumbnailsResponse
import com.example.data.model.OmniSearchResponse
import com.example.data.model.PresenceRequestBody
import com.example.data.model.PresenceResponse
import com.example.data.model.PublicUserDto
import com.example.data.model.SetAvatarTypeRequest
import com.example.data.model.SetBodyColorsRequest
import com.example.data.model.SetWearingAssetsRequest
import com.example.data.model.SimpleSuccessResponse
import com.example.data.model.ThumbnailsResponse
import com.example.data.model.UserGamesResponse
import com.example.data.model.UserSearchResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Direct REST calls to official public Roblox endpoints.
 * No intermediary server, no credential logging.
 */
interface RobloxApiService {

    // --- Explore & Search ---

    @GET("https://apis.roblox.com/explore-api/v1/get-sorts")
    suspend fun getExploreSorts(
        @Query("sessionId") sessionId: String,
        @Query("device") device: String = "computer",
        @Query("country") country: String = "all",
    ): Response<ExploreSortsResponse>

    @GET("https://apis.roblox.com/explore-api/v1/get-sort-content")
    suspend fun getExploreSortContent(
        @Query("sessionId") sessionId: String,
        @Query("sortId") sortId: String,
        @Query("device") device: String = "computer",
        @Query("country") country: String = "all",
    ): Response<ExploreSortContentResponse>

    @GET("https://apis.roblox.com/search-api/omni-search")
    suspend fun omniSearch(
        @Query("searchQuery") searchQuery: String,
        @Query("sessionId") sessionId: String,
        @Query("pageType") pageType: String = "all",
        @Query("verticalType") verticalType: String = "game",
        @Query("pageToken") pageToken: String? = null,
    ): Response<OmniSearchResponse>

    @GET("https://games.roblox.com/v1/games")
    suspend fun getGamesDetails(
        @Query("universeIds") universeIds: String,
    ): Response<GamesDetailsResponse>

    @GET("https://games.roblox.com/v1/games/votes")
    suspend fun getGamesVotes(
        @Query("universeIds") universeIds: String,
    ): Response<GameVotesResponse>

    @GET("https://games.roblox.com/v2/users/{userId}/games")
    suspend fun getUserPublicGames(
        @Path("userId") userId: Long,
        @Query("accessFilter") accessFilter: Int = 2,
        @Query("limit") limit: Int = 10,
        @Query("sortOrder") sortOrder: String = "Desc",
    ): Response<UserGamesResponse>

    @GET("https://games.roblox.com/v1/games/recommendations/game/{universeId}")
    suspend fun getGameRecommendations(
        @Path("universeId") universeId: Long,
        @Query("maxRows") maxRows: Int = 12,
    ): Response<GameRecommendationsResponse>

    // --- Thumbnails & Real 3D Avatar ---

    @GET("https://thumbnails.roblox.com/v1/games/icons")
    suspend fun getGameIcons(
        @Query("universeIds") universeIds: String,
        @Query("returnPolicy") returnPolicy: String = "PlaceHolder",
        @Query("size") size: String = "256x256",
        @Query("format") format: String = "Png",
        @Query("isCircular") isCircular: Boolean = false,
    ): Response<ThumbnailsResponse>

    @GET("https://thumbnails.roblox.com/v1/games/multiget/thumbnails")
    suspend fun getGameThumbnails(
        @Query("universeIds") universeIds: String,
        @Query("countPerUniverse") countPerUniverse: Int = 1,
        @Query("defaults") defaults: Boolean = true,
        @Query("size") size: String = "768x432",
        @Query("format") format: String = "Png",
        @Query("isCircular") isCircular: Boolean = false,
    ): Response<MultiThumbnailsResponse>

    @GET("https://thumbnails.roblox.com/v1/assets")
    suspend fun getAssetThumbnails(
        @Query("assetIds") assetIds: String,
        @Query("size") size: String = "150x150",
        @Query("format") format: String = "Png",
        @Query("isCircular") isCircular: Boolean = false,
    ): Response<ThumbnailsResponse>

    @GET("https://thumbnails.roblox.com/v1/users/avatar-headshot")
    suspend fun getUserAvatarHeadshot(
        @Query("userIds") userIds: String,
        @Query("size") size: String = "150x150",
        @Query("format") format: String = "Png",
        @Query("isCircular") isCircular: Boolean = false,
    ): Response<ThumbnailsResponse>

    @GET("https://thumbnails.roblox.com/v1/users/avatar")
    suspend fun getUserAvatarFull(
        @Query("userIds") userIds: String,
        @Query("size") size: String = "420x420",
        @Query("format") format: String = "Png",
        @Query("isCircular") isCircular: Boolean = false,
    ): Response<ThumbnailsResponse>

    @GET("https://thumbnails.roblox.com/v1/users/avatar-3d")
    suspend fun getUserAvatar3D(
        @Query("userId") userId: Long,
        @Header("Cookie") cookieHeader: String? = null,
    ): Response<Avatar3DEndpointResponse>

    @GET("https://thumbnails.roblox.com/v1/assets-thumbnail-3d")
    suspend fun getAssetThumbnail3D(
        @Query("assetId") assetId: Long,
        @Header("Cookie") cookieHeader: String? = null,
    ): Response<com.example.data.model.Asset3DItemDto>

    @GET("https://assetdelivery.roblox.com/v2/assetId/{assetId}")
    suspend fun getAssetDeliveryV2(
        @Path("assetId") assetId: Long,
        @Header("Cookie") cookieHeader: String? = null,
    ): Response<com.example.data.model.AssetDeliveryV2Response>

    @GET("https://assetdelivery.roblox.com/v1/asset/")
    suspend fun getAssetDeliveryV1(
        @Query("id") assetId: Long,
        @Header("Cookie") cookieHeader: String? = null,
        @Header("User-Agent") userAgent: String = "Roblox/WinInet",
    ): Response<okhttp3.ResponseBody>

    @GET("https://games.roblox.com/v1/games/{placeId}/servers/Public")
    suspend fun getPublicGameServers(
        @Path("placeId") placeId: Long,
        @Query("sortOrder") sortOrder: String = "Desc",
        @Query("limit") limit: Int = 10,
        @Query("excludeFullGames") excludeFullGames: Boolean = false,
    ): Response<com.example.data.model.PublicServersResponse>

    @POST("https://gamejoin.roblox.com/v1/join-game")
    suspend fun requestGameJoin(
        @Header("Cookie") cookieHeader: String,
        @Header("Referer") referer: String,
        @Header("Origin") origin: String = "https://www.roblox.com",
        @Header("User-Agent") userAgent: String = "Roblox/WinInet",
        @Body body: com.example.data.model.GameJoinRequestBody,
    ): Response<com.example.data.model.GameJoinResponseDto>

    @POST("https://gamejoin.roblox.com/v1/join-game-instance")
    suspend fun requestGameJoinInstance(
        @Header("Cookie") cookieHeader: String,
        @Header("Referer") referer: String,
        @Header("Origin") origin: String = "https://www.roblox.com",
        @Header("User-Agent") userAgent: String = "Roblox/WinInet",
        @Body body: com.example.data.model.GameJoinInstanceRequestBody,
    ): Response<com.example.data.model.GameJoinResponseDto>

    // --- Users ---

    @GET("https://users.roblox.com/v1/users/authenticated")
    suspend fun getAuthenticatedUser(
        @Header("Cookie") cookieHeader: String,
    ): Response<AuthenticatedUserDto>

    @GET("https://users.roblox.com/v1/users/{userId}")
    suspend fun getPublicUser(
        @Path("userId") userId: Long,
    ): Response<PublicUserDto>

    @GET("https://users.roblox.com/v1/users/search")
    suspend fun searchUsers(
        @Query("keyword") keyword: String,
        @Query("limit") limit: Int = 25,
        @Query("cursor") cursor: String? = null,
    ): Response<UserSearchResponse>

    // --- Friends & Presence ---

    @GET("https://friends.roblox.com/v1/users/{userId}/friends")
    suspend fun getUserFriends(
        @Path("userId") userId: Long,
        @Header("Cookie") cookieHeader: String? = null,
    ): Response<FriendsListResponse>

    @GET("https://friends.roblox.com/v1/users/{userId}/friends/online")
    suspend fun getUserOnlineFriends(
        @Path("userId") userId: Long,
        @Header("Cookie") cookieHeader: String,
    ): Response<FriendsListResponse>

    @GET("https://friends.roblox.com/v1/users/{userId}/friends/count")
    suspend fun getFriendsCount(
        @Path("userId") userId: Long,
    ): Response<CountResponse>

    @GET("https://friends.roblox.com/v1/users/{userId}/followers/count")
    suspend fun getFollowersCount(
        @Path("userId") userId: Long,
    ): Response<CountResponse>

    @GET("https://friends.roblox.com/v1/users/{userId}/followings/count")
    suspend fun getFollowingCount(
        @Path("userId") userId: Long,
    ): Response<CountResponse>

    @GET("https://friends.roblox.com/v1/my/friends/requests")
    suspend fun getFriendRequests(
        @Header("Cookie") cookieHeader: String,
        @Query("limit") limit: Int = 25,
        @Query("cursor") cursor: String? = null,
    ): Response<FriendRequestsResponse>

    @GET("https://friends.roblox.com/v1/users/{userId}/friends/statuses")
    suspend fun getFriendshipStatuses(
        @Path("userId") userId: Long,
        @Query("userIds") targetUserIds: String,
        @Header("Cookie") cookieHeader: String,
    ): Response<FriendStatusesResponse>

    @POST("https://friends.roblox.com/v1/users/{targetUserId}/request-friendship")
    suspend fun sendFriendRequest(
        @Path("targetUserId") targetUserId: Long,
        @Header("Cookie") cookieHeader: String,
        @Body body: Map<String, String> = emptyMap(),
    ): Response<SimpleSuccessResponse>

    @POST("https://friends.roblox.com/v1/users/{requesterUserId}/accept-friend-request")
    suspend fun acceptFriendRequest(
        @Path("requesterUserId") requesterUserId: Long,
        @Header("Cookie") cookieHeader: String,
        @Body body: Map<String, String> = emptyMap(),
    ): Response<SimpleSuccessResponse>

    @POST("https://friends.roblox.com/v1/users/{requesterUserId}/decline-friend-request")
    suspend fun declineFriendRequest(
        @Path("requesterUserId") requesterUserId: Long,
        @Header("Cookie") cookieHeader: String,
        @Body body: Map<String, String> = emptyMap(),
    ): Response<SimpleSuccessResponse>

    @POST("https://friends.roblox.com/v1/users/{targetUserId}/unfriend")
    suspend fun unfriendUser(
        @Path("targetUserId") targetUserId: Long,
        @Header("Cookie") cookieHeader: String,
        @Body body: Map<String, String> = emptyMap(),
    ): Response<SimpleSuccessResponse>

    @POST("https://presence.roblox.com/v1/presence/users")
    suspend fun getUsersPresence(
        @Body body: PresenceRequestBody,
        @Header("Cookie") cookieHeader: String? = null,
    ): Response<PresenceResponse>

    // --- Avatar (v1 / v4) & Editor ---

    @GET("https://avatar.roblox.com/v1/avatar")
    suspend fun getMyAvatar(
        @Header("Cookie") cookieHeader: String,
    ): Response<AvatarStateResponse>

    @GET("https://avatar.roblox.com/v1/users/{userId}/avatar")
    suspend fun getUserAvatarV1(
        @Path("userId") userId: Long,
    ): Response<AvatarStateResponse>

    @GET("https://avatar.roblox.com/v4/avatar/users/{userId}")
    suspend fun getUserAvatarV4(
        @Path("userId") userId: Long,
    ): Response<AvatarStateResponse>

    @POST("https://avatar.roblox.com/v2/avatar/set-wearing-assets")
    suspend fun setWearingAssets(
        @Header("Cookie") cookieHeader: String,
        @Body body: SetWearingAssetsRequest,
    ): Response<SimpleSuccessResponse>

    @POST("https://avatar.roblox.com/v1/avatar/set-body-colors")
    suspend fun setBodyColors(
        @Header("Cookie") cookieHeader: String,
        @Body body: SetBodyColorsRequest,
    ): Response<SimpleSuccessResponse>

    @POST("https://avatar.roblox.com/v1/avatar/set-player-avatar-type")
    suspend fun setPlayerAvatarType(
        @Header("Cookie") cookieHeader: String,
        @Body body: SetAvatarTypeRequest,
    ): Response<SimpleSuccessResponse>

    @POST("https://avatar.roblox.com/v1/avatar/set-scales")
    suspend fun setAvatarScales(
        @Header("Cookie") cookieHeader: String,
        @Body body: com.example.data.model.SetScalesRequest,
    ): Response<SimpleSuccessResponse>

    // --- Catalog & Inventory ---

    @GET("https://catalog.roblox.com/v1/search/items/details")
    suspend fun searchCatalogItems(
        @Query("Keyword") keyword: String? = null,
        @Query("Category") category: Int? = null,
        @Query("Subcategory") subcategory: Int? = null,
        @Query("Limit") limit: Int = 28,
        @Query("Cursor") cursor: String? = null,
    ): Response<CatalogSearchResponse>

    @GET("https://inventory.roblox.com/v2/users/{userId}/inventory/{assetTypeId}")
    suspend fun getUserInventoryByType(
        @Path("userId") userId: Long,
        @Path("assetTypeId") assetTypeId: Int,
        @Query("limit") limit: Int = 25,
        @Query("sortOrder") sortOrder: String = "Desc",
        @Header("Cookie") cookieHeader: String? = null,
    ): Response<InventoryResponse>
}
