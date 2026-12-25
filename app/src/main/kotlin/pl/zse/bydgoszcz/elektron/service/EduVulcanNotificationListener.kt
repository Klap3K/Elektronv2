package pl.zse.bydgoszcz.elektron.service

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pl.zse.bydgoszcz.elektron.data.local.SchoolEventDao
import pl.zse.bydgoszcz.elektron.data.local.SchoolEventEntity
import pl.zse.bydgoszcz.elektron.data.repository.toDomain
import pl.zse.bydgoszcz.elektron.data.repository.toEntity
import pl.zse.bydgoszcz.elektron.domain.model.GradeCalculator
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEventType
import pl.zse.bydgoszcz.elektron.domain.model.StudentGrade
import pl.zse.bydgoszcz.elektron.domain.repository.AttendanceRepository
import pl.zse.bydgoszcz.elektron.domain.repository.CalendarRepository
import pl.zse.bydgoszcz.elektron.widget.WidgetUpdater
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pomocnik do integracji z zainstalowaną na urządzeniu oficjalną aplikacją eduVULCAN
 * (pl.edu.vulcan.hebece / Dzienniczek VULCAN).
 */
object EduVulcanAppBridge {

    val EDUVULCAN_PACKAGES = setOf(
        "pl.edu.vulcan.hebece",
        "pl.edu.vulcan.uonetmobile",
        "pl.vulcan.uonetmobile"
    )

    /**
     * Sprawdza, czy oficjalna aplikacja eduVULCAN jest zainstalowana na telefonie.
     */
    fun isEduVulcanAppInstalled(context: Context): Boolean {
        val pm = context.packageManager
        return EDUVULCAN_PACKAGES.any { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }
    }

    /**
     * Sprawdza, czy użytkownik przyznał uprawnienie do odczytu powiadomień z aplikacji eduVULCAN.
     */
    fun isNotificationBridgeEnabled(context: Context): Boolean {
        return runCatching {
            NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)
        }.getOrDefault(false)
    }

    /**
     * Otwiera zainstalowaną aplikację eduVULCAN na telefonie.
     */
    fun openInstalledEduVulcanApp(context: Context): Boolean {
        val pm = context.packageManager
        for (pkg in EDUVULCAN_PACKAGES) {
            val intent = pm.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return runCatching {
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
            }
        }
        return false
    }

    /**
     * Otwiera ustawienia systemowe dostępu do powiadomień (Notification Listener).
     */
    fun openNotificationAccessSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}

/**
 * Usługa nasłuchująca powiadomień z zalogowanej na telefonie oficjalnej aplikacji eduVULCAN.
 * Automatycznie przechwytuje nowe sprawdziany, kartkówki, zadania domowe oraz wpisy frekwencji
 * pojawiające się na urządzeniu i zapisuje je do lokalnej bazy danych Elektron-Vulcan.
 */
class EduVulcanNotificationListener : NotificationListenerService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ListenerEntryPoint {
        fun schoolEventDao(): SchoolEventDao
        fun gradeDao(): pl.zse.bydgoszcz.elektron.data.local.GradeDao
        fun calendarRepository(): CalendarRepository
        fun attendanceRepository(): AttendanceRepository
        fun widgetUpdater(): WidgetUpdater
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        // Po podłączeniu skanujemy również aktualnie widoczne powiadomienia z eduVULCAN
        runCatching {
            activeNotifications?.forEach { sbn ->
                processNotification(sbn)
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn != null) {
            processNotification(sbn)
        }
    }

    private fun processNotification(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg !in EduVulcanAppBridge.EDUVULCAN_PACKAGES) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()

        val combined = "$title $text".trim()
        if (combined.isBlank()) return

        val lower = combined.lowercase(Locale.getDefault())
        // Data powiadomienia, nie dzisiejsza: po ponownym podłączeniu usługi system podaje też
        // wczorajsze, nadal widoczne powiadomienia - z datą "dziś" zapisywały się drugi raz.
        val postedOn = Instant.ofEpochMilli(sbn.postTime).atZone(ZoneId.systemDefault()).toLocalDate()

        val entryPoint = runCatching {
            EntryPointAccessors.fromApplication(applicationContext, ListenerEntryPoint::class.java)
        }.getOrNull() ?: return

