package com.myworld.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myworld.core.model.AppSessionState

@Composable
fun SettingsRoute(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val linked = session as? AppSessionState.Linked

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
