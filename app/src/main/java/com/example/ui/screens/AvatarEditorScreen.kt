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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.avatar3d.Avatar3DViewport
import com.example.avatar3d.RobloxRigBuilder
import com.example.data.model.AvatarAssetItem
import com.example.data.model.AvatarEditorCategory
import com.example.data.model.AvatarType
import com.example.data.model.CatalogItem
import com.example.data.model.RobloxBrickColorPalette
import com.example.data.model.RobloxUserProfile
import com.example.ui.components.GameThumbnailImage
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.AvatarEditorState
import com.example.ui.viewmodel.AvatarViewMode

@Composable
fun AvatarEditorScreen(
    userProfile: RobloxUserProfile?,
    state: AvatarEditorState,
    onSetViewMode: (AvatarViewMode) -> Unit,
    onRefresh3D: () -> Unit,
    onSelectCategory: (AvatarEditorCategory) -> Unit,
    onSetAvatarType: (AvatarType) -> Unit,
    onSetBodyColor: (String, Int) -> Unit,
    onToggleAsset: (AvatarAssetItem) -> Unit,
    onSaveChanges: () -> Unit,
    onResetChanges: () -> Unit,
    onOpenAuth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRuBloxColors.current
    var selectedBodyPart by remember { mutableStateOf("all") }

    val rigModel = remember(state.draftType, state.draftBodyColors) {
        RobloxRigBuilder.buildRigModel(state.draftType, state.draftBodyColors)
    }

    val activeModel = when {
        state.viewMode == AvatarViewMode.REAL_OBJ_3D && state.real3DModel != null -> state.real3DModel
        else -> rigModel
    }

    val categories = remember { AvatarEditorCategory.entries }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("avatar_editor_screen"),
    ) {
        // Real 3D Avatar Viewport Header
        item(key = "avatar_stage") {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (state.viewMode == AvatarViewMode.RENDER_2D) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(276.dp)
                                .clip(MaterialTheme.shapes.large)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .border(1.dp, ext.cardBorder, MaterialTheme.shapes.large),
                        ) {
                            val img = userProfile?.avatarFullUrl ?: userProfile?.avatarHeadshotUrl
                            if (!img.isNullOrBlank()) {
                                AsyncImage(
                                    model = img,
                                    contentDescription = userProfile?.displayName ?: "Avatar",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().padding(14.dp),
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.avatar_mode_2d),
                                    color = ext.textMuted,
                                )
                            }
                        }
                    } else {
                        Avatar3DViewport(
                            model = activeModel,
                            badgeText = if (state.viewMode == AvatarViewMode.REAL_OBJ_3D && state.real3DModel != null) {
                                stringResource(R.string.avatar_mode_3d_obj)
                            } else {
                                "${stringResource(R.string.avatar_mode_3d_rig)} • ${state.draftType.name}"
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(276.dp),
                        )
                    }

                    // Loading overlay for real 3D OBJ fetch
                    if (state.isLoading3D) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(14.dp)
                                .size(22.dp),
                            strokeWidth = 2.dp,
                        )
                    } else if (userProfile != null) {
                        IconButton(
                            onClick = onRefresh3D,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .testTag("refresh_avatar_3d_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.cd_refresh_catalog),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // View mode + R6 / R15 selector row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ModeChip(
                            label = "OBJ 3D",
                            selected = state.viewMode == AvatarViewMode.REAL_OBJ_3D,
                            enabled = state.real3DModel != null,
                            onClick = { onSetViewMode(AvatarViewMode.REAL_OBJ_3D) },
                        )
                        ModeChip(
                            label = "Rig 3D",
                            selected = state.viewMode == AvatarViewMode.RIG_3D,
                            enabled = true,
                            onClick = { onSetViewMode(AvatarViewMode.RIG_3D) },
                        )
                        ModeChip(
                            label = "2D",
                            selected = state.viewMode == AvatarViewMode.RENDER_2D,
                            enabled = userProfile != null,
                            onClick = { onSetViewMode(AvatarViewMode.RENDER_2D) },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ModeChip(
                            label = "R6",
                            selected = state.draftType == AvatarType.R6,
                            enabled = true,
                            onClick = { onSetAvatarType(AvatarType.R6) },
                        )
                        ModeChip(
                            label = "R15",
                            selected = state.draftType == AvatarType.R15,
                            enabled = true,
                            onClick = { onSetAvatarType(AvatarType.R15) },
                        )
                    }
                }

                // Honest notice for guest users or avatar-3d auth requirement
                if (userProfile == null) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.avatar_guest_notice),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onOpenAuth) {
                                Text(stringResource(R.string.guest_banner_action), color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                } else if (!state.avatar3DNotice.isNullOrBlank() && state.real3DModel == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(ext.warningContainer)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = ext.warning, modifier = Modifier.size(16.dp))
                        Text(
                            text = state.avatar3DNotice,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                // Save / Undo bar when changes exist
                AnimatedVisibility(visible = state.hasUnsavedChanges || !state.saveFeedback.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (state.saveError) ext.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (state.saveError) MaterialTheme.colorScheme.error else ext.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(12.dp),
                        ) {
                            val bannerText = state.saveFeedback
                                ?: stringResource(R.string.avatar_unsaved_changes)
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (state.saveError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                            if (state.hasUnsavedChanges && userProfile != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = onResetChanges,
                                        enabled = !state.isSaving,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.weight(1f).height(48.dp),
                                    ) {
                                        Icon(Icons.Outlined.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.avatar_reset_btn))
                                    }
                                    Button(
                                        onClick = onSaveChanges,
                                        enabled = !state.isSaving,
                                        shape = MaterialTheme.shapes.small,
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("avatar_save_btn"),
                                    ) {
                                        if (state.isSaving) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.avatar_saving))
                                        } else {
                                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.avatar_save_btn))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 12 Avatar Editor Category Tabs
        item(key = "category_tabs") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(categories) { cat ->
                    val selected = state.selectedCategory == cat
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectCategory(cat) },
                        label = {
                            Text(
                                text = categoryLabel(cat),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = ext.cardBorder,
                            selectedBorderColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("avatar_cat_${cat.name.lowercase()}"),
                    )
                }
            }
        }

        // Body Color Picker when "Corpo" category is selected
        if (state.selectedCategory == AvatarEditorCategory.BODY) {
            item(key = "body_color_picker") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = "Cores do corpo (BrickColor)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            listOf(
                                "all" to "Tudo",
                                "head" to "Cabeça",
                                "torso" to "Torso",
                                "arms" to "Braços",
                                "legs" to "Pernas",
                            )
                        ) { (key, label) ->
                            ModeChip(
                                label = label,
                                selected = selectedBodyPart == key,
                                enabled = true,
                                onClick = { selectedBodyPart = key },
                            )
                        }
                    }

                    // 4 rows x 6 authentic BrickColor swatches
                    val rows = RobloxBrickColorPalette.bodyToneColors.chunked(6)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { rowColors ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                rowColors.forEach { swatch ->
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(CircleShape)
                                            .background(Color(swatch.hex))
                                            .border(1.5.dp, ext.cardBorder, CircleShape)
                                            .clickable { onSetBodyColor(selectedBodyPart, swatch.id) }
                                            .testTag("brick_color_${swatch.id}"),
                                    ) {}
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Equipped / Owned Items section
            if (state.isLoadingCategory) {
                item(key = "cat_loading") {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            } else {
                if (!state.categoryNotice.isNullOrBlank()) {
                    item(key = "cat_notice") {
                        Text(
                            text = state.categoryNotice,
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }

                // Currently worn / owned assets
                val combinedOwned = (state.ownedItems + state.wearingAssetsMap.values.filter { worn ->
                    state.selectedCategory.inventoryAssetTypeId == null || worn.assetTypeId == state.selectedCategory.inventoryAssetTypeId
                }).distinctBy { it.id }

                if (combinedOwned.isNotEmpty()) {
                    item(key = "owned_header") {
                        Text(
                            text = "Seu inventário / Equipados",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    item(key = "owned_grid") {
                        val rows = combinedOwned.chunked(3)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        ) {
                            rows.forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    row.forEach { asset ->
                                        val isEquipped = state.draftWearingIds.contains(asset.id)
                                        AvatarAssetTile(
                                            asset = asset,
                                            isEquipped = isEquipped,
                                            onClick = { onToggleAsset(asset) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }

                // Public catalog items for category
                if (state.catalogItems.isNotEmpty()) {
                    item(key = "catalog_header") {
                        Text(
                            text = "Catálogo Roblox — ${categoryLabel(state.selectedCategory)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    item(key = "catalog_grid") {
                        val rows = state.catalogItems.take(18).chunked(3)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        ) {
                            rows.forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    row.forEach { item ->
                                        CatalogEditorTile(
                                            item = item,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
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
private fun ModeChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val ext = LocalRuBloxColors.current
    FilterChip(
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.primary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = ext.cardBorder,
            selectedBorderColor = MaterialTheme.colorScheme.primary,
        ),
    )
}

@Composable
private fun AvatarAssetTile(
    asset: AvatarAssetItem,
    isEquipped: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRuBloxColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(if (isEquipped) 2.dp else 0.8.dp, if (isEquipped) MaterialTheme.colorScheme.primary else ext.cardBorder),
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("avatar_asset_${asset.id}"),
    ) {
        Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp)),
            ) {
                GameThumbnailImage(
                    url = asset.thumbnailUrl,
                    contentDescription = asset.name,
                    modifier = Modifier.fillMaxSize(),
                )
                if (isEquipped) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                }
            }
            Text(
                text = asset.name,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CatalogEditorTile(
    item: CatalogItem,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRuBloxColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.8.dp, ext.cardBorder),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            GameThumbnailImage(
                url = item.thumbnailUrl,
                contentDescription = item.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp)),
            )
            Text(
                text = item.name,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.price?.let { if (it == 0) "Grátis" else "R$ $it" } ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun categoryLabel(category: AvatarEditorCategory): String = when (category) {
    AvatarEditorCategory.CHARACTERS -> stringResource(R.string.avatar_cat_characters)
    AvatarEditorCategory.HEAD -> stringResource(R.string.avatar_cat_head)
    AvatarEditorCategory.FACE -> stringResource(R.string.avatar_cat_face)
    AvatarEditorCategory.HAIR -> stringResource(R.string.avatar_cat_hair)
    AvatarEditorCategory.HATS -> stringResource(R.string.avatar_cat_hats)
    AvatarEditorCategory.ACCESSORIES -> stringResource(R.string.avatar_cat_accessories)
    AvatarEditorCategory.CLASSIC_CLOTHING -> stringResource(R.string.avatar_cat_classic)
    AvatarEditorCategory.LAYERED_CLOTHING -> stringResource(R.string.avatar_cat_layered)
    AvatarEditorCategory.SHIRTS -> stringResource(R.string.avatar_cat_shirts)
    AvatarEditorCategory.PANTS -> stringResource(R.string.avatar_cat_pants)
    AvatarEditorCategory.ANIMATIONS -> stringResource(R.string.avatar_cat_animations)
    AvatarEditorCategory.BODY -> stringResource(R.string.avatar_cat_body)
}
