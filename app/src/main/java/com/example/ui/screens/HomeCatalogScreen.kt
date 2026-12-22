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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.RobloxGame
import com.example.data.model.RobloxPlayerSummary
import com.example.data.model.RobloxUserProfile
import com.example.ui.components.CatalogErrorView
import com.example.ui.components.FeaturedGameCard
import com.example.ui.components.PresenceDot
import com.example.ui.components.RankedGameRow
import com.example.ui.components.RobloxGameCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.CatalogUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeCatalogScreen(
    userProfile: RobloxUserProfile?,
    friends: List<RobloxPlayerSummary>,
    catalogState: CatalogUiState,
    isRefreshing: Boolean,
    isGuestMode: Boolean,
    onRefresh: () -> Unit,
    onGameClick: (RobloxGame) -> Unit,
    onPlayGame: (RobloxGame) -> Unit,
    onFriendClick: (Long) -> Unit,
    onOpenAuth: () -> Unit,
    onOpenOwnProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (catalogState) {
        is CatalogUiState.Loading -> {
            Column(
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = modifier
                    .fillMaxSize()
                    .padding(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(4) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(120.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                        )
                    }
                }
            }
        }

        is CatalogUiState.Error -> CatalogErrorView(message = catalogState.message, onRetry = onRefresh, modifier = modifier)

        is CatalogUiState.Success -> {
            val catalog = catalogState.catalog
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = modifier.fillMaxSize(),
            ) {
                Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 920.dp)
                            .testTag("home_catalog_list"),
                    ) {
                        // Subtle guest prompt strip (only when not logged in)
                        if (isGuestMode) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.guest_banner_text),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = onOpenAuth,
                                            modifier = Modifier.testTag("guest_sign_in_btn"),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.guest_banner_action),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Compact greeting row with circular user avatar
                        if (userProfile != null) {
                            item {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onOpenOwnProfile)
                                        .padding(horizontal = 16.dp)
                                        .testTag("home_greeting_row"),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainer),
                                    ) {
                                        if (!userProfile.avatarHeadshotUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = userProfile.avatarHeadshotUrl,
                                                contentDescription = userProfile.displayName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(Icons.Outlined.Person, contentDescription = null)
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = userProfile.displayName,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "@${userProfile.username}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LocalRuBloxColors.current.textMuted,
                                        )
                                    }
                                }
                            }
                        }

                        // Friends / Connections horizontal circle strip (signature Roblox Home element)
                        if (friends.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SectionHeader(title = stringResource(R.string.home_connections_strip))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(friends.take(20), key = { it.userId }) { friend ->
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                                modifier = Modifier
                                                    .width(68.dp)
                                                    .clickable { onFriendClick(friend.userId) }
                                                    .testTag("home_friend_${friend.userId}"),
                                            ) {
                                                Box(modifier = Modifier.size(62.dp)) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.surfaceContainer),
                                                    ) {
                                                        if (!friend.avatarHeadshotUrl.isNullOrBlank()) {
                                                            AsyncImage(
                                                                model = friend.avatarHeadshotUrl,
                                                                contentDescription = friend.displayName,
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize(),
                                                            )
                                                        } else {
                                                            Icon(Icons.Outlined.Person, contentDescription = null)
                                                        }
                                                    }
                                                    PresenceDot(
                                                        presenceType = friend.presenceType,
                                                        sizeDp = 15,
                                                        modifier = Modifier.align(Alignment.BottomEnd),
                                                    )
                                                }
                                                Text(
                                                    text = friend.displayName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center,
                                                )
                                                Text(
                                                    text = "@${friend.username}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = LocalRuBloxColors.current.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Continue Playing / Featured 16:9 horizontal carousel
                        if (catalog.featured.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SectionHeader(title = stringResource(R.string.section_continue))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(catalog.featured, key = { it.universeId }) { game ->
                                            FeaturedGameCard(
                                                game = game,
                                                onClick = { onGameClick(game) },
                                                onOpen = { onPlayGame(game) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Recommended square rounded carousel
                        if (catalog.recommendations.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SectionHeader(title = stringResource(R.string.section_recommendations))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(catalog.recommendations, key = { it.universeId }) { game ->
                                            RobloxGameCard(game = game, onClick = { onGameClick(game) })
                                        }
                                    }
                                }
                            }
                        }

                        // Popular square rounded carousel
                        if (catalog.popular.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SectionHeader(title = stringResource(R.string.section_popular))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(catalog.popular, key = { it.universeId }) { game ->
                                            RobloxGameCard(game = game, onClick = { onGameClick(game) })
                                        }
                                    }
                                }
                            }
                        }

                        // Sponsored carousel (only if real data returned)
                        if (catalog.sponsored.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SectionHeader(title = stringResource(R.string.section_sponsored))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(catalog.sponsored, key = { it.universeId }) { game ->
                                            RobloxGameCard(game = game, onClick = { onGameClick(game) })
                                        }
                                    }
                                }
                            }
                        }

                        // Most Played clean flat hairline list
                        if (catalog.mostPlayed.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(2.dp))
                                SectionHeader(title = stringResource(R.string.section_most_played))
                            }
                            itemsIndexed(catalog.mostPlayed.take(10), key = { _, g -> g.universeId }) { idx, game ->
                                RankedGameRow(
                                    rank = idx + 1,
                                    game = game,
                                    onClick = { onGameClick(game) },
                                    onOpen = { onPlayGame(game) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
