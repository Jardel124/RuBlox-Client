package com.example.world3d

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AvatarType
import com.example.ui.components.RuBloxLogo
import com.example.ui.viewmodel.RuBloxWorldSession
import com.example.ui.viewmodel.ServerPlayerInfo
import kotlin.math.roundToInt

enum class EscMenuTab {
    PLAYERS,
    SETTINGS,
    REPORT,
    HELP,
}

/**
 * Authentic Roblox Mobile in-game ESC menu:
 * - Tabs: Pessoas (Players), Configurações (Settings), Denunciar (Report), Ajuda (Help)
 * - Bottom action buttons: Continuar (Resume), Redefinir Personagem (Reset), Sair da Experiência (Leave)
 * - NO artificial animation players or avatar editors inside the live game menu.
 */
@Composable
fun RuBloxEscMenuOverlay(
    session: RuBloxWorldSession,
    rigType: AvatarType,
    initialTab: EscMenuTab = EscMenuTab.PLAYERS,
    onUpdateRenderSettings: (WorldRenderSettings) -> Unit,
    onRespawn: () -> Unit,
    onClose: () -> Unit,
    onExit: () -> Unit,
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }

    val backdropInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(
                interactionSource = backdropInteraction,
                indication = null,
                onClick = onClose,
            )
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 16.dp)
            .testTag("world_esc_overlay"),
    ) {
        Surface(
            color = Color(0xFF191B22),
            contentColor = Color.White,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                .clickable(
                    interactionSource = panelInteraction,
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header (Game Title + Close)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        RuBloxLogo(size = 28.dp)
                        Column {
                            Text(
                                text = session.game.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Por ${session.game.creatorName.ifBlank { "Roblox" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f),
                                maxLines = 1,
                            )
                        }
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("esc_close_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Fechar menu",
                            tint = Color.White,
                        )
                    }
                }

                // Authentic Roblox Mobile Tab Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EscTabItem(
                        label = "Pessoas (${session.serverPlayers.size + 1})",
                        icon = Icons.Outlined.People,
                        isSelected = activeTab == EscMenuTab.PLAYERS,
                        onClick = { activeTab = EscMenuTab.PLAYERS },
                        tag = "esc_tab_players",
                    )
                    EscTabItem(
                        label = "Configurações",
                        icon = Icons.Outlined.Settings,
                        isSelected = activeTab == EscMenuTab.SETTINGS,
                        onClick = { activeTab = EscMenuTab.SETTINGS },
                        tag = "esc_tab_settings",
                    )
                    EscTabItem(
                        label = "Denunciar",
                        icon = Icons.Outlined.Flag,
                        isSelected = activeTab == EscMenuTab.REPORT,
                        onClick = { activeTab = EscMenuTab.REPORT },
                        tag = "esc_tab_report",
                    )
                    EscTabItem(
                        label = "Ajuda",
                        icon = Icons.Outlined.HelpOutline,
                        isSelected = activeTab == EscMenuTab.HELP,
                        onClick = { activeTab = EscMenuTab.HELP },
                        tag = "esc_tab_help",
                    )
                }

                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier.padding(vertical = 8.dp),
                )

                // Tab Content
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                ) {
                    when (activeTab) {
                        EscMenuTab.PLAYERS -> EscPlayersTab(session.serverPlayers)
                        EscMenuTab.SETTINGS -> EscSettingsTab(session.renderSettings, onUpdateRenderSettings)
                        EscMenuTab.REPORT -> EscReportTab(session.game.name, session.serverPlayers)
                        EscMenuTab.HELP -> EscHelpTab()
                    }
                }

                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier.padding(top = 8.dp),
                )

                // Bottom Action Buttons (Roblox Mobile style)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Resume button (Continuar)
                    Button(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("esc_resume_btn"),
                    ) {
                        Text(
                            text = "Continuar",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Reset character button
                        OutlinedButton(
                            onClick = { showResetConfirm = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("esc_reset_btn"),
                        ) {
                            Text(
                                text = "Redefinir",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }

                        // Leave game button
                        Button(
                            onClick = { showLeaveConfirm = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("esc_leave_btn"),
                        ) {
                            Text(
                                text = "Sair",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                }
            }
        }

        // Reset Character Confirmation Dialog
        if (showResetConfirm) {
            AlertDialog(
                onDismissRequest = { showResetConfirm = false },
                containerColor = Color(0xFF222630),
                titleContentColor = Color.White,
                textContentColor = Color.White.copy(alpha = 0.85f),
                title = { Text("Redefinir Personagem?") },
                text = { Text("Tem certeza de que deseja redefinir o seu personagem? Você renascerá no ponto de spawn.") },
                confirmButton = {
                    Button(
                        onClick = {
                            showResetConfirm = false
                            onRespawn()
                            onClose()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.testTag("esc_confirm_reset_btn"),
                    ) {
                        Text("Redefinir")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetConfirm = false }) {
                        Text("Cancelar", color = Color.White)
                    }
                },
            )
        }

        // Leave Game Confirmation Dialog
        if (showLeaveConfirm) {
            AlertDialog(
                onDismissRequest = { showLeaveConfirm = false },
                containerColor = Color(0xFF222630),
                titleContentColor = Color.White,
                textContentColor = Color.White.copy(alpha = 0.85f),
                title = { Text("Sair da Experiência?") },
                text = { Text("Tem certeza de que deseja sair da experiência e retornar para a tela inicial?") },
                confirmButton = {
                    Button(
                        onClick = {
                            showLeaveConfirm = false
                            onExit()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("esc_confirm_leave_btn"),
                    ) {
                        Text("Sair")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLeaveConfirm = false }) {
                        Text("Cancelar", color = Color.White)
                    }
                },
            )
        }
    }
}

@Composable
private fun EscTabItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    Surface(
        color = if (isSelected) Color.White.copy(alpha = 0.15f) else Color.Transparent,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isSelected) Color.White else Color.White.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                ),
                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.65f),
            )
        }
    }
}

