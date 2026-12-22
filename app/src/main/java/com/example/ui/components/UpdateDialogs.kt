package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.RobloxUserProfile
import com.example.ui.theme.LocalRuBloxColors
import com.example.ui.viewmodel.UpdateUiState
import java.util.Locale

@Composable
fun UpdateAvailableBanner(
    currentVersion: String,
    newVersion: String,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("update_banner"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.update_banner_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "v$currentVersion → $newVersion",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                TextButton(
                    onClick = onLater,
                    modifier = Modifier.testTag("update_banner_later_btn"),
                ) {
                    Text(
                        text = stringResource(R.string.update_later),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = onUpdateNow,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.testTag("update_banner_now_btn"),
                ) {
                    Text(
                        text = stringResource(R.string.update_now),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
fun UpdateDialog(
    state: UpdateUiState,
    onCheckNow: () -> Unit,
    onSaveRepo: (String) -> Unit,
    onStartDownload: () -> Unit,
    onConfirmInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ext = LocalRuBloxColors.current
    var repoInput by remember(state.repoSlug) { mutableStateOf(state.repoSlug) }
    var showRepoField by remember(state.repoSlug) { mutableStateOf(state.repoSlug.isBlank()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.update_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                // Version summary row
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.update_current_version),
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted,
                        )
                        Text(
                            text = "v${state.currentVersion}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    state.availableUpdate?.let { upd ->
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.update_new_version),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = upd.versionTag,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Checking indicator
                if (state.isChecking) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = stringResource(R.string.update_checking),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                // Update details + download/install progress
                state.availableUpdate?.let { upd ->
                    val sizeText = if (upd.apkSizeBytes > 0L) formatMb(upd.apkSizeBytes) else null
                    Text(
                        text = buildString {
                            append(upd.apkName)
                            if (sizeText != null) append(" • $sizeText")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (upd.releaseNotes.isNotBlank()) {
                        Text(
                            text = upd.releaseNotes.take(700),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    if (state.isDownloading) {
                        val prog = state.downloadProgress
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (prog != null && prog.percent >= 0) {
                                LinearProgressIndicator(
                                    progress = { prog.percent / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "${prog.percent}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    val sizeProgress = if (prog.totalBytes > 0L) {
                                        "${formatMb(prog.downloadedBytes)} / ${formatMb(prog.totalBytes)}"
                                    } else {
                                        formatMb(prog.downloadedBytes)
                                    }
                                    Text(
                                        text = sizeProgress,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted,
                                    )
                                }
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = stringResource(R.string.update_downloading),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }

                    if (state.readyApkPath != null && state.sha256Verified) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ext.successContainer, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = ext.success,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.update_sha_verified),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.success,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                state.sha256Hex?.let {
                                    Text(
                                        text = "SHA-256: ${it.take(16)}…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // Status / error message
                state.statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    text = stringResource(R.string.update_keep_current_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted,
                )

                // Configurable GitHub repository channel
                if (showRepoField) {
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = stringResource(R.string.update_repo_unconfigured),
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted,
                    )
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.update_repo_label)) },
                        placeholder = { Text(stringResource(R.string.update_repo_placeholder)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_repo_input"),
                    )
                    TextButton(
                        onClick = { onSaveRepo(repoInput) },
                        enabled = !state.isChecking && !state.isDownloading,
                        modifier = Modifier.testTag("update_repo_save_btn"),
                    ) {
                        Text(stringResource(R.string.update_repo_save))
                    }
                } else {
                    TextButton(
                        onClick = { showRepoField = true },
                        modifier = Modifier.testTag("update_repo_edit_btn"),
                    ) {
                        Text(
                            text = "Canal: ${state.repoSlug}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted,
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !state.isDownloading,
                modifier = Modifier.testTag("update_dialog_close_btn"),
            ) {
                Text(stringResource(R.string.btn_close))
            }
        },
        confirmButton = {
            when {
                state.readyApkPath != null && state.sha256Verified -> {
                    Button(
                        onClick = onConfirmInstall,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.testTag("update_install_btn"),
                    ) {
                        Text(stringResource(R.string.update_install_btn))
                    }
                }
                state.availableUpdate != null && !state.isDownloading -> {
                    Button(
                        onClick = onStartDownload,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.testTag("update_download_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.update_download_btn))
                    }
                }
                else -> {
                    Button(
                        onClick = onCheckNow,
                        enabled = !state.isChecking && !state.isDownloading && state.repoSlug.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.testTag("update_check_btn"),
                    ) {
                        Text(stringResource(R.string.update_check_btn))
                    }
                }
            }
        },
    )
}

private fun formatMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

@Composable
fun SettingsDialog(
    userProfile: RobloxUserProfile?,
    onLogout: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ext = LocalRuBloxColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Configurações",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                if (userProfile != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Conta Conectada",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.textMuted,
                        )
                        Text(
                            text = "${userProfile.displayName} (@${userProfile.username})",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "ID: ${userProfile.userId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textMuted,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Sobre o RuBlox",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.textMuted,
                    )
                    Text(
                        text = "RuBlox Engine v1.0.4 (Roblox Mobile Core & Rust Bridge)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (userProfile != null) {
                    Button(
                        onClick = {
                            onDismiss()
                            onLogout()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_logout_btn"),
                    ) {
                        Text(
                            text = stringResource(R.string.btn_logout),
                            color = MaterialTheme.colorScheme.onError,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("settings_close_btn"),
            ) {
                Text(stringResource(R.string.btn_close))
            }
        },
    )
}

