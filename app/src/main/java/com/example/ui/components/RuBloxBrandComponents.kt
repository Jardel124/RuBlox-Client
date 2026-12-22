package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.RuBloxOrange

/**
 * Displays the official attached RuBlox logo verbatim without redrawing or altering it.
 */
@Composable
fun RuBloxLogo(
    size: Dp,
    modifier: Modifier = Modifier,
    showGlow: Boolean = false,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .then(
                if (showGlow) {
                    Modifier.drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    RuBloxOrange.copy(alpha = 0.24f),
                                    RuBloxOrange.copy(alpha = 0.06f),
                                    Color.Transparent,
                                ),
                                radius = this.size.maxDimension * 0.7f,
                            ),
                            radius = this.size.maxDimension * 0.7f,
                        )
                    }
                } else {
                    Modifier
                }
            ),
    ) {
        Image(
            painter = painterResource(id = R.drawable.rublox_logo_icon),
            contentDescription = stringResource(R.string.cd_rublox_logo),
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size),
        )
    }
}

@Composable
fun RuBloxWordmark(
    modifier: Modifier = Modifier,
    showVersionPill: Boolean = true,
    onDarkSurface: Boolean = false,
) {
    val secondWordColor = if (onDarkSurface) Color.White else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = RuBloxOrange, fontWeight = FontWeight.Bold)) {
                    append("Ru")
                }
                withStyle(SpanStyle(color = secondWordColor, fontWeight = FontWeight.Bold)) {
                    append("Blox")
                }
            },
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
        if (showVersionPill) {
            Text(
                text = stringResource(R.string.app_version_label),
                style = MaterialTheme.typography.labelSmall,
                color = RuBloxOrange,
            )
        }
    }
}

@Composable
fun RuBloxStatusPill(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    @Suppress("UNUSED_PARAMETER") borderColor: Color = Color.Transparent,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
        )
    }
}