/**
 * "Pessoas" tab listing all players connected to the active server.
 */
@Composable
private fun EscPlayersTab(serverPlayers: List<ServerPlayerInfo>) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize().testTag("esc_players_list"),
    ) {
        // You (local player)
        item {
            Surface(
                color = Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        ) {
                            Text(
                                text = "Eu",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                        Column {
                            Text(
                                text = "Você (Jogador)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                            Text(
                                text = "Anfitrião local • Conectado",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.60f),
                            )
                        }
                    }
                }
            }
        }

        // Other players in server
        items(serverPlayers, key = { it.userId }) { player ->
            var friendSent by remember { mutableStateOf(false) }

            Surface(
                color = Color.White.copy(alpha = 0.04f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("esc_player_row_${player.username}"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF383C48)),
                        ) {
                            Text(
                                text = player.displayName.take(1).uppercase(),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                        Column {
                            Text(
                                text = player.displayName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                            Text(
                                text = "@${player.username} • ${player.rigType}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.60f),
                            )
                        }
                    }

                    IconButton(
                        onClick = { friendSent = !friendSent },
                        modifier = Modifier.testTag("esc_friend_btn_${player.username}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonAdd,
                            contentDescription = "Adicionar amigo",
                            tint = if (friendSent) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.70f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * "Configurações" tab (Camera, Movement, Audio, Graphics).
 */
@Composable
private fun EscSettingsTab(
    settings: WorldRenderSettings,
    onUpdate: (WorldRenderSettings) -> Unit,
) {
    var sensitivity by remember(settings.cameraSensitivity) { mutableFloatStateOf(settings.cameraSensitivity) }
    var showAccessories by remember(settings.showAccessories) { mutableStateOf(settings.showAccessories) }
    var showShadows by remember(settings.showShadows) { mutableStateOf(settings.showShadows) }
    var graphicsQuality by remember { mutableFloatStateOf(settings.graphicsQuality.toFloat()) }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("esc_settings_panel"),
    ) {
        // Shift Lock / Mouse Lock
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Trava do Mouse (Shift Lock)", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                Text("Alinha a orientação do avatar diretamente com a câmera", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.60f))
            }
            Switch(
                checked = false,
                onCheckedChange = {},
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White),
            )
        }

        // Camera Sensitivity
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Sensibilidade da Câmera", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                Text("${(sensitivity * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = sensitivity,
                onValueChange = {
                    sensitivity = it
                    onUpdate(settings.copy(cameraSensitivity = it))
                },
                valueRange = 0.2f..3.0f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.testTag("esc_sensitivity_slider"),
            )
        }

        // Graphics Quality
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Qualidade dos Gráficos", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                Text("Nível ${graphicsQuality.roundToInt()}/10", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = graphicsQuality,
                onValueChange = {
                    graphicsQuality = it
                    onUpdate(settings.copy(graphicsQuality = it.roundToInt()))
                },
                valueRange = 1f..10f,
                steps = 8,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }

        // Render Accessories toggle
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Renderizar Acessórios 3D", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                Text("Chapéus, cabelos, rostos e itens anexados", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.60f))
            }
            Switch(
                checked = showAccessories,
                onCheckedChange = {
                    showAccessories = it
                    onUpdate(settings.copy(showAccessories = it))
                },
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White),
            )
        }

        // Render Shadows toggle
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Sombras no Chão", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                Text("Projeta sombra suave sob o avatar", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.60f))
            }
            Switch(
                checked = showShadows,
                onCheckedChange = {
                    showShadows = it
                    onUpdate(settings.copy(showShadows = it))
                },
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White),
            )
        }
    }
}

