package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.model.AvatarEditorCategory
import com.example.data.model.CatalogItem
import com.example.data.model.RobloxGame
import com.example.data.model.RobloxPlayerSummary
import com.example.ui.components.CreatorRow
import com.example.ui.components.GameGridCard
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.DiscoverCategory
import com.example.ui.viewmodel.DiscoverState

@OptIn(ExperimentalMaterial3Api::class)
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
    onCatalogItemClick: (CatalogItem?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ext = LocalRuBloxColors.current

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
            // Pill Search Bar matching Roblox Mobile
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(start = 14.dp, end = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = ext.textMuted,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (state.query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = state.query,
                        onValueChange = onQueryChanged,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSubmitSearch(state.query) }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("discover_search_input"),
                    )
                }
                if (state.query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChanged("") },
                        modifier = Modifier.testTag("discover_clear_search"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_clear_search),
                            tint = ext.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Flat underlined category tabs (Experiências | Pessoas | Avatar)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                val tabs = listOf(
                    DiscoverCategory.EXPERIENCES to R.string.discover_tab_experiences,
                    DiscoverCategory.PEOPLE to R.string.discover_tab_people,
                    DiscoverCategory.AVATAR_ITEMS to R.string.discover_tab_avatar_items,
                )
                tabs.forEach { (cat, resId) ->
                    val selected = state.category == cat
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onCategorySelected(cat) }
                            .padding(top = 10.dp)
                            .testTag("discover_tab_${cat.name}"),
                    ) {
                        Text(
                            text = stringResource(resId),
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
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent
                                ),
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

            // Optional avatar filter strip when in Avatar Items tab
            if (state.category == DiscoverCategory.AVATAR_ITEMS) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterChip(
                            selected = state.selectedAvatarCategory == null,
                            onClick = { onAvatarFilterSelected(null) },
                            label = { Text("Todos") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                    val filters = listOf(
                        AvatarEditorCategory.HATS to "Chapéus",
                        AvatarEditorCategory.HAIR to "Cabelo",
                        AvatarEditorCategory.FACE to "Rosto",
                        AvatarEditorCategory.ACCESSORIES to "Acessórios",
                        AvatarEditorCategory.SHIRTS to "Camisas",
                        AvatarEditorCategory.PANTS to "Calças",
                        AvatarEditorCategory.LAYERED_CLOTHING to "Roupas 3D",
                    )
                    items(filters) { (cat, label) ->
                        FilterChip(
                            selected = state.selectedAvatarCategory == cat,
                            onClick = { onAvatarFilterSelected(cat) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
            }

            // Recent search history rows (48.dp touch targets fixed!)
            if (state.history.isNotEmpty() && state.query.isBlank() && state.category != DiscoverCategory.AVATAR_ITEMS) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.search_history_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        TextButton(
                            onClick = onClearHistory,
                            modifier = Modifier.testTag("clear_search_history"),
                        ) {
                            Text(
                                text = stringResource(R.string.search_clear_history),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    state.history.take(6).forEach { term ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable { onSubmitSearch(term) }
                                .padding(start = 16.dp, end = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = ext.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = term,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { onRemoveHistory(term) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("remove_history_$term"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_clear_search),
                                    tint = ext.textMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Results area
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 920.dp),
        ) {
            when {
                state.isLoading -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                state.error != null -> {
                    DiscoverCenteredMessage(
                        icon = Icons.Outlined.SearchOff,
                        title = state.error,
                        body = stringResource(R.string.search_empty_body),
                    )
                }

                state.category == DiscoverCategory.EXPERIENCES -> {
                    if (state.query.isBlank() && state.experiences.isEmpty()) {
                        DiscoverCenteredMessage(
                            icon = Icons.Outlined.Search,
                            title = stringResource(R.string.search_hint_title),
                            body = stringResource(R.string.search_hint_body),
                        )
                    } else if (state.experiences.isEmpty()) {
                        DiscoverCenteredMessage(
                            icon = Icons.Outlined.SearchOff,
                            title = stringResource(R.string.search_empty_title),
                            body = stringResource(R.string.search_empty_body),
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.experiences, key = { it.universeId }) { game ->
                                GameGridCard(game = game, onClick = { onGameClick(game) })
                            }
                            if (state.experiencesNextToken != null) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    LoadMoreRow(state.isLoadingMore, onLoadMore)
                                }
                            }
                        }
                    }
                }

                state.category == DiscoverCategory.PEOPLE -> {
                    if (state.query.isBlank() && state.people.isEmpty()) {
                        DiscoverCenteredMessage(
                            icon = Icons.Outlined.Person,
                            title = stringResource(R.string.friends_tab_search),
                            body = stringResource(R.string.friends_search_placeholder),
                        )
                    } else if (state.people.isEmpty()) {
                        DiscoverCenteredMessage(
                            icon = Icons.Outlined.SearchOff,
                            title = stringResource(R.string.search_empty_title),
                            body = stringResource(R.string.search_empty_body),
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(1),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.people, key = { it.userId }) { player ->
                                DiscoverPlayerRow(player = player, onClick = { onPlayerClick(player.userId) })
                            }
                            if (state.peopleNextCursor != null) {
                                item { LoadMoreRow(state.isLoadingMore, onLoadMore) }
                            }
                        }
                    }
                }

                state.category == DiscoverCategory.AVATAR_ITEMS -> {
                    if (state.avatarItems.isEmpty()) {
                        DiscoverCenteredMessage(
                            icon = Icons.Outlined.Checkroom,
                            title = stringResource(R.string.search_empty_title),
                            body = stringResource(R.string.search_empty_body),
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.avatarItems, key = { it.id }) { item ->
                                DiscoverCatalogItemTile(
                                    item = item,
                                    onClick = { onCatalogItemClick(item) },
                                )
                            }
                            if (state.avatarItemsNextCursor != null) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    LoadMoreRow(state.isLoadingMore, onLoadMore)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    state.selectedCatalogItem?.let { item ->
        ModalBottomSheet(
            onDismissRequest = { onCatalogItemClick(null) },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        if (!item.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = item.thumbnailUrl,
                                contentDescription = item.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp),
                            )
                        } else {
                            Icon(Icons.Outlined.Checkroom, contentDescription = null)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "${stringResource(R.string.avatar_item_creator)}: ${item.creatorName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textMuted,
                        )
                        Text(
                            text = when (val p = item.price) {
                                null -> "${stringResource(R.string.avatar_item_id)}: ${item.id}"
                                0 -> stringResource(R.string.avatar_item_free)
                                else -> "R$ $p"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (item.price == 0) ext.success else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (item.description.isNotBlank()) {
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.roblox.com/catalog/${item.id}"))
                            )
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("discover_open_item_roblox"),
                ) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.avatar_item_open_roblox))
                }
            }
        }
    }
}

@Composable
private fun DiscoverPlayerRow(
    player: RobloxPlayerSummary,
    onClick: () -> Unit,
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
                .testTag("discover_player_${player.userId}"),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            ) {
                if (!player.avatarHeadshotUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = player.avatarHeadshotUrl,
                        contentDescription = player.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Outlined.Person, contentDescription = null, tint = ext.textMuted)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                CreatorRow(
                    name = player.displayName,
                    verified = player.hasVerifiedBadge,
                    textColor = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "@${player.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 76.dp, end = 16.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

@Composable
private fun DiscoverCatalogItemTile(
    item: CatalogItem,
    onClick: () -> Unit,
) {
    val ext = LocalRuBloxColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("discover_catalog_item_${item.id}"),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            if (!item.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                )
            } else {
                Icon(Icons.Outlined.Checkroom, contentDescription = item.name, tint = ext.textMuted)
            }
        }
        Text(
            text = item.name,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = when (val p = item.price) {
                null -> item.creatorName
                0 -> stringResource(R.string.avatar_item_free)
                else -> "R$ $p"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (item.price == 0) ext.success else ext.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LoadMoreRow(isLoading: Boolean, onLoadMore: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            TextButton(onClick = onLoadMore) {
                Text(stringResource(R.string.btn_load_more), color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun DiscoverCenteredMessage(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
) {
    val ext = LocalRuBloxColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
    ) {
        Icon(icon, contentDescription = null, tint = ext.textMuted, modifier = Modifier.size(44.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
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
