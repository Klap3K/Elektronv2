package pl.zse.bydgoszcz.elektron.presentation.grades

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import pl.zse.bydgoszcz.elektron.domain.model.EduVulcanSession
import pl.zse.bydgoszcz.elektron.domain.model.GradeCalculator
import pl.zse.bydgoszcz.elektron.domain.model.StudentGrade
import pl.zse.bydgoszcz.elektron.domain.model.SubjectGradesSummary
import pl.zse.bydgoszcz.elektron.domain.model.VirtualGrade
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.repository.CalendarRepository
import pl.zse.bydgoszcz.elektron.domain.repository.GradeRepository
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class GradesViewModel @Inject constructor(
    private val gradeRepository: GradeRepository,
    private val calendarRepository: CalendarRepository
) : ViewModel() {

    private val _selectedPeriod = MutableStateFlow<Int?>(null)
    val selectedPeriod: StateFlow<Int?> = _selectedPeriod.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _needsEduVulcanReauth = MutableStateFlow(false)
    val needsEduVulcanReauth: StateFlow<Boolean> = _needsEduVulcanReauth.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val vulcanAccount: StateFlow<VulcanAccount?> = calendarRepository.vulcanAccount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allGrades: StateFlow<List<StudentGrade>> = gradeRepository.grades
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val availablePeriods: StateFlow<List<Int>> = combine(allGrades) { (grades) ->
        grades.map { it.periodNumber }.distinct().sorted().ifEmpty { listOf(1) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf(1))

    val subjectSummaries: StateFlow<List<SubjectGradesSummary>> = combine(
        allGrades,
        _selectedPeriod
    ) { grades, period ->
        GradeCalculator.summarizeBySubject(grades, period)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val overallAverage: StateFlow<Double?> = combine(subjectSummaries) { (summaries) ->
        GradeCalculator.overallAverage(summaries)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _virtualGrades = MutableStateFlow<List<VirtualGrade>>(emptyList())
    val virtualGrades: StateFlow<List<VirtualGrade>> = _virtualGrades.asStateFlow()

    val overallSimulatedAverage: StateFlow<Double?> = combine(
        subjectSummaries,
        _virtualGrades
    ) { summaries, virtuals ->
        if (virtuals.isEmpty()) return@combine null
        val simulatedSummaries = summaries.map { summary ->
            val vGradesForSubject = virtuals.filter { it.subject.equals(summary.subject, ignoreCase = true) }
            if (vGradesForSubject.isEmpty()) {
                summary
            } else {
                val newAvg = GradeCalculator.calculateWeightedAverageWithVirtual(summary.grades, vGradesForSubject)
                summary.copy(average = newAvg ?: summary.average)
            }
        }
        GradeCalculator.overallAverage(simulatedSummaries)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun addVirtualGrade(
        subject: String,
        value: String,
        weight: Double = 1.0,
        description: String = "Symulacja"
    ) {
        val cleanSubj = subject.trim()
        val cleanVal = value.trim()
        if (cleanSubj.isBlank() || cleanVal.isBlank()) return
        val current = _virtualGrades.value.toMutableList()
        current.add(
            VirtualGrade(
                subject = cleanSubj,
                value = cleanVal,
                weight = weight.coerceAtLeast(0.5),
                description = description.ifBlank { "Symulacja" }
            )
        )
        _virtualGrades.value = current
    }

    fun removeVirtualGrade(id: String) {
        _virtualGrades.value = _virtualGrades.value.filter { it.id != id }
    }

    fun clearVirtualGrades(subject: String? = null) {
        if (subject == null) {
            _virtualGrades.value = emptyList()
        } else {
            _virtualGrades.value = _virtualGrades.value.filter { !it.subject.equals(subject, ignoreCase = true) }
        }
    }

    fun selectPeriod(period: Int) {
        _selectedPeriod.value = period
    }

    fun importFromEduVulcan() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            _statusMessage.value = null
            try {
                val account = calendarRepository.vulcanAccount.first()
                if (account == null) {
                    _statusMessage.value = "Najpierw zaloguj się do konta eduVULCAN."
                    return@launch
                }
                // Pełna synchronizacja w CalendarRepository odświeża zarówno sesję, oceny, jak i sprawdziany/prace klasowe/frekwencję
                val fullSync = calendarRepository.sync()
                val syncErrMsg = calendarRepository.lastSyncError.first()
                if (fullSync.isSuccess && syncErrMsg != null) {
                    _needsEduVulcanReauth.value = syncErrMsg.contains("sesja", ignoreCase = true)
                    _statusMessage.value = syncErrMsg
                } else if (fullSync.isSuccess) {
                    _needsEduVulcanReauth.value = false
                    val totalNow = gradeRepository.grades.first().count { g -> g.value.isNotBlank() }
                    _statusMessage.value = "Zaimportowano $totalNow ocen oraz zsynchronizowano sprawdziany z eduVULCAN."
                } else {
                    val fullErr = fullSync.exceptionOrNull()
                    if (fullErr is EduVulcanSessionExpiredException ||
                        fullErr?.message?.contains("sesja", ignoreCase = true) == true ||
                        syncErrMsg?.contains("sesja", ignoreCase = true) == true
                    ) {
                        _needsEduVulcanReauth.value = true
                        _statusMessage.value = fullErr?.localizedMessage ?: syncErrMsg ?: "Sesja eduVULCAN wygasła. Zaloguj się ponownie."
                        return@launch
                    }
                    val res = gradeRepository.syncFromEduVulcan(account)
                    res.fold(
                        onSuccess = { count ->
                            _needsEduVulcanReauth.value = false
                            _statusMessage.value = "Zaimportowano $count ocen z dziennika eduVULCAN."
                        },
                        onFailure = { err ->
                            if (err is EduVulcanSessionExpiredException || err.message?.contains("sesja", ignoreCase = true) == true) {
                                _needsEduVulcanReauth.value = true
                            }
                            _statusMessage.value = err.localizedMessage ?: "Błąd importu ocen z eduVULCAN"
                        }
                    )
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun connectAndImportEduVulcan(session: EduVulcanSession) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            _statusMessage.value = "Pobieranie ocen z eduVULCAN..."
            try {
                val res = calendarRepository.connectEduVulcan(session)
                res.fold(
                    onSuccess = {
                        val syncError = calendarRepository.lastSyncError.first()
                        _needsEduVulcanReauth.value = syncError?.contains("sesja", ignoreCase = true) == true
                        if (syncError != null) {
                            _statusMessage.value = syncError
                            return@fold
                        }
                        val totalNow = gradeRepository.grades.first().count { it.value.isNotBlank() }
                        _statusMessage.value = "Połączono z eduVULCAN i zaimportowano oceny ($totalNow)."
                    },
                    onFailure = { e ->
                        if (e is EduVulcanSessionExpiredException) {
                            _needsEduVulcanReauth.value = true
                        }
                        _statusMessage.value = e.localizedMessage ?: "Błąd podczas importu ocen"
                    }
                )
            } catch (e: Exception) {
                if (e is EduVulcanSessionExpiredException) {
                    _needsEduVulcanReauth.value = true
                }
                _statusMessage.value = e.localizedMessage ?: "Błąd podczas importu ocen"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun addManualGrade(
        subject: String,
        value: String,
        weight: Double,
        category: String?,
        description: String?
    ) {
        val cleanSubj = subject.trim()
        val cleanVal = value.trim()
        if (cleanSubj.isBlank() || cleanVal.isBlank()) return
        val period = _selectedPeriod.value
            ?: allGrades.value.firstOrNull { it.isActivePeriod }?.periodNumber
            ?: 1
        val todayStr = pl.zse.bydgoszcz.elektron.domain.util.AppClock.today().format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))

        viewModelScope.launch {
            gradeRepository.upsertGrade(
                StudentGrade(
                    id = "manual_${UUID.randomUUID()}",
                    subject = cleanSubj,
                    value = cleanVal,
                    weight = weight.coerceAtLeast(0.5),
                    category = category?.trim()?.takeIf { it.isNotBlank() } ?: "Własny wpis",
                    description = description?.trim()?.takeIf { it.isNotBlank() },
                    teacher = null,
                    dateText = todayStr,
                    periodNumber = period,
                    isActivePeriod = true,
                    isSuperseded = false,
                    apiSubjectAverage = null,
                    proposedGrade = null,
                    finalGrade = null,
                    updatedAtEpochSeconds = System.currentTimeMillis() / 1000
                )
            )
            _statusMessage.value = "Dodano ocenę $cleanVal ($cleanSubj)"
        }
    }

    fun deleteGrade(id: String) {
        viewModelScope.launch {
            gradeRepository.deleteGrade(id)
        }
    }

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }
}
