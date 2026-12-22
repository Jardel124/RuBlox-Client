package com.example.ui.screens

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.RobloxGame
import com.example.data.model.RuBloxFormatters
import com.example.ui.components.CreatorRow
import com.example.ui.components.GameThumbnailImage
import com.example.ui.components.RobloxGameCard
import com.example.ui.components.RuBloxStatusPill
import com.example.ui.components.launchRobloxExperience
import com.example.ui.theme.LocalRuBloxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameDetailBottomSheet(
    game: RobloxGame,
    recommendations: List<RobloxGame>,
    isLoadingRecommendations: Boolean,
    onSelectRecommendation: (RobloxGame) -> Unit,
    onCreatorClick: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val ext = LocalRuBloxColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            GameThumbnailImage(
                url = game.bestImageUrl,
                contentDescription = game.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.large),
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text(
                    text = game.name,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val canOpenCreator = game.creatorType.equals("User", ignoreCase = true) && game.creatorId > 0L
                    CreatorRow(
                        name = "${stringResource(R.string.detail_by_creator)} ${game.creatorName}",
                        verified = game.creatorVerified,
                        textColor = if (canOpenCreator) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (canOpenCreator) Modifier.clickable { onCreatorClick(game.creatorId) } else Modifier
                            ),
                    )
                    if (game.genre.isNotBlank() && !game.genre.equals("All", ignoreCase = true)) {
                        Spacer(modifier = Modifier.width(8.dp))
                        RuBloxStatusPill(text = game.genre)
                    }
                }
            }

            // Live Stats
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                DetailStatTile(
                    icon = Icons.Outlined.Group,
                    label = stringResource(R.string.detail_playing),
                    value = RuBloxFormatters.formatCompactCount(game.playing),
                    modifier = Modifier.weight(1f),
                )
                game.ratingPercent?.let { pct ->
                    DetailStatTile(
                        icon = Icons.Outlined.ThumbUp,
                        label = stringResource(R.string.detail_rating),
                        value = "$pct%",
                        modifier = Modifier.weight(1f),
                    )
                }
                DetailStatTile(
                    icon = Icons.Outlined.Public,
                    label = stringResource(R.string.detail_visits),
                    value = RuBloxFormatters.formatCompactCount(game.visits),
                    modifier = Modifier.weight(1f),
                )
                DetailStatTile(
                    icon = Icons.Outlined.FavoriteBorder,
                    label = stringResource(R.string.detail_favorites),
                    value = RuBloxFormatters.formatCompactCount(game.favorites),
                    modifier = Modifier.weight(1f),
                )
            }

            // Primary Play Action
            Button(
                onClick = { launchRobloxExperience(context, game.rootPlaceId) },
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(54.dp)
                    .testTag("detail_open_roblox_btn"),
            ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.btn_open_in_roblox), style = MaterialTheme.typography.labelLarge)
            }

            HorizontalDivider(color = ext.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.detail_description_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = game.description.ifBlank { stringResource(R.string.detail_no_description) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (game.description.isBlank()) ext.textMuted else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (isLoadingRecommendations || recommendations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.detail_recommendations_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    if (isLoadingRecommendations) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(90.dp)) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(recommendations, key = { "rel_${it.universeId}" }) { rec ->
                                RobloxGameCard(game = rec, onClick = { onSelectRecommendation(rec) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRuBloxColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(0.8.dp, ext.cardBorder, RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Text(value, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
    }
}
