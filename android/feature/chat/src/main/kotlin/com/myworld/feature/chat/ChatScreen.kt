package com.myworld.feature.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import coil.compose.AsyncImage
import com.myworld.core.designsystem.components.PartnerAvatar
import com.myworld.core.designsystem.components.StatePlaceholder
import com.myworld.core.designsystem.theme.CoupleThemePalettes
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.ChatMessage
import com.myworld.core.model.DeleteMessageScope
import com.myworld.core.model.MessageSyncState
import com.myworld.core.model.MessageType
import com.myworld.core.model.SharedChatThemeId
import com.myworld.core.model.StickerItem
import com.myworld.core.network.WsConnectionState

@Composable
fun ChatRoute(
    modifier: Modifier = Modifier,
    onStartAudioCall: () -> Unit = {},
    onStartVideoCall: () -> Unit = {},
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val wsState by viewModel.wsState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val messages = viewModel.pagedMessages.collectAsLazyPagingItems()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(viewModel::sendPhotoUri) },
    )
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let { viewModel.sendSelectedFileOrVideo(it, isVideo = true) } },
    )
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> uri?.let { viewModel.sendSelectedFileOrVideo(it, isVideo = false) } },
    )
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> if (granted) viewModel.startVoiceRecording() },
    )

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
                        isActivePulse = wsState == WsConnectionState.CONNECTED,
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onStartAudioCall) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = "Voice Call",
                            tint = palette.onHeader,
                        )
                    }
                    IconButton(onClick = onStartVideoCall) {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = "Video Call",
                            tint = palette.onHeader,
                        )
                    }
                    IconButton(onClick = viewModel::openNicknameDialog) {
                        Icon(
                            imageVector = Icons.Rounded.Badge,
                            contentDescription = "Nicknames",
                            tint = palette.onHeader,
                        )
                    }
                    IconButton(onClick = viewModel::openThemePicker) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = "Chat Theme",
                            tint = palette.onHeader,
                        )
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
                    description = "Send messages, photos, voice notes, stickers, or files up to 200 MB.",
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
                            val mediaId = item.source.mediaObjectId
                            if (!item.isDeletedTombstone &&
                                item.source.localMediaUri == null &&
                                mediaId != null &&
                                item.source.type == MessageType.IMAGE
                            ) {
                                LaunchedEffect(mediaId) {
                                    viewModel.ensureMediaUrlResolved(mediaId)
                                }
                            }
                            MessageBubbleRow(
                                item = item,
                                palette = palette,
                                resolvedUrl = mediaId?.let { uiState.resolvedMediaUrls[it] },
                                isPlayingAudio = uiState.playingAudioMessageId == item.clientMessageId,
                                onToggleAudio = { viewModel.toggleVoicePlayback(item.source) },
                                onOpenAttachment = {
                                    val url = item.source.localMediaUri
                                        ?: mediaId?.let { uiState.resolvedMediaUrls[it] }
                                    if (url != null) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        }
                                    } else if (mediaId != null) {
                                        viewModel.ensureMediaUrlResolved(mediaId)
                                    }
                                },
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

        AnimatedVisibility(visible = uiState.attachTrayOpen) {
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    TextButton(onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Rounded.Photo, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Photo")
                    }
                    TextButton(onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }) {
                        Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Video")
                    }
                    TextButton(onClick = {
                        filePicker.launch(arrayOf("application/pdf", "text/plain"))
                    }) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("File")
                    }
                    TextButton(onClick = viewModel::openStickerPicker) {
                        Icon(Icons.Rounded.EmojiEmotions, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stickers")
                    }
                }
            }
        }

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

        Surface(tonalElevation = 2.dp) {
            if (uiState.isRecordingVoice) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Recording voice note • ${formatDurationMs(uiState.recordingElapsedMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = viewModel::cancelVoiceRecording) { Text("Cancel") }
                        Button(onClick = viewModel::stopAndSendVoiceNote) { Text("Send") }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(onClick = viewModel::toggleAttachTray) {
                        Icon(
                            imageVector = if (uiState.attachTrayOpen) Icons.Rounded.Close else Icons.Rounded.Add,
                            contentDescription = "Attachments",
                        )
                    }
                    OutlinedTextField(
                        value = uiState.draftText,
                        onValueChange = viewModel::onDraftChanged,
                        placeholder = { Text("Message...") },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f),
                    )
                    if (uiState.draftText.isBlank()) {
                        FilledTonalIconButton(onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                viewModel.startVoiceRecording()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }) {
                            Icon(imageVector = Icons.Rounded.Mic, contentDescription = "Voice note")
                        }
                    } else {
                        FilledIconButton(onClick = viewModel::sendDraft) {
                            Icon(imageVector = Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message")
                        }
                    }
                }
            }
        }
    }

    if (uiState.stickerPickerOpen) {
        StickerPickerDialog(
            uiState = uiState,
            onQueryChange = viewModel::onStickerQueryChanged,
            onCategorySelect = viewModel::onStickerCategorySelected,
            onSendSticker = viewModel::sendSticker,
            onToggleFavorite = viewModel::toggleFavoriteSticker,
            onDismiss = viewModel::closeStickerPicker,
        )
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
    resolvedUrl: String?,
    isPlayingAudio: Boolean,
    onToggleAudio: () -> Unit,
    onOpenAttachment: () -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item.replyPreview?.let { preview ->
                Text(
                    text = "↪ $preview",
                    style = MaterialTheme.typography.labelSmall,
                    color = fgColor.copy(alpha = 0.8f),
                )
            }

            if (!item.isDeletedTombstone) {
                when (item.source.type) {
                    MessageType.IMAGE -> {
                        val imgSource = item.source.localMediaUri ?: resolvedUrl
                        if (imgSource != null) {
                            AsyncImage(
                                model = imgSource,
                                contentDescription = "Shared photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(200.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                        } else {
                            Text("Loading photo...", color = fgColor, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    MessageType.VOICE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(onClick = onToggleAudio) {
                                Text(if (isPlayingAudio) "Pause" else "Play", color = fgColor)
                            }
                            Text(
                                text = "Voice • ${formatDurationMs(item.source.durationMs ?: 0L)}",
                                color = fgColor,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    MessageType.VIDEO, MessageType.FILE -> {
                        val sizeMb = ((item.source.sizeBytes ?: 0L) / (1024.0 * 1024.0))
                        Text(
                            text = "${item.source.type.name}: ${item.source.fileName ?: "Attachment"} (${String.format("%.1f", sizeMb)} MB)",
                            color = fgColor,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.clickable(onClick = onOpenAttachment),
                        )
                    }

                    MessageType.STICKER -> {
                        Text(
                            text = "✨ ${item.displayText}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = fgColor,
                        )
                    }

                    else -> {
                        Text(
                            text = item.displayText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = fgColor,
                        )
                    }
                }

                val progress = item.source.uploadProgress
                if (progress != null && progress in 0..99 && item.syncState == MessageSyncState.PENDING) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                    )
                }
            } else {
                Text(
                    text = item.displayText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = fgColor,
                )
            }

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StickerPickerDialog(
    uiState: ChatScreenUiState,
    onQueryChange: (String) -> Unit,
    onCategorySelect: (String?) -> Unit,
    onSendSticker: (StickerItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val categories = listOf(
        null to "All",
        ChatViewModel.CATEGORY_FAVORITES to "Favorites",
        "Cute Couples" to "Couples",
        "Hugs" to "Hugs",
        "Kisses" to "Kisses",
        "Missing You" to "Missing",
        "Good Morning" to "Morning",
        "Good Night" to "Night",
        "Funny" to "Funny",
        "Celebrations" to "Celebrate",
        "Playful" to "Playful",
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stickers & GIFs") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = uiState.stickerQuery,
                    onValueChange = onQueryChange,
                    label = { Text("Search stickers") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    categories.forEach { (key, label) ->
                        FilterChip(
                            selected = uiState.selectedStickerCategory == key,
                            onClick = { onCategorySelect(key) },
                            label = { Text(label) },
                        )
                    }
                }
                uiState.stickers.forEach { sticker ->
                    val isFav = sticker.id in uiState.favoriteAssetIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSendSticker(sticker) }
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${sticker.emojiFallback}  ${sticker.label} (${sticker.category})")
                        TextButton(onClick = { onToggleFavorite(sticker.id) }) {
                            Text(if (isFav) "★" else "☆")
                        }
                    }
                }
                if (!uiState.gifProviderConfigured) {
                    Text(
                        text = "External GIF search activates once a licensed GIF API key is configured on the backend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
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
