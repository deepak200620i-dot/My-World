package com.myworld.feature.together

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myworld.core.designsystem.components.StatePlaceholder
import com.myworld.core.model.ActivityDeck
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.CalendarEvent
import com.myworld.core.model.CalendarOccurrenceHelper
import com.myworld.core.model.RecurrenceRule
import com.myworld.core.model.VirtualDate
import com.myworld.core.model.VirtualDateActivityType
import com.myworld.core.model.VirtualDateStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun TogetherRoute(
    modifier: Modifier = Modifier,
    onStartAudioCall: () -> Unit = {},
    onStartVideoCall: () -> Unit = {},
    viewModel: TogetherViewModel = hiltViewModel(),
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val events by viewModel.calendarEvents.collectAsStateWithLifecycle()
    val dates by viewModel.virtualDates.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val linked = session as? AppSessionState.Linked
    if (linked == null) {
        StatePlaceholder(
            title = "Together Unavailable",
            description = "Link with your partner to unlock Love Calendar and Virtual Dates.",
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    val activeSession = uiState.activeDateSession
    if (activeSession != null) {
        VirtualDateSessionOverlay(
            date = activeSession,
            decks = uiState.activityBank,
            onToggleChecklist = { itemId -> viewModel.toggleChecklistItem(activeSession, itemId) },
            onCompleteDate = { viewModel.completeVirtualDate(activeSession) },
            onStartAudioCall = onStartAudioCall,
            onStartVideoCall = onStartVideoCall,
            onBack = viewModel::closeDateSessionOverlay,
            modifier = modifier,
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                )
                Text(
                    text = "Together",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            TextButton(onClick = viewModel::refreshAll, enabled = !uiState.isSyncing) {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Sync")
            }
        }

        if (uiState.isSyncing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        uiState.statusBanner?.let { banner ->
            Text(banner, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        uiState.errorMessage?.let { err ->
            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TogetherSection.entries.forEach { sec ->
                FilterChip(
                    selected = uiState.selectedSection == sec,
                    onClick = { viewModel.selectSection(sec) },
                    label = { Text(sec.label) },
                )
            }
        }

        AnimatedContent(targetState = uiState.selectedSection, label = "together_section") { section ->
            when (section) {
                TogetherSection.CALENDAR -> CalendarSection(
                    events = events,
                    onAddEvent = viewModel::openCreateCalendarDialog,
                    onEditEvent = viewModel::openEditCalendarDialog,
                    onDeleteEvent = { evt -> viewModel.deleteCalendarEvent(evt.id) },
                )
                TogetherSection.DATES -> VirtualDatesSection(
                    dates = dates.filter { it.status == VirtualDateStatus.PLANNED || it.status == VirtualDateStatus.ACTIVE },
                    onPlanDate = viewModel::openPlanDateDialog,
                    onStartDate = viewModel::startOrOpenDateSession,
                    onCancelDate = viewModel::cancelVirtualDate,
                )
                TogetherSection.HISTORY -> DateHistorySection(
                    dates = dates.filter { it.status == VirtualDateStatus.COMPLETED || it.status == VirtualDateStatus.CANCELLED },
                    onDeleteDate = { d -> viewModel.deleteVirtualDate(d.id) },
                )
            }
        }
    }

    if (uiState.calendarDialogOpen) {
        CalendarEventDialog(
            uiState = uiState,
            onTitleChanged = viewModel::onCalTitleChanged,
            onDescriptionChanged = viewModel::onCalDescriptionChanged,
            onAllDayChanged = viewModel::onCalAllDayChanged,
            onDateChanged = viewModel::onCalDateChanged,
            onTimeChanged = viewModel::onCalTimeChanged,
            onRecurrenceChanged = viewModel::onCalRecurrenceChanged,
            onReminderChanged = viewModel::onCalReminderChanged,
            onSave = viewModel::saveCalendarEvent,
            onDismiss = viewModel::closeCalendarDialog,
        )
    }

    if (uiState.dateDialogOpen) {
        PlanVirtualDateDialog(
            uiState = uiState,
            onTitleChanged = viewModel::onDateTitleChanged,
            onDescriptionChanged = viewModel::onDateDescriptionChanged,
            onDateChanged = viewModel::onDateDateChanged,
            onTimeChanged = viewModel::onDateTimeChanged,
            onActivityTypeSelected = viewModel::onDateActivityTypeSelected,
            onChecklistChanged = viewModel::onDateChecklistRawChanged,
            onSave = viewModel::createVirtualDate,
            onDismiss = viewModel::closePlanDateDialog,
        )
    }
}

@Composable
private fun CalendarSection(
    events: List<CalendarEvent>,
    onAddEvent: () -> Unit,
    onEditEvent: (CalendarEvent) -> Unit,
    onDeleteEvent: (CalendarEvent) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = onAddEvent, modifier = Modifier.fillMaxWidth()) {
            Text("Add Milestone or Event")
        }

        if (events.isEmpty()) {
            StatePlaceholder(
                title = "No Milestones Yet",
                description = "Add anniversaries, birthdays, first-meet dates, or upcoming plans.",
                modifier = Modifier.fillMaxSize(),
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(events, key = { it.id }) { event ->
                val daysUntil = CalendarOccurrenceHelper.daysUntilNext(event, today, zone)
                val nextDate = CalendarOccurrenceHelper.nextOccurrenceDate(event, today, zone)
                val timeLabel = if (event.allDay) {
                    "All-day (${event.localDate ?: ""})"
                } else {
                    val instant = event.startAtIso?.let { runCatching { Instant.parse(it) }.getOrNull() }
                    instant?.atZone(zone)?.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) ?: event.startAtIso.orEmpty()
                }
                val countdownLabel = when (daysUntil) {
                    null -> "Past"
                    0L -> "Today!"
                    1L -> "Tomorrow"
                    else -> "In $daysUntil d"
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = event.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    text = countdownLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Text(
                            text = buildString {
                                append(timeLabel)
                                append(" • ")
                                append(event.recurrenceRule.displayLabel)
                                if (nextDate != null && event.recurrenceRule != RecurrenceRule.NONE) {
                                    append(" (Next: $nextDate)")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        event.description?.let { desc ->
                            Text(desc, style = MaterialTheme.typography.bodyMedium)
                        }

                        event.reminderMinutesBefore?.let { mins ->
                            Text(
                                text = "Reminder: ${formatReminderMinutes(mins)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onEditEvent(event) }) {
                                Text("Edit")
                            }
                            TextButton(onClick = { onDeleteEvent(event) }) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VirtualDatesSection(
    dates: List<VirtualDate>,
    onPlanDate: () -> Unit,
    onStartDate: (VirtualDate) -> Unit,
    onCancelDate: (VirtualDate) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = onPlanDate, modifier = Modifier.fillMaxWidth()) {
            Text("Plan Virtual Date")
        }

        if (dates.isEmpty()) {
            StatePlaceholder(
                title = "No Planned Virtual Dates",
                description = "Schedule intentional shared time — prompts, quizzes, sketch sessions, or calls.",
                modifier = Modifier.fillMaxSize(),
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(dates, key = { it.id }) { date ->
                val schedFormatted = runCatching { Instant.parse(date.scheduledAtIso).atZone(zone) }
                    .getOrNull()
                    ?.format(DateTimeFormatter.ofPattern("EEE, MMM d • HH:mm"))
                    ?: date.scheduledAtIso

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = date.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = date.status.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (date.status == VirtualDateStatus.ACTIVE) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Text(
                            text = "${date.activityType.displayName} • $schedFormatted",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        date.description?.let { desc ->
                            Text(desc, style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onStartDate(date) }) {
                                Text(if (date.status == VirtualDateStatus.ACTIVE) "Resume Date" else "Start Date")
                            }
                            OutlinedButton(onClick = { onCancelDate(date) }) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DateHistorySection(
    dates: List<VirtualDate>,
    onDeleteDate: (VirtualDate) -> Unit,
) {
    if (dates.isEmpty()) {
        StatePlaceholder(
            title = "No Completed Dates Yet",
            description = "Finished and cancelled Virtual Dates appear here as your shared log.",
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(dates, key = { it.id }) { date ->
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(date.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(date.status.name, style = MaterialTheme.typography.labelMedium)
                    }
                    Text(
                        text = date.activityType.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { onDeleteDate(date) }) {
                        Text("Remove from Log", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun VirtualDateSessionOverlay(
    date: VirtualDate,
    decks: List<ActivityDeck>,
    onToggleChecklist: (String) -> Unit,
    onCompleteDate: () -> Unit,
    onStartAudioCall: () -> Unit,
    onStartVideoCall: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val matchingDeck = remember(decks, date.activityType) {
        decks.firstOrNull { it.activityType == date.activityType }
    }
    var cardIndex by remember(date.id) { mutableIntStateOf(0) }
    var selectedQuizOption by remember(date.id, cardIndex) { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("← Back") }
            Text(
                text = "Active Date",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            TextButton(onClick = onCompleteDate) { Text("Finish Date") }
        }

        Text(
            text = date.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = date.activityType.displayName,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        when (date.activityType) {
            VirtualDateActivityType.DRAWING_TOGETHER -> {
                val strokes = remember(date.id) { mutableStateListOf<List<Offset>>() }
                var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
                val inkColor = MaterialTheme.colorScheme.primary

                Text(
                    text = matchingDeck?.items?.getOrNull(cardIndex % (matchingDeck.items.size.coerceAtLeast(1)))?.prompt
                        ?: "Sketch something together below!",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { start -> activeStroke = listOf(start) },
                                onDrag = { change, _ ->
                                    change.consume()
                                    activeStroke = activeStroke + change.position
                                },
                                onDragEnd = {
                                    if (activeStroke.isNotEmpty()) {
                                        strokes.add(activeStroke)
                                        activeStroke = emptyList()
                                    }
                                },
                            )
                        },
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        (strokes + listOf(activeStroke)).forEach { pts ->
                            for (i in 0 until pts.size - 1) {
                                drawLine(
                                    color = inkColor,
                                    start = pts[i],
                                    end = pts[i + 1],
                                    strokeWidth = 8f,
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { strokes.clear() }) { Text("Clear Canvas") }
                    if (matchingDeck != null && matchingDeck.items.isNotEmpty()) {
                        OutlinedButton(onClick = { cardIndex = (cardIndex + 1) % matchingDeck.items.size }) {
                            Text("Next Sketch Prompt")
                        }
                    }
                }
            }

            VirtualDateActivityType.DATE_CHECKLIST -> {
                val itemsList = date.checklistItems
                if (itemsList.isEmpty()) {
                    Text("No checklist items attached to this date.")
                } else {
                    itemsList.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleChecklist(item.id) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = item.checked,
                                onCheckedChange = { onToggleChecklist(item.id) },
                            )
                            Text(text = item.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }

            else -> {
                val itemsList = matchingDeck?.items.orEmpty()
                if (itemsList.isNotEmpty()) {
                    val prompt = itemsList[cardIndex % itemsList.size]
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Card ${cardIndex + 1} of ${itemsList.size}",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text(
                                text = prompt.prompt,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            prompt.followUp?.let { hint ->
                                Text(
                                    text = hint,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            prompt.options.forEach { opt ->
                                val picked = selectedQuizOption == opt
                                OutlinedButton(
                                    onClick = { selectedQuizOption = opt },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (picked) "✓ $opt" else opt)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { cardIndex = if (cardIndex == 0) itemsList.lastIndex else cardIndex - 1 },
                        ) {
                            Text("Previous")
                        }
                        Button(
                            onClick = { cardIndex = (cardIndex + 1) % itemsList.size },
                        ) {
                            Text("Next Card")
                        }
                    }
                } else {
                    Text(date.description ?: "Enjoy your intentional date time together!")
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Explicit user-controlled call launch (never auto-turns on mic or camera!)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Optional Voice or Video Call",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Microphone and camera stay off until you explicitly tap a call button below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onStartAudioCall) { Text("Start Voice Call") }
                    Button(onClick = onStartVideoCall) { Text("Start Video Call") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarEventDialog(
    uiState: TogetherUiState,
    onTitleChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onAllDayChanged: (Boolean) -> Unit,
    onDateChanged: (String) -> Unit,
    onTimeChanged: (String) -> Unit,
    onRecurrenceChanged: (RecurrenceRule) -> Unit,
    onReminderChanged: (Int?) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (uiState.editingEvent == null) "New Love Calendar Event" else "Edit Event") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = uiState.calTitle,
                    onValueChange = onTitleChanged,
                    label = { Text("Title") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = uiState.calDescription,
                    onValueChange = onDescriptionChanged,
                    label = { Text("Description (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("All-Day Milestone", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Pins the exact calendar date across timezones",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = uiState.calAllDay, onCheckedChange = onAllDayChanged)
                }
                OutlinedTextField(
                    value = uiState.calDateInput,
                    onValueChange = onDateChanged,
                    label = { Text("Date (YYYY-MM-DD)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!uiState.calAllDay) {
                    OutlinedTextField(
                        value = uiState.calTimeInput,
                        onValueChange = onTimeChanged,
                        label = { Text("Time (HH:mm 24h)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text("Recurrence", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RecurrenceRule.entries.forEach { rule ->
                        FilterChip(
                            selected = uiState.calRecurrence == rule,
                            onClick = { onRecurrenceChanged(rule) },
                            label = { Text(rule.displayLabel) },
                        )
                    }
                }
                Text("Reminder", style = MaterialTheme.typography.labelLarge)
                val options: List<Pair<Int?, String>> = listOf(
                    null to "Off",
                    15 to "15m",
                    60 to "1h",
                    1440 to "1d",
                    10080 to "1w",
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { (mins, label) ->
                        FilterChip(
                            selected = uiState.calReminderMinutes == mins,
                            onClick = { onReminderChanged(mins) },
                            label = { Text(label) },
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
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanVirtualDateDialog(
    uiState: TogetherUiState,
    onTitleChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onDateChanged: (String) -> Unit,
    onTimeChanged: (String) -> Unit,
    onActivityTypeSelected: (VirtualDateActivityType) -> Unit,
    onChecklistChanged: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Plan a Virtual Date") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = uiState.dateTitle,
                    onValueChange = onTitleChanged,
                    label = { Text("Date Title") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = uiState.dateDateInput,
                    onValueChange = onDateChanged,
                    label = { Text("Date (YYYY-MM-DD)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = uiState.dateTimeInput,
                    onValueChange = onTimeChanged,
                    label = { Text("Time (HH:mm 24h)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Activity", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VirtualDateActivityType.entries.forEach { type ->
                        FilterChip(
                            selected = uiState.dateActivityType == type,
                            onClick = { onActivityTypeSelected(type) },
                            label = { Text(type.displayName) },
                        )
                    }
                }
                OutlinedTextField(
                    value = uiState.dateDescription,
                    onValueChange = onDescriptionChanged,
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (uiState.dateActivityType == VirtualDateActivityType.DATE_CHECKLIST) {
                    OutlinedTextField(
                        value = uiState.dateChecklistRaw,
                        onValueChange = onChecklistChanged,
                        label = { Text("Checklist items (one per line)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                uiState.errorMessage?.let { err ->
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = onSave, enabled = !uiState.isSyncing) {
                Text("Schedule Date")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun formatReminderMinutes(minutes: Int): String = when {
    minutes == 0 -> "At start time"
    minutes < 60 -> "$minutes minutes before"
    minutes < 1440 -> "${minutes / 60} hour(s) before"
    else -> "${minutes / 1440} day(s) before"
}
