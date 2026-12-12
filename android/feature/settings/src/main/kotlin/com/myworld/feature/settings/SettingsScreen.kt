package com.myworld.feature.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myworld.core.model.AppSessionState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SettingsRoute(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lastSyncMs by viewModel.lastSyncEpochMs.collectAsStateWithLifecycle()
    val linked = session as? AppSessionState.Linked
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Profile & Couple Settings",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Your Profile", style = MaterialTheme.typography.titleMedium)
                if (linked != null) {
                    Text(
                        text = linked.user.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = uiState.displayNameInput,
                    onValueChange = viewModel::onDisplayNameChanged,
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = viewModel::saveDisplayName,
                    enabled = uiState.displayNameInput.isNotBlank() && !uiState.isBusy,
                ) {
                    Text("Save Name")
                }
            }
        }

        if (linked != null) {
            val partner = linked.couple.members.firstOrNull { it.userId != linked.user.id }
            val partnerLabel = partner?.sharedNickname?.takeIf { it.isNotBlank() }
                ?: partner?.displayName
                ?: "Partner"
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Couple Space", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Linked with: $partnerLabel",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "Love Clock theme: ${linked.couple.loveClockThemeId} • Chat theme: ${linked.couple.sharedThemeId}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { viewModel.setUnlinkDialogVisible(true) },
                        enabled = !uiState.isBusy,
                    ) {
                        Text("Unlink Couple Space")
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Privacy Controls", style = MaterialTheme.typography.titleMedium)
                    ToggleRow(
                        title = "Read Receipts",
                        subtitle = "Show when you have seen messages",
                        checked = linked.user.readReceiptsEnabled,
                        onCheckedChange = viewModel::toggleReadReceipts,
                    )
                    ToggleRow(
                        title = "Typing Indicators",
                        subtitle = "Show when you are typing in chat",
                        checked = linked.user.typingIndicatorsEnabled,
                        onCheckedChange = viewModel::toggleTypingIndicators,
                    )
                }
            }
        }

        if (uiState.notificationPrefs.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Notification Categories", style = MaterialTheme.typography.titleMedium)
                    uiState.notificationPrefs.forEach { pref ->
                        ToggleRow(
                            title = pref.category.lowercase().replaceFirstChar { it.uppercase() },
                            subtitle = "Preview: ${pref.previewMode.lowercase()}",
                            checked = pref.enabled,
                            onCheckedChange = { enabled -> viewModel.toggleMessageNotifications(pref, enabled) },
                        )
                    }
                }
            }
        }

        uiState.diagnostics?.let { diag ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Sync & Notification Diagnostics", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Notifications enabled: ${if (diag.notificationsEnabled && diag.postPermissionGranted) "Yes" else "Blocked"}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "Messages channel active: ${if (diag.messagesChannelEnabled) "Yes" else "Disabled"}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "Battery unrestricted: ${if (diag.batteryOptimizationIgnored) "Yes" else "System managed (Doze may delay push)"}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    val lastSyncText = lastSyncMs?.let { ms ->
                        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                            .withZone(ZoneId.systemDefault())
                            .format(Instant.ofEpochMilli(ms))
                    } ?: "Not synced yet"
                    Text(
                        text = "Last message sync: $lastSyncText",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = viewModel::sendTestNotification) {
                            Text("Test Sound & Alert")
                        }
                        OutlinedButton(onClick = {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            context.startActivity(intent)
                        }) {
                            Text("App Settings")
                        }
                        TextButton(onClick = viewModel::refreshDiagnosticsAndPreferences) {
                            Text("Refresh")
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Account", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = viewModel::signOut,
                    enabled = !uiState.isBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Sign Out")
                }
                Button(
                    onClick = { viewModel.setDeleteAccountDialogVisible(true) },
                    enabled = !uiState.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Delete Account")
                }
            }
        }

        uiState.statusMessage?.let { msg ->
            Text(text = msg, color = MaterialTheme.colorScheme.primary)
        }
        uiState.errorMessage?.let { err ->
            Text(text = err, color = MaterialTheme.colorScheme.error)
        }
    }

    if (uiState.confirmUnlinkOpen && linked != null) {
        AlertDialog(
            onDismissRequest = { viewModel.setUnlinkDialogVisible(false) },
            title = { Text("Unlink Couple Space?") },
            text = {
                Text("Unlinking ends the shared space for both partners immediately. Existing invites are revoked.")
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmUnlink(linked.couple.id) }) {
                    Text("Unlink", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setUnlinkDialogVisible(false) }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (uiState.confirmDeleteAccountOpen) {
        AlertDialog(
            onDismissRequest = { viewModel.setDeleteAccountDialogVisible(false) },
            title = { Text("Delete Account Permanently?") },
            text = {
                Text("This permanently deletes your profile, signs you out of all devices, and unlinks any active couple space.")
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDeleteAccount) {
                    Text("Delete Forever", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setDeleteAccountDialogVisible(false) }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
