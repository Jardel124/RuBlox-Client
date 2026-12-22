package com.example.ui.viewmodel

import com.example.avatar3d.AnimationState
import com.example.avatar3d.ParsedAvatarModel
import com.example.avatar3d.RbxKeyframeSequence
import com.example.world3d.WorldSceneData
import com.example.data.model.AvatarAssetItem
import com.example.data.model.AvatarBodyColors
import com.example.data.model.AvatarConfig
import com.example.data.model.AvatarEditorCategory
import com.example.data.model.AvatarScales
import com.example.data.model.AvatarType
import com.example.data.model.AvatarVisualAssets
import com.example.data.model.CatalogItem
import com.example.data.model.FriendRequestItem
import com.example.data.model.GameJoinProbeResult
import com.example.data.model.HomeCatalog
import com.example.data.model.PublicGameServer
import com.example.data.model.RobloxGame
import com.example.data.model.RobloxPlayerSummary
import com.example.data.model.RobloxUserProfile
import com.example.data.updater.AvailableUpdate
import com.example.data.updater.UpdateConfig
import com.example.data.updater.UpdateDownloadProgress
import com.example.world3d.WorldRenderSettings

enum class AppRoute {
    SPLASH,
    AUTH_WELCOME,
    COOKIE_LOGIN,
    ROBLOX_WEB_LOGIN,
    MAIN,
}

enum class MainTab {
    HOME,
    DISCOVER,
    AVATAR,
    FRIENDS,
    PROFILE,
}

enum class DiscoverCategory {
    EXPERIENCES,
    PEOPLE,
    AVATAR_ITEMS,
}

enum class FriendsSubTab {
    FRIENDS,
    REQUESTS,
    SEARCH,
}

enum class AvatarViewMode {
    REAL_OBJ_3D,
    RIG_3D,
    RENDER_2D,
}

enum class AvatarEditorSubMode {
    CUSTOMIZE,
    MARKETPLACE,
}

data class UpdateUiState(
    val currentVersion: String = UpdateConfig.CURRENT_VERSION,
    val repoSlug: String = UpdateConfig.DEFAULT_GITHUB_REPO,
    val isChecking: Boolean = false,
    val availableUpdate: AvailableUpdate? = null,
    val bannerDismissed: Boolean = false,
    val showDialog: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: UpdateDownloadProgress? = null,
    val readyApkPath: String? = null,
    val sha256Verified: Boolean = false,
    val sha256Hex: String? = null,
    val statusMessage: String? = null,
    val isError: Boolean = false,
)

sealed interface CatalogUiState {
    data object Loading : CatalogUiState
    data class Success(val catalog: HomeCatalog) : CatalogUiState
    data class Error(val message: String) : CatalogUiState
}

sealed interface AuthFeedbackState {
    data object Idle : AuthFeedbackState
    data object Loading : AuthFeedbackState
    data class Success(val message: String) : AuthFeedbackState
    data class Error(val message: String) : AuthFeedbackState
}

data class DiscoverState(
    val category: DiscoverCategory = DiscoverCategory.EXPERIENCES,
    val query: String = "",
    val history: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val experiences: List<RobloxGame> = emptyList(),
    val experiencesNextToken: String? = null,
    val people: List<RobloxPlayerSummary> = emptyList(),
    val peopleNextCursor: String? = null,
    val avatarItems: List<CatalogItem> = emptyList(),
    val avatarItemsNextCursor: String? = null,
    val selectedAvatarCategory: AvatarEditorCategory? = null,
    val selectedCatalogItem: CatalogItem? = null,
)

data class FriendsState(
    val activeSubTab: FriendsSubTab = FriendsSubTab.FRIENDS,
    val isLoadingFriends: Boolean = false,
    val friendsError: String? = null,
    val friends: List<RobloxPlayerSummary> = emptyList(),
    val isLoadingRequests: Boolean = false,
    val requestsError: String? = null,
    val requests: List<FriendRequestItem> = emptyList(),
    val searchQuery: String = "",
    val isSearchingPeople: Boolean = false,
    val searchResults: List<RobloxPlayerSummary> = emptyList(),
    val searchNextCursor: String? = null,
    val actionFeedback: String? = null,
)

