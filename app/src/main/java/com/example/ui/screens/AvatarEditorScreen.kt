package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.avatar3d.AnimationState
import com.example.avatar3d.Avatar3DViewport
import com.example.avatar3d.OfficialAnimPreset
import com.example.avatar3d.RobloxOfficialAnimations
import com.example.avatar3d.RobloxRigBuilder
import com.example.data.model.AvatarAssetItem
import com.example.data.model.AvatarConfig
import com.example.data.model.AvatarEditorCategory
import com.example.data.model.AvatarScales
import com.example.data.model.AvatarType
import com.example.data.model.CatalogItem
import com.example.data.model.RobloxBrickColorPalette
import com.example.data.model.RobloxUserProfile
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.AvatarEditorState
import com.example.ui.viewmodel.AvatarEditorSubMode
import com.example.ui.viewmodel.AvatarViewMode
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AvatarEditorScreen(
    userProfile: RobloxUserProfile?,
    state: AvatarEditorState,
    onSetViewMode: (AvatarViewMode) -> Unit,
    onSetSubMode: (AvatarEditorSubMode) -> Unit,
    onSetAnimation: (AnimationState, Boolean) -> Unit,
    onPlayEmote: (OfficialAnimPreset) -> Unit = {},
    onLoadCustomRbxAsset: (String) -> Unit = {},
    onStopActionAnimation: () -> Unit = {},
    onAnimationStateInfo: (String?) -> Unit = {},
    onRefresh3D: () -> Unit,
    onSelectCategory: (AvatarEditorCategory) -> Unit,
    onSetAvatarType: (AvatarType) -> Unit,
    onSetBodyColor: (String, Int) -> Unit,
    onSetScale: ((AvatarScales) -> AvatarScales) -> Unit,
    onResetScales: () -> Unit,
    onToggleAsset: (AvatarAssetItem) -> Unit,
    onSelectCatalogItem: (CatalogItem?) -> Unit,
    onTryOnCatalogItem: (CatalogItem) -> Unit = {},
    onSaveChanges: () -> Unit,
    onResetChanges: () -> Unit,
    onOpenAuth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRuBloxColors.current
    var showRbxDialog by remember { mutableStateOf(false) }
    var customRbxInput by remember { mutableStateOf("507770239") }
    val emotePresets = remember(state.draftType) { RobloxOfficialAnimations.presetsForRig(state.draftType) }

    // Live AvatarLook built from current draft (reflects R6/R15, colors, scales, clothing & accessories immediately!)
    val draftWearingAssets = remember(state.draftWearingIds, state.wearingAssetsMap) {
        state.draftWearingIds.mapNotNull { state.wearingAssetsMap[it] }
    }
    val liveRigModel = remember(
        state.draftType,
        state.draftBodyColors,
        state.draftScales,
        draftWearingAssets,
        state.visualAssets,
        state.originalConfig.defaultShirtApplied,
        state.originalConfig.defaultPantsApplied,
    ) {
        val draftConfig = AvatarConfig(
            avatarType = state.draftType,
            bodyColors = state.draftBodyColors,
            wearingAssets = draftWearingAssets,
            scales = state.draftScales,
            defaultShirtApplied = state.originalConfig.defaultShirtApplied,
            defaultPantsApplied = state.originalConfig.defaultPantsApplied,
        )
        RobloxRigBuilder.buildLookModel(draftConfig.toAvatarLook(), state.visualAssets)
    }

    val modelToRender = if (state.viewMode == AvatarViewMode.REAL_OBJ_3D && state.real3DModel != null) {
        state.real3DModel
    } else {
        liveRigModel
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Full-width borderless 3D Avatar stage (Roblox Avatar Editor layout)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(268.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                if (state.viewMode == AvatarViewMode.RENDER_2D && !userProfile?.avatarFullUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = userProfile.avatarFullUrl,
                        contentDescription = userProfile.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                    )
                } else {
                    Avatar3DViewport(
                        model = modelToRender,
                        stageBackground = MaterialTheme.colorScheme.surfaceContainerLow,
                        animationState = state.animationState,
                        isAnimationPlaying = state.isAnimationPlaying,
                        actionSequence = state.activeActionSequence,
                        actionTriggerToken = state.actionTriggerToken,
                        onAnimationStateInfo = onAnimationStateInfo,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Compact top-left mode pill (OBJ / Rig / 2D)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                        .padding(3.dp),
                ) {
                    if (state.real3DModel != null) {
                        StageMiniChip(
                            label = "OBJ",
                            selected = state.viewMode == AvatarViewMode.REAL_OBJ_3D,
                            onClick = { onSetViewMode(AvatarViewMode.REAL_OBJ_3D) },
                        )
                    }
                    StageMiniChip(
                        label = "3D",
                        selected = state.viewMode == AvatarViewMode.RIG_3D || (state.viewMode == AvatarViewMode.REAL_OBJ_3D && state.real3DModel == null),
                        onClick = { onSetViewMode(AvatarViewMode.RIG_3D) },
                    )
                    if (!userProfile?.avatarFullUrl.isNullOrBlank()) {
                        StageMiniChip(
                            label = "2D",
                            selected = state.viewMode == AvatarViewMode.RENDER_2D,
                            onClick = { onSetViewMode(AvatarViewMode.RENDER_2D) },
                        )
                    }
                }

                // Top-right R6/R15 switch & refresh
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                            .padding(3.dp),
                    ) {
                        StageMiniChip(
                            label = "R6",
                            selected = state.draftType == AvatarType.R6,
                            onClick = { onSetAvatarType(AvatarType.R6) },
                        )
                        StageMiniChip(
                            label = "R15",
                            selected = state.draftType == AvatarType.R15,
                            onClick = { onSetAvatarType(AvatarType.R15) },
                        )
                    }
                    IconButton(
                        onClick = onRefresh3D,
                        enabled = !state.isLoading3D,
                        modifier = Modifier.testTag("avatar_refresh_3d_btn"),
                    ) {
                        if (state.isLoading3D) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.cd_refresh_catalog))
                        }
                    }
                }

                // Compact bottom animation bar (Idle / Andar / Correr / Pular / Queda + Play/Pause)
                if (state.viewMode != AvatarViewMode.RENDER_2D) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                    ) {
                        val activeIdInfo = state.activeRbxAssetId
                        val statusMsg = state.rbxAssetError ?: buildString {
                            if (!activeIdInfo.isNullOrBlank()) append("Animator: $activeIdInfo")
                            val realCount = state.visualAssets.asset3DMeshes.size
                            if (realCount > 0) {
                                if (isNotEmpty()) append(" • ")
                                append("$realCount item(ns) 3D")
                            }
                        }.takeIf { it.isNotBlank() }

                        if (statusMsg != null) {
                            Text(
                                text = statusMsg,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.rbxAssetError != null) MaterialTheme.colorScheme.error else ext.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item {
                                IconButton(
                                    onClick = { onSetAnimation(state.animationState, !state.isAnimationPlaying) },
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                                        .testTag("avatar_anim_toggle_btn"),
                                ) {
                                    Icon(
                                        imageVector = if (state.isAnimationPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                        contentDescription = if (state.isAnimationPlaying) "Pausar animação" else "Reproduzir animação",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            items(AnimationState.entries) { anim ->
                                val selected = state.animationState == anim && state.isAnimationPlaying
                                Surface(
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { onSetAnimation(anim, true) }
                                        .testTag("avatar_anim_${anim.name}"),
                                ) {
                                    Text(
                                        text = anim.displayName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    )
                                }
                            }
                            items(emotePresets, key = { it.rbxAssetId }) { preset ->
                                val selected = state.activeActionSequence?.rbxAssetId == preset.rbxAssetId
                                Surface(
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { onPlayEmote(preset) }
                                        .testTag("avatar_emote_${preset.label}"),
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    )
                                }
                            }
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { showRbxDialog = true }
                                        .testTag("avatar_rbx_asset_btn"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        if (state.isLoadingRbxAsset) {
                                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(12.dp))
                                        } else {
                                            Icon(Icons.Outlined.Animation, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "rbxassetid://",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            if (state.activeActionSequence != null) {
                                item {
                                    IconButton(
                                        onClick = onStopActionAnimation,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                                    ) {
                                        Icon(Icons.Outlined.Stop, contentDescription = "Parar emote", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Guest notice banner if not authenticated
            if (userProfile == null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.guest_banner_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted,
                    )
                    TextButton(onClick = onOpenAuth) {
                        Text(stringResource(R.string.guest_banner_action), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Primary underlined tabs: Personalizar | Mercado
            Row(modifier = Modifier.fillMaxWidth()) {
                val subTabs = listOf(
                    AvatarEditorSubMode.CUSTOMIZE to R.string.avatar_tab_customize,
                    AvatarEditorSubMode.MARKETPLACE to R.string.avatar_tab_marketplace,
                )
                subTabs.forEach { (mode, resId) ->
                    val selected = state.subMode == mode
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSetSubMode(mode) }
                            .padding(top = 12.dp)
                            .testTag("avatar_subtab_${mode.name}"),
                    ) {
                        Text(
                            text = stringResource(resId),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (selected) MaterialTheme.colorScheme.onBackground else ext.textMuted,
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

            // Horizontal category pill strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(AvatarEditorCategory.entries) { cat ->
                    val selected = state.selectedCategory == cat
                    val label = when (cat) {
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
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .clickable { onSelectCategory(cat) }
                            .testTag("avatar_cat_${cat.name}"),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            // Inline feedback banner
            state.saveFeedback?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.saveError) MaterialTheme.colorScheme.error else ext.success,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            // Content panel (Body colors + Scales OR Owned / Marketplace Grid)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (state.selectedCategory == AvatarEditorCategory.BODY) {
                    BodyColorsAndScalesPanel(
                        state = state,
                        onSetBodyColor = onSetBodyColor,
                        onSetScale = onSetScale,
                        onResetScales = onResetScales,
                    )
                } else if (state.isLoadingCategory) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = if (state.hasUnsavedChanges) 88.dp else 20.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (state.subMode == AvatarEditorSubMode.CUSTOMIZE) {
                            if (state.ownedItems.isNotEmpty()) {
                                items(state.ownedItems, key = { "owned_${it.id}" }) { asset ->
                                    val equipped = state.draftWearingIds.contains(asset.id)
                                    OwnedEditorTile(
                                        asset = asset,
                                        equipped = equipped,
                                        onClick = { onToggleAsset(asset) },
                                    )
                                }
                            } else {
                                item(span = { GridItemSpan(3) }) {
                                    Text(
                                        text = state.categoryNotice ?: "Nenhum item desta categoria no inventário.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.textMuted,
                                        modifier = Modifier.padding(vertical = 18.dp),
                                    )
                                }
                            }
                        } else {
                            if (state.catalogItems.isNotEmpty()) {
                                items(state.catalogItems, key = { "cat_${it.id}" }) { item ->
                                    CatalogEditorTile(
                                        item = item,
                                        onClick = { onSelectCatalogItem(item) },
                                    )
                                }
                            } else {
                                item(span = { GridItemSpan(3) }) {
                                    Text(
                                        text = state.categoryNotice ?: "Nenhum item encontrado no catálogo.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.textMuted,
                                        modifier = Modifier.padding(vertical = 18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Save / Undo bar only when there are unsaved changes
        if (state.hasUnsavedChanges) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    OutlinedButton(
                        onClick = onResetChanges,
                        enabled = !state.isSaving,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text(stringResource(R.string.avatar_reset_btn))
                    }
                    Button(
                        onClick = onSaveChanges,
                        enabled = !state.isSaving,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("avatar_save_btn"),
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.avatar_saving))
                        } else {
                            Text(stringResource(R.string.avatar_save_btn), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Catalog Item Detail Sheet (fixes dead CatalogEditorTile!)
    state.selectedCatalogItem?.let { item ->
        ModalBottomSheet(
            onDismissRequest = { onSelectCatalogItem(null) },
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
                    onClick = { onTryOnCatalogItem(item) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("avatar_catalog_try_on_btn"),
                ) {
                    Icon(Icons.Outlined.Checkroom, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.avatar_item_try_on), fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onSelectCatalogItem(null) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text(stringResource(R.string.btn_close))
                }
            }
        }
    }

    if (showRbxDialog) {
        AlertDialog(
            onDismissRequest = { showRbxDialog = false },
            title = { Text(stringResource(R.string.animator_rbx_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.animator_rbx_dialog_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = customRbxInput,
                        onValueChange = { customRbxInput = it },
                        label = { Text("ID ou rbxassetid://") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onLoadCustomRbxAsset(customRbxInput)
                        showRbxDialog = false
                    },
                ) {
                    Text(stringResource(R.string.animator_rbx_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRbxDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            },
        )
    }
}

@Composable
private fun BodyColorsAndScalesPanel(
    state: AvatarEditorState,
    onSetBodyColor: (String, Int) -> Unit,
    onSetScale: ((AvatarScales) -> AvatarScales) -> Unit,
    onResetScales: () -> Unit,
) {
    val ext = LocalRuBloxColors.current
    var selectedPart by remember { mutableStateOf("all") }
    val parts = listOf("all" to "Tudo", "head" to "Cabeça", "torso" to "Torso", "arms" to "Braços", "legs" to "Pernas")
    val activeColorId = when (selectedPart) {
        "head" -> state.draftBodyColors.headColorId
        "torso" -> state.draftBodyColors.torsoColorId
        "arms" -> state.draftBodyColors.leftArmColorId
        "legs" -> state.draftBodyColors.leftLegColorId
        else -> state.draftBodyColors.torsoColorId
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(6),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 6.dp,
            bottom = if (state.hasUnsavedChanges) 88.dp else 24.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(6) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                parts.forEach { (key, label) ->
                    val selected = selectedPart == key
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { selectedPart = key },
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        items(RobloxBrickColorPalette.bodyToneColors, key = { it.id }) { entry ->
            val selected = activeColorId == entry.id
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .background(Color(entry.hex))
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else ext.cardBorder,
                        shape = CircleShape,
                    )
                    .clickable { onSetBodyColor(selectedPart, entry.id) },
            ) {
                if (selected) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = entry.name,
                        tint = if (entry.id == 26) Color.White else Color.Black,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // All 6 Roblox AvatarScales sliders (height, width, head, depth, proportion, bodyType)
        item(span = { GridItemSpan(6) }) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 18.dp),
            ) {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Proporções",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    TextButton(onClick = onResetScales) {
                        Text(stringResource(R.string.avatar_reset_scales), color = MaterialTheme.colorScheme.primary)
                    }
                }
                val s = state.draftScales
                ScaleSliderRow(stringResource(R.string.avatar_scale_height), s.height, 0.90f..1.05f) { v ->
                    onSetScale { it.copy(height = v) }
                }
                ScaleSliderRow(stringResource(R.string.avatar_scale_width), s.width, 0.70f..1.00f) { v ->
                    onSetScale { it.copy(width = v) }
                }
                ScaleSliderRow(stringResource(R.string.avatar_scale_head), s.head, 0.95f..1.00f) { v ->
                    onSetScale { it.copy(head = v) }
                }
                ScaleSliderRow(stringResource(R.string.avatar_scale_depth), s.depth, 0.70f..1.00f) { v ->
                    onSetScale { it.copy(depth = v) }
                }
                ScaleSliderRow(stringResource(R.string.avatar_scale_proportion), s.proportion, 0.0f..1.0f) { v ->
                    onSetScale { it.copy(proportion = v) }
                }
                ScaleSliderRow(stringResource(R.string.avatar_scale_body_type), s.bodyType, 0.0f..1.0f) { v ->
                    onSetScale { it.copy(bodyType = v) }
                }
            }
        }
    }
}

@Composable
private fun ScaleSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = label, style = MaterialTheme.typography.labelMedium)
            Text(
                text = String.format(Locale.US, "%d%%", (value * 100).toInt()),
                style = MaterialTheme.typography.labelSmall,
                color = LocalRuBloxColors.current.textMuted,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}

@Composable
private fun StageMiniChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun OwnedEditorTile(
    asset: AvatarAssetItem,
    equipped: Boolean,
    onClick: () -> Unit,
) {
    val ext = LocalRuBloxColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("owned_asset_${asset.id}"),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = if (equipped) 2.dp else 0.dp,
                    color = if (equipped) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = RoundedCornerShape(10.dp),
                ),
        ) {
            if (!asset.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = asset.thumbnailUrl,
                    contentDescription = asset.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                )
            } else {
                Icon(Icons.Outlined.Checkroom, contentDescription = null, tint = ext.textMuted)
            }
            if (equipped) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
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
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CatalogEditorTile(
    item: CatalogItem,
    onClick: () -> Unit,
) {
    val ext = LocalRuBloxColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("catalog_item_${item.id}"),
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
                Icon(Icons.Outlined.Checkroom, contentDescription = null, tint = ext.textMuted)
            }
        }
        Text(
            text = item.name,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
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
        )
    }
}
