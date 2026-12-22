package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.avatar3d.Avatar3DViewport
import com.example.avatar3d.ParsedAvatarModel
import com.example.avatar3d.RobloxRigBuilder
import com.example.data.model.AuthMethod
import com.example.data.model.AvatarConfig
import com.example.data.model.AvatarVisualAssets
import com.example.data.model.FriendshipStatus
import com.example.data.model.RobloxGame
import com.example.data.model.RobloxUserProfile
import com.example.data.model.RuBloxFormatters
import com.example.ui.components.CreatorRow
import com.example.ui.components.RobloxGameCard
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.ViewedPlayerState

@Composable
fun ProfileScreen(
    userProfile: RobloxUserProfile?,
    avatarConfig: AvatarConfig,
    visualAssets: AvatarVisualAssets = AvatarVisualAssets(),
    self3DModel: ParsedAvatarModel?,
    self3DNotice: String?,
    isRefreshing: Boolean,
    statusMessage: String?,
    onRefreshProfile: () -> Unit,
    onEditAvatar: () -> Unit,
    onCheckUpdates: () -> Unit,
    onGameClick: (RobloxGame) -> Unit,
    onLogout: () -> Unit,
    onLoginWithRoblox: () -> Unit,
    onLoginWithCookies: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ext = LocalRuBloxColors.current
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }

    if (userProfile == null) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(28.dp),
        ) {
            Icon(Icons.Outlined.Person, contentDescription = null, tint = ext.textMuted, modifier = Modifier.size(56.dp))
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.profile_guest_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.profile_guest_body),
                style = MaterialTheme.typography.bodyMedium,
                color = ext.textMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(22.dp))
            Button(
                onClick = onLoginWithRoblox,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .height(48.dp),
            ) {
                Text(stringResource(R.string.btn_login_roblox))
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onLoginWithCookies,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .height(48.dp),
            ) {
                Text(stringResource(R.string.btn_login_cookies))
            }
            Spacer(modifier = Modifier.height(14.dp))
            TextButton(onClick = onCheckUpdates, modifier = Modifier.testTag("guest_check_updates_btn")) {
                Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.menu_check_updates))
            }
        }
        return
    }

    RobloxProfileContent(
        profile = userProfile,
        avatarConfig = avatarConfig,
        visualAssets = visualAssets,
        real3DModel = self3DModel,
        avatar3DNotice = self3DNotice,
        isSelf = true,
        isRefreshing = isRefreshing,
        statusMessage = statusMessage,
        onBack = null,
        onRefresh = onRefreshProfile,
        onGameClick = onGameClick,
        onPrimaryAction = onEditAvatar,
        primaryActionLabel = stringResource(R.string.btn_edit_avatar),
        primaryActionIcon = Icons.Outlined.Checkroom,
        onSecondaryAction = null,
        secondaryActionLabel = null,
        isPerformingAction = false,
        overflowActions = { dismiss ->
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_user_id) + " (${userProfile.userId})") },
                leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                onClick = {
                    dismiss()
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Roblox User ID", userProfile.userId.toString()))
                    Toast.makeText(context, "ID copiado", Toast.LENGTH_SHORT).show()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_check_updates)) },
                leadingIcon = { Icon(Icons.Outlined.SystemUpdate, contentDescription = null) },
                onClick = {
                    dismiss()
                    onCheckUpdates()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_security_info)) },
                leadingIcon = { Icon(Icons.Outlined.Shield, contentDescription = null) },
                onClick = {
                    dismiss()
                    showSecurityDialog = true
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.profile_about_title)) },
                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                onClick = {
                    dismiss()
                    showAboutDialog = true
                },
            )
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            DropdownMenuItem(
                text = { Text(stringResource(R.string.btn_logout), color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(
                        Icons.AutoMirrored.Outlined.Logout,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    dismiss()
                    showLogoutDialog = true
                },
            )
        },
        modifier = modifier,
    )

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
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
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_logout_btn"),
                ) {
                    Text(stringResource(R.string.btn_confirm_logout))
                }
            },
        )
    }

    if (showSecurityDialog) {
        val methodText = when (userProfile.authMethod) {
            AuthMethod.ROBLOX_WEBVIEW -> stringResource(R.string.profile_session_method_web)
            AuthMethod.COOKIE -> stringResource(R.string.profile_session_method_cookie)
            null -> stringResource(R.string.profile_session_security)
        }
        AlertDialog(
            onDismissRequest = { showSecurityDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.profile_session_security)) },
            text = { Text("$methodText\n\nAES-256-GCM • Android Keystore • Sem servidor próprio.") },
            confirmButton = {
                TextButton(onClick = { showSecurityDialog = false }) { Text(stringResource(R.string.btn_close)) }
            },
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.profile_about_title)) },
            text = { Text(stringResource(R.string.profile_about_body)) },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text(stringResource(R.string.btn_close)) }
            },
        )
    }
}

