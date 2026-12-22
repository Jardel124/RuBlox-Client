package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.PlayerPresenceType
import com.example.data.model.RobloxPlayerSummary
import com.example.ui.components.CatalogErrorView
import com.example.ui.components.PresenceDot
import com.example.ui.components.RuBloxLogo
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.FriendsState
import com.example.ui.viewmodel.FriendsSubTab

@Composable
fun FriendsScreen(
    isAuthenticated: Boolean,
    state: FriendsState,
    onSelectSubTab: (FriendsSubTab) -> Unit,
    onRefreshFriends: () -> Unit,
    onRefreshRequests: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onPlayerClick: (Long) -> Unit,
    onSendRequest: (Long) -> Unit,
    onAcceptRequest: (Long) -> Unit,
    onDeclineRequest: (Long) -> Unit,
    onRemoveFriend: (Long) -> Unit,
    onLoginWithRoblox: () -> Unit,
    onLoginWithCookies: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!isAuthenticated) {
        FriendsAuthGate(
            onLoginWithRoblox = onLoginWithRoblox,
            onLoginWithCookies = onLoginWithCookies,
            modifier = modifier,
        )
        return
    }

    val ext = LocalRuBloxColors.current
    val focusManager = LocalFocusManager.current
    var pendingRemoveFriend by remember { mutableStateOf<RobloxPlayerSummary?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        SecondaryTabRow(
            selectedTabIndex = state.activeSubTab.ordinal,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            listOf(
                FriendsSubTab.FRIENDS to "${stringResource(R.string.friends_tab_all)} (${state.friends.size})",
                FriendsSubTab.REQUESTS to "${stringResource(R.string.friends_tab_requests)} (${state.requests.size})",
                FriendsSubTab.SEARCH to stringResource(R.string.friends_tab_search),
            ).forEach { (tab, label) ->
                Tab(
                    selected = state.activeSubTab == tab,
                    onClick = { onSelectSubTab(tab) },
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    },
                    modifier = Modifier.testTag("friends_tab_${tab.name.lowercase()}"),
                )
            }
        }

        AnimatedVisibility(visible = !state.actionFeedback.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = MaterialTheme.shapes.small,
            ) {
                Text(
                    text = state.actionFeedback.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        when (state.activeSubTab) {
            FriendsSubTab.FRIENDS -> {
                when {
                    state.isLoadingFriends -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                    state.friendsError != null -> CatalogErrorView(message = state.friendsError, onRetry = onRefreshFriends)
                    state.friends.isEmpty() -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize().padding(28.dp),
                        ) {
                            Icon(Icons.Outlined.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(stringResource(R.string.friends_empty_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(stringResource(R.string.friends_empty_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                    }
                    else -> {
                        val online = state.friends.filter { it.presenceType != PlayerPresenceType.OFFLINE }
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (online.isNotEmpty()) {
                                item(key = "online_header") {
                                    SectionHeader(
                                        title = stringResource(R.string.friends_online_title),
                                        trailingText = "${online.size}",
                                    )
                                }
                                item(key = "online_row") {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(online, key = { "on_${it.userId}" }) { f ->
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .width(66.dp)
                                                    .clickable { onPlayerClick(f.userId) },
                                            ) {
                                                Box(modifier = Modifier.size(54.dp)) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                                    ) {
                                                        if (f.avatarHeadshotUrl.isNullOrBlank()) {
                                                            Icon(Icons.Outlined.Person, contentDescription = f.displayName, tint = ext.textMuted)
                                                        } else {
                                                            AsyncImage(
                                                                model = f.avatarHeadshotUrl,
                                                                contentDescription = f.displayName,
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize(),
                                                            )
                                                        }
                                                    }
                                                    PresenceDot(presenceType = f.presenceType, modifier = Modifier.align(Alignment.BottomEnd))
                                                }
                                                Text(
                                                    text = f.displayName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            item(key = "all_header") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                                ) {
                                    SectionHeader(
                                        title = stringResource(R.string.friends_tab_all),
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = onRefreshFriends) {
                                        Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.cd_refresh_catalog))
                                    }
                                }
                            }
                            items(state.friends, key = { "fr_${it.userId}" }) { friend ->
                                PlayerSummaryRowCard(
                                    player = friend,
                                    onClick = { onPlayerClick(friend.userId) },
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    trailingContent = {
                                        IconButton(
                                            onClick = { pendingRemoveFriend = friend },
                                            modifier = Modifier.testTag("remove_friend_${friend.userId}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PersonRemove,
                                                contentDescription = stringResource(R.string.btn_remove_friend),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            FriendsSubTab.REQUESTS -> {
                when {
                    state.isLoadingRequests -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                    state.requestsError != null -> CatalogErrorView(message = state.requestsError, onRetry = onRefreshRequests)
                    state.requests.isEmpty() -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize().padding(28.dp),
                        ) {
                            Icon(Icons.Outlined.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.friends_requests_empty),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.requests, key = { "req_${it.userId}" }) { req ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(0.8.dp, ext.cardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPlayerClick(req.userId) },
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.padding(12.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        ) {
                                            if (req.avatarHeadshotUrl.isNullOrBlank()) {
                                                Icon(Icons.Outlined.Person, contentDescription = req.displayName, tint = ext.textMuted)
                                            } else {
                                                AsyncImage(
                                                    model = req.avatarHeadshotUrl,
                                                    contentDescription = req.displayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = req.displayName,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "@${req.username}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(
                                            onClick = { onAcceptRequest(req.userId) },
                                            modifier = Modifier.testTag("accept_req_${req.userId}"),
                                        ) {
                                            Icon(Icons.Outlined.Check, contentDescription = stringResource(R.string.btn_accept_friend), tint = ext.success)
                                        }
                                        IconButton(
                                            onClick = { onDeclineRequest(req.userId) },
                                            modifier = Modifier.testTag("decline_req_${req.userId}"),
                                        ) {
                                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.btn_decline_friend), tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            FriendsSubTab.SEARCH -> {
                Column(modifier = Modifier.fillMaxSize().padding(top = 12.dp)) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchQueryChanged,
                        placeholder = { Text(stringResource(R.string.friends_search_placeholder), color = ext.textMuted) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            focusManager.clearFocus()
                            onSubmitSearch()
                        }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = ext.cardBorder,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("friends_search_input"),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (state.isSearchingPeople) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.searchResults, key = { "sr_${it.userId}" }) { player ->
                                PlayerSummaryRowCard(
                                    player = player,
                                    onClick = { onPlayerClick(player.userId) },
                                    trailingContent = {
                                        IconButton(
                                            onClick = { onSendRequest(player.userId) },
                                            modifier = Modifier.testTag("add_friend_${player.userId}"),
                                        ) {
                                            Icon(Icons.Outlined.PersonAdd, contentDescription = stringResource(R.string.btn_add_friend), tint = MaterialTheme.colorScheme.primary)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRemoveFriend?.let { friend ->
        AlertDialog(
            onDismissRequest = { pendingRemoveFriend = null },
            title = { Text("Remover amigo?") },
            text = { Text("Deseja remover ${friend.displayName} (@${friend.username}) da sua lista de amigos?") },
            dismissButton = {
                TextButton(onClick = { pendingRemoveFriend = null }) { Text(stringResource(R.string.btn_cancel)) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRemoveFriend = null
                        onRemoveFriend(friend.userId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White),
                ) {
                    Text(stringResource(R.string.btn_remove_friend))
                }
            },
        )
    }
}

@Composable
private fun FriendsAuthGate(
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
                RuBloxLogo(size = 84.dp, showGlow = true)
                Text(stringResource(R.string.friends_title), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(stringResource(R.string.friends_auth_required), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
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
