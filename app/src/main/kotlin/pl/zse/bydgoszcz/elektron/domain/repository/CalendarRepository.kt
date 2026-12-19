package pl.zse.bydgoszcz.elektron.domain.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import pl.zse.bydgoszcz.elektron.domain.model.EduVulcanSession
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.model.VulcanRegistrationInput
import java.time.LocalDate

interface CalendarRepository {
    /** URL subskrypcji iCal (.ics) z Dziennika VULCAN. */
    val calendarUrl: Flow<String?>
    suspend fun setCalendarUrl(url: String?)

    /** Znacznik czasu ostatniej udanej synchronizacji (epoch seconds). */
    val lastSyncEpochSeconds: Flow<Long?>

    /** Błąd ostatniej próby synchronizacji, jeśli wystąpił. */
    val lastSyncError: Flow<String?>

    /** Serwer wymaga zalogowania po próbie odnowienia sesji bieżącego konta. */
    val eduVulcanReauthRequired: Flow<Boolean> get() = flowOf(false)

    /** Obserwuje wydarzenia dla konkretnego dnia. */
    fun observeEventsForDate(date: LocalDate): Flow<List<SchoolEvent>>

    /** Obserwuje wydarzenia dla zakresu dat (np. dla tygodnia). */
    fun observeEventsForRange(from: LocalDate, to: LocalDate): Flow<List<SchoolEvent>>

    /** Obserwuje nadchodzące wydarzenia (od dzisiaj, posortowane, z limitem). */
    fun observeUpcomingEvents(limit: Int = 10): Flow<List<SchoolEvent>>

    /** Zarejestrowane konto w systemie eduVULCAN / VULCAN. */
    val vulcanAccount: Flow<VulcanAccount?>

    /** Zapisuje aktywną sesję eduVULCAN (po zalogowaniu hasłem) i wykonuje synchronizację sprawdzianów oraz frekwencji. */
    suspend fun connectEduVulcan(session: EduVulcanSession): Result<VulcanAccount>

    /** Loguje się hasłem do eduVULCAN w tle i pobiera sprawdziany oraz frekwencję. */
    suspend fun loginEduVulcanWithPassword(username: String, password: String): Result<VulcanAccount>

    /** Cicho odświeża sesję eduVULCAN przy użyciu aktywnej sesji SSO (OkHttp / WebView). */
    suspend fun refreshEduVulcanSession(): Result<VulcanAccount>

    /** Wariant deduplikujący równoczesne odświeżenia: pomija odnowienie, jeśli zapisane ciasteczka już się zmieniły. */
    suspend fun refreshEduVulcanSession(failedCookiesHeader: String?): Result<VulcanAccount> =
        refreshEduVulcanSession()

    /** Podtrzymuje aktywność sesji eduVULCAN (lekkie odświeżenie /api/Context i zapis zrotowanych ciasteczek). */
    suspend fun keepAliveEduVulcanSession() {}

    /** Aktualizuje zapisane ciasteczka sesyjne po odświeżeniu przez nagłówki Set-Cookie z API. */
    suspend fun updateEduVulcanCookies(cookiesHeader: String) {}

    /** Rejestruje konto VULCAN za pomocą starszego Tokenu, Symbolu i PIN-u. */
    suspend fun registerVulcan(input: VulcanRegistrationInput): Result<VulcanAccount>

    /** Odłącza konto eduVULCAN / VULCAN i usuwa powiązane dane uwierzytelniające. */
    suspend fun clearVulcanAccount()

    /** Pobiera sprawdziany i frekwencję z połączonego konta eduVULCAN lub skonfigurowanego URL iCal, parsuje i zapisuje do bazy. */
    suspend fun sync(): Result<Int>

    /** Wykonuje krótką operację pod wspólną blokadą konta (ochrona przed wyścigiem z wylogowaniem). */
    suspend fun <T> withAccountLock(block: suspend () -> T): T = block()

    /** Czyści zapisane wydarzenia i resetuje konfigurację. */
    suspend fun clear()
}