@Composable
fun ViewedPlayerProfileScreen(
    state: ViewedPlayerState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onGameClick: (RobloxGame) -> Unit,
    onAddFriend: (Long) -> Unit,
    onRemoveFriend: (Long) -> Unit,
    onAcceptFriend: (Long) -> Unit,
    onDeclineFriend: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val profile = state.profile

    when {
        state.isLoading -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.btn_back))
                }
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }

        state.error != null || profile == null -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(28.dp),
            ) {
                Text(
                    text = state.error ?: "Perfil indisponível.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack) { Text(stringResource(R.string.btn_back)) }
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    ) { Text(stringResource(R.string.btn_retry)) }
                }
            }
        }

        else -> {
            val (primaryLabel, primaryIcon, primaryAction) = when (profile.friendshipStatus) {
                FriendshipStatus.FRIENDS -> Triple(
                    stringResource(R.string.btn_remove_friend),
                    Icons.Outlined.PersonRemove,
                ) { onRemoveFriend(profile.userId) }
                FriendshipStatus.REQUEST_RECEIVED -> Triple(
                    stringResource(R.string.btn_accept_friend),
                    Icons.Outlined.PersonAdd,
                ) { onAcceptFriend(profile.userId) }
                FriendshipStatus.REQUEST_SENT -> Triple(
                    stringResource(R.string.btn_cancel_request),
                    Icons.Outlined.PersonRemove,
                ) { onDeclineFriend(profile.userId) }
                else -> Triple(
                    stringResource(R.string.btn_add_friend),
                    Icons.Outlined.PersonAdd,
                ) { onAddFriend(profile.userId) }
            }

            RobloxProfileContent(
                profile = profile,
                avatarConfig = state.avatarConfig ?: AvatarConfig(),
                visualAssets = state.visualAssets,
                real3DModel = state.real3DModel,
                avatar3DNotice = state.avatar3DNotice,
                isSelf = false,
                isRefreshing = state.isLoading3D,
                statusMessage = state.actionFeedback,
                onBack = onBack,
                onRefresh = onRetry,
                onGameClick = onGameClick,
                onPrimaryAction = primaryAction,
                primaryActionLabel = primaryLabel,
                primaryActionIcon = primaryIcon,
                onSecondaryAction = if (profile.friendshipStatus == FriendshipStatus.REQUEST_RECEIVED) {
                    { onDeclineFriend(profile.userId) }
                } else null,
                secondaryActionLabel = if (profile.friendshipStatus == FriendshipStatus.REQUEST_RECEIVED) {
                    stringResource(R.string.btn_decline_friend)
                } else null,
                isPerformingAction = state.isPerformingAction,
                overflowActions = { dismiss ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_user_id) + " (${profile.userId})") },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                        onClick = {
                            dismiss()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Roblox User ID", profile.userId.toString()))
                            Toast.makeText(context, "ID copiado", Toast.LENGTH_SHORT).show()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.btn_open_in_roblox)) },
                        onClick = {
                            dismiss()
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.roblox.com/users/${profile.userId}/profile"))
                                )
                            }
                        },
                    )
                },
                modifier = modifier.windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }
    }
}

