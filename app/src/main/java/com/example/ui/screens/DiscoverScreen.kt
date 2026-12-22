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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.model.AvatarEditorCategory
import com.example.data.model.CatalogItem
import com.example.data.model.RobloxGame
import com.example.data.model.RobloxPlayerSummary
import com.example.ui.components.CatalogErrorView
import com.example.ui.components.GameGridCard
import com.example.ui.components.GameThumbnailImage
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.DiscoverCategory
import com.example.ui.viewmodel.DiscoverState

private val DISCOVER_AVATAR_FILTERS = listOf(
    null to "Todos",
    AvatarEditorCategory.HATS to "Chapéus",
    AvatarEditorCategory.HAIR to "Cabelo",
    AvatarEditorCategory.FACE to "Rosto",
    AvatarEditorCategory.SHIRTS to "Camisas",
    AvatarEditorCategory.PANTS to "Calças",
    AvatarEditorCategory.LAYERED_CLOTHING to "Roupas 3D",
)

@Composable
fun DiscoverScreen(
    state: DiscoverState,
    onCategorySelected: (DiscoverCategory) -> Unit,
    onAvatarFilterSelected: (AvatarEditorCategory?) -> Unit,
    onQueryChanged: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onGameClick: (RobloxGame) -> Unit,
    onPlayerClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val ext = LocalRuBloxColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 10.dp),
    ) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChanged,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_placeholder),
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChanged("") },
                        modifier = Modifier.testTag("clear_search_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_clear_search),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    focusManager.clearFocus()
                    onSubmitSearch(state.query)
                },
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = ext.cardBorder,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                cursorColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("discover_search_input"),
        )

        Spacer(modifier = Modifier.height(8.dp))

        // 3 Categories matching Roblox Discover/Search
        SecondaryTabRow(
            selectedTabIndex = state.category.ordinal,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            listOf(
                DiscoverCategory.EXPERIENCES to R.string.discover_tab_experiences,
                DiscoverCategory.PEOPLE to R.string.discover_tab_people,
                DiscoverCategory.AVATAR_ITEMS to R.string.discover_tab_avatar_items,
            ).forEach { (cat, labelRes) ->
                Tab(
                    selected = state.category == cat,
                    onClick = { onCategorySelected(cat) },
                    text = {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    },
                    modifier = Modifier.testTag("discover_tab_${cat.name.lowercase()}"),
                )
            }
        }

        // Category filter chips when browsing Avatar Items
        if (state.category == DiscoverCategory.AVATAR_ITEMS) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(DISCOVER_AVATAR_FILTERS) { (cat, label) ->
                    val selected = state.selectedAvatarCategory == cat
                    FilterChip(
                        selected = selected,
                        onClick = { onAvatarFilterSelected(cat) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = ext.cardBorder,
                            selectedBorderColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
        }

        // Search History strip when query is blank and not loading
        if (state.query.isBlank() && state.history.isNotEmpty() && state.category != DiscoverCategory.AVATAR_ITEMS) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.search_history_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                TextButton(onClick = onClearHistory) {
                    Text(
                        text = stringResource(R.string.search_clear_history),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.history, key = { "hist_$it" }) { term ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            focusManager.clearFocus()
                            onSubmitSearch(term)
                        },
                        leadingIcon = {
                            Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { onRemoveHistory(term) },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        },
                        label = { Text(term, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when {
            state.isLoading -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            state.error != null -> {
                CatalogErrorView(message = state.error, onRetry = { onSubmitSearch(state.query) })
            }
            state.category == DiscoverCategory.EXPERIENCES -> {
                if (state.query.isBlank() && state.experiences.isEmpty()) {
                    DiscoverEmptyState(
                        icon = Icons.Outlined.Search,
                        title = stringResource(R.string.search_hint_title),
                        body = stringResource(R.string.search_hint_body),
                    )
                } else if (state.experiences.isEmpty()) {
                    DiscoverEmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = stringResource(R.string.search_empty_title),
                        body = stringResource(R.string.search_empty_body),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.experiences, key = { it.universeId }) { game ->
                            GameGridCard(game = game, onClick = { onGameClick(game) })
                        }
                        if (!state.experiencesNextToken.isNullOrBlank()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                LoadMoreButton(loading = state.isLoadingMore, onClick = onLoadMore)
                            }
                        }
                    }
                }
            }
            state.category == DiscoverCategory.PEOPLE -> {
                if (state.people.isEmpty()) {
                    DiscoverEmptyState(
                        icon = if (state.query.isBlank()) Icons.Outlined.Person else Icons.Outlined.SearchOff,
                        title = if (state.query.isBlank()) "Buscar jogadores" else stringResource(R.string.search_empty_title),
                        body = if (state.query.isBlank()) "Digite pelo menos 2 letras para encontrar perfis públicos." else stringResource(R.string.search_empty_body),
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.people, key = { it.userId }) { player ->
                            PlayerSummaryRowCard(player = player, onClick = { onPlayerClick(player.userId) })
                        }
                        if (!state.peopleNextCursor.isNullOrBlank()) {
                            item { LoadMoreButton(loading = state.isLoadingMore, onClick = onLoadMore) }
                        }
                    }
                }
            }
            state.category == DiscoverCategory.AVATAR_ITEMS -> {
                if (state.avatarItems.isEmpty()) {
                    DiscoverEmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = stringResource(R.string.search_empty_title),
                        body = stringResource(R.string.search_empty_body),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 148.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.avatarItems, key = { "${it.itemType}_${it.id}" }) { item ->
                            CatalogItemGridCard(item = item)
                        }
                        if (!state.avatarItemsNextCursor.isNullOrBlank()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                LoadMoreButton(loading = state.isLoadingMore, onClick = onLoadMore)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerSummaryRowCard(
    player: RobloxPlayerSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val ext = LocalRuBloxColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.8.dp, ext.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("player_row_${player.userId}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Box(modifier = Modifier.size(48.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    if (player.avatarHeadshotUrl.isNullOrBlank()) {
                        Icon(Icons.Outlined.Person, contentDescription = player.displayName, tint = ext.textMuted)
                    } else {
                        AsyncImage(
                            model = player.avatarHeadshotUrl,
                            contentDescription = player.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                com.example.ui.components.PresenceDot(
                    presenceType = player.presenceType,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = player.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (player.hasVerifiedBadge) {
                        Icon(
                            imageVector = Icons.Outlined.Verified,
                            contentDescription = null,
                            tint = ext.verifiedBadge,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Text(
                    text = "@${player.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (!player.lastLocation.isNullOrBlank() && player.presenceType != com.example.data.model.PlayerPresenceType.OFFLINE) {
                    Text(
                        text = player.lastLocation,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailingContent != null) trailingContent()
        }
    }
}

@Composable
private fun CatalogItemGridCard(item: CatalogItem) {
    val ext = LocalRuBloxColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.8.dp, ext.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GameThumbnailImage(
                url = item.thumbnailUrl,
                contentDescription = item.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(MaterialTheme.shapes.small),
            )
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.price?.let { if (it == 0) "Grátis" else "R$ $it" } ?: "Catálogo",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun LoadMoreButton(loading: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        OutlinedButton(
            onClick = onClick,
            enabled = !loading,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.height(48.dp),
        ) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(stringResource(R.string.btn_load_more))
        }
    }
}

@Composable
private fun DiscoverEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
