package pl.zse.bydgoszcz.elektron.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import pl.zse.bydgoszcz.elektron.data.local.AttendanceDao
import pl.zse.bydgoszcz.elektron.data.local.AttendanceEntity
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.PartialAttendanceException
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.VulcanApiClient
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.domain.model.OverallAttendance
import pl.zse.bydgoszcz.elektron.domain.model.SubjectAttendance
import pl.zse.bydgoszcz.elektron.domain.repository.AttendanceRepository
import pl.zse.bydgoszcz.elektron.domain.repository.CalendarRepository
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton

import kotlinx.coroutines.flow.distinctUntilChanged
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent

@Singleton
class AttendanceRepositoryImpl @Inject constructor(
    private val dao: AttendanceDao,
    private val calendarRepository: CalendarRepository,
    private val vulcanApiClient: VulcanApiClient,
    private val settingsRepository: SettingsRepository
) : AttendanceRepository {

    override fun observeAll(): Flow<List<SubjectAttendance>> =
        combine(
            dao.getAll().map { list -> list.map { it.toDomain() } },
            settingsRepository.activeGroupSelections
        ) { list, groups ->
            val isReligionDisabled = groups.any { (base, choice) ->
                LessonGroups.isReligion(base) && choice == LessonGroups.NONE
            }
            list.filterNot { item ->
                (isReligionDisabled && LessonGroups.isReligion(item.subject)) ||
                    groups.any { (base, choice) ->
                        choice == LessonGroups.NONE && (
                            base.equals(item.subject, ignoreCase = true) ||
                            SchoolEvent.subjectsMatch(item.subject, base)
                        )
                    }
            }
        }.distinctUntilChanged()

    override fun observeOverall(): Flow<OverallAttendance> =
        observeAll().map { OverallAttendance.fromSubjects(it) }

    override suspend fun sync(): Result<Int> = withContext(Dispatchers.IO) {
        // 1. Jeśli użytkownik jest zalogowany do eduVULCAN, pobierz prawdziwe statystyki frekwencji z uczen.eduvulcan.pl
        val account = runCatching { calendarRepository.vulcanAccount.first() }.getOrNull()
        if (account != null && account.isEduVulcan) {
            var effectiveAccount = account
            var res = vulcanApiClient.fetchEduVulcanAttendance(effectiveAccount)
            val rotatedBeforeRefresh = vulcanApiClient.latestCookiesFor(effectiveAccount)
            if (rotatedBeforeRefresh.isNotBlank() && rotatedBeforeRefresh != effectiveAccount.cookiesHeader) {
                calendarRepository.updateEduVulcanCookies(rotatedBeforeRefresh)
            }
            if (res.isFailure && res.exceptionOrNull() is EduVulcanSessionExpiredException) {
                val refreshed = calendarRepository.refreshEduVulcanSession(rotatedBeforeRefresh)
                if (refreshed.isSuccess) {
                    effectiveAccount = refreshed.getOrThrow()
                    res = vulcanApiClient.fetchEduVulcanAttendance(effectiveAccount)
                } else {
                    return@withContext Result.failure(
                        refreshed.exceptionOrNull()
                            ?: EduVulcanSessionExpiredException("Sesja eduVULCAN wygasła – wymagane ponowne logowanie.")
                    )
                }
            }

            val updatedCookies = vulcanApiClient.latestCookiesFor(effectiveAccount)
            if (updatedCookies.isNotBlank() && updatedCookies != effectiveAccount.cookiesHeader) {
                calendarRepository.updateEduVulcanCookies(updatedCookies)
            }

            if (res.isSuccess) {
                val stats = res.getOrDefault(emptyList())
                if (stats.isNotEmpty()) {
                    val saved = calendarRepository.withAccountLock {
                        if (calendarRepository.vulcanAccount.first()?.sameDiaryAs(account) != true) {
                            return@withAccountLock false
                        }
                        dao.syncStats(stats.map { it.toEntity() })
                        true
                    }
                    if (!saved) {
                        return@withContext Result.failure(EduVulcanSessionExpiredException("Konto zostało wylogowane."))
                    }
                    return@withContext Result.success(stats.size)
                }
                val current = dao.getAll().first()
                return@withContext Result.success(current.size)
            }
            val error = res.exceptionOrNull() ?: Exception("Błąd pobierania frekwencji")
            // Pobrane przedmioty zapisujemy obok starych; wynik nadal jest błędem (dane niepełne).
            if (error is PartialAttendanceException && error.partial.isNotEmpty()) {
                calendarRepository.withAccountLock {
                    if (calendarRepository.vulcanAccount.first()?.sameDiaryAs(account) == true) {
                        dao.upsertAll(error.partial.map { it.toEntity() })
                    }
                }
            }
            return@withContext Result.failure(error)
        }

        val current = dao.getAll().first()
        Result.success(current.size)
    }

    override suspend fun saveStats(stats: List<SubjectAttendance>) {
        dao.replaceAll(stats.map { it.toEntity() })
    }

    override suspend fun clear() {
        dao.clear()
    }

    private fun AttendanceEntity.toDomain(): SubjectAttendance =
        SubjectAttendance(
            subject = subject,
            presentHours = presentHours,
            absentHours = absentHours,
            excusedHours = excusedHours,
            lateHours = lateHours,
            schoolObligationHours = schoolObligationHours,
            lastUpdatedEpochSeconds = lastUpdatedEpochSeconds
        )

    private fun SubjectAttendance.toEntity(): AttendanceEntity =
        AttendanceEntity(
            subject = subject,
            presentHours = presentHours,
            absentHours = absentHours,
            excusedHours = excusedHours,
            lateHours = lateHours,
            schoolObligationHours = schoolObligationHours,
            lastUpdatedEpochSeconds = lastUpdatedEpochSeconds
        )
}
