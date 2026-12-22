package com.example.data.model

import com.squareup.moshi.JsonClass

// --- Explore API (Charts / Sorts) ---

@JsonClass(generateAdapter = true)
data class ExploreSortsResponse(
    val sorts: List<ExploreSortDto>? = null,
)

@JsonClass(generateAdapter = true)
data class ExploreSortDto(
    val sortId: String? = null,
    val sortDisplayName: String? = null,
    val topic: String? = null,
    val contentType: String? = null,
    val games: List<ExploreGameDto>? = null,
)

@JsonClass(generateAdapter = true)
data class ExploreSortContentResponse(
    val sortId: String? = null,
    val sortDisplayName: String? = null,
    val games: List<ExploreGameDto>? = null,
)

@JsonClass(generateAdapter = true)
data class ExploreGameDto(
    val universeId: Long? = null,
    val rootPlaceId: Long? = null,
    val name: String? = null,
    val playerCount: Long? = null,
    val creatorId: Long? = null,
    val totalUpVotes: Long? = null,
    val totalDownVotes: Long? = null,
    val isSponsored: Boolean? = null,
)

// --- Omni Search API ---

@JsonClass(generateAdapter = true)
data class OmniSearchResponse(
    val searchResults: List<OmniSearchGroupDto>? = null,
    val nextPageToken: String? = null,
)

@JsonClass(generateAdapter = true)
data class OmniSearchGroupDto(
    val contentGroupType: String? = null,
    val contents: List<OmniSearchItemDto>? = null,
)

@JsonClass(generateAdapter = true)
data class OmniSearchItemDto(
    val universeId: Long? = null,
    val rootPlaceId: Long? = null,
    val name: String? = null,
    val description: String? = null,
    val playerCount: Long? = null,
    val creatorId: Long? = null,
    val creatorName: String? = null,
    val creatorHasVerifiedBadge: Boolean? = null,
    val totalUpVotes: Long? = null,
    val totalDownVotes: Long? = null,
)

// --- Games Details, Votes & User Games API ---

@JsonClass(generateAdapter = true)
data class GamesDetailsResponse(
    val data: List<GameDetailDto>? = null,
)

@JsonClass(generateAdapter = true)
data class GameDetailDto(
    val id: Long? = null,
    val rootPlaceId: Long? = null,
    val name: String? = null,
    val description: String? = null,
    val creator: GameCreatorDto? = null,
    val playing: Long? = null,
    val visits: Long? = null,
    val favoritedCount: Long? = null,
    val genre: String? = null,
    val genreL1: String? = null,
)

