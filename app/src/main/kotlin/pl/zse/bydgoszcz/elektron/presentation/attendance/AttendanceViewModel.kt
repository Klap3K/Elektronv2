package pl.zse.bydgoszcz.elektron.presentation.attendance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.domain.model.EduVulcanSession
import pl.zse.bydgoszcz.elektron.domain.model.OverallAttendance
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.repository.AttendanceRepository
import pl.zse.bydgoszcz.elektron.domain.repository.CalendarRepository
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import javax.inject.Inject

@HiltViewModel
class AttendanceViewModel @Inject constructor(
    private val repo: AttendanceRepository,
    private val calendarRepo: CalendarRepository,
    private val settings: SettingsRepository
) : ViewModel() {

    private val simulatedMissed = MutableStateFlow(0)
    private val selectedSubjectForSimulation = MutableStateFlow<String?>(null)

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing

    val vulcanAccount: StateFlow<VulcanAccount?> = calendarRepo.vulcanAccount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val overallAttendance: StateFlow<OverallAttendance?> = repo.observeOverall()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val targetThresholdPercent: StateFlow<Int> = settings.attendanceTargetPercent
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 75)

    data class SimulationState(
        val simulatedMissedHours: Int = 0,
        val simulatedSubject: String? = null,
        val simulatedOverallPercentage: Float? = null,
        val simulatedSubjectPercentage: Float? = null
    )

    val simulationState: StateFlow<SimulationState> = combine(
        repo.observeOverall(),
        simulatedMissed,
        selectedSubjectForSimulation
    ) { overall, missed, subjName ->
        val subj = overall.subjects.firstOrNull { it.subject == subjName }
        val simOverall = overall.simulate(simulatedAbsentHours = missed)
        val simSubj = subj?.simulate(simulatedAbsentHours = missed)
        SimulationState(
            simulatedMissedHours = missed,
            simulatedSubject = subjName,
            simulatedOverallPercentage = simOverall,
            simulatedSubjectPercentage = simSubj
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SimulationState())

    init {
        viewModelScope.launch {
            // Inicjalizuj dane demonstracyjne tylko przy braku konta i pustej bazie — nie wywołuj
            // zbędnych zapytań sieciowych do eduVULCAN przy każdym otwarciu zakładki Dziennik.
            val account = runCatching { calendarRepo.vulcanAccount.first() }.getOrNull()
            val overall = runCatching { repo.observeOverall().first() }.getOrNull()
            if (account == null && (overall == null || overall.totalHours == 0)) {
                repo.sync()
            }
        }
    }

    fun setSimulatedMissed(hours: Int) {
        simulatedMissed.value = hours.coerceIn(0, 100)
    }

    fun setTargetThresholdPercent(percent: Int) {
        viewModelScope.launch {
            settings.setAttendanceTargetPercent(percent)
        }
    }

    fun selectSubjectForSimulation(subject: String?) {
        selectedSubjectForSimulation.value = subject
    }

    fun refresh() {
        if (_isSyncing.value) return
        _isSyncing.value = true
        viewModelScope.launch {
            try {
                val account = runCatching { calendarRepo.vulcanAccount.first() }.getOrNull()
                val syncRes = calendarRepo.sync()
                // calendarRepo.sync() synchronizuje również frekwencję dla konta eduVULCAN;
                // repo.sync() wywołujemy tylko jako fallback (np. dla danych demo lub częściowego błędu).
                if (account == null || !account.isEduVulcan || syncRes.isFailure) {
                    repo.sync()
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun connectEduVulcan(session: EduVulcanSession) {
        if (_isSyncing.value) return
        _isSyncing.value = true
        viewModelScope.launch {
            try {
                val res = calendarRepo.connectEduVulcan(session)
                if (res.isFailure) {
                    repo.sync()
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }
}