/**
 * "Denunciar" tab.
 */
@Composable
private fun EscReportTab(gameName: String, serverPlayers: List<ServerPlayerInfo>) {
    var selectedTarget by remember { mutableStateOf("Experiência: $gameName") }
    var reportReason by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Text(
            text = "Denunciar conteúdo ou comportamento impróprio",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        )

        OutlinedTextField(
            value = selectedTarget,
            onValueChange = {},
            readOnly = true,
            label = { Text("Alvo da Denúncia") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = reportReason,
            onValueChange = { reportReason = it },
            label = { Text("Motivo da Denúncia") },
            placeholder = { Text("Descreva o motivo (linguagem ofensiva, trapaça, etc.)...") },
            minLines = 3,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        if (submitted) {
            Text(
                text = "✓ Denúncia enviada com sucesso para moderação.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            Button(
                onClick = { submitted = true },
                enabled = reportReason.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Enviar Denúncia")
            }
        }
    }
}

/**
 * "Ajuda" tab with touch control instructions.
 */
@Composable
private fun EscHelpTab() {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Text("Guia de Controles Móveis", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))

        HelpInstructionItem(
            title = "Mover Avatar",
            desc = "Toque e arraste o direcional virtual no canto inferior esquerdo da tela para andar e correr.",
        )
        HelpInstructionItem(
            title = "Girar Câmera",
            desc = "Deslize um dedo no lado direito da tela para olhar ao redor e orbitar o personagem.",
        )
        HelpInstructionItem(
            title = "Aproximar / Zoom",
            desc = "Faça o gesto de pinça com dois dedos na tela para aproximar ou afastar a câmera.",
        )
        HelpInstructionItem(
            title = "Pular",
            desc = "Toque no botão circular de salto no canto inferior direito.",
        )
        HelpInstructionItem(
            title = "Menu Principal",
            desc = "Toque no ícone do RuBlox no canto superior esquerdo para abrir este menu ou o botão Voltar do Android.",
        )
    }
}

@Composable
private fun HelpInstructionItem(title: String, desc: String) {
    Surface(
        color = Color.White.copy(alpha = 0.05f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
            Spacer(modifier = Modifier.height(2.dp))
            Text(desc, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
        }
    }
}
