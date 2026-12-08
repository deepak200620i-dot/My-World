package com.myworld.feature.together

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myworld.core.model.ActivityDeck
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.CalendarEvent
import com.myworld.core.model.ChecklistItem
import com.myworld.core.model.RecurrenceRule
import com.myworld.core.model.VirtualDate
import com.myworld.core.model.VirtualDateActivityType
import com.myworld.core.model.VirtualDateStatus
import com.myworld.core.network.ApiException
import com.myworld.core.network.ChatWebSocketClient
import com.myworld.core.network.CoupleRealtimeEvent
import com.myworld.core.network.SessionRepository
import com.myworld.core.network.TogetherRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

enum class TogetherSection(val label: String) {
    CALENDAR("Love Calendar"),
    DATES("Virtual Dates"),
    HISTORY("Date Log"),
}

@Immutable
data class TogetherUiState(
    val selectedSection: TogetherSection = TogetherSection.CALENDAR,
    val isSyncing: Boolean = false,
    val errorMessage: String? = null,
    val statusBanner: String? = null,
    val activityBank: List<ActivityDeck> = emptyList(),
    val activeDateSession: VirtualDate? = null,
    // Calendar dialog state
    val calendarDialogOpen: Boolean = false,
    val editingEvent: CalendarEvent? = null,
    val calTitle: String = "",
    val calDescription: String = "",
    val calAllDay: Boolean = true,
    val calDateInput: String = LocalDate.now().plusDays(1).toString(),
    val calTimeInput: String = "19:30",
    val calRecurrence: RecurrenceRule = RecurrenceRule.NONE,
    val calReminderMinutes: Int? = 60,
    // Virtual date dialog state
    val dateDialogOpen: Boolean = false,
    val dateTitle: String = "",
    val dateDescription: String = "",
    val dateDateInput: String = LocalDate.now().toString(),
    val dateTimeInput: String = "20:00",
    val dateActivityType: VirtualDateActivityType = VirtualDateActivityType.CONVERSATION_PROMPTS,
    val dateChecklistRaw: String = "",
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TogetherViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val togetherRepository: TogetherRepository,
    private val webSocketClient: ChatWebSocketClient,
) : ViewModel() {

    val sessionState: StateFlow<AppSessionState> = sessionRepository.state

    val calendarEvents: StateFlow<List<CalendarEvent>> = sessionRepository.state
        .flatMapLatest { session ->
            if (session is AppSessionState.Linked) {
                togetherRepository.observeCalendarEvents(session.couple.id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val virtualDates: StateFlow<List<VirtualDate>> = sessionRepository.state
        .flatMapLatest { session ->
            if (session is AppSessionState.Linked) {
                togetherRepository.observeVirtualDates(session.couple.id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(TogetherUiState())
    val uiState: StateFlow<TogetherUiState> = _uiState.asStateFlow()

    init {
        refreshAll()
        loadActivityBank()
        viewModelScope.launch {
            webSocketClient.events.collectLatest { event ->
                if (event is CoupleRealtimeEvent.CalendarChanged || event is CoupleRealtimeEvent.VirtualDateChanged) {
                    val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return@collectLatest
                    runCatching { togetherRepository.refreshAll(linked.couple.id) }
                }
            }
        }
        viewModelScope.launch {
            virtualDates.collectLatest { dates ->
                val activeId = _uiState.value.activeDateSession?.id ?: return@collectLatest
                val updated = dates.firstOrNull { it.id == activeId }
                if (updated != null) {
                    _uiState.update { it.copy(activeDateSession = updated) }
                }
            }
        }
    }

    fun selectSection(section: TogetherSection) {
        _uiState.update { it.copy(selectedSection = section, errorMessage = null) }
    }

    fun refreshAll() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            runCatching {
                togetherRepository.refreshAll(linked.couple.id)
            }.onSuccess {
                _uiState.update { it.copy(isSyncing = false, statusBanner = null) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        statusBanner = "Showing cached data (${readableError(err)})",
                    )
                }
            }
        }
    }

    private fun loadActivityBank() {
        viewModelScope.launch {
            runCatching { togetherRepository.loadActivityBank() }
                .onSuccess { decks ->
                    _uiState.update { it.copy(activityBank = decks) }
                }
        }
    }

    fun openCreateCalendarDialog() {
        _uiState.update {
            it.copy(
                calendarDialogOpen = true,
                editingEvent = null,
                calTitle = "",
                calDescription = "",
                calAllDay = true,
                calDateInput = LocalDate.now().plusDays(1).toString(),
                calTimeInput = "19:30",
                calRecurrence = RecurrenceRule.NONE,
                calReminderMinutes = 60,
                errorMessage = null,
            )
        }
    }

    fun openEditCalendarDialog(event: CalendarEvent) {
        val zone = ZoneId.systemDefault()
        val parsedZoned = event.startAtIso?.let { runCatching { Instant.parse(it).atZone(zone) }.getOrNull() }
        val dateStr = if (event.allDay) {
            event.localDate ?: LocalDate.now(zone).toString()
        } else {
            parsedZoned?.toLocalDate()?.toString() ?: LocalDate.now(zone).toString()
        }
        val timeStr = parsedZoned?.toLocalTime()?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "19:30"
        _uiState.update {
            it.copy(
                calendarDialogOpen = true,
                editingEvent = event,
                calTitle = event.title,
                calDescription = event.description.orEmpty(),
                calAllDay = event.allDay,
                calDateInput = dateStr,
                calTimeInput = timeStr,
                calRecurrence = event.recurrenceRule,
                calReminderMinutes = event.reminderMinutesBefore,
                errorMessage = null,
            )
        }
    }

    fun closeCalendarDialog() {
        _uiState.update { it.copy(calendarDialogOpen = false, editingEvent = null, errorMessage = null) }
    }

    fun onCalTitleChanged(value: String) = _uiState.update { it.copy(calTitle = value.take(120)) }
    fun onCalDescriptionChanged(value: String) = _uiState.update { it.copy(calDescription = value.take(2000)) }
    fun onCalAllDayChanged(allDay: Boolean) = _uiState.update { it.copy(calAllDay = allDay) }
    fun onCalDateChanged(value: String) = _uiState.update { it.copy(calDateInput = value) }
    fun onCalTimeChanged(value: String) = _uiState.update { it.copy(calTimeInput = value) }
    fun onCalRecurrenceChanged(rule: RecurrenceRule) = _uiState.update { it.copy(calRecurrence = rule) }
    fun onCalReminderChanged(minutes: Int?) = _uiState.update { it.copy(calReminderMinutes = minutes) }

    fun saveCalendarEvent() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        val state = _uiState.value
        val title = state.calTitle.trim()
        if (title.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Please enter a title") }
            return
        }
        val parsedDate = runCatching { LocalDate.parse(state.calDateInput.trim()) }.getOrNull()
        if (parsedDate == null) {
            _uiState.update { it.copy(errorMessage = "Use YYYY-MM-DD for date") }
            return
        }

        val startIso: String? = if (!state.calAllDay) {
            val parsedTime = runCatching { LocalTime.parse(state.calTimeInput.trim()) }.getOrNull()
            if (parsedTime == null) {
                _uiState.update { it.copy(errorMessage = "Use HH:mm (24h) for time") }
                return
            }
            LocalDateTime.of(parsedDate, parsedTime).atZone(ZoneId.systemDefault()).toInstant().toString()
        } else {
            null
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            val editing = state.editingEvent
            val result = runCatching {
                if (editing == null) {
                    togetherRepository.createCalendarEvent(
                        coupleId = linked.couple.id,
                        title = title,
                        description = state.calDescription.trim().takeIf { it.isNotEmpty() },
                        allDay = state.calAllDay,
                        localDate = if (state.calAllDay) parsedDate.toString() else null,
                        startAtIso = startIso,
                        endAtIso = null,
                        recurrenceRule = state.calRecurrence,
                        reminderMinutesBefore = state.calReminderMinutes,
                    )
                } else {
                    togetherRepository.updateCalendarEvent(
                        coupleId = linked.couple.id,
                        eventId = editing.id,
                        expectedVersion = editing.version,
                        title = title,
                        description = state.calDescription,
                        allDay = state.calAllDay,
                        localDate = if (state.calAllDay) parsedDate.toString() else null,
                        startAtIso = startIso,
                        endAtIso = null,
                        recurrenceRule = state.calRecurrence,
                        reminderMinutesBefore = state.calReminderMinutes,
                        clearReminder = state.calReminderMinutes == null,
                    )
                }
            }
            result.onSuccess {
                _uiState.update { it.copy(isSyncing = false, calendarDialogOpen = false, editingEvent = null) }
            }.onFailure { err ->
                _uiState.update { it.copy(isSyncing = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun deleteCalendarEvent(eventId: String) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            runCatching { togetherRepository.deleteCalendarEvent(linked.couple.id, eventId) }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = readableError(err)) } }
        }
    }

    fun openPlanDateDialog() {
        _uiState.update {
            it.copy(
                dateDialogOpen = true,
                dateTitle = "",
                dateDescription = "",
                dateDateInput = LocalDate.now().toString(),
                dateTimeInput = "20:00",
                dateActivityType = VirtualDateActivityType.CONVERSATION_PROMPTS,
                dateChecklistRaw = "",
                errorMessage = null,
            )
        }
    }

    fun closePlanDateDialog() {
        _uiState.update { it.copy(dateDialogOpen = false, errorMessage = null) }
    }

    fun onDateTitleChanged(value: String) = _uiState.update { it.copy(dateTitle = value.take(120)) }
    fun onDateDescriptionChanged(value: String) = _uiState.update { it.copy(dateDescription = value.take(2000)) }
    fun onDateDateChanged(value: String) = _uiState.update { it.copy(dateDateInput = value) }
    fun onDateTimeChanged(value: String) = _uiState.update { it.copy(dateTimeInput = value) }
    fun onDateActivityTypeSelected(type: VirtualDateActivityType) = _uiState.update { it.copy(dateActivityType = type) }
    fun onDateChecklistRawChanged(value: String) = _uiState.update { it.copy(dateChecklistRaw = value) }

    fun createVirtualDate() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        val state = _uiState.value
        val title = state.dateTitle.trim()
        if (title.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Please enter a date title") }
            return
        }
        val d = runCatching { LocalDate.parse(state.dateDateInput.trim()) }.getOrNull()
        val t = runCatching { LocalTime.parse(state.dateTimeInput.trim()) }.getOrNull()
        if (d == null || t == null) {
            _uiState.update { it.copy(errorMessage = "Use YYYY-MM-DD and HH:mm for date & time") }
            return
        }
        val scheduledIso = LocalDateTime.of(d, t).atZone(ZoneId.systemDefault()).toInstant().toString()
        val checklist = state.dateChecklistRaw
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { idx, label -> ChecklistItem(id = "ck-${idx + 1}", label = label, checked = false) }
            .takeIf { it.isNotEmpty() }

        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            runCatching {
                togetherRepository.createVirtualDate(
                    coupleId = linked.couple.id,
                    title = title,
                    scheduledAtIso = scheduledIso,
                    activityType = state.dateActivityType,
                    description = state.dateDescription.trim().takeIf { it.isNotEmpty() },
                    checklistItems = checklist,
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(isSyncing = false, dateDialogOpen = false, selectedSection = TogetherSection.DATES)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isSyncing = false, errorMessage = readableError(err)) }
            }
        }
    }

    /**
     * Blueprint §3.10: "Start Date" starts the date activity session WITHOUT auto-enabling camera/mic.
     */
    fun startOrOpenDateSession(date: VirtualDate) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        if (date.status == VirtualDateStatus.ACTIVE) {
            _uiState.update { it.copy(activeDateSession = date) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            runCatching {
                togetherRepository.startVirtualDate(linked.couple.id, date.id)
            }.onSuccess { started ->
                _uiState.update { it.copy(isSyncing = false, activeDateSession = started) }
            }.onFailure { err ->
                _uiState.update { it.copy(isSyncing = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun closeDateSessionOverlay() {
        _uiState.update { it.copy(activeDateSession = null) }
    }

    fun toggleChecklistItem(date: VirtualDate, itemId: String) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        val updatedList = date.checklistItems.map { item ->
            if (item.id == itemId) item.copy(checked = !item.checked) else item
        }
        viewModelScope.launch {
            runCatching {
                togetherRepository.updateVirtualDateChecklist(linked.couple.id, date, updatedList)
            }.onSuccess { saved ->
                _uiState.update { it.copy(activeDateSession = saved) }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = readableError(err)) }
            }
        }
    }

    fun completeVirtualDate(date: VirtualDate) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            runCatching { togetherRepository.completeVirtualDate(linked.couple.id, date.id) }
                .onSuccess {
                    _uiState.update { it.copy(activeDateSession = null, selectedSection = TogetherSection.HISTORY) }
                }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = readableError(err)) } }
        }
    }

    fun cancelVirtualDate(date: VirtualDate) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            runCatching { togetherRepository.cancelVirtualDate(linked.couple.id, date.id) }
                .onSuccess { _uiState.update { it.copy(activeDateSession = null) } }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = readableError(err)) } }
        }
    }

    fun deleteVirtualDate(dateId: String) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            runCatching { togetherRepository.deleteVirtualDate(linked.couple.id, dateId) }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = readableError(err)) } }
        }
    }

    private fun readableError(err: Throwable): String =
        if (err is ApiException) err.message else err.message ?: "Request failed"
}
