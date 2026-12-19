package pl.zse.bydgoszcz.elektron.presentation.grades

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import pl.zse.bydgoszcz.elektron.domain.model.ClassificationAverages
import pl.zse.bydgoszcz.elektron.domain.model.EduVulcanSession
import pl.zse.bydgoszcz.elektron.domain.model.GradeCalculator
import pl.zse.bydgoszcz.elektron.domain.model.StudentGrade
import pl.zse.bydgoszcz.elektron.domain.model.SubjectClassificationSummary
import pl.zse.bydgoszcz.elektron.domain.model.SubjectGradesSummary
import pl.zse.bydgoszcz.elektron.domain.model.VirtualGrade
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.repository.CalendarRepository
import pl.zse.bydgoszcz.elektron.domain.repository.GradeRepository
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SYNC_WARNING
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

    val needsEduVulcanReauth: StateFlow<Boolean> = calendarRepository.eduVulcanReauthRequired
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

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

    val classificationSummaries: StateFlow<List<SubjectClassificationSummary>> = combine(allGrades) { (grades) ->
        GradeCalculator.summarizeClassification(grades)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val classificationAverages: StateFlow<ClassificationAverages> = combine(classificationSummaries) { (summaries) ->
        GradeCalculator.calculateClassificationAverages(summaries)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ClassificationAverages(
            periodAverages = emptyList(),
            annualProposedAverage = null,
            annualProposedCount = 0,
            annualFinalAverage = null,
            annualFinalCount = 0,
            totalCountableSubjects = 0
        )
    )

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
        _isSyncing.value = true
        _statusMessage.value = null
        viewModelScope.launch {
            try {
                val account = calendarRepository.vulcanAccount.first()
                if (account == null) {
                    _statusMessage.value = "Najpierw zaloguj się do konta eduVULCAN."
                    return@launch
                }
                val fullSync = calendarRepository.sync()
                if (calendarRepository.eduVulcanReauthRequired.first()) return@launch
                _statusMessage.value = when {
                    fullSync.isSuccess -> {
                        if (calendarRepository.lastSyncError.first() != null) {
                            EDU_VULCAN_SYNC_WARNING
                        } else {
                            val total = gradeRepository.grades.first().count { it.value.isNotBlank() }
                            "Zaimportowano $total ocen oraz zsynchronizowano sprawdziany z eduVULCAN."
                        }
                    }
                    fullSync.exceptionOrNull() is EduVulcanSessionExpiredException -> EDU_VULCAN_SYNC_WARNING
                    else -> {
                        val gradesSync = gradeRepository.syncFromEduVulcan(account)
                        when {
                            calendarRepository.eduVulcanReauthRequired.first() -> null
                            gradesSync.isFailure -> "Nie udało się odświeżyć ocen. Spróbuj ponownie."
                            else -> "Zaimportowano ${gradesSync.getOrThrow()} ocen z dziennika eduVULCAN."
                        }
                    }
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun connectAndImportEduVulcan(session: EduVulcanSession) {
        if (_isSyncing.value) return
        _isSyncing.value = true
        _statusMessage.value = null
        viewModelScope.launch {
            try {
                val result = calendarRepository.connectEduVulcan(session)
                _statusMessage.value = when {
                    result.isFailure || calendarRepository.eduVulcanReauthRequired.first() ->
                        "Nie udało się połączyć z eduVULCAN."
                    calendarRepository.lastSyncError.first() != null -> EDU_VULCAN_SYNC_WARNING
                    else -> {
                        val total = gradeRepository.grades.first().count { it.value.isNotBlank() }
                        "Połączono z eduVULCAN i zaimportowano oceny ($total)."
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _statusMessage.value = "Nie udało się połączyć z eduVULCAN."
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
