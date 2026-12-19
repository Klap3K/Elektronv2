package pl.zse.bydgoszcz.elektron.presentation.calendar

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import pl.zse.bydgoszcz.elektron.domain.model.EduVulcanSession
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.model.VulcanRegistrationInput
import pl.zse.bydgoszcz.elektron.domain.repository.CalendarRepository
import java.time.LocalDate

internal class FakeCalendarRepository : CalendarRepository {
    val events = MutableStateFlow<List<SchoolEvent>>(emptyList())
    var onSync: suspend () -> Result<Int> = { Result.success(0) }
    var connectResult: Result<VulcanAccount> = Result.success(account)
    var connectedSession: EduVulcanSession? = null
        private set

    override val calendarUrl = MutableStateFlow<String?>(null)
    override val lastSyncEpochSeconds = flowOf<Long?>(null)
    override val lastSyncError = MutableStateFlow<String?>(null)
    override val eduVulcanReauthRequired = MutableStateFlow(false)
    override val vulcanAccount = MutableStateFlow<VulcanAccount?>(account)

    override suspend fun setCalendarUrl(url: String?) { calendarUrl.value = url }
    override fun observeEventsForDate(date: LocalDate) = events
    override fun observeEventsForRange(from: LocalDate, to: LocalDate) = events
    override fun observeUpcomingEvents(limit: Int) = events

    override suspend fun connectEduVulcan(session: EduVulcanSession): Result<VulcanAccount> {
        connectedSession = session
        return connectResult.onSuccess {
            vulcanAccount.value = it
            eduVulcanReauthRequired.value = false
        }
    }

    override suspend fun loginEduVulcanWithPassword(username: String, password: String) = Result.success(account)
    override suspend fun refreshEduVulcanSession() = Result.success(account)
    override suspend fun registerVulcan(input: VulcanRegistrationInput) = Result.success(account)
    override suspend fun clearVulcanAccount() {
        vulcanAccount.value = null
        eduVulcanReauthRequired.value = false
    }

    override suspend fun sync(): Result<Int> = onSync()
    override suspend fun clear() { events.value = emptyList() }

    companion object {
        val session = EduVulcanSession(
            symbol = "bydgoszcz",
            studentKey = "test-student",
            idDziennik = 100,
            pupilName = "Jan Kowalski",
            schoolName = "ZSE Bydgoszcz",
            cookiesHeader = "cookie=val",
            loginUsername = "test@example.test"
        )
        val account = session.toVulcanAccount()
    }
}
