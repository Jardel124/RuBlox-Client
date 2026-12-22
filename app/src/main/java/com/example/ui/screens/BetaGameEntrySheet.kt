package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GameJoinProbeResult
import com.example.data.model.PublicGameServer
import com.example.ui.components.launchRobloxExperience
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.BetaEntryStep
import com.example.ui.viewmodel.BetaGameEntryState

/**
 * Strictly honest Server Entry & Beta Rust Renderer prototype sheet.
 * Lists real active public servers from games.roblox.com, negotiates gamejoin.roblox.com,
 * tests UDP RakNet handshake via DatagramSocket, and NEVER fakes a playable 3D world.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BetaGameEntrySheet(
    state: BetaGameEntryState,
    onSelectServer: (String?) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val ext = LocalRuBloxColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val issued = state.joinProbeResult as? GameJoinProbeResult.TicketIssued

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("beta_game_entry_sheet"),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.isRunning) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.beta_entry_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "${state.game.name} • Place ID ${state.game.rootPlaceId}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted,
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

            // Checklist of real checks executed
            DiagnosticRow(
                label = "Metadados da experiência (games.roblox.com)",
                ok = state.placeDetailsFetched,
                pending = state.currentStep == BetaEntryStep.REQUESTING_METADATA && state.isRunning,
            )
            DiagnosticRow(
                label = "Servidores públicos ativos (/servers/Public)",
                ok = state.publicServers.isNotEmpty(),
                pending = state.isLoadingServers,
            )
            DiagnosticRow(
                label = "Matchmaking & Endpoint (gamejoin.roblox.com)",
                ok = issued != null,
                pending = state.currentStep == BetaEntryStep.CHECKING_JOIN_TICKET && state.isRunning,
            )
            DiagnosticRow(
                label = issued?.udpProbe?.let { udp ->
                    val rttText = udp.rttMs?.let { "${it}ms" } ?: "sem eco"
                    "Handshake UDP RakNet (${udp.targetAddress}:${udp.targetPort} • $rttText)"
                } ?: "Handshake UDP RakNet (socket real)",
                ok = issued?.udpProbe?.let { it.pongReceived || it.handshakeReplyReceived } == true,
                pending = state.currentStep == BetaEntryStep.CHECKING_JOIN_TICKET && state.isRunning,
            )
            DiagnosticRow(
                label = "Motor nativo Rust (librublox_renderer.so)",
                ok = state.rustNativeLibraryAvailable,
                pending = state.currentStep == BetaEntryStep.CHECKING_NATIVE_RUNTIME && state.isRunning,
            )

            // Active public servers list
            Text(
                text = "Servidores públicos ativos (toque para testar conexão)",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            when {
                state.isLoadingServers -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Buscando servidores ativos…",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textMuted,
                        )
                    }
                }
                state.publicServers.isEmpty() -> {
                    Text(
                        text = state.serversError ?: "Nenhum servidor público retornado agora.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted,
                    )
                }
                else -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        state.publicServers.take(5).forEachIndexed { index, srv ->
                            PublicServerRow(
                                server = srv,
                                isSelected = state.selectedJobId == srv.jobId,
                                enabled = !state.isRunning,
                                onClick = { onSelectServer(srv.jobId) },
                                modifier = Modifier.testTag("beta_public_server_$index"),
                            )
                        }
                    }
                }
            }

            // Honest limitation / UDP result box once completed
            if (!state.isRunning && state.limitationReason.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(12.dp),
                ) {
                    Text(
                        text = state.limitationReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Live sanitized diagnostic log (zero cookies/tokens/tickets)
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 170.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                state.diagnosticLog.forEach { line ->
                    Text(
                        text = "• $line",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("beta_entry_close_btn"),
                ) {
                    Text(stringResource(R.string.btn_close))
                }
                Button(
                    onClick = {
                        onDismiss()
                        launchRobloxExperience(context, state.game.rootPlaceId)
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("beta_entry_open_roblox_btn"),
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_open_in_roblox))
                }
            }
        }
    }
}

@Composable
private fun PublicServerRow(
    server: PublicGameServer,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRuBloxColors.current
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
            .border(
                width = if (isSelected) 1.dp else 0.5.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Dns,
            contentDescription = null,
            tint = if (isSelected) MaterialTheme.colorScheme.primary else ext.textMuted,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = server.name?.takeIf { it.isNotBlank() } ?: "Servidor ${server.jobId.take(8)}…",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val pingStr = server.pingMs?.let { " • ${it}ms" }.orEmpty()
            val fpsStr = server.fps?.let { " • ${it.toInt()} FPS" }.orEmpty()
            Text(
                text = "${server.playing}/${server.maxPlayers} jogadores$pingStr$fpsStr",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted,
                maxLines = 1,
            )
        }
        Text(
            text = if (isSelected) "Ativo" else "Conectar",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    ok: Boolean,
    pending: Boolean,
) {
    val ext = LocalRuBloxColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        when {
            pending -> CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            ok -> Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = ext.success,
                modifier = Modifier.size(18.dp),
            )
            else -> Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