@JsonClass(generateAdapter = true)
data class GameCreatorDto(
    val id: Long? = null,
    val name: String? = null,
    val type: String? = null,
    val hasVerifiedBadge: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class GameVotesResponse(
    val data: List<GameVoteDto>? = null,
)

@JsonClass(generateAdapter = true)
data class GameVoteDto(
    val id: Long? = null,
    val upVotes: Long? = null,
    val downVotes: Long? = null,
)

@JsonClass(generateAdapter = true)
data class UserGamesResponse(
    val data: List<UserGameItemDto>? = null,
    val nextPageCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class UserGameItemDto(
    val id: Long? = null,
    val name: String? = null,
    val description: String? = null,
    val rootPlace: RootPlaceRefDto? = null,
    val placeVisits: Long? = null,
)

@JsonClass(generateAdapter = true)
data class RootPlaceRefDto(
    val id: Long? = null,
)

// --- Recommendations API ---

@JsonClass(generateAdapter = true)
data class GameRecommendationsResponse(
    val games: List<RecommendedGameDto>? = null,
)

@JsonClass(generateAdapter = true)
data class RecommendedGameDto(
    val universeId: Long? = null,
    val placeId: Long? = null,
    val name: String? = null,
    val playerCount: Long? = null,
    val creatorId: Long? = null,
    val creatorName: String? = null,
    val creatorType: String? = null,
    val creatorHasVerifiedBadge: Boolean? = null,
)

// --- Thumbnails API ---

@JsonClass(generateAdapter = true)
data class ThumbnailsResponse(
    val data: List<ThumbnailDto>? = null,
)

@JsonClass(generateAdapter = true)
data class ThumbnailDto(
    val targetId: Long? = null,
    val state: String? = null,
    val imageUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class MultiThumbnailsResponse(
    val data: List<MultiThumbnailUniverseDto>? = null,
)

@JsonClass(generateAdapter = true)
data class MultiThumbnailUniverseDto(
    val universeId: Long? = null,
    val thumbnails: List<ThumbnailDto>? = null,
)

// --- Avatar 3D Endpoint & rbxcdn Manifest ---

@JsonClass(generateAdapter = true)
data class Avatar3DEndpointResponse(
    val targetId: Long? = null,
    val state: String? = null,
    val imageUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class Avatar3DManifestDto(
    val camera: Avatar3DCameraDto? = null,
    val aabb: Avatar3DAabbDto? = null,
    val mtl: String? = null,
    val obj: String? = null,
    val textures: List<String>? = null,
)

@JsonClass(generateAdapter = true)
data class Avatar3DCameraDto(
    val position: Vec3Dto? = null,
    val direction: Vec3Dto? = null,
    val fov: Float? = null,
)

@JsonClass(generateAdapter = true)
data class Avatar3DAabbDto(
    val min: Vec3Dto? = null,
    val max: Vec3Dto? = null,
)

@JsonClass(generateAdapter = true)
data class Vec3Dto(
    val x: Float? = null,
    val y: Float? = null,
    val z: Float? = null,
)

@JsonClass(generateAdapter = true)
data class Assets3DBatchResponse(
    val data: List<Asset3DItemDto>? = null,
)

@JsonClass(generateAdapter = true)
data class Asset3DItemDto(
    val targetId: Long? = null,
    val state: String? = null,
    val imageUrl: String? = null,
    val version: String? = null,
)

@JsonClass(generateAdapter = true)
data class AssetDeliveryV2Response(
    val locations: List<AssetLocationDto>? = null,
    val assetTypeId: Int? = null,
)

@JsonClass(generateAdapter = true)
data class AssetLocationDto(
    val assetFormat: String? = null,
    val location: String? = null,
)

@JsonClass(generateAdapter = true)
data class PublicServersResponse(
    val nextPageCursor: String? = null,
    val data: List<PublicServerDto>? = null,
)

@JsonClass(generateAdapter = true)
data class PublicServerDto(
    val id: String? = null,
    val maxPlayers: Int? = null,
    val playing: Int? = null,
    val fps: Float? = null,
    val ping: Int? = null,
    val name: String? = null,
)

@JsonClass(generateAdapter = true)
data class GameJoinRequestBody(
    val placeId: Long,
    val gameJoinAttemptId: String,
    val isTeleport: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class GameJoinInstanceRequestBody(
    val placeId: Long,
    val gameId: String,
    val gameJoinAttemptId: String,
    val isTeleport: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class GameJoinResponseDto(
    val jobId: String? = null,
    val status: Int? = null,
    val joinScriptUrl: String? = null,
    val authenticationUrl: String? = null,
    val authenticationTicket: String? = null,
    val message: String? = null,
    val queuePosition: Int? = null,
    val joinScript: JoinScriptDto? = null,
)

@JsonClass(generateAdapter = true)
data class JoinScriptDto(
    val MachineAddress: String? = null,
    val ServerPort: Int? = null,
    val UdmuxEndpoints: List<UdmuxEndpointDto>? = null,
    val DataCenterId: Int? = null,
    val JobId: String? = null,
    val SessionId: String? = null,
    val PlaceId: Long? = null,
    val UniverseId: Long? = null,
    val PingUrl: String? = null,
    val PingInterval: Int? = null,
)

@JsonClass(generateAdapter = true)
data class UdmuxEndpointDto(
    val Address: String? = null,
    val Port: Int? = null,
)

// --- Users, Friends, Presence ---

@JsonClass(generateAdapter = true)
data class AuthenticatedUserDto(
    val id: Long? = null,
    val name: String? = null,
    val displayName: String? = null,
)

@JsonClass(generateAdapter = true)
data class PublicUserDto(
    val id: Long? = null,
    val name: String? = null,
    val displayName: String? = null,
    val description: String? = null,
    val created: String? = null,
    val isBanned: Boolean? = null,
    val hasVerifiedBadge: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class UserSearchResponse(
    val data: List<UserSearchItemDto>? = null,
    val nextPageCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class UserSearchItemDto(
    val id: Long? = null,
    val name: String? = null,
    val displayName: String? = null,
    val hasVerifiedBadge: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class CountResponse(
    val count: Int? = null,
)

@JsonClass(generateAdapter = true)
data class FriendsListResponse(
    val data: List<FriendUserDto>? = null,
)

@JsonClass(generateAdapter = true)
data class FriendUserDto(
    val id: Long? = null,
    val name: String? = null,
    val displayName: String? = null,
    val isOnline: Boolean? = null,
    val hasVerifiedBadge: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class FriendRequestsResponse(
    val data: List<FriendRequestDto>? = null,
    val nextPageCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class FriendRequestDto(
    val id: Long? = null,
    val name: String? = null,
    val displayName: String? = null,
    val hasVerifiedBadge: Boolean? = null,
    val friendRequest: FriendRequestMetaDto? = null,
    val mutualFriendsList: List<String>? = null,
)

@JsonClass(generateAdapter = true)
data class FriendRequestMetaDto(
    val sentAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class FriendStatusesResponse(
    val data: List<FriendStatusDto>? = null,
)

@JsonClass(generateAdapter = true)
data class FriendStatusDto(
    val id: Long? = null,
    val status: String? = null, // NotFriends, Friends, RequestSent, RequestReceived
)

@JsonClass(generateAdapter = true)
data class PresenceRequestBody(
    val userIds: List<Long>,
)

@JsonClass(generateAdapter = true)
data class PresenceResponse(
    val userPresences: List<UserPresenceDto>? = null,
)

@JsonClass(generateAdapter = true)
data class UserPresenceDto(
    val userPresenceType: Int? = null,
    val lastLocation: String? = null,
    val placeId: Long? = null,
    val universeId: Long? = null,
    val userId: Long? = null,
)

// --- Avatar API (v1 & v4) & Editor Mutations ---

@JsonClass(generateAdapter = true)
data class AvatarStateResponse(
    val scales: AvatarScalesDto? = null,
    val playerAvatarType: String? = null,
    val bodyColors: AvatarBodyColorsDto? = null,
    val bodyColorsModel: AvatarBodyColorsModelDto? = null,
    val assets: List<AvatarAssetDto>? = null,
    val defaultShirtApplied: Boolean? = null,
    val defaultPantsApplied: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class AvatarScalesDto(
    val height: Float? = null,
    val width: Float? = null,
    val head: Float? = null,
    val depth: Float? = null,
    val proportion: Float? = null,
    val bodyType: Float? = null,
)

@JsonClass(generateAdapter = true)
data class AvatarBodyColorsDto(
    val headColorId: Int? = null,
    val torsoColorId: Int? = null,
    val rightArmColorId: Int? = null,
    val leftArmColorId: Int? = null,
    val rightLegColorId: Int? = null,
    val leftLegColorId: Int? = null,
)

@JsonClass(generateAdapter = true)
data class AvatarBodyColorsModelDto(
    val headColor: String? = null,
    val torsoColor: String? = null,
    val rightArmColor: String? = null,
    val leftArmColor: String? = null,
    val rightLegColor: String? = null,
    val leftLegColor: String? = null,
    val headColorId: Int? = null,
    val torsoColorId: Int? = null,
    val rightArmColorId: Int? = null,
    val leftArmColorId: Int? = null,
    val rightLegColorId: Int? = null,
    val leftLegColorId: Int? = null,
)

@JsonClass(generateAdapter = true)
data class AvatarAssetDto(
    val id: Long? = null,
    val name: String? = null,
    val assetType: AvatarAssetTypeDto? = null,
    val currentVersionId: Long? = null,
    val meta: AvatarAssetMetaDto? = null,
)

@JsonClass(generateAdapter = true)
data class AvatarAssetMetaDto(
    val order: Int? = null,
    val puffiness: Float? = null,
    val version: Int? = null,
    val position: Vec3Dto? = null,
    val rotation: Vec3Dto? = null,
    val scale: Vec3Dto? = null,
)

@JsonClass(generateAdapter = true)
data class AvatarAssetTypeDto(
    val id: Int? = null,
    val name: String? = null,
)

@JsonClass(generateAdapter = true)
data class SetWearingAssetsRequest(
    val assetIds: List<Long>,
)

@JsonClass(generateAdapter = true)
data class SetBodyColorsRequest(
    val headColorId: Int,
    val torsoColorId: Int,
    val rightArmColorId: Int,
    val leftArmColorId: Int,
    val rightLegColorId: Int,
    val leftLegColorId: Int,
)

@JsonClass(generateAdapter = true)
data class SetAvatarTypeRequest(
    val playerAvatarType: String,
)

@JsonClass(generateAdapter = true)
data class SetScalesRequest(
    val height: Float,
    val width: Float,
    val head: Float,
    val depth: Float,
    val proportion: Float,
    val bodyType: Float,
)

@JsonClass(generateAdapter = true)
data class SimpleSuccessResponse(
    val success: Boolean? = null,
)

// --- Catalog & Inventory API ---

@JsonClass(generateAdapter = true)
data class CatalogSearchResponse(
    val data: List<CatalogSearchItemDto>? = null,
    val nextPageCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class CatalogSearchItemDto(
    val id: Long? = null,
    val itemType: String? = null,
    val name: String? = null,
    val description: String? = null,
    val price: Int? = null,
    val lowestPrice: Int? = null,
    val creatorName: String? = null,
    val creatorHasVerifiedBadge: Boolean? = null,
    val assetType: Int? = null,
)

@JsonClass(generateAdapter = true)
data class InventoryResponse(
    val data: List<InventoryItemDto>? = null,
    val nextPageCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class InventoryItemDto(
    val assetId: Long? = null,
    val name: String? = null,
    val assetName: String? = null,
    val assetType: Int? = null,
)
