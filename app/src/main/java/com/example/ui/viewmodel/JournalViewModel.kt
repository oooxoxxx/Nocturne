package com.example.ui.viewmodel

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.ai.AiHighDemandException
import com.example.ai.AiReviewScope
import com.example.ai.AiUiState
import com.example.ai.EmptyAiResponseException
import com.example.ai.EntryAiReflection
import com.example.ai.JournalAiReview
import com.example.ai.JournalAiService
import com.example.data.firebase.UiState
import com.example.data.model.JournalEntry
import com.example.data.model.JournalMood
import com.example.data.repository.JournalDataSource
import com.example.data.repository.JournalRepository
import com.example.util.DateUtils
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class JournalStats(
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val totalEntries: Int = 0,
    val totalWords: Int = 0,
    val activeDateKeys: Set<String> = emptySet(),
    val moodCounts: Map<JournalMood, Int> = emptyMap()
)

data class JournalActionFeedback(
    @StringRes val messageRes: Int,
    val detail: String? = null,
    val isError: Boolean = false
)

class JournalViewModel(
    private val dataSource: JournalDataSource,
    private val currentUserId: String,
    val isLocalMode: Boolean,
    val userDisplayName: String?,
    val userEmail: String?,
    val userPhotoUrl: String?,
    private val aiService: JournalAiService = JournalAiService()
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedMoodFilter = MutableStateFlow<JournalMood?>(null)
    val selectedMoodFilter: StateFlow<JournalMood?> = _selectedMoodFilter.asStateFlow()

    private val _bookmarkedOnlyFilter = MutableStateFlow(false)
    val bookmarkedOnlyFilter: StateFlow<Boolean> = _bookmarkedOnlyFilter.asStateFlow()

    private val _selectedDayFilter = MutableStateFlow<String?>(null)
    val selectedDayFilter: StateFlow<String?> = _selectedDayFilter.asStateFlow()

    private val _calendarSelectedDateKey = MutableStateFlow(DateUtils.todayKey())
    val calendarSelectedDateKey: StateFlow<String> = _calendarSelectedDateKey.asStateFlow()

    private val _displayedMonth = MutableStateFlow(
        Calendar.getInstance().let { it.get(Calendar.YEAR) to it.get(Calendar.MONTH) }
    )
    val displayedMonth: StateFlow<Pair<Int, Int>> = _displayedMonth.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _actionFeedback = MutableStateFlow<JournalActionFeedback?>(null)
    val actionFeedback: StateFlow<JournalActionFeedback?> = _actionFeedback.asStateFlow()

    private val _aiReviewScope = MutableStateFlow(AiReviewScope.SEVEN_DAYS)
    val aiReviewScope: StateFlow<AiReviewScope> = _aiReviewScope.asStateFlow()

    private val _aiReviewState = MutableStateFlow<AiUiState<JournalAiReview>>(AiUiState.Idle)
    val aiReviewState: StateFlow<AiUiState<JournalAiReview>> = _aiReviewState.asStateFlow()

    private val _entryReflectionState = MutableStateFlow<AiUiState<EntryAiReflection>>(AiUiState.Idle)
    val entryReflectionState: StateFlow<AiUiState<EntryAiReflection>> = _entryReflectionState.asStateFlow()

    val entriesState: StateFlow<UiState<List<JournalEntry>>> = dataSource.observeEntries(currentUserId)
        .map<List<JournalEntry>, UiState<List<JournalEntry>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing entries", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to load your journal entries."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val reminderEnabledState: StateFlow<Boolean> = dataSource.observeReminderEnabled(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing reminder preference", firestoreError ?: error)
            emit(false)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = false
        )

    val filteredEntriesState: StateFlow<UiState<List<JournalEntry>>> = combine(
        entriesState,
        _searchQuery,
        _selectedMoodFilter,
        _bookmarkedOnlyFilter,
        _selectedDayFilter
    ) { state, query, mood, bookmarkedOnly, dayFilter ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> state
            is UiState.Success -> {
                val trimmed = query.trim().lowercase()
                val filtered = state.data.filter { entry ->
                    val matchesQuery = trimmed.isEmpty() ||
                        entry.title.lowercase().contains(trimmed) ||
                        entry.content.lowercase().contains(trimmed) ||
                        entry.tags.any { it.lowercase().contains(trimmed) }
                    val matchesMood = mood == null || entry.resolvedMood() == mood
                    val matchesBookmark = !bookmarkedOnly || entry.bookmarked
                    val matchesDay = dayFilter == null || entry.entryDateKey == dayFilter
                    matchesQuery && matchesMood && matchesBookmark && matchesDay
                }
                UiState.Success(filtered)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    val stats: StateFlow<JournalStats> = entriesState.map { state ->
        val entries = (state as? UiState.Success)?.data ?: emptyList()
        val dateKeys = entries.map { it.entryDateKey }.filter { it.isNotBlank() }.toSet()
        val (currentStreak, longestStreak) = DateUtils.calculateStreaks(dateKeys)
        val totalWords = entries.sumOf { it.wordCount.toInt() }
        val moodCounts = entries.groupingBy { it.resolvedMood() }.eachCount()
        JournalStats(
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            totalEntries = entries.size,
            totalWords = totalWords,
            activeDateKeys = dateKeys,
            moodCounts = moodCounts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = JournalStats()
    )

    fun syncUserProfile(user: FirebaseUser) {
        val repo = dataSource as? JournalRepository ?: return
        viewModelScope.launch {
            repo.ensureUserProfile(user)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectMoodFilter(mood: JournalMood?) {
        _selectedMoodFilter.value = if (_selectedMoodFilter.value == mood) null else mood
    }

    fun toggleBookmarkedOnlyFilter() {
        _bookmarkedOnlyFilter.value = !_bookmarkedOnlyFilter.value
    }

    fun toggleDayFilter(dateKey: String) {
        _selectedDayFilter.value = if (_selectedDayFilter.value == dateKey) null else dateKey
    }

    fun clearAllFilters() {
        _searchQuery.value = ""
        _selectedMoodFilter.value = null
        _bookmarkedOnlyFilter.value = false
        _selectedDayFilter.value = null
    }

    fun selectCalendarDate(dateKey: String) {
        _calendarSelectedDateKey.value = dateKey
    }

    fun shiftMonth(delta: Int) {
        val (year, month) = _displayedMonth.value
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, delta)
        }
        _displayedMonth.value = cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    }

    fun findEntryById(entryId: String): JournalEntry? {
        val entries = (entriesState.value as? UiState.Success)?.data ?: return null
        return entries.firstOrNull { it.id == entryId }
    }

    fun saveEntry(
        entryId: String?,
        title: String,
        content: String,
        mood: JournalMood,
        tags: List<String>,
        bookmarked: Boolean,
        promptText: String?,
        entryDateKey: String,
        onSaved: (String) -> Unit
    ) {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        if (cleanTitle.isBlank()) {
            _actionFeedback.value = JournalActionFeedback(R.string.feedback_title_required, isError = true)
            return
        }
        if (cleanTitle.length > 160) {
            _actionFeedback.value = JournalActionFeedback(R.string.feedback_title_too_long, isError = true)
            return
        }
        if (cleanContent.isBlank()) {
            _actionFeedback.value = JournalActionFeedback(R.string.feedback_content_required, isError = true)
            return
        }
        if (cleanContent.length > 20000) {
            _actionFeedback.value = JournalActionFeedback(R.string.feedback_content_too_long, isError = true)
            return
        }

        viewModelScope.launch {
            _isSaving.value = true
            if (entryId.isNullOrBlank()) {
                val result = dataSource.createEntry(
                    userId = currentUserId,
                    title = cleanTitle,
                    content = cleanContent,
                    mood = mood,
                    tags = tags,
                    bookmarked = bookmarked,
                    promptText = promptText,
                    entryDateKey = entryDateKey
                )
                _isSaving.value = false
                result.onSuccess { newId ->
                    _actionFeedback.value = JournalActionFeedback(R.string.feedback_entry_saved)
                    onSaved(newId)
                }.onFailure { err ->
                    _actionFeedback.value = JournalActionFeedback(
                        R.string.feedback_save_failed,
                        detail = err.localizedMessage,
                        isError = true
                    )
                }
            } else {
                val result = dataSource.updateEntry(
                    userId = currentUserId,
                    entryId = entryId,
                    title = cleanTitle,
                    content = cleanContent,
                    mood = mood,
                    tags = tags,
                    bookmarked = bookmarked,
                    entryDateKey = entryDateKey
                )
                _isSaving.value = false
                result.onSuccess {
                    _actionFeedback.value = JournalActionFeedback(R.string.feedback_entry_updated)
                    onSaved(entryId)
                }.onFailure { err ->
                    _actionFeedback.value = JournalActionFeedback(
                        R.string.feedback_update_failed,
                        detail = err.localizedMessage,
                        isError = true
                    )
                }
            }
        }
    }

    fun toggleBookmark(entry: JournalEntry) {
        viewModelScope.launch {
            val result = dataSource.toggleBookmark(
                userId = currentUserId,
                entryId = entry.id,
                bookmarked = !entry.bookmarked
            )
            result.onFailure { err ->
                _actionFeedback.value = JournalActionFeedback(
                    R.string.feedback_bookmark_failed,
                    detail = err.localizedMessage,
                    isError = true
                )
            }
        }
    }

    fun deleteEntry(entryId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val result = dataSource.deleteEntry(currentUserId, entryId)
            result.onSuccess {
                _actionFeedback.value = JournalActionFeedback(R.string.feedback_entry_deleted)
                onDeleted()
            }.onFailure { err ->
                _actionFeedback.value = JournalActionFeedback(
                    R.string.feedback_delete_failed,
                    detail = err.localizedMessage,
                    isError = true
                )
            }
        }
    }

    fun toggleReminderPreference(enabled: Boolean) {
        viewModelScope.launch {
            val result = dataSource.updateReminderPreference(currentUserId, enabled)
            result.onFailure { err ->
                _actionFeedback.value = JournalActionFeedback(
                    R.string.feedback_pref_failed,
                    detail = err.localizedMessage,
                    isError = true
                )
            }
        }
    }

    fun selectAiReviewScope(scope: AiReviewScope) {
        if (_aiReviewScope.value != scope) {
            _aiReviewScope.value = scope
            val current = (_aiReviewState.value as? AiUiState.Success)?.data
            if (current != null && current.scope != scope) {
                _aiReviewState.value = AiUiState.Idle
            }
        }
    }

    fun generatePeriodReview(
        timeoutMessage: String,
        emptyMessage: String,
        highDemandMessage: String,
        genericMessage: String
    ) {
        val allEntries = (entriesState.value as? UiState.Success)?.data ?: emptyList()
        val scope = _aiReviewScope.value
        val scoped = aiService.filterEntriesForScope(allEntries, scope)
        if (scoped.isEmpty()) return

        viewModelScope.launch {
            _aiReviewState.value = AiUiState.Loading
            try {
                val review = aiService.generatePeriodReview(entries = allEntries, scope = scope)
                _aiReviewState.value = AiUiState.Success(review)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI period review timed out", e)
                _aiReviewState.value = AiUiState.Error(timeoutMessage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: EmptyAiResponseException) {
                Log.e(TAG, "AI period review returned empty response", e)
                _aiReviewState.value = AiUiState.Error(emptyMessage)
            } catch (e: AiHighDemandException) {
                Log.e(TAG, "AI period review high demand on primary & fallback", e)
                _aiReviewState.value = AiUiState.Error(highDemandMessage)
            } catch (e: Exception) {
                Log.e(TAG, "AI period review failed", e)
                _aiReviewState.value = AiUiState.Error(e.localizedMessage ?: genericMessage)
            }
        }
    }

    fun generateEntryReflection(
        entry: JournalEntry,
        timeoutMessage: String,
        emptyMessage: String,
        highDemandMessage: String,
        genericMessage: String
    ) {
        viewModelScope.launch {
            _entryReflectionState.value = AiUiState.Loading
            try {
                val reflection = aiService.generateEntryReflection(entry)
                _entryReflectionState.value = AiUiState.Success(reflection)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI entry reflection timed out", e)
                _entryReflectionState.value = AiUiState.Error(timeoutMessage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: EmptyAiResponseException) {
                Log.e(TAG, "AI entry reflection returned empty response", e)
                _entryReflectionState.value = AiUiState.Error(emptyMessage)
            } catch (e: AiHighDemandException) {
                Log.e(TAG, "AI entry reflection high demand on primary & fallback", e)
                _entryReflectionState.value = AiUiState.Error(highDemandMessage)
            } catch (e: Exception) {
                Log.e(TAG, "AI entry reflection failed", e)
                _entryReflectionState.value = AiUiState.Error(e.localizedMessage ?: genericMessage)
            }
        }
    }

    fun syncEntryReflectionContext(entryId: String) {
        val current = (_entryReflectionState.value as? AiUiState.Success)?.data
        if (current != null && current.entryId != entryId) {
            _entryReflectionState.value = AiUiState.Idle
        }
    }

    fun clearAiStates() {
        _aiReviewState.value = AiUiState.Idle
        _entryReflectionState.value = AiUiState.Idle
    }

    fun clearFeedback() {
        _actionFeedback.value = null
    }

    private companion object {
        const val TAG = "JournalVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
