package com.example.world3d

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.RobloxGame
import com.example.ui.components.RuBloxLogo

/**
 * Authentic Roblox Mobile full-screen loading overlay when entering an experience:
 * - Game thumbnail / cover art
 * - Title and Creator metadata
 * - Animated Roblox-style spinning cube loader
 * - Step-by-step progress status (Connecting, Downloading .rbxl, Loading Assets, Entering)
 * - Cancel button to return to catalog / discover
 */
@Composable
fun RuBloxWorldLoadingOverlay(
    game: RobloxGame,
    progressStatus: String,
    progressFraction: Float = 0f,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "loading_spin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spin_angle",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF0F1115),
                        Color(0xFF191B22),
                        Color(0xFF0B0D11),
                    )
                )
            )
            .safeDrawingPadding()
            .padding(24.dp)
            .testTag("world_loading_screen"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxSize(),
        ) {
            Spacer(modifier = Modifier.weight(1f))

            // Game Icon / Thumbnail
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF222630),
                modifier = Modifier
                    .size(118.dp)
                    .border(2.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(22.dp))
                    .testTag("world_loading_icon"),
            ) {
                if (!game.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = game.thumbnailUrl,
                        contentDescription = game.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        RuBloxLogo(size = 54.dp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Game Title
            Text(
                text = game.name,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("world_loading_title"),
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Creator Name
            Text(
                text = "Por ${game.creatorName.ifBlank { "Roblox Creator" }}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
                maxLines = 1,
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Place ID Badge
            Surface(
                color = Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(50),
            ) {
                Text(
                    text = "Place ID: ${game.rootPlaceId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.60f),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }

            Spacer(modifier = Modifier.height(36.dp))

            // Animated Roblox Logo Spinner
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(52.dp),
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(48.dp),
                )
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(spinAngle),
                ) {
                    RuBloxLogo(size = 22.dp)
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            LinearProgressIndicator(
                progress = { progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = 0.12f),
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Progress status description
            Text(
                text = progressStatus.ifBlank { "Conectando ao servidor..." },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = 0.90f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.testTag("world_loading_status"),
            )

            Spacer(modifier = Modifier.weight(1f))

            // Cancel Button
            Button(
                onClick = onCancel,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White.copy(alpha = 0.12f),
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .widthIn(min = 160.dp)
                    .heightIn(min = 48.dp)
                    .testTag("world_loading_cancel_btn"),
            ) {
                Text(
                    text = "Cancelar",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
