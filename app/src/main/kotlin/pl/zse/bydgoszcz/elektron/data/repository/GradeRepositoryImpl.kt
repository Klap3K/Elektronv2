package pl.zse.bydgoszcz.elektron.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import pl.zse.bydgoszcz.elektron.data.local.GradeDao
import pl.zse.bydgoszcz.elektron.data.local.GradeEntity
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.VulcanApiClient
import pl.zse.bydgoszcz.elektron.domain.model.StudentGrade
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.repository.CalendarRepository
import pl.zse.bydgoszcz.elektron.domain.repository.GradeRepository
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

@Singleton
class GradeRepositoryImpl @Inject constructor(
    private val dao: GradeDao,
    private val vulcanApiClient: VulcanApiClient,
    private val calendarRepositoryProvider: Provider<CalendarRepository>
) : GradeRepository {

    override val grades: Flow<List<StudentGrade>> = dao.observeAll()
        .map { list -> list.map { it.toDomain() } }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    override suspend fun syncFromEduVulcan(account: VulcanAccount): Result<Int> = withContext(Dispatchers.IO) {
        var effectiveAccount = account
        var res = vulcanApiClient.fetchEduVulcanGrades(effectiveAccount)
        val rotatedBeforeRefresh = vulcanApiClient.latestCookiesFor(effectiveAccount)
        if (rotatedBeforeRefresh.isNotBlank() && rotatedBeforeRefresh != effectiveAccount.cookiesHeader) {
            calendarRepositoryProvider.get().updateEduVulcanCookies(rotatedBeforeRefresh)
        }

        if (res.isFailure && res.exceptionOrNull() is EduVulcanSessionExpiredException) {
            val refreshed = calendarRepositoryProvider.get().refreshEduVulcanSession(rotatedBeforeRefresh)
            if (refreshed.isSuccess) {
                effectiveAccount = refreshed.getOrThrow()
                res = vulcanApiClient.fetchEduVulcanGrades(effectiveAccount)
            } else {
                return@withContext Result.failure(
                    refreshed.exceptionOrNull()
                        ?: EduVulcanSessionExpiredException("Sesja eduVULCAN wygasła – wymagane ponowne logowanie.")
                )
            }
        }

        val updatedCookies = vulcanApiClient.latestCookiesFor(effectiveAccount)
        if (updatedCookies.isNotBlank() && updatedCookies != effectiveAccount.cookiesHeader) {
            calendarRepositoryProvider.get().updateEduVulcanCookies(updatedCookies)
        }

        val remoteGrades = res.getOrElse { return@withContext Result.failure(it) }
        val calRepo = calendarRepositoryProvider.get()
        val saved = calRepo.withAccountLock {
            if (calRepo.vulcanAccount.first()?.sameDiaryAs(account) != true) return@withAccountLock false
            // Pusta odpowiedź nie kasuje zapisanych ocen - tak samo jak w pełnej synchronizacji.
            if (remoteGrades.isNotEmpty()) dao.replaceRemoteKeepingManual(remoteGrades.map { it.toEntity() })
            true
        }
        if (!saved) return@withContext Result.failure(IllegalStateException("Zmieniono konto dziennika."))
        Result.success(remoteGrades.count { it.value.isNotBlank() })
    }

    override suspend fun upsertGrade(grade: StudentGrade) = withContext(Dispatchers.IO) {
        dao.upsert(grade.toEntity())
    }

    override suspend fun deleteGrade(id: String) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
    }

    override suspend fun clearGrades() = withContext(Dispatchers.IO) {
        dao.clear()
    }
}

internal fun GradeEntity.toDomain(): StudentGrade = StudentGrade(
    id = id,
    subject = subject,
    value = value,
    weight = weight,
    category = category,
    description = description,
    teacher = teacher,
    dateText = dateText,
    periodNumber = periodNumber,
    isActivePeriod = isActivePeriod,
    isSuperseded = isSuperseded,
    apiSubjectAverage = apiSubjectAverage,
    proposedGrade = proposedGrade,
    finalGrade = finalGrade,
    annualProposedGrade = annualProposedGrade,
    annualFinalGrade = annualFinalGrade,
    updatedAtEpochSeconds = updatedAtEpochSeconds
)

internal fun StudentGrade.toEntity(): GradeEntity = GradeEntity(
    id = id,
    subject = subject,
    value = value,
    weight = weight,
    category = category,
    description = description,
    teacher = teacher,
    dateText = dateText,
    periodNumber = periodNumber,
    isActivePeriod = isActivePeriod,
    isSuperseded = isSuperseded,
    apiSubjectAverage = apiSubjectAverage,
    proposedGrade = proposedGrade,
    finalGrade = finalGrade,
    annualProposedGrade = annualProposedGrade,
    annualFinalGrade = annualFinalGrade,
    updatedAtEpochSeconds = updatedAtEpochSeconds
)
