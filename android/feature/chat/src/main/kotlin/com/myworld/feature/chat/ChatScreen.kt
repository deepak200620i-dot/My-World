package com.myworld.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myworld.core.designsystem.components.PartnerAvatar
import com.myworld.core.designsystem.components.StatePlaceholder
import com.myworld.core.designsystem.theme.CoupleThemePalettes
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.SharedChatThemeId

@Composable
fun ChatRoute(
    modifier: Modifier = Modifier,
    viewModel: ChatCustomizationViewModel = hiltViewModel(),
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val linked = session as? AppSessionState.Linked
    if (linked == null) {
        StatePlaceholder(
            title = "Private Couple Chat",
            description = "Link with your partner to customize your shared chat space.",
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    val partner = linked.couple.members.firstOrNull { it.userId != linked.user.id }
    val partnerLabel = partner?.sharedNickname?.takeIf { it.isNotBlank() }
        ?: partner?.displayName
        ?: "Partner"
    val themeId = SharedChatThemeId.fromWireId(linked.couple.sharedThemeId)
    val palette = CoupleThemePalettes.chatPalette(themeId, isSystemInDarkTheme())

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.chatBackground),
    ) {
        // Shared Chat Header
        Surface(color = palette.headerContainer) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PartnerAvatar(
                        displayName = partnerLabel,
                        imageUrl = null,
                        backgroundColor = palette.sentBubble,
                        contentColor = palette.onSentBubble,
                        size = 40.dp,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = partnerLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.onHeader,
                        )
                        Text(
                            text = "Theme: ${themeId.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onHeader,
                        )
                    }
                }
                Row {
                    TextButton(onClick = viewModel::openNicknameDialog) {
                        Text("Nicknames", color = palette.onHeader)
                    }
                    TextButton(onClick = viewModel::openThemePicker) {
                        Text("Theme", color = palette.onHeader)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            uiState.statusMessage?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            uiState.errorMessage?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            // Live synchronized theme preview bubbles (M3 wires durable outbox & timeline)
            Box(
                modifier = Modifier
                    .align(Alignment.Start)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.receivedBubble)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    text = "Hey $partnerLabel, our shared chat theme syncs to both phones!",
                    color = palette.onReceivedBubble,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.End)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.sentBubble)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    text = "Full durable text messaging, receipts & FCM arrive in Milestone 3.",
                    color = palette.onSentBubble,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }

    if (uiState.themePickerOpen) {
        ChatThemePickerDialog(
            currentTheme = themeId,
            isBusy = uiState.isBusy,
            errorMessage = uiState.errorMessage,
            onSelect = viewModel::selectChatTheme,
            onDismiss = viewModel::closeThemePicker,
        )
    }

    if (uiState.nicknameDialogOpen) {
        NicknameEditorDialog(
            uiState = uiState,
            partnerDisplayName = partner?.displayName ?: "Partner",
            onMyChange = viewModel::onMyNicknameChanged,
            onPartnerChange = viewModel::onPartnerNicknameChanged,
            onSave = viewModel::saveNicknames,
            onDismiss = viewModel::closeNicknameDialog,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatThemePickerDialog(
    currentTheme: SharedChatThemeId,
    isBusy: Boolean,
    errorMessage: String?,
    onSelect: (SharedChatThemeId) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Shared Chat Theme") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Changing the chat theme updates both partners' devices.",
                    style = MaterialTheme.typography.bodySmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SharedChatThemeId.entries.forEach { theme ->
                        FilterChip(
                            selected = theme == currentTheme,
                            enabled = !isBusy,
                            onClick = { onSelect(theme) },
                            label = { Text(theme.displayName) },
                        )
                    }
                }
                errorMessage?.let { err ->
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun NicknameEditorDialog(
    uiState: ChatCustomizationUiState,
    partnerDisplayName: String,
    onMyChange: (String) -> Unit,
    onPartnerChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Shared Couple Nicknames") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = uiState.myNicknameInput,
                    onValueChange = onMyChange,
                    label = { Text("Your shared nickname") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = uiState.partnerNicknameInput,
                    onValueChange = onPartnerChange,
                    label = { Text("$partnerDisplayName's shared nickname") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                uiState.errorMessage?.let { err ->
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = onSave, enabled = !uiState.isBusy) {
                Text("Save & Sync")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
