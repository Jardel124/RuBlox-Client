package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.RuBloxLogo
import com.example.ui.components.RuBloxWordmark
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkSurfaceCard
import com.example.ui.theme.DarkTextMuted
import com.example.ui.theme.DarkTextSecondary
import com.example.ui.theme.RuBloxOrange
import com.example.ui.theme.RuBloxPureBlack
import com.example.ui.theme.RuBloxWhite

@Composable
fun AuthWelcomeScreen(
    onLoginWithCookies: () -> Unit,
    onLoginWithRoblox: () -> Unit,
    onBrowsePublicCatalog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(RuBloxPureBlack)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            RuBloxOrange.copy(alpha = 0.20f),
                            RuBloxOrange.copy(alpha = 0.04f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width / 2f, size.height * 0.28f),
                        radius = size.minDimension * 0.85f,
                    ),
                    center = Offset(size.width / 2f, size.height * 0.28f),
                    radius = size.minDimension * 0.85f,
                )
            }
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 480.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                RuBloxLogo(size = 196.dp, showGlow = true)
                Spacer(modifier = Modifier.height(14.dp))
                RuBloxWordmark(showVersionPill = true, onDarkSurface = true)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.auth_welcome_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = DarkTextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }

            Spacer(modifier = Modifier.height(36.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = onLoginWithCookies,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.2.dp, DarkBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = DarkSurfaceCard,
                        contentColor = RuBloxWhite,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("btn_login_cookies"),
                ) {
                    Icon(Icons.Outlined.Key, contentDescription = null, tint = RuBloxOrange, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(stringResource(R.string.btn_login_cookies), style = MaterialTheme.typography.labelLarge)
                }

                Button(
                    onClick = onLoginWithRoblox,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = RuBloxOrange, contentColor = RuBloxWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("btn_login_roblox"),
                ) {
                    Icon(Icons.Outlined.Public, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(stringResource(R.string.btn_login_roblox), style = MaterialTheme.typography.labelLarge)
                }

                TextButton(
                    onClick = onBrowsePublicCatalog,
                    modifier = Modifier.height(48.dp).testTag("btn_browse_public"),
                ) {
                    Icon(Icons.Outlined.Explore, contentDescription = null, tint = DarkTextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_browse_public), style = MaterialTheme.typography.titleSmall, color = DarkTextSecondary)
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Shield, contentDescription = null, tint = DarkTextMuted, modifier = Modifier.size(14.dp))
                    Text(stringResource(R.string.auth_privacy_note), style = MaterialTheme.typography.labelSmall, color = DarkTextMuted)
                }
            }
        }
    }
}
