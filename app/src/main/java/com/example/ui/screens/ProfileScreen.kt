package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.avatar3d.Avatar3DViewport
import com.example.avatar3d.ParsedAvatarModel
import com.example.avatar3d.RobloxRigBuilder
import com.example.data.model.AuthMethod
import com.example.data.model.AvatarConfig
import com.example.data.model.FriendshipStatus
import com.example.data.model.PlayerPresenceType
import com.example.data.model.RobloxGame
import com.example.data.model.RobloxUserProfile
import com.example.data.model.RuBloxFormatters
import com.example.ui.components.CatalogErrorView
import com.example.ui.components.PresenceDot
import com.example.ui.components.RobloxGameCard
import com.example.ui.components.RuBloxLogo
import com.example.ui.components.RuBloxStatusPill
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.ViewedPlayerState

@Composable
fun ProfileScreen(
    userProfile: RobloxUserProfile?,
    avatarConfig: AvatarConfig,
    self3DModel: ParsedAvatarModel?,
    self3DNotice: String?,
    isRefreshing: Boolean,
    statusMessage: String?,
    onRefreshProfile: () -> Unit,
    onGameClick: (RobloxGame) -> Unit,
    onLogout: () -> Unit,
    onLoginWithRoblox: () -> Unit,
    onLoginWithCookies: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showLogoutDialog by remember { mutableStateOf(false) }

    if (userProfile == null) {
        GuestProfileCard(
            onLoginWithRoblox = onLoginWithRoblox,
            onLoginWithCookies = onLoginWithCookies,
            modifier = modifier,
        )
        return
    }

    PlayerProfileBody(
        profile = userProfile,
        avatarConfig = avatarConfig,
        real3DModel = self3DModel,
        avatar3DNotice = self3DNotice,
        isSelf = true,
        isRefreshing = isRefreshing,
        statusMessage = statusMessage,
        isPerformingAction = false,
        onRefresh = onRefreshProfile,
        onGameClick = onGameClick,
        onAddFriend = {},
        onRemoveFriend = {},
        onAcceptFriend = {},
        onDeclineFriend = {},
        onRequestLogout = { showLogoutDialog = true },
        modifier = modifier,
    )

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(stringResource(R.string.logout_confirm_title)) },
            text = { Text(stringResource(R.string.logout_confirm_body)) },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) { Text(stringResource(R.string.btn_cancel)) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_logout_btn"),
                ) {
                    Text(stringResource(R.string.btn_confirm_logout))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewedPlayerProfileScreen(
    state: ViewedPlayerState,
    onBack: () -> Unit,
    onGameClick: (RobloxGame) -> Unit,
    onAddFriend: (Long) -> Unit,
    onRemoveFriend: (Long) -> Unit,
    onAcceptFriend: (Long) -> Unit,
    onDeclineFriend: (Long) -> Unit,
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            title = {
                Text(
                    text = state.profile?.displayName ?: stringResource(R.string.profile_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("viewed_profile_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.btn_back))
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        )

        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            state.error != null || state.profile == null -> CatalogErrorView(
                message = state.error ?: "Perfil indisponível.",
                onRetry = onBack,
            )
            else -> {
                val p = state.profile
                PlayerProfileBody(
                    profile = p,
                    avatarConfig = state.avatarConfig ?: AvatarConfig(),
                    real3DModel = state.real3DModel,
                    avatar3DNotice = state.avatar3DNotice,
                    isSelf = false,
                    isRefreshing = state.isLoading3D,
                    statusMessage = state.actionFeedback,
                    isPerformingAction = state.isPerformingAction,
                    onRefresh = {},
                    onGameClick = onGameClick,
                    onAddFriend = { onAddFriend(p.userId) },
                    onRemoveFriend = { onRemoveFriend(p.userId) },
                    onAcceptFriend = { onAcceptFriend(p.userId) },
                    onDeclineFriend = { onDeclineFriend(p.userId) },
                    onRequestLogout = {},
                )
            }
        }
    }
}

@Composable
private fun PlayerProfileBody(
    profile: RobloxUserProfile,
    avatarConfig: AvatarConfig,
    real3DModel: ParsedAvatarModel?,
    avatar3DNotice: String?,
    isSelf: Boolean,
    isRefreshing: Boolean,
    statusMessage: String?,
    isPerformingAction: Boolean,
    onRefresh: () -> Unit,
    onGameClick: (RobloxGame) -> Unit,
    onAddFriend: () -> Unit,
    onRemoveFriend: () -> Unit,
    onAcceptFriend: () -> Unit,
    onDeclineFriend: () -> Unit,
    onRequestLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRuBloxColors.current
    var show2D by remember { mutableStateOf(false) }

    val active3DModel = remember(real3DModel, avatarConfig.avatarType, avatarConfig.bodyColors) {
        real3DModel ?: RobloxRigBuilder.buildRigModel(avatarConfig.avatarType, avatarConfig.bodyColors)
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            // Hero 3D Avatar Card
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(14.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        RuBloxStatusPill(
                            text = "ID: ${profile.userId}",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.primary,
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = !show2D,
                                onClick = { show2D = false },
                                label = { Text("3D", style = MaterialTheme.typography.labelSmall) },
                            )
                            FilterChip(
                                selected = show2D,
                                onClick = { show2D = true },
                                label = { Text("2D", style = MaterialTheme.typography.labelSmall) },
                            )
                            if (isSelf) {
                                IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                                    if (isRefreshing) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.cd_refresh_catalog))
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (!show2D) {
                        Avatar3DViewport(
                            model = active3DModel,
                            badgeText = if (real3DModel != null) {
                                stringResource(R.string.avatar_mode_3d_obj)
                            } else {
                                "${stringResource(R.string.avatar_mode_3d_rig)} • ${avatarConfig.avatarType.name}"
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp),
                        )
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large),
                        ) {
                            AsyncImage(
                                model = profile.avatarFullUrl ?: profile.avatarHeadshotUrl,
                                contentDescription = profile.displayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                            )
                        }
                    }

                    if (!avatar3DNotice.isNullOrBlank() && real3DModel == null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ext.warningContainer, MaterialTheme.shapes.small)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Outlined.Info, contentDescription = null, tint = ext.warning, modifier = Modifier.size(15.dp))
                            Text(avatar3DNotice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PresenceDot(presenceType = profile.presenceType, sizeDp = 11)
                        Text(
                            text = profile.displayName.ifBlank { profile.username },
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (profile.hasVerifiedBadge) {
                            Icon(Icons.Outlined.Verified, contentDescription = null, tint = ext.verifiedBadge, modifier = Modifier.size(20.dp))
                        }
                    }
                    Text(
                        text = "@${profile.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!profile.lastLocation.isNullOrBlank() && profile.presenceType != PlayerPresenceType.OFFLINE) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = profile.lastLocation,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    // Social action button for other players
                    if (!isSelf) {
                        Spacer(modifier = Modifier.height(12.dp))
                        when (profile.friendshipStatus) {
                            FriendshipStatus.FRIENDS -> {
                                OutlinedButton(
                                    onClick = onRemoveFriend,
                                    enabled = !isPerformingAction,
                                    shape = MaterialTheme.shapes.medium,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("profile_remove_friend_btn"),
                                ) {
                                    Icon(Icons.Outlined.PersonRemove, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.btn_remove_friend))
                                }
                            }
                            FriendshipStatus.REQUEST_SENT -> {
                                OutlinedButton(
                                    onClick = {},
                                    enabled = false,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                ) {
                                    Text("Solicitação enviada")
                                }
                            }
                            FriendshipStatus.REQUEST_RECEIVED -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = onAcceptFriend,
                                        enabled = !isPerformingAction,
                                        shape = MaterialTheme.shapes.medium,
                                        colors = ButtonDefaults.buttonColors(containerColor = ext.success, contentColor = Color.White),
                                        modifier = Modifier.weight(1f).height(48.dp),
                                    ) {
                                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.btn_accept_friend))
                                    }
                                    OutlinedButton(
                                        onClick = onDeclineFriend,
                                        enabled = !isPerformingAction,
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier.weight(1f).height(48.dp),
                                    ) {
                                        Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.btn_decline_friend))
                                    }
                                }
                            }
                            FriendshipStatus.NOT_FRIENDS -> {
                                Button(
                                    onClick = onAddFriend,
                                    enabled = !isPerformingAction,
                                    shape = MaterialTheme.shapes.medium,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("profile_add_friend_btn"),
                                ) {
                                    Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.btn_add_friend))
                                }
                            }
                            else -> Unit
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = ext.cardBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    // Stats
                    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                        StatColumn(stringResource(R.string.profile_friends), profile.friendsCount?.let { RuBloxFormatters.formatCompactCount(it.toLong()) } ?: "—")
                        StatColumn(stringResource(R.string.profile_followers), profile.followersCount?.let { RuBloxFormatters.formatCompactCount(it.toLong()) } ?: "—")
                        StatColumn(stringResource(R.string.profile_following), profile.followingCount?.let { RuBloxFormatters.formatCompactCount(it.toLong()) } ?: "—")
                    }

                    if (!statusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(statusMessage, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // About / Description
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(0.8.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.profile_bio_title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = profile.description.ifBlank { stringResource(R.string.profile_no_bio) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (profile.description.isBlank()) ext.textMuted else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(color = ext.cardBorder)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(
                            text = "${stringResource(R.string.profile_created_at)}: ${RuBloxFormatters.formatDate(profile.createdIso)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Public Created Experiences
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(0.8.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 14.dp)) {
                    Text(
                        text = stringResource(R.string.profile_experiences_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    if (profile.createdExperiences.isEmpty()) {
                        Text(
                            text = stringResource(R.string.profile_no_experiences),
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textMuted,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(profile.createdExperiences, key = { "pe_${it.universeId}" }) { game ->
                                RobloxGameCard(game = game, onClick = { onGameClick(game) })
                            }
                        }
                    }
                }
            }

            // Session security & Logout (only on authenticated user's own profile)
            if (isSelf) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = ext.successContainer,
                    border = BorderStroke(1.dp, ext.success.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = ext.success, modifier = Modifier.size(22.dp))
                        Column {
                            Text(stringResource(R.string.profile_session_security), style = MaterialTheme.typography.titleSmall, color = ext.success)
                            Text(
                                text = when (profile.authMethod) {
                                    AuthMethod.COOKIE -> stringResource(R.string.profile_session_method_cookie)
                                    else -> stringResource(R.string.profile_session_method_web)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Button(
                    onClick = onRequestLogout,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = ext.errorContainer, contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_logout"),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_logout))
                }

                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(0.8.dp, ext.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(14.dp),
                    ) {
                        RuBloxLogo(size = 42.dp)
                        Column {
                            Text(
                                text = "${stringResource(R.string.profile_about_title)} • ${stringResource(R.string.app_version_label)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.profile_about_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuestProfileCard(
    onLoginWithRoblox: () -> Unit,
    onLoginWithCookies: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRuBloxColors.current
    Box(contentAlignment = Alignment.Center, modifier = modifier.fillMaxSize().padding(20.dp)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, ext.cardBorder),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(24.dp),
            ) {
                RuBloxLogo(size = 92.dp, showGlow = true)
                Text(stringResource(R.string.profile_guest_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(stringResource(R.string.profile_guest_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onLoginWithRoblox,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Icon(Icons.Outlined.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_login_roblox))
                }
                OutlinedButton(
                    onClick = onLoginWithCookies,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Icon(Icons.Outlined.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_login_cookies))
                }
            }
        }
    }
}

@Composable
private fun StatColumn(label: String, value: String) {
    val ext = LocalRuBloxColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
    }
}
