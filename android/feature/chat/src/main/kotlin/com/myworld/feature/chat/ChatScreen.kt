package com.myworld.feature.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.myworld.core.designsystem.components.PartnerAvatar
import com.myworld.core.designsystem.components.StatePlaceholder
import com.myworld.core.designsystem.theme.CoupleThemePalettes
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.ChatMessage
import com.myworld.core.model.DeleteMessageScope
import com.myworld.core.model.MessageSyncState
import com.myworld.core.model.SharedChatThemeId
import com.myworld.core.network.WsConnectionState

@Composable
fun ChatRoute(
    modifier: Modifier = Modifier,
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val wsState by viewModel.wsState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val messages = viewModel.pagedMessages.collectAsLazyPagingItems()
    val clipboard = LocalClipboardManager.current

    val linked = session as? AppSessionState.Linked
    if (linked == null) {
        StatePlaceholder(
            title = "Private Couple Chat",
            description = "Link with your partner to message privately.",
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

    // Trigger read acknowledgements when unread incoming items are loaded in the visible timeline.
    val visibleCount = messages.itemCount
    LaunchedEffect(visibleCount) {
        val unreadIncomingIds = (0 until minOf(visibleCount, 20)).mapNotNull { index ->
            val item = messages.peek(index) ?: return@mapNotNull null
            if (!item.isMine && item.source.readAtEpochMs == null && item.source.serverMessageId != null) {
                item.source.serverMessageId
            } else {
                null
            }
        }
        if (unreadIncomingIds.isNotEmpty()) {
            viewModel.markVisibleRead(unreadIncomingIds)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.chatBackground),
    ) {
        Surface(color = palette.headerContainer) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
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
                        val subtitle = when {
                            uiState.partnerTyping -> "typing..."
                            wsState == WsConnectionState.CONNECTED -> "Live • ${themeId.displayName}"
                            wsState == WsConnectionState.CONNECTING -> "Connecting..."
                            else -> "Offline/Syncing • ${themeId.displayName}"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onHeader,
                        )
                    }
                }
                Row {
                    TextButton(onClick = viewModel::openNicknameDialog) {
                        Text("Names", color = palette.onHeader)
                    }
                    TextButton(onClick = viewModel::openThemePicker) {
                        Text("Theme", color = palette.onHeader)
                    }
                }
            }
        }

        uiState.errorMessage?.let { err ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = viewModel::syncNow) { Text("Sync") }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.itemCount == 0) {
                StatePlaceholder(
                    title = "Say hello to $partnerLabel",
                    description = "Messages are queued offline if your connection drops and delivered reliably when back online.",
                    actionLabel = "Sync History",
                    onAction = viewModel::syncNow,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    reverseLayout = true,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        count = messages.itemCount,
                        key = messages.itemKey { it.clientMessageId },
                    ) { index ->
                        val item = messages[index]
                        if (item != null) {
                            MessageBubbleRow(
                                item = item,
                                palette = palette,
                                onLongClick = { viewModel.openMessageActions(item.source) },
                                onRetry = { viewModel.retryMessage(item.clientMessageId) },
                            )
                        }
                    }

                    if (uiState.hasMoreHistory) {
                        item(key = "load_older_header") {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(
                                    onClick = viewModel::loadOlderHistory,
                                    enabled = !uiState.isLoadingOlder,
                                ) {
                                    Text(if (uiState.isLoadingOlder) "Loading..." else "Load older messages")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Reply Preview Banner
        uiState.replyTarget?.let { reply ->
            Surface(color = palette.headerContainer) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Replying to: ${reply.body.orEmpty().take(60)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onHeader,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { viewModel.setReplyTarget(null) }) {
                        Text("Cancel", color = palette.onHeader)
                    }
                }
            }
        }

        // Composer Row
        Surface(tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = uiState.draftText,
                    onValueChange = viewModel::onDraftChanged,
                    placeholder = { Text("Write a message...") },
                    maxLines = 4,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = viewModel::sendDraft,
                    enabled = uiState.draftText.isNotBlank(),
                ) {
                    Text("Send")
                }
            }
        }
    }

    uiState.selectedMessage?.let { msg ->
        MessageActionsDialog(
            message = msg,
            isMine = msg.senderId == linked.user.id,
            onReply = { viewModel.setReplyTarget(msg) },
            onCopy = {
                msg.body?.let { clipboard.setText(AnnotatedString(it)) }
                viewModel.closeMessageActions()
            },
            onDeleteForSelf = { viewModel.deleteMessage(msg, DeleteMessageScope.SELF) },
            onDeleteForEveryone = { viewModel.deleteMessage(msg, DeleteMessageScope.EVERYONE) },
            onDismiss = viewModel::closeMessageActions,
        )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleRow(
    item: ChatMessageUiItem,
    palette: com.myworld.core.designsystem.theme.ChatThemePalette,
    onLongClick: () -> Unit,
    onRetry: () -> Unit,
) {
    val bgColor = if (item.isMine) palette.sentBubble else palette.receivedBubble
    val fgColor = if (item.isMine) palette.onSentBubble else palette.onReceivedBubble

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (item.isMine) Alignment.End else Alignment.Start,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 290.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(bgColor)
                .combinedClickable(
                    onClick = { if (item.syncState == MessageSyncState.FAILED) onRetry() },
                    onLongClick = onLongClick,
                )
                .padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
            item.replyPreview?.let { preview ->
                Text(
                    text = "↪ $preview",
                    style = MaterialTheme.typography.labelSmall,
                    color = fgColor.copy(alpha = 0.8f),
                )
            }
            Text(
                text = item.displayText,
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = if (item.isDeletedTombstone) FontStyle.Italic else FontStyle.Normal,
                color = fgColor,
            )
            if (item.isMine && !item.isDeletedTombstone) {
                val badge = when (item.syncState) {
                    MessageSyncState.PENDING, MessageSyncState.SENDING -> "Pending"
                    MessageSyncState.SENT -> "✓ Sent"
                    MessageSyncState.DELIVERED -> "✓✓ Delivered"
                    MessageSyncState.READ -> "✓✓ Read"
                    MessageSyncState.FAILED -> "Failed • Tap to retry"
                    MessageSyncState.DELETED_FOR_EVERYONE -> ""
                }
                if (badge.isNotEmpty()) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = fgColor.copy(alpha = 0.85f),
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageActionsDialog(
    message: ChatMessage,
    isMine: Boolean,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onDeleteForSelf: () -> Unit,
    onDeleteForEveryone: () -> Unit,
    onDismiss: () -> Unit,
) {
    val deleted = message.deletedForEveryoneAtEpochMs != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Message Options") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!deleted && message.serverMessageId != null) {
                    TextButton(onClick = onReply, modifier = Modifier.fillMaxWidth()) { Text("Reply") }
                }
                if (!deleted && !message.body.isNullOrBlank()) {
                    TextButton(onClick = onCopy, modifier = Modifier.fillMaxWidth()) { Text("Copy Text") }
                }
                TextButton(onClick = onDeleteForSelf, modifier = Modifier.fillMaxWidth()) {
                    Text("Delete for me")
                }
                if (isMine && !deleted && message.serverMessageId != null) {
                    TextButton(onClick = onDeleteForEveryone, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Delete for everyone (up to 10m after seen)",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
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
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun NicknameEditorDialog(
    uiState: ChatScreenUiState,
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
            Button(onClick = onSave, enabled = !uiState.isBusy) { Text("Save & Sync") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
