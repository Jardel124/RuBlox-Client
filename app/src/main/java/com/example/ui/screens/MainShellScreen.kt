package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.RuBloxLogo
import com.example.ui.components.RuBloxWordmark
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.MainTab
import com.example.ui.viewmodel.RuBloxUiState
import com.example.ui.viewmodel.RuBloxViewModel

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

    // Overlay another player's full profile when tapped anywhere in the app
    val viewedPlayer = uiState.viewedPlayer
    if (viewedPlayer != null) {
        ViewedPlayerProfileScreen(
            state = viewedPlayer,
            onBack = vm::closeViewedPlayerProfile,
            onGameClick = vm::openGameDetails,
            onAddFriend = vm::sendFriendRequest,
            onRemoveFriend = vm::removeFriend,
            onAcceptFriend = vm::acceptFriendRequest,
            onDeclineFriend = vm::declineFriendRequest,
        )
        uiState.selectedGame?.let { selected ->
            GameDetailBottomSheet(
                game = selected,
                recommendations = uiState.relatedRecommendations,
                isLoadingRecommendations = uiState.isLoadingRelated,
                onSelectRecommendation = vm::openGameDetails,
                onCreatorClick = vm::openPlayerProfile,
                onDismiss = vm::closeGameDetails,
            )
        }
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            RuBloxLogo(size = 34.dp)
                            RuBloxWordmark(showVersionPill = true)
                        }
                    },
                    actions = {
                        if (uiState.activeTab == MainTab.HOME) {
                            IconButton(
                                onClick = { vm.loadCatalog(isRefresh = true) },
                                modifier = Modifier.testTag("topbar_refresh_btn"),
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.cd_refresh_catalog))
                            }
                        }
                        val avatarUrl = uiState.userProfile?.avatarHeadshotUrl
                        if (!avatarUrl.isNullOrBlank() && uiState.activeTab != MainTab.PROFILE) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable { vm.selectTab(MainTab.PROFILE) }
                                    .testTag("topbar_avatar_btn"),
                            ) {
                                AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = uiState.userProfile.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        modifier = Modifier.border(0.5.dp, ext.cardBorder),
                    ) {
                        FIVE_TAB_DESTINATIONS.forEach { dest ->
                            val selected = uiState.activeTab == dest.tab
                            NavigationBarItem(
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
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = ext.textMuted,
                                    unselectedTextColor = ext.textMuted,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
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
                        modifier = Modifier
                            .fillMaxHeight()
                            .border(0.5.dp, ext.cardBorder),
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
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = ext.textMuted,
                                    unselectedTextColor = ext.textMuted,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (uiState.activeTab) {
                        MainTab.HOME -> HomeCatalogScreen(
                            userProfile = uiState.userProfile,
                            friends = uiState.friends.friends,
                            catalogState = uiState.catalogState,
                            isRefreshing = uiState.isRefreshingCatalog,
                            isGuestMode = uiState.userProfile == null,
                            onRefresh = { vm.loadCatalog(isRefresh = true) },
                            onGameClick = vm::openGameDetails,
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
                        )

                        MainTab.AVATAR -> AvatarEditorScreen(
                            userProfile = uiState.userProfile,
                            state = uiState.avatarEditor,
                            onSetViewMode = vm::setAvatarViewMode,
                            onRefresh3D = { vm.fetchRealSelf3DModel() },
                            onSelectCategory = vm::selectAvatarCategory,
                            onSetAvatarType = vm::setDraftAvatarType,
                            onSetBodyColor = vm::setDraftBodyColor,
                            onToggleAsset = vm::toggleDraftAsset,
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
                            self3DModel = uiState.selfAvatar3DModel,
                            self3DNotice = uiState.selfAvatar3DNotice,
                            isRefreshing = uiState.isRefreshingProfile,
                            statusMessage = uiState.profileMessage,
                            onRefreshProfile = vm::refreshProfile,
                            onGameClick = vm::openGameDetails,
                            onLogout = vm::logout,
                            onLoginWithRoblox = vm::navigateToRobloxWebLogin,
                            onLoginWithCookies = vm::navigateToCookieLogin,
                        )
                    }
                }
            }
        }

        uiState.selectedGame?.let { selected ->
            GameDetailBottomSheet(
                game = selected,
                recommendations = uiState.relatedRecommendations,
                isLoadingRecommendations = uiState.isLoadingRelated,
                onSelectRecommendation = vm::openGameDetails,
                onCreatorClick = vm::openPlayerProfile,
                onDismiss = vm::closeGameDetails,
            )
        }
    }
}

@Composable
private fun NavTabIcon(
    dest: NavDestination,
    selected: Boolean,
    badgeCount: Int,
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
            Icon(imageVector = icon, contentDescription = stringResource(dest.labelRes))
        }
    } else {
        Icon(imageVector = icon, contentDescription = stringResource(dest.labelRes))
    }
}
