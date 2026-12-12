package com.myworld.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.myworld.core.designsystem.components.PartnerAvatar
import com.myworld.core.designsystem.components.StatePlaceholder
import com.myworld.core.designsystem.theme.CoupleThemePalettes
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.CalendarEvent
import com.myworld.core.model.CalendarOccurrenceHelper
import com.myworld.core.model.LoveClockDateMode
import com.myworld.core.model.LoveClockThemeId
import com.myworld.core.model.MoodExpiryOption
import com.myworld.core.model.MoodPreset
import com.myworld.core.model.MoodStatus
import com.myworld.core.model.VirtualDate
import com.myworld.core.model.VirtualDateStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HomeRoute(
    modifier: Modifier = Modifier,
    onOpenTogether: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val moods by viewModel.moodsState.collectAsStateWithLifecycle()
    val calendarEvents by viewModel.calendarEventsState.collectAsStateWithLifecycle()
    val virtualDates by viewModel.virtualDatesState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val linked = session as? AppSessionState.Linked
    if (linked == null) {
        StatePlaceholder(
            title = "Home Unavailable",
            description = "Link with your partner to unlock your shared Love Clock and Mood Status.",
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    val couple = linked.couple
    val meMember = couple.members.firstOrNull { it.userId == linked.user.id }
    val partnerMember = couple.members.firstOrNull { it.userId != linked.user.id }
    val myName = meMember?.sharedNickname?.takeIf { it.isNotBlank() } ?: linked.user.displayName
    val partnerName = partnerMember?.sharedNickname?.takeIf { it.isNotBlank() }
        ?: partnerMember?.displayName
        ?: "Partner"

    val clockThemeId = LoveClockThemeId.fromWireId(couple.loveClockThemeId)
    val clockPalette = CoupleThemePalettes.loveClockPalette(clockThemeId, isSystemInDarkTheme())

    val lifecycleOwner = LocalLifecycleOwner.current
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Visibility-scoped 1-second timer; pauses automatically when Home leaves foreground.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                nowEpochMs = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }

    val startInstant = remember(couple.relationshipStartAtIso) {
        couple.relationshipStartAtIso?.let { runCatching { Instant.parse(it) }.getOrNull() }
    }
    val displayZone = remember(couple.relationshipTimezone) {
        runCatching { ZoneId.of(couple.relationshipTimezone) }.getOrDefault(ZoneId.systemDefault())
    }
    val elapsed = remember(startInstant, nowEpochMs, displayZone, couple.relationshipDateMode) {
        startInstant?.let {
            LoveClockCalculator.calculate(
                startUtc = it,
                nowUtc = Instant.ofEpochMilli(nowEpochMs),
                displayZone = displayZone,
                mode = couple.relationshipDateMode,
            )
        }
    }

    val myMood = moods.firstOrNull { it.userId == linked.user.id }
    val partnerMood = moods.firstOrNull { it.userId != linked.user.id }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = "My World",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            TextButton(onClick = viewModel::refreshAll, enabled = !uiState.isSyncing) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Sync")
            }
        }

        if (uiState.isSyncing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        uiState.bannerMessage?.let { banner ->
            Text(
                text = banner,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Signature Love Clock Card
        val heartPulse = rememberInfiniteTransition(label = "heart_beat")
        val heartScale by heartPulse.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.18f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "heart_scale",
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = clockPalette.container),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PartnerAvatar(
                            displayName = myName,
                            imageUrl = null,
                            backgroundColor = clockPalette.accent,
                            contentColor = clockPalette.onAccent,
                            size = 52.dp,
                            isActivePulse = true,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = myName,
                            style = MaterialTheme.typography.labelMedium,
                            color = clockPalette.onContainer,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = clockPalette.accent,
                        modifier = Modifier.size((28 * heartScale).dp),
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PartnerAvatar(
                            displayName = partnerName,
                            imageUrl = null,
                            backgroundColor = clockPalette.accent,
                            contentColor = clockPalette.onAccent,
                            size = 52.dp,
                            isActivePulse = true,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = partnerName,
                            style = MaterialTheme.typography.labelMedium,
                            color = clockPalette.onContainer,
                        )
                    }
                }

                if (elapsed != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ClockUnitChip(elapsed.years.toString(), "Years", clockPalette.chipBackground, clockPalette.onContainer, Modifier.weight(1f))
                        ClockUnitChip(elapsed.days.toString(), "Days", clockPalette.chipBackground, clockPalette.onContainer, Modifier.weight(1f))
                        ClockUnitChip(elapsed.hours.toString().padStart(2, '0'), "Hrs", clockPalette.chipBackground, clockPalette.onContainer, Modifier.weight(1f))
                        ClockUnitChip(elapsed.minutes.toString().padStart(2, '0'), "Min", clockPalette.chipBackground, clockPalette.onContainer, Modifier.weight(1f))
                        ClockUnitChip(elapsed.seconds.toString().padStart(2, '0'), "Sec", clockPalette.chipBackground, clockPalette.onContainer, Modifier.weight(1f))
                    }
                } else {
                    Text(
                        text = "Set your relationship start date to start the Love Clock.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = clockPalette.onContainer,
                        textAlign = TextAlign.Center,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Theme: ${clockThemeId.displayName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = clockPalette.onContainer,
                    )
                    OutlinedButton(onClick = viewModel::openClockEditor) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (elapsed == null) "Set Date" else "Customize")
                    }
                }
            }
        }

        // Mood Status Section
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Mood,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Mood Status",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }

        MoodCard(
            ownerLabel = "$partnerName's Mood",
            moodStatus = partnerMood,
            emptyHint = "No active mood shared right now.",
            actionLabel = null,
            onAction = null,
        )

        MoodCard(
            ownerLabel = "Your Mood",
            moodStatus = myMood,
            emptyHint = "Share how you feel right now.",
            actionLabel = if (myMood == null) "Set Mood" else "Update",
            onAction = { viewModel.openMoodEditor(myMood) },
        )

        UpcomingTogetherCard(
            calendarEvents = calendarEvents,
            virtualDates = virtualDates,
            onOpenTogether = onOpenTogether,
        )
    }

    if (uiState.clockEditorOpen) {
        LoveClockEditorDialog(
            uiState = uiState,
            onDateChange = viewModel::onDateInputChanged,
            onTimeChange = viewModel::onTimeInputChanged,
            onModeSelect = viewModel::onDateModeSelected,
            onThemeSelect = viewModel::onClockThemeSelected,
            onSave = viewModel::saveClockSettings,
            onDismiss = viewModel::closeClockEditor,
        )
    }

    if (uiState.moodEditorOpen) {
        MoodEditorDialog(
            uiState = uiState,
            hasExistingMood = myMood != null,
            onMoodSelect = viewModel::onMoodPresetSelected,
            onNoteChange = viewModel::onMoodNoteChanged,
            onExpirySelect = viewModel::onMoodExpirySelected,
            onSave = viewModel::saveMood,
            onClear = viewModel::clearMyMood,
            onDismiss = viewModel::closeMoodEditor,
        )
    }
}