data class AvatarEditorState(
    val isLoadingConfig: Boolean = false,
    val isLoading3D: Boolean = false,
    val viewMode: AvatarViewMode = AvatarViewMode.RIG_3D,
    val real3DModel: ParsedAvatarModel? = null,
    val visualAssets: AvatarVisualAssets = AvatarVisualAssets(),
    val animationState: AnimationState = AnimationState.IDLE,
    val isAnimationPlaying: Boolean = true,
    val activeActionSequence: RbxKeyframeSequence? = null,
    val actionTriggerToken: Int = 0,
    val activeRbxAssetId: String? = null,
    val isLoadingRbxAsset: Boolean = false,
    val rbxAssetError: String? = null,
    val avatar3DNotice: String? = null,
    val originalConfig: AvatarConfig = AvatarConfig(),
    val draftType: AvatarType = AvatarType.R15,
    val draftBodyColors: AvatarBodyColors = AvatarBodyColors(),
    val draftScales: AvatarScales = AvatarScales(),
    val draftWearingIds: Set<Long> = emptySet(),
    val wearingAssetsMap: Map<Long, AvatarAssetItem> = emptyMap(),
    val subMode: AvatarEditorSubMode = AvatarEditorSubMode.CUSTOMIZE,
    val selectedCategory: AvatarEditorCategory = AvatarEditorCategory.HATS,
    val isLoadingCategory: Boolean = false,
    val ownedItems: List<AvatarAssetItem> = emptyList(),
    val catalogItems: List<CatalogItem> = emptyList(),
    val catalogNextCursor: String? = null,
    val categoryNotice: String? = null,
    val selectedCatalogItem: CatalogItem? = null,
    val isSaving: Boolean = false,
    val saveFeedback: String? = null,
    val saveError: Boolean = false,
) {
    val hasUnsavedChanges: Boolean
        get() = draftType != originalConfig.avatarType ||
            draftBodyColors != originalConfig.bodyColors ||
            draftScales.clamped() != originalConfig.scales.clamped() ||
            draftWearingIds != originalConfig.wearingAssets.map { it.id }.toSet()
}

data class ViewedPlayerState(
    val userId: Long = 0L,
    val isLoading: Boolean = false,
    val error: String? = null,
    val profile: RobloxUserProfile? = null,
    val avatarConfig: AvatarConfig? = null,
    val visualAssets: AvatarVisualAssets = AvatarVisualAssets(),
    val real3DModel: ParsedAvatarModel? = null,
    val avatar3DNotice: String? = null,
    val isLoading3D: Boolean = false,
    val isPerformingAction: Boolean = false,
    val actionFeedback: String? = null,
)

enum class BetaEntryStep {
    REQUESTING_METADATA,
    CHECKING_JOIN_TICKET,
    CHECKING_NATIVE_RUNTIME,
    COMPLETED_WITH_LIMITATION,
}

data class BetaGameEntryState(
    val game: RobloxGame,
    val currentStep: BetaEntryStep = BetaEntryStep.REQUESTING_METADATA,
    val isRunning: Boolean = true,
    val placeIdValid: Boolean = false,
    val placeDetailsFetched: Boolean = false,
    val loadedAssetCount: Int = 0,
    val isLoadingServers: Boolean = true,
    val publicServers: List<com.example.data.model.PublicGameServer> = emptyList(),
    val serversError: String? = null,
    val selectedJobId: String? = null,
    val joinProbeResult: GameJoinProbeResult? = null,
    val rustNativeLibraryAvailable: Boolean = false,
    val limitationReason: String = "",
    val diagnosticLog: List<String> = emptyList(),
)

data class ServerPlayerInfo(
    val userId: Long,
    val username: String,
    val displayName: String,
    val px: Float,
    val py: Float,
    val pz: Float,
    val yawDeg: Float = 0f,
    val rigType: com.example.data.model.AvatarType = com.example.data.model.AvatarType.R15,
    val isFriend: Boolean = false,
)

data class RuBloxWorldSession(
    val game: RobloxGame,
    val isLoadingWorld: Boolean,
    val worldScene: WorldSceneData,
    val rigModel: ParsedAvatarModel,
    val customEmoteSequence: RbxKeyframeSequence? = null,
    val emoteTriggerToken: Int = 0,
    val isLoadingEmote: Boolean = false,
    val emoteError: String? = null,
    val publicServers: List<PublicGameServer> = emptyList(),
    val isLoadingServers: Boolean = false,
    val serversError: String? = null,
    val connectedJobId: String? = null,
    val isConnectingServer: Boolean = false,
    val serverProbeResult: GameJoinProbeResult? = null,
    val renderSettings: WorldRenderSettings = WorldRenderSettings(),
    val serverPlayers: List<ServerPlayerInfo> = emptyList(),
    val loadingProgressText: String = "Conectando ao servidor...",
    val loadingProgressFraction: Float = 0.05f,
)

data class RuBloxUiState(
    val route: AppRoute = AppRoute.SPLASH,
    val activeTab: MainTab = MainTab.HOME,
    val userProfile: RobloxUserProfile? = null,
    val isGuestMode: Boolean = false,
    val catalogState: CatalogUiState = CatalogUiState.Loading,
    val isRefreshingCatalog: Boolean = false,
    val discover: DiscoverState = DiscoverState(),
    val friends: FriendsState = FriendsState(),
    val avatarEditor: AvatarEditorState = AvatarEditorState(),
    val selfAvatar3DModel: ParsedAvatarModel? = null,
    val selfAvatar3DNotice: String? = null,
    val viewedPlayer: ViewedPlayerState? = null,
    val cookieAuthFeedback: AuthFeedbackState = AuthFeedbackState.Idle,
    val webAuthFeedback: AuthFeedbackState = AuthFeedbackState.Idle,
    val selectedGame: RobloxGame? = null,
    val betaGameEntry: BetaGameEntryState? = null,
    val activeWorld: RuBloxWorldSession? = null,
    val relatedRecommendations: List<RobloxGame> = emptyList(),
    val isLoadingRelated: Boolean = false,
    val isRefreshingProfile: Boolean = false,
    val profileMessage: String? = null,
    val updateState: UpdateUiState = UpdateUiState(),
    val showSettingsDialog: Boolean = false,
)
