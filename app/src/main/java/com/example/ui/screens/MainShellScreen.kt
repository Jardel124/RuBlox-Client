package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.RuBloxLogo
import com.example.ui.components.UpdateAvailableBanner
import com.example.ui.components.UpdateDialog
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.MainTab
import com.example.ui.viewmodel.RuBloxUiState
import com.example.ui.viewmodel.RuBloxViewModel
import com.example.world3d.RuBloxWorldScreen

private data class NavDestination(
    val tab: MainTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val FIVE_TAB_DESTINATIONS = listOf(
    NavDestination(MainTab.HOME, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    NavDestination(MainTab.DISCOVER, R.string.nav_discover, Icons.Filled.Explore, Icons.Outlined.Explore, "nav_discover"),
    NavDestination(MainTab.AVATAR, R.string.nav_avatar, Icons.Filled.AccessibilityNew, Icons.Outlined.AccessibilityNew, "nav_avatar"),
    NavDestination(MainTab.FRIENDS, R.string.nav_friends, Icons.Filled.Group, Icons.Outlined.Group, "nav_friends"),
    NavDestination(MainTab.PROFILE, R.string.nav_profile, Icons.Filled.Person, Icons.Outlined.Person, "nav_profile"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShellScreen(
    uiState: RuBloxUiState,
    vm: RuBloxViewModel,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRuBloxColors.current
    val pendingRequestsCount = uiState.friends.requests.size
    val updateState = uiState.updateState
    val showUpdateBanner = updateState.availableUpdate != null && !updateState.bannerDismissed

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                // Minimal per-screen Roblox-style header (no bulky logo/pill repeated on every tab)
                when (uiState.activeTab) {
                    MainTab.HOME -> {
                        TopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    RuBloxLogo(size = 28.dp)
                                    Text(
                                        text = stringResource(R.string.nav_home),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { vm.selectTab(MainTab.DISCOVER) },
                                    modifier = Modifier.testTag("home_search_btn"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = stringResource(R.string.cd_search),
                                    )
                                }
                                IconButton(
                                    onClick = vm::openSettingsDialog,
                                    modifier = Modifier.testTag("home_settings_btn"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = "Configurações",
                                    )
                                }
                                IconButton(
                                    onClick = vm::openUpdateDialog,
                                    modifier = Modifier.testTag("home_updates_btn"),
                                ) {
                                    if (updateState.availableUpdate != null) {
                                        BadgedBox(
                                            badge = {
                                                Badge(
                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(8.dp),
                                                )
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.SystemUpdate,
                                                contentDescription = stringResource(R.string.cd_updates),
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.SystemUpdate,
                                            contentDescription = stringResource(R.string.cd_updates),
                                        )
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                                titleContentColor = MaterialTheme.colorScheme.onBackground,
                                actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                            ),
                        )
                    }
                    else -> Unit // Discover, Avatar, Friends, and Profile render their own clean Roblox-style headers
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    RobloxBottomNavBar(
                        activeTab = uiState.activeTab,
                        pendingRequestsCount = pendingRequestsCount,
                        onSelectTab = vm::selectTab,
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        FIVE_TAB_DESTINATIONS.forEach { dest ->
                            val selected = uiState.activeTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { vm.selectTab(dest.tab) },
                                icon = {
                                    NavTabIcon(
                                        dest = dest,
                                        selected = selected,
                                        badgeCount = if (dest.tab == MainTab.FRIENDS) pendingRequestsCount else 0,
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = Color.Transparent,
                                    unselectedIconColor = ext.textMuted,
                                    unselectedTextColor = ext.textMuted,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (showUpdateBanner && updateState.availableUpdate != null) {
                        UpdateAvailableBanner(
                            currentVersion = updateState.currentVersion,
                            newVersion = updateState.availableUpdate.versionTag,
                            onUpdateNow = vm::openUpdateDialog,
                            onLater = vm::dismissUpdateBanner,
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (uiState.activeTab) {
                            MainTab.HOME -> HomeCatalogScreen(
                                userProfile = uiState.userProfile,
                                friends = uiState.friends.friends,
                                catalogState = uiState.catalogState,
                                isRefreshing = uiState.isRefreshingCatalog,
                                isGuestMode = uiState.userProfile == null,
                                onRefresh = { vm.loadCatalog(isRefresh = true) },
                                onGameClick = vm::openGameDetails,
                                onPlayGame = vm::enterRuBloxWorld,
                                onFriendClick = vm::openPlayerProfile,
                                onOpenAuth = vm::openAuthScreenFromGuest,
                                onOpenOwnProfile = { vm.selectTab(MainTab.PROFILE) },
                            )

                            MainTab.DISCOVER -> DiscoverScreen(
                                state = uiState.discover,
                                onCategorySelected = vm::selectDiscoverCategory,
                                onAvatarFilterSelected = vm::selectDiscoverAvatarFilter,
                                onQueryChanged = vm::onDiscoverQueryChanged,
                                onSubmitSearch = vm::submitDiscoverSearch,
                                onLoadMore = vm::loadMoreDiscoverResults,
                                onRemoveHistory = vm::removeSearchHistoryItem,
                                onClearHistory = vm::clearSearchHistory,
                                onGameClick = vm::openGameDetails,
                                onPlayerClick = vm::openPlayerProfile,
                                onCatalogItemClick = vm::selectDiscoverCatalogItem,
                                onTryOnItem = { item -> vm.tryOnCatalogItem(item, switchToAvatarTab = true) },
                            )

                            MainTab.AVATAR -> AvatarEditorScreen(
                                userProfile = uiState.userProfile,
                                state = uiState.avatarEditor,
                                onSetViewMode = vm::setAvatarViewMode,
                                onSetSubMode = vm::setAvatarSubMode,
                                onSetAnimation = vm::setAvatarAnimation,
                                onPlayEmote = { preset -> vm.playOfficialEmote(preset, inWorld = false) },
                                onLoadCustomRbxAsset = { uri -> vm.loadCustomRbxAssetAnimation(uri, inWorld = false) },
                                onStopActionAnimation = { vm.stopAvatarActionAnimation(inWorld = false) },
                                onAnimationStateInfo = vm::onAvatarAnimationStateInfo,
                                onRefresh3D = { vm.fetchRealSelf3DModel() },
                                onSelectCategory = vm::selectAvatarCategory,
                                onSetAvatarType = vm::setDraftAvatarType,
                                onSetBodyColor = vm::setDraftBodyColor,
                                onSetScale = vm::setDraftScale,
                                onResetScales = vm::resetDraftScales,
                                onToggleAsset = vm::toggleDraftAsset,
                                onSelectCatalogItem = vm::selectCatalogItemDetail,
                                onTryOnCatalogItem = { item -> vm.tryOnCatalogItem(item, switchToAvatarTab = false) },
                                onSaveChanges = vm::saveAvatarChanges,
                                onResetChanges = vm::resetAvatarDraft,
                                onOpenAuth = vm::openAuthScreenFromGuest,
                            )

                            MainTab.FRIENDS -> FriendsScreen(
                                isAuthenticated = uiState.userProfile != null,
                                state = uiState.friends,
                                onSelectSubTab = vm::selectFriendsSubTab,
                                onRefreshFriends = vm::loadFriends,
                                onRefreshRequests = vm::loadFriendRequests,
                                onSearchQueryChanged = vm::onFriendsSearchQueryChanged,
                                onSubmitSearch = vm::submitFriendsPeopleSearch,
                                onLoadMoreSearch = vm::loadMoreFriendsSearch,
                                onPlayerClick = vm::openPlayerProfile,
                                onSendRequest = vm::sendFriendRequest,
                                onAcceptRequest = vm::acceptFriendRequest,
                                onDeclineRequest = vm::declineFriendRequest,
                                onRemoveFriend = vm::removeFriend,
                                onLoginWithRoblox = vm::navigateToRobloxWebLogin,
                                onLoginWithCookies = vm::navigateToCookieLogin,
                            )

                            MainTab.PROFILE -> ProfileScreen(
                                userProfile = uiState.userProfile,
                                avatarConfig = uiState.avatarEditor.originalConfig,
                                visualAssets = uiState.avatarEditor.visualAssets,
                                self3DModel = uiState.selfAvatar3DModel,
                                self3DNotice = uiState.selfAvatar3DNotice,
                                isRefreshing = uiState.isRefreshingProfile,
                                statusMessage = uiState.profileMessage,
                                onRefreshProfile = vm::refreshProfile,
                                onEditAvatar = { vm.selectTab(MainTab.AVATAR) },
                                onCheckUpdates = vm::openUpdateDialog,
                                onGameClick = vm::openGameDetails,
                                onLogout = vm::logout,
                                onLoginWithRoblox = vm::navigateToRobloxWebLogin,
                                onLoginWithCookies = vm::navigateToCookieLogin,
                            )
                        }
                    }
                }
            }
        }

        // Overlay another player's profile WITHOUT unmounting the Scaffold (preserves scroll positions!)
        val viewedPlayer = uiState.viewedPlayer
        if (viewedPlayer != null) {
            ViewedPlayerProfileScreen(
                state = viewedPlayer,
                onBack = vm::closeViewedPlayerProfile,
                onRetry = vm::retryViewedPlayerProfile,
                onGameClick = vm::openGameDetails,
                onAddFriend = vm::sendFriendRequest,
                onRemoveFriend = vm::removeFriend,
                onAcceptFriend = vm::acceptFriendRequest,
                onDeclineFriend = vm::declineFriendRequest,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            )
        }

        uiState.selectedGame?.let { selected ->
            GameDetailBottomSheet(
                game = selected,
                recommendations = uiState.relatedRecommendations,
                isLoadingRecommendations = uiState.isLoadingRelated,
                onSelectRecommendation = vm::openGameDetails,
                onCreatorClick = vm::openPlayerProfile,
                onPlayGame = vm::enterRuBloxWorld,
                onBrowseRealServers = vm::startBetaGameEntryTest,
                onDismiss = vm::closeGameDetails,
            )
        }

        uiState.activeWorld?.let { worldSession ->
            RuBloxWorldScreen(
                session = worldSession,
                onPlayPresetEmote = { preset -> vm.playOfficialEmote(preset, inWorld = true) },
                onLoadCustomRbxAsset = { uri -> vm.loadCustomRbxAssetAnimation(uri, inWorld = true) },
                onStopEmote = { vm.stopAvatarActionAnimation(inWorld = true) },
                onSwitchRigType = vm::switchWorldRigType,
                onRefreshServers = vm::refreshWorldServers,
                onConnectServer = vm::connectInWorldToServer,
                onUpdateRenderSettings = vm::updateWorldRenderSettings,
                onExit = vm::exitRuBloxWorld,
                modifier = Modifier.fillMaxSize(),
            )
        }

        uiState.betaGameEntry?.let { entryState ->
            BetaGameEntrySheet(
                state = entryState,
                onSelectServer = vm::connectToPublicServer,
                onEnterWorld3D = {
                    vm.enterRuBloxWorldFromServer(
                        game = entryState.game,
                        selectedJobId = entryState.selectedJobId,
                        preloadedServers = entryState.publicServers,
                        joinProbe = entryState.joinProbeResult,
                    )
                },
                onDismiss = vm::closeBetaGameEntryTest,
            )
        }

        if (updateState.showDialog) {
            UpdateDialog(
                state = updateState,
                onCheckNow = { vm.checkForUpdates(manual = true) },
                onSaveRepo = vm::saveUpdateRepoSlug,
                onStartDownload = vm::startUpdateDownload,
                onConfirmInstall = vm::confirmInstallUpdate,
                onDismiss = vm::closeUpdateDialog,
            )
        }

        if (uiState.showSettingsDialog) {
            com.example.ui.components.SettingsDialog(
                userProfile = uiState.userProfile,
                onLogout = vm::logout,
                onDismiss = vm::closeSettingsDialog,
            )
        }
    }
}

/**
 * Slim, flat 5-tab bottom navigation bar faithful to the official Roblox mobile app.
 * No chunky indicator pills; crisp orange highlight for active tab.
 */
@Composable
private fun RobloxBottomNavBar(
    activeTab: MainTab,
    pendingRequestsCount: Int,
    onSelectTab: (MainTab) -> Unit,
) {
    val ext = LocalRuBloxColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
            ) {
                FIVE_TAB_DESTINATIONS.forEach { dest ->
                    val selected = activeTab == dest.tab
                    val tint = if (selected) MaterialTheme.colorScheme.primary else ext.textMuted
                    val interactionSource = remember { MutableInteractionSource() }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = false, radius = 28.dp),
                                onClick = { onSelectTab(dest.tab) },
                            )
                            .testTag(dest.testTag),
                    ) {
                        NavTabIcon(
                            dest = dest,
                            selected = selected,
                            badgeCount = if (dest.tab == MainTab.FRIENDS) pendingRequestsCount else 0,
                            tint = tint,
                        )
                        Text(
                            text = stringResource(dest.labelRes),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = tint,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavTabIcon(
    dest: NavDestination,
    selected: Boolean,
    badgeCount: Int,
    tint: Color = Color.Unspecified,
) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White) {
                    Text(if (badgeCount > 9) "9+" else "$badgeCount")
                }
            },
        ) {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(dest.labelRes),
                tint = tint,
                modifier = Modifier.size(23.dp),
            )
        }
    } else {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(dest.labelRes),
            tint = tint,
            modifier = Modifier.size(23.dp),
        )
    }
}