@Composable
private fun ClockUnitChip(
    value: String,
    label: String,
    backgroundColor: androidx.compose.ui.graphics.Color,
    textColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(backgroundColor)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = textColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
        )
    }
}

@Composable
private fun MoodCard(
    ownerLabel: String,
    moodStatus: MoodStatus?,
    emptyHint: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = ownerLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (moodStatus != null) {
                    Text(
                        text = "${moodStatus.mood.emoji} ${moodStatus.mood.label}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    moodStatus.optionalText?.let { note ->
                        Text(text = note, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    Text(
                        text = emptyHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (actionLabel != null && onAction != null) {
                OutlinedButton(onClick = onAction) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LoveClockEditorDialog(
    uiState: HomeUiState,
    onDateChange: (String) -> Unit,
    onTimeChange: (String) -> Unit,
    onModeSelect: (LoveClockDateMode) -> Unit,
    onThemeSelect: (LoveClockThemeId) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Love Clock Settings") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = uiState.dateInput,
                    onValueChange = onDateChange,
                    label = { Text("Start Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = uiState.selectedDateMode == LoveClockDateMode.DATE_ONLY,
                        onClick = { onModeSelect(LoveClockDateMode.DATE_ONLY) },
                        label = { Text("Date Only") },
                    )
                    FilterChip(
                        selected = uiState.selectedDateMode == LoveClockDateMode.EXACT_INSTANT,
                        onClick = { onModeSelect(LoveClockDateMode.EXACT_INSTANT) },
                        label = { Text("Exact Time") },
                    )
                }
                if (uiState.selectedDateMode == LoveClockDateMode.EXACT_INSTANT) {
                    OutlinedTextField(
                        value = uiState.timeInput,
                        onValueChange = onTimeChange,
                        label = { Text("Time (HH:MM 24h)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text("Love Clock Theme", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LoveClockThemeId.entries.forEach { theme ->
                        FilterChip(
                            selected = uiState.selectedClockTheme == theme,
                            onClick = { onThemeSelect(theme) },
                            label = { Text(theme.displayName) },
                        )
                    }
                }
                uiState.errorMessage?.let { err ->
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = onSave, enabled = !uiState.isSyncing) {
                Text("Save & Sync")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoodEditorDialog(
    uiState: HomeUiState,
    hasExistingMood: Boolean,
    onMoodSelect: (MoodPreset) -> Unit,
    onNoteChange: (String) -> Unit,
    onExpirySelect: (MoodExpiryOption) -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Your Mood") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MoodPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = uiState.selectedMood == preset,
                            onClick = { onMoodSelect(preset) },
                            label = { Text("${preset.emoji} ${preset.label}") },
                        )
                    }
                }
                OutlinedTextField(
                    value = uiState.moodNoteInput,
                    onValueChange = onNoteChange,
                    label = { Text("Optional note (max 160 chars)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Expires", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MoodExpiryOption.entries.forEach { option ->
                        FilterChip(
                            selected = uiState.selectedMoodExpiry == option,
                            onClick = { onExpirySelect(option) },
                            label = { Text(option.label) },
                        )
                    }
                }
                uiState.errorMessage?.let { err ->
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = onSave, enabled = !uiState.isSyncing) {
                Text("Share Mood")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasExistingMood) {
                    TextButton(onClick = onClear, enabled = !uiState.isSyncing) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun UpcomingTogetherCard(
    calendarEvents: List<CalendarEvent>,
    virtualDates: List<VirtualDate>,
    onOpenTogether: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)

    val nearestEvent = remember(calendarEvents, today, zone) {
        calendarEvents
            .mapNotNull { evt ->
                val days = CalendarOccurrenceHelper.daysUntilNext(evt, today, zone) ?: return@mapNotNull null
                val nextDate = CalendarOccurrenceHelper.nextOccurrenceDate(evt, today, zone) ?: return@mapNotNull null
                Triple(evt, days, nextDate)
            }
            .minByOrNull { it.second }
    }

    val nextPlannedDate = remember(virtualDates) {
        virtualDates
            .filter { it.status == VirtualDateStatus.PLANNED || it.status == VirtualDateStatus.ACTIVE }
            .minByOrNull { it.scheduledAtIso }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Upcoming Together",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(onClick = onOpenTogether) {
                    Text("Open Together")
                }
            }

            if (nearestEvent != null) {
                val (evt, days, nextDate) = nearestEvent
                val countdown = when (days) {
                    0L -> "Today!"
                    1L -> "Tomorrow"
                    else -> "In $days days"
                }
                Text(
                    text = "${evt.title} — $countdown",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "${nextDate.format(DateTimeFormatter.ISO_LOCAL_DATE)} • ${evt.recurrenceRule.displayLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = "No upcoming Love Calendar milestones yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (nextPlannedDate != null) {
                val dateInstant = runCatching { Instant.parse(nextPlannedDate.scheduledAtIso) }.getOrNull()
                val formattedDate = dateInstant?.atZone(zone)?.format(DateTimeFormatter.ofPattern("MMM d, HH:mm")) ?: nextPlannedDate.scheduledAtIso
                Text(
                    text = "Next Virtual Date: ${nextPlannedDate.title} ($formattedDate)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
