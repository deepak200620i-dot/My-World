package com.myworld.feature.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.CalendarEvent
import com.myworld.core.model.CalendarOccurrenceHelper
import com.myworld.core.model.LoveClockDateMode
import com.myworld.core.model.LoveClockThemeId
import com.myworld.core.model.MoodExpiryOption
import com.myworld.core.model.MoodPreset
import com.myworld.core.model.MoodStatus
import com.myworld.core.model.UpdateCoupleSettingsInput
import com.myworld.core.model.VirtualDate
import com.myworld.core.model.VirtualDateStatus
import com.myworld.core.network.ApiException
import com.myworld.core.network.MoodRepository
import com.myworld.core.network.SessionRepository
import com.myworld.core.network.TogetherRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

@Immutable
data class HomeUiState(
    val isSyncing: Boolean = false,
    val bannerMessage: String? = null,
    val errorMessage: String? = null,
    val clockEditorOpen: Boolean = false,
    val moodEditorOpen: Boolean = false,
    val dateInput: String = "",
    val timeInput: String = "00:00",
    val selectedDateMode: LoveClockDateMode = LoveClockDateMode.DATE_ONLY,
    val selectedClockTheme: LoveClockThemeId = LoveClockThemeId.PASTEL_DREAM,
    val selectedMood: MoodPreset = MoodPreset.HAPPY,
    val moodNoteInput: String = "",
    val selectedMoodExpiry: MoodExpiryOption = MoodExpiryOption.HOURS_8,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val moodRepository: MoodRepository,
    private val togetherRepository: TogetherRepository,
) : ViewModel() {

    val sessionState: StateFlow<AppSessionState> = sessionRepository.state

    val moodsState: StateFlow<List<MoodStatus>> = sessionRepository.state
        .flatMapLatest { session ->
            if (session is AppSessionState.Linked) {
                moodRepository.observeActiveMoods(session.couple.id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val calendarEventsState: StateFlow<List<CalendarEvent>> = sessionRepository.state
        .flatMapLatest { session ->
            if (session is AppSessionState.Linked) {
                togetherRepository.observeCalendarEvents(session.couple.id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val virtualDatesState: StateFlow<List<VirtualDate>> = sessionRepository.state
        .flatMapLatest { session ->
            if (session is AppSessionState.Linked) {
                togetherRepository.observeVirtualDates(session.couple.id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        refreshAll()
    }

    fun refreshAll() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null, bannerMessage = null) }
            runCatching {
                sessionRepository.refreshCoupleState()
                moodRepository.refreshMoods(linked.couple.id)
                togetherRepository.refreshAll(linked.couple.id)
            }.onSuccess {
                _uiState.update { it.copy(isSyncing = false) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        bannerMessage = "Showing cached data (${readableError(err)})",
                    )
                }
            }
        }
    }

    fun openClockEditor() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        val couple = linked.couple
        val zone = runCatching { ZoneId.of(couple.relationshipTimezone) }.getOrDefault(ZoneId.systemDefault())
        val existingInstant = couple.relationshipStartAtIso?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val localDateTime = existingInstant?.atZone(zone)?.toLocalDateTime()
        _uiState.update {
            it.copy(
                clockEditorOpen = true,
                errorMessage = null,
                dateInput = localDateTime?.toLocalDate()?.toString() ?: LocalDate.now(zone).toString(),
                timeInput = localDateTime?.toLocalTime()?.toString()?.take(5) ?: "00:00",
                selectedDateMode = couple.relationshipDateMode,
                selectedClockTheme = LoveClockThemeId.fromWireId(couple.loveClockThemeId),
            )
        }
    }

    fun closeClockEditor() {
        _uiState.update { it.copy(clockEditorOpen = false, errorMessage = null) }
    }

    fun onDateInputChanged(value: String) {
        _uiState.update { it.copy(dateInput = value.take(10), errorMessage = null) }
    }

    fun onTimeInputChanged(value: String) {
        _uiState.update { it.copy(timeInput = value.take(5), errorMessage = null) }
    }

    fun onDateModeSelected(mode: LoveClockDateMode) {
        _uiState.update { it.copy(selectedDateMode = mode) }
    }

    fun onClockThemeSelected(theme: LoveClockThemeId) {
        _uiState.update { it.copy(selectedClockTheme = theme) }
    }

    fun saveClockSettings() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        val state = _uiState.value
        val zone = ZoneId.systemDefault()
        val parsedDate = runCatching { LocalDate.parse(state.dateInput.trim()) }.getOrNull()
        if (parsedDate == null) {
            _uiState.update { it.copy(errorMessage = "Enter date as YYYY-MM-DD (for example 2024-02-14)") }
            return
        }
        val parsedTime = if (state.selectedDateMode == LoveClockDateMode.EXACT_INSTANT) {
            runCatching { LocalTime.parse(state.timeInput.trim()) }.getOrNull() ?: run {
                _uiState.update { it.copy(errorMessage = "Enter time as HH:MM (24-hour, e.g. 19:30)") }
                return
            }
        } else {
            LocalTime.MIDNIGHT
        }
        val instantIso = LocalDateTime.of(parsedDate, parsedTime).atZone(zone).toInstant().toString()

        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            runCatching {
                sessionRepository.updateCoupleSettings(
                    coupleId = linked.couple.id,
                    input = UpdateCoupleSettingsInput(
                        expectedVersion = linked.couple.version,
                        relationshipStartAtIso = instantIso,
                        relationshipDateMode = state.selectedDateMode,
                        relationshipTimezone = zone.id,
                        loveClockThemeId = state.selectedClockTheme,
                    ),
                )
            }.onSuccess {
                _uiState.update { it.copy(isSyncing = false, clockEditorOpen = false) }
            }.onFailure { err ->
                _uiState.update { it.copy(isSyncing = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun openMoodEditor(currentMood: MoodStatus?) {
        _uiState.update {
            it.copy(
                moodEditorOpen = true,
                errorMessage = null,
                selectedMood = currentMood?.mood ?: MoodPreset.HAPPY,
                moodNoteInput = currentMood?.optionalText.orEmpty(),
            )
        }
    }

    fun closeMoodEditor() {
        _uiState.update { it.copy(moodEditorOpen = false, errorMessage = null) }
    }

    fun onMoodPresetSelected(preset: MoodPreset) {
        _uiState.update { it.copy(selectedMood = preset) }
    }

    fun onMoodNoteChanged(value: String) {
        _uiState.update { it.copy(moodNoteInput = value.take(160)) }
    }

    fun onMoodExpirySelected(expiry: MoodExpiryOption) {
        _uiState.update { it.copy(selectedMoodExpiry = expiry) }
    }

    fun saveMood() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            runCatching {
                moodRepository.setMood(
                    coupleId = linked.couple.id,
                    mood = state.selectedMood,
                    optionalText = state.moodNoteInput.trim().takeIf { it.isNotEmpty() },
                    expiry = state.selectedMoodExpiry,
                )
            }.onSuccess {
                _uiState.update { it.copy(isSyncing = false, moodEditorOpen = false) }
            }.onFailure { err ->
                _uiState.update { it.copy(isSyncing = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun clearMyMood() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            runCatching {
                moodRepository.clearMood(linked.couple.id, linked.user.id)
            }.onSuccess {
                _uiState.update { it.copy(isSyncing = false, moodEditorOpen = false) }
            }.onFailure { err ->
                _uiState.update { it.copy(isSyncing = false, errorMessage = readableError(err)) }
            }
        }
    }

    private fun readableError(err: Throwable): String = when (err) {
        is ApiException -> err.message
        else -> err.message ?: "Offline or unable to sync right now."
    }
}
