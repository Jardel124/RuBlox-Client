package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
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
import com.example.ui.components.CreatorRow
import com.example.ui.components.PresenceDot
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
    onLoadMoreSearch: () -> Unit,
    onPlayerClick: (Long) -> Unit,
    onSendRequest: (Long) -> Unit,
    onAcceptRequest: (Long) -> Unit,
    onDeclineRequest: (Long) -> Unit,
    onRemoveFriend: (Long) -> Unit,
    onLoginWithRoblox: () -> Unit,
    onLoginWithCookies: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRuBloxColors.current

    if (!isAuthenticated) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(28.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Group,
                contentDescription = null,
                tint = ext.textMuted,
                modifier = Modifier.size(52.dp),
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.friends_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.friends_auth_required),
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
        }
        return
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 920.dp),
        ) {
            // Minimal Roblox header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 4.dp, top = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.friends_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                IconButton(
                    onClick = {
                        when (state.activeSubTab) {
                            FriendsSubTab.FRIENDS -> onRefreshFriends()
                            FriendsSubTab.REQUESTS -> onRefreshRequests()
                            FriendsSubTab.SEARCH -> onSubmitSearch()
                        }
                    },
                    modifier = Modifier.testTag("friends_refresh_btn"),
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.cd_refresh_catalog))
                }
            }

            // Flat underlined tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                val tabs = listOf(
                    FriendsSubTab.FRIENDS to "${stringResource(R.string.friends_tab_all)} (${state.friends.size})",
                    FriendsSubTab.REQUESTS to if (state.requests.isNotEmpty()) {
                        "${stringResource(R.string.friends_tab_requests)} (${state.requests.size})"
                    } else {
                        stringResource(R.string.friends_tab_requests)
                    },
                    FriendsSubTab.SEARCH to stringResource(R.string.friends_tab_search),
                )
                tabs.forEach { (tab, label) ->
                    val selected = state.activeSubTab == tab
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectSubTab(tab) }
                            .padding(top = 8.dp)
                            .testTag("friends_tab_${tab.name}"),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (selected) MaterialTheme.colorScheme.onBackground else ext.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

            state.actionFeedback?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 920.dp),
        ) {
            when (state.activeSubTab) {
                FriendsSubTab.FRIENDS -> {
                    if (state.isLoadingFriends) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    } else if (state.friends.isEmpty()) {
                        EmptySocialView(
                            title = stringResource(R.string.friends_empty_title),
                            body = stringResource(R.string.friends_empty_body),
                        )
                    } else {
                        val onlineFriends = state.friends.filter { it.presenceType != PlayerPresenceType.OFFLINE }
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (onlineFriends.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "${stringResource(R.string.friends_online_title)} (${onlineFriends.size})",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(onlineFriends, key = { it.userId }) { friend ->
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier
                                                    .width(66.dp)
                                                    .clickable { onPlayerClick(friend.userId) },
                                            ) {
                                                Box(modifier = Modifier.size(58.dp)) {
                                                    PlayerAvatarCircle(friend.avatarHeadshotUrl, friend.displayName, 58)
                                                    PresenceDot(friend.presenceType, Modifier.align(Alignment.BottomEnd), 14)
                                                }
                                                Text(
                                                    text = friend.displayName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "@${friend.username}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ext.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    HorizontalDivider(
                                        modifier = Modifier.padding(top = 6.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                            }

                            items(state.friends, key = { it.userId }) { friend ->
                                FriendListRow(
                                    player = friend,
                                    onClick = { onPlayerClick(friend.userId) },
                                    trailing = {
                                        TextButton(onClick = { onRemoveFriend(friend.userId) }) {
                                            Text(
                                                text = "Remover",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ext.textMuted,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                FriendsSubTab.REQUESTS -> {
                    if (state.isLoadingRequests) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    } else if (state.requests.isEmpty()) {
                        EmptySocialView(
                            title = stringResource(R.string.friends_tab_requests),
                            body = stringResource(R.string.friends_requests_empty),
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.requests, key = { it.userId }) { req ->
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onPlayerClick(req.userId) }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                    ) {
                                        PlayerAvatarCircle(req.avatarHeadshotUrl, req.displayName, 48)
                                        Column(modifier = Modifier.weight(1f)) {
                                            CreatorRow(
                                                name = req.displayName,
                                                verified = req.hasVerifiedBadge,
                                                textColor = MaterialTheme.colorScheme.onBackground,
                                            )
                                            Text(
                                                text = "@${req.username}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ext.textMuted,
                                            )
                                        }
                                        TextButton(onClick = { onDeclineRequest(req.userId) }) {
                                            Text(stringResource(R.string.btn_decline_friend), color = ext.textMuted)
                                        }
                                        Button(
                                            onClick = { onAcceptRequest(req.userId) },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                        ) {
                                            Text(stringResource(R.string.btn_accept_friend))
                                        }
                                    }
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 76.dp, end = 16.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                FriendsSubTab.SEARCH -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .height(44.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 14.dp),
                        ) {
                            Icon(Icons.Outlined.Search, contentDescription = null, tint = ext.textMuted, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (state.searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.friends_search_placeholder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ext.textMuted,
                                    )
                                }
                                BasicTextField(
                                    value = state.searchQuery,
                                    onValueChange = onSearchQueryChanged,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("friends_search_input"),
                                )
                            }
                        }

                        if (state.isSearchingPeople && state.searchResults.isEmpty()) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(state.searchResults, key = { it.userId }) { player ->
                                    FriendListRow(
                                        player = player,
                                        onClick = { onPlayerClick(player.userId) },
                                        trailing = {
                                            TextButton(
                                                onClick = { onSendRequest(player.userId) },
                                                modifier = Modifier.testTag("send_friend_${player.userId}"),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.btn_add_friend),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        },
                                    )
                                }
                                if (state.searchNextCursor != null) {
                                    item {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                        ) {
                                            if (state.isSearchingPeople) {
                                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                            } else {
                                                TextButton(
                                                    onClick = onLoadMoreSearch,
                                                    modifier = Modifier.testTag("friends_load_more_btn"),
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.btn_load_more),
                                                        color = MaterialTheme.colorScheme.primary,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendListRow(
    player: RobloxPlayerSummary,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val ext = LocalRuBloxColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("friend_row_${player.userId}"),
        ) {
            Box(modifier = Modifier.size(48.dp)) {
                PlayerAvatarCircle(player.avatarHeadshotUrl, player.displayName, 48)
                if (player.presenceType != PlayerPresenceType.OFFLINE) {
                    PresenceDot(player.presenceType, Modifier.align(Alignment.BottomEnd), 13)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                CreatorRow(
                    name = player.displayName,
                    verified = player.hasVerifiedBadge,
                    textColor = MaterialTheme.colorScheme.onBackground,
                )
                val subtitle = when (player.presenceType) {
                    PlayerPresenceType.IN_GAME -> player.lastLocation?.takeIf { it.isNotBlank() } ?: stringResource(R.string.status_in_game)
                    PlayerPresenceType.ONLINE -> stringResource(R.string.status_online)
                    PlayerPresenceType.IN_STUDIO -> stringResource(R.string.status_in_studio)
                    else -> "@${player.username}"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = when (player.presenceType) {
                        PlayerPresenceType.IN_GAME -> ext.presenceInGame
                        PlayerPresenceType.ONLINE -> ext.presenceOnline
                        PlayerPresenceType.IN_STUDIO -> ext.presenceInStudio
                        else -> ext.textMuted
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            trailing()
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 76.dp, end = 16.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

@Composable
private fun PlayerAvatarCircle(url: String?, contentDescription: String, sizeDp: Int) {
    val ext = LocalRuBloxColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(Icons.Outlined.Person, contentDescription = null, tint = ext.textMuted)
        }
    }
}

@Composable
private fun EmptySocialView(title: String, body: String) {
    val ext = LocalRuBloxColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
    ) {
        Icon(Icons.Outlined.Group, contentDescription = null, tint = ext.textMuted, modifier = Modifier.size(44.dp))
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = ext.textMuted,
            textAlign = TextAlign.Center,
        )
    }
}