        scope.launch {
            // 1. Sprawdź czy powiadomienie dotyczy sprawdzianu, kartkówki lub zadania domowego
            val isExamOrQuiz = EduVulcanNotificationParser.isExamOrHomework(combined)

            if (isExamOrQuiz) {
                val eventType = when {
                    lower.contains("kartk") -> SchoolEventType.QUIZ
                    lower.contains("zadanie") || lower.contains("domow") -> SchoolEventType.HOMEWORK
                    else -> SchoolEventType.EXAM
                }

                val parsedDate = EduVulcanNotificationParser.date(combined, postedOn) ?: postedOn.plusDays(1)
                val parsedSubject = EduVulcanNotificationParser.subject(title, text)
                val eventTitle = title.ifBlank {
                    when (eventType) {
                        SchoolEventType.QUIZ -> "Kartkówka"
                        SchoolEventType.HOMEWORK -> "Zadanie domowe"
                        else -> "Sprawdzian"
                    } + (if (!parsedSubject.isNullOrBlank()) ": $parsedSubject" else "")
                }

                val hashId = "notif_eduvulcan_${(eventTitle + parsedDate.toString() + text).hashCode()}"
                val entity = SchoolEventEntity(
                    id = hashId,
                    title = eventTitle,
                    description = text.ifBlank { null },
                    eventType = eventType.name,
                    subject = parsedSubject,
                    dateEpochDay = parsedDate.toEpochDay(),
                    timeFrom = null,
                    timeTo = null,
                    location = null,
                    rawSummary = "$eventTitle ${parsedSubject.orEmpty()} $text"
                )

                entryPoint.schoolEventDao().upsertAll(listOf(entity))
                entryPoint.widgetUpdater().requestUpdate()
            }

            // 2. Jeśli powiadomienie dotyczy nowej oceny, frekwencji lub terminarza – zsynchronizuj dane z eduVULCAN
            val isGrade = lower.contains("ocen") || lower.contains("stopie")
            if (isGrade) {
                runCatching {
                    val dao = entryPoint.gradeDao()
                    val period = GradeCalculator.activePeriod(dao.getAll().map { it.toDomain() })
                    EduVulcanNotificationParser.grade(title, text, postedOn, period)?.let { dao.upsert(it.toEntity()) }
                }
            }

            val isAttendance = lower.contains("frekwencj") || lower.contains("nieobecno") || lower.contains("spóźnien")
            if (isExamOrQuiz || isGrade || isAttendance) {
                syncMutex.withLock {
                    runCatching { entryPoint.calendarRepository().sync() }
                    if (isAttendance) {
                        runCatching { entryPoint.attendanceRepository().sync() }
                    }
                }
            }
        }
    }
}

/** Odczyt danych z treści powiadomienia eduVULCAN (bez zależności od Androida). */
internal object EduVulcanNotificationParser {

    /** "test" tylko na początku wyrazu - "protest" to nie sprawdzian. */
    private val EXAM_OR_HOMEWORK =
        Regex("sprawdzian|kartk[óo]wk|klas[óo]wk|zadanie domowe|terminarz|(?<!\\p{L})test", RegexOption.IGNORE_CASE)

    // Procent przed cyfrą, a cyfra bez dalszych cyfr: z "100%" i "10" wychodziła ocena 1.
    private val GRADE = Regex(
        """(?:ocen[aęy]|stopie[nń])\s*[:\-]?\s*(\d{1,3}%|[1-6][+-]?(?![\d%]|\.\d))""",
        RegexOption.IGNORE_CASE
    )
    private val ISO_DATE = Regex("(\\d{4}-\\d{2}-\\d{2})")
    private val DOT_DATE = Regex("(\\d{1,2}\\.\\d{1,2}\\.\\d{4})")
    private val DOT_FORMAT = DateTimeFormatter.ofPattern("d.M.yyyy")
    private val STORED_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    fun isExamOrHomework(text: String): Boolean = EXAM_OR_HOMEWORK.containsMatchIn(text)

    /** Ocena z powiadomienia do czasu synchronizacji z dziennikiem; [period] - bieżący okres. */
    fun grade(title: String, body: String, postedOn: LocalDate, period: Int): StudentGrade? {
        val value = GRADE.find("$title $body")?.groupValues?.get(1) ?: return null
        val subject = subject(title, body) ?: "Przedmiot szkolny"
        val dateText = postedOn.format(STORED_FORMAT)
        return StudentGrade(
            id = "${StudentGrade.NOTIFICATION_ID_PREFIX}grade_${(subject + value + dateText + body).hashCode()}",
            subject = subject,
            value = value,
            category = "Z powiadomienia eduVULCAN",
            description = body.takeIf { it.isNotBlank() },
            dateText = dateText,
            periodNumber = period,
            updatedAtEpochSeconds = System.currentTimeMillis() / 1000
        )
    }

    /** Data z treści; "jutro" i "dziś" liczone od dnia powiadomienia [postedOn]. */
    fun date(text: String, postedOn: LocalDate): LocalDate? {
        ISO_DATE.find(text)?.let { m -> runCatching { return LocalDate.parse(m.value) } }
        DOT_DATE.find(text)?.let { m -> runCatching { return LocalDate.parse(m.value, DOT_FORMAT) } }

        val lower = text.lowercase(Locale.getDefault())
        if (lower.contains("jutro")) return postedOn.plusDays(1)
        if (lower.contains("pojutrze")) return postedOn.plusDays(2)
        if (lower.contains("dzisiaj") || lower.contains("dziś")) return postedOn
        return null
    }

    fun subject(title: String, body: String): String? {
        val afterColon = "$title: $body".substringAfter(":", "").trim()
        if (afterColon.isBlank()) return null
        val candidate = afterColon.substringBefore("\n").substringBefore("(").substringBefore("-").trim()
        return candidate.takeIf { it.length in 2..40 }
    }
}