@Composable
private fun RobloxProfileContent(
    profile: RobloxUserProfile,
    avatarConfig: AvatarConfig,
    visualAssets: AvatarVisualAssets = AvatarVisualAssets(),
    real3DModel: ParsedAvatarModel?,
    avatar3DNotice: String?,
    isSelf: Boolean,
    isRefreshing: Boolean,
    statusMessage: String?,
    onBack: (() -> Unit)?,
    onRefresh: () -> Unit,
    onGameClick: (RobloxGame) -> Unit,
    onPrimaryAction: () -> Unit,
    primaryActionLabel: String,
    primaryActionIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onSecondaryAction: (() -> Unit)?,
    secondaryActionLabel: String?,
    isPerformingAction: Boolean,
    overflowActions: @Composable (dismiss: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRuBloxColors.current
    var show2D by remember(profile.userId) { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    val lookModel = remember(avatarConfig, visualAssets) {
        RobloxRigBuilder.buildLookModel(avatarConfig.toAvatarLook(), visualAssets)
    }
    val modelToDisplay = real3DModel ?: lookModel

    LazyColumn(
        contentPadding = PaddingValues(bottom = 32.dp),
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Full-width borderless 3D Avatar banner (matching official Roblox Profile)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                if (show2D && !profile.avatarFullUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = profile.avatarFullUrl,
                        contentDescription = profile.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 18.dp, bottom = 12.dp),
                    )
                } else {
                    Avatar3DViewport(
                        model = modelToDisplay,
                        stageBackground = MaterialTheme.colorScheme.surfaceContainerLow,
                        badgeText = if (real3DModel != null) "3D" else avatarConfig.avatarType.name,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Back button (for viewed player profiles)
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.28f)),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.btn_back),
                            tint = Color.White,
                        )
                    }
                }

                // Top-right refresh + overflow menu
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                ) {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        modifier = Modifier.testTag("profile_refresh_btn"),
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.cd_refresh_catalog))
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("profile_more_btn"),
                        ) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.cd_more_options))
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            overflowActions { menuExpanded = false }
                        }
                    }
                }

                // Floating 3D / 2D toggle pill
                if (!profile.avatarFullUrl.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
                            .clickable { show2D = !show2D }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = if (show2D) "3D" else "2D",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // Identity + inline stats + primary action (NO nested cards!)
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    CreatorRow(
                        name = profile.displayName,
                        verified = profile.hasVerifiedBadge,
                        textColor = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "@${profile.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.textMuted,
                    )
                }

                // Inline Roblox stats row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileInlineStat(stringResource(R.string.profile_friends), RuBloxFormatters.formatCompactCount((profile.friendsCount ?: 0).toLong()))
                    ProfileInlineStat(stringResource(R.string.profile_followers), RuBloxFormatters.formatCompactCount((profile.followersCount ?: 0).toLong()))
                    ProfileInlineStat(stringResource(R.string.profile_following), RuBloxFormatters.formatCompactCount((profile.followingCount ?: 0).toLong()))
                }

                // Primary action button (+ optional decline for incoming requests)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onPrimaryAction,
                        enabled = !isPerformingAction,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelf) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
                            contentColor = if (isSelf) MaterialTheme.colorScheme.onSurface else Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("profile_primary_action_btn"),
                    ) {
                        if (isPerformingAction) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(primaryActionIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(primaryActionLabel, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                    if (onSecondaryAction != null && secondaryActionLabel != null) {
                        OutlinedButton(
                            onClick = onSecondaryAction,
                            enabled = !isPerformingAction,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text(secondaryActionLabel)
                        }
                    }
                }

                statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                if (!avatar3DNotice.isNullOrBlank() && real3DModel == null && !show2D) {
                    Text(
                        text = avatar3DNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted,
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }

        // About / Bio section
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.profile_bio_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = profile.description.ifBlank { stringResource(R.string.profile_no_bio) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!profile.createdIso.isNullOrBlank()) {
                    Text(
                        text = "${stringResource(R.string.profile_created_at)}: ${RuBloxFormatters.formatDate(profile.createdIso)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted,
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }

        // Public Experiences carousel
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 16.dp),
            ) {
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(profile.createdExperiences, key = { it.universeId }) { game ->
                            RobloxGameCard(game = game, onClick = { onGameClick(game) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileInlineStat(label: String, value: String) {
    val ext = LocalRuBloxColors.current
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ext.textMuted,
        )
    }
}
