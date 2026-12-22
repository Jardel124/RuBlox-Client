package com.example.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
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
import com.example.ui.components.launchRobloxExperience
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.CatalogUiState

/**
 * Roblox-faithful Home screen featuring:
 * - User greeting with real avatar
 * - Horizontal Friends/Connections strip with live online presence dots
 * - Continue Playing / Sponsored (when returned by Roblox API)
 * - Recommended for you, Featured, Popular, and Most Played ranked experiences
 */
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
    onFriendClick: (Long) -> Unit,
    onOpenAuth: () -> Unit,
    onOpenOwnProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ext = LocalRuBloxColors.current

    when (catalogState) {
        is CatalogUiState.Loading -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = modifier.fillMaxSize(),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = stringResource(R.string.catalog_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        is CatalogUiState.Error -> {
            CatalogErrorView(
                message = catalogState.message,
                onRetry = onRefresh,
                modifier = modifier,
            )
        }

        is CatalogUiState.Success -> {
            val catalog = catalogState.catalog
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("home_catalog_list"),
                ) {
                    // Roblox-style greeting header
                    item(key = "home_greeting") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clickable { if (userProfile != null) onOpenOwnProfile() else onOpenAuth() },
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                            ) {
                                val avatar = userProfile?.avatarHeadshotUrl
                                if (avatar.isNullOrBlank()) {
                                    Icon(
                                        imageVector = Icons.Outlined.Person,
                                        contentDescription = null,
                                        tint = ext.textMuted,
                                    )
                                } else {
                                    AsyncImage(
                                        model = avatar,
                                        contentDescription = userProfile.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (userProfile != null) {
                                        "${stringResource(R.string.home_greeting_prefix)} ${userProfile.displayName}"
                                    } else {
                                        stringResource(R.string.home_greeting_guest)
                                    },
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (userProfile != null) "@${userProfile.username}" else stringResource(R.string.app_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // Guest mode transparent banner
                    if (isGuestMode && userProfile == null) {
                        item(key = "guest_banner") {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.LockOpen,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.guest_banner_text),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                    TextButton(
                                        onClick = onOpenAuth,
                                        modifier = Modifier.testTag("guest_banner_login_btn"),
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

                    // Horizontal Friends / Connections Strip (when logged in and friends exist)
                    if (friends.isNotEmpty()) {
                        item(key = "friends_strip_header") {
                            SectionHeader(
                                title = stringResource(R.string.home_connections_strip),
                                trailingText = "${friends.size}",
                            )
                        }
                        item(key = "friends_strip") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(friends.take(15), key = { "hf_${it.userId}" }) { friend ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(68.dp)
                                            .clickable { onFriendClick(friend.userId) }
                                            .testTag("home_friend_${friend.userId}"),
                                    ) {
                                        Box(modifier = Modifier.size(58.dp)) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                    .border(1.dp, ext.cardBorder, CircleShape),
                                            ) {
                                                if (friend.avatarHeadshotUrl.isNullOrBlank()) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Person,
                                                        contentDescription = friend.displayName,
                                                        tint = ext.textMuted,
                                                    )
                                                } else {
                                                    AsyncImage(
                                                        model = friend.avatarHeadshotUrl,
                                                        contentDescription = friend.displayName,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                }
                                            }
                                            PresenceDot(
                                                presenceType = friend.presenceType,
                                                modifier = Modifier.align(Alignment.BottomEnd),
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = friend.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Continue Playing (when real data is returned)
                    if (catalog.continuePlaying.isNotEmpty()) {
                        item(key = "continue_header") {
                            SectionHeader(title = stringResource(R.string.section_continue))
                        }
                        item(key = "continue_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(catalog.continuePlaying, key = { "cont_${it.universeId}" }) { game ->
                                    RobloxGameCard(game = game, onClick = { onGameClick(game) })
                                }
                            }
                        }
                    }

                    // Featured Hero Row
                    if (catalog.featured.isNotEmpty()) {
                        item(key = "featured_header") {
                            SectionHeader(
                                title = stringResource(R.string.section_featured),
                                trailingText = "AO VIVO",
                            )
                        }
                        item(key = "featured_carousel") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(catalog.featured, key = { "feat_${it.universeId}" }) { game ->
                                    FeaturedGameCard(
                                        game = game,
                                        onClick = { onGameClick(game) },
                                        onOpen = { launchRobloxExperience(context, game.rootPlaceId) },
                                    )
                                }
                            }
                        }
                    }

                    // Recommended For You
                    if (catalog.recommendations.isNotEmpty()) {
                        item(key = "rec_header") {
                            SectionHeader(title = stringResource(R.string.section_recommendations))
                        }
                        item(key = "rec_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(catalog.recommendations, key = { "rec_${it.universeId}" }) { game ->
                                    RobloxGameCard(game = game, onClick = { onGameClick(game) })
                                }
                            }
                        }
                    }

                    // Sponsored (only shown when Roblox actually returns sponsored entries)
                    if (catalog.sponsored.isNotEmpty()) {
                        item(key = "sponsored_header") {
                            SectionHeader(title = stringResource(R.string.section_sponsored))
                        }
                        item(key = "sponsored_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(catalog.sponsored, key = { "spon_${it.universeId}" }) { game ->
                                    RobloxGameCard(game = game, onClick = { onGameClick(game) })
                                }
                            }
                        }
                    }

                    // Popular
                    if (catalog.popular.isNotEmpty()) {
                        item(key = "pop_header") {
                            SectionHeader(title = stringResource(R.string.section_popular))
                        }
                        item(key = "pop_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(catalog.popular, key = { "pop_${it.universeId}" }) { game ->
                                    RobloxGameCard(game = game, onClick = { onGameClick(game) })
                                }
                            }
                        }
                    }

                    // Most Played Ranked List
                    if (catalog.mostPlayed.isNotEmpty()) {
                        item(key = "most_played_header") {
                            SectionHeader(
                                title = stringResource(R.string.section_most_played),
                                trailingText = "TOP ${catalog.mostPlayed.size.coerceAtMost(8)}",
                            )
                        }
                        itemsIndexed(
                            items = catalog.mostPlayed.take(8),
                            key = { _, game -> "rank_${game.universeId}" },
                        ) { idx, game ->
                            RankedGameRow(
                                rank = idx + 1,
                                game = game,
                                onClick = { onGameClick(game) },
                                onOpen = { launchRobloxExperience(context, game.rootPlaceId) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
