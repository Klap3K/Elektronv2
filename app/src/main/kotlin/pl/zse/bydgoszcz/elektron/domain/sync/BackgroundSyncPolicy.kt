package pl.zse.bydgoszcz.elektron.domain.sync

import pl.zse.bydgoszcz.elektron.domain.model.SyncOutcome
import java.time.LocalTime

object BackgroundSyncPolicy {
    /** Noc: szkoła nie publikuje wtedy zastępstw ani ogłoszeń - sprawdzanie co 15 min tylko budziło radio. */
    val NIGHT_FROM: LocalTime = LocalTime.of(23, 0)
    val NIGHT_TO: LocalTime = LocalTime.of(5, 0)
    /** Krócej niż próg "Sprawdzono: …" widżetu (3 h): przy cyklu co 15 min napis nie pojawia się w nocy. */
    const val NIGHT_INTERVAL = 150 * 60L

    /**
     * Odstęp krótszy niż 15-minutowy cykl WorkManagera. Kolejny cykl może podtrzymać sesję
     * również w nocy, a wcześniejsze ponowienie pomija ping po świeżej próbie.
     */
    const val KEEPALIVE_INTERVAL = 10 * 60L

    fun isNight(time: LocalTime): Boolean = time >= NIGHT_FROM || time < NIGHT_TO

    fun isKeepAliveDue(lastAttempt: Long?, now: Long): Boolean =
        lastAttempt == null || now < lastAttempt || now - lastAttempt >= KEEPALIVE_INTERVAL

    /** [lastCheck] to czas odniesienia źródła, a [time] to lokalna godzina przebiegu. */
    fun isDue(source: String, lastCheck: Long?, now: Long, time: LocalTime? = null): Boolean {
        val night = time != null && isNight(time)
        val interval = when (source) {
            SyncOutcome.SIDEBAR -> 24 * 60 * 60L
            SyncOutcome.TIMETABLE -> 6 * 60 * 60L
            SyncOutcome.ANNOUNCEMENTS -> if (night) NIGHT_INTERVAL else 60 * 60L
            // eduVULCAN: pełny sync (terminarz, frekwencja, oceny) co 60 min w dzień i co 2,5 h w nocy,
            // aby uniknąć limitów HTTP 429 oraz nadmiernego wybudzania baterii.
            SyncOutcome.CALENDAR -> if (night) NIGHT_INTERVAL else 60 * 60L
            // Zastępstwa przy każdym cyklicznym przebiegu, w nocy najwyżej co 2,5 h
            // (push w wersji z GitHuba i tak wywołuje sprawdzenie od razu).
            else -> if (night) NIGHT_INTERVAL else 0L
        }
        if (lastCheck == null || now < lastCheck) return true
        // Pierwszy przebieg po północy sprawdza zastępstwa raz: odczyt sprzed północy
        // widżet pokazuje jako "Sprawdzono: wczoraj …".
        if (night && source == SyncOutcome.SUBSTITUTIONS && time < NIGHT_TO && now - lastCheck > time.toSecondOfDay()) return true
        return now - lastCheck >= interval
    }
}
