package pl.zse.bydgoszcz.elektron.service

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.domain.model.ClassroomDuty
import pl.zse.bydgoszcz.elektron.domain.model.DayOfWeek
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroup
import pl.zse.bydgoszcz.elektron.domain.model.SchoolClass
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent
import pl.zse.bydgoszcz.elektron.domain.model.SchoolRoom
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyle
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.Teacher
import pl.zse.bydgoszcz.elektron.domain.repository.CalendarRepository
import pl.zse.bydgoszcz.elektron.domain.repository.DutyRepository
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveBellNotificationManagerTest {

    private class FakeTimetable(var lessons: List<Lesson>) : TimetableRepository {
        override suspend fun syncSidebar() = error("No network")
        override suspend fun syncTimetable(classId: String, anchorDate: LocalDate) = error("No network")
        override fun observeClasses() = flowOf(emptyList<SchoolClass>())
        override fun observeTeachers() = flowOf(emptyList<Teacher>())
        override fun observeRooms() = flowOf(emptyList<SchoolRoom>())
        override fun observeLessons(classId: String, from: LocalDate, to: LocalDate) = flowOf(lessons)
        override fun observeAllLessons(from: LocalDate, to: LocalDate) = flowOf(lessons)
        override suspend fun getLessonsOnce(classId: String, from: LocalDate, to: LocalDate) =
            lessons.filter { it.classId == classId && it.date in from..to }
        override suspend fun enrichWithTeacherNames(lessons: List<Lesson>) = lessons
        override suspend fun hasLessons(classId: String, from: LocalDate, to: LocalDate) = true
    }

    private val fakeCalendar: CalendarRepository = Proxy.newProxyInstance(
        CalendarRepository::class.java.classLoader,
        arrayOf(CalendarRepository::class.java)
    ) { _, method, _ ->
        when (method.name) {
            "observeEventsForDate" -> flowOf(emptyList<SchoolEvent>())
            else -> error("Unexpected method: ${method.name}")
        }
    } as CalendarRepository

    private val fakeDuty = object : DutyRepository {
        override val studentNumber: Flow<Int?> = flowOf(null)
        override val classSize: Flow<Int> = flowOf(30)
        override fun observeDuty(date: LocalDate): Flow<ClassroomDuty> =
            flowOf(ClassroomDuty(null, 30, 1, 2, false, false, null))
        override suspend fun setStudentNumber(number: Int?) {}
        override suspend fun setClassSize(size: Int) {}
    }

    private lateinit var app: Application
    private lateinit var nm: NotificationManager
    private lateinit var settings: FakeSettings

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        nm = app.getSystemService(NotificationManager::class.java)
        settings = FakeSettings().apply {
            runBlocking {
                setSelectedClassId("o3")
                setLiveBellNotificationEnabled(true)
            }
        }
    }

    @Test
    fun duringSubstitutedLessonShowsSubstituteInsteadOfOriginalSubject() = runBlocking {
        val day = LocalDate.of(2026, 12, 17)
        val sub = Substitution(
            id = "s1",
            date = day,
            lessonNumber = 5,
            classShortName = "2B",
            groupNumber = null,
            roomOrInfo = "214",
            substituteTeacher = "M. Chełminiak",
            notes = null,
            originalTeacher = "AB",
            originalSubject = "fizyka"
        )
        val lesson5 = Lesson(
            id = "l5",
            classId = "o3",
            className = "2B",
            date = day,
            dayOfWeek = DayOfWeek.CZWARTEK,
            number = 5,
            timeFrom = LocalTime.of(11, 40),
            timeTo = LocalTime.of(12, 25),
            groups = listOf(LessonGroup("fizyka", "AB", null, null, "211", null, null, null)),
            note = null,
            substitution = sub
        )
        val lesson6 = Lesson(
            id = "l6",
            classId = "o3",
            className = "2B",
            date = day,
            dayOfWeek = DayOfWeek.CZWARTEK,
            number = 6,
            timeFrom = LocalTime.of(12, 35),
            timeTo = LocalTime.of(13, 20),
            groups = listOf(LessonGroup("zaj.z wych.", "CD", null, null, "218", null, null, null)),
            note = null,
            substitution = null
        )

        val mgr = LiveBellNotificationManager(app, settings, FakeTimetable(listOf(lesson5, lesson6)), fakeCalendar, fakeDuty)
        mgr.updateNotification(LocalDateTime.of(day, LocalTime.of(11, 54)))

        val posted = shadowOf(nm).allNotifications.singleOrNull {
            shadowOf(nm).getNotification(LiveBellNotificationManager.NOTIFICATION_ID) != null
        } ?: shadowOf(nm).getNotification(LiveBellNotificationManager.NOTIFICATION_ID)
        assertNotNull(posted)

        val title = posted.extras.getString(Notification.EXTRA_TITLE).orEmpty()
        val text = posted.extras.getString(Notification.EXTRA_TEXT).orEmpty()

        assertTrue("Expected substitution headline in title, got: $title", title.contains("Zastępstwo: M. Chełminiak"))
        assertTrue("Expected substitution room in title, got: $title", title.contains("s. 214"))
        assertFalse("Original subject 'fizyka' must not appear in title: $title", title.contains("fizyka"))
        assertEquals("11:40–12:25 • Następna: zaj.z wych. (s. 218)", text)
    }

    @Test
    fun duringRegularLessonUsesCustomSubjectStyleAndSkipsFreedNextLesson() = runBlocking {
        val day = LocalDate.of(2026, 12, 17)
        settings.setSubjectStyle("j.polski", SubjectStyle(name = "Polski"))

        val lesson5 = Lesson(
            id = "l5",
            classId = "o3",
            className = "2B",
            date = day,
            dayOfWeek = DayOfWeek.CZWARTEK,
            number = 5,
            timeFrom = LocalTime.of(11, 40),
            timeTo = LocalTime.of(12, 25),
            groups = listOf(LessonGroup("j.polski", "EF", null, null, "105", null, null, null)),
            note = null,
            substitution = null
        )
        val freedLesson6 = Lesson(
            id = "l6",
            classId = "o3",
            className = "2B",
            date = day,
            dayOfWeek = DayOfWeek.CZWARTEK,
            number = 6,
            timeFrom = LocalTime.of(12, 35),
            timeTo = LocalTime.of(13, 20),
            groups = listOf(LessonGroup("wf", "GH", null, null, "S1", null, null, null)),
            note = null,
            substitution = Substitution("s2", day, 6, "2B", null, "Uczniowie zwolnieni do domu", null, null, "GH")
        )

        val mgr = LiveBellNotificationManager(app, settings, FakeTimetable(listOf(lesson5, freedLesson6)), fakeCalendar, fakeDuty)
        mgr.updateNotification(LocalDateTime.of(day, LocalTime.of(11, 50)))

        val posted = shadowOf(nm).getNotification(LiveBellNotificationManager.NOTIFICATION_ID)
        assertNotNull(posted)

        val title = posted.extras.getString(Notification.EXTRA_TITLE).orEmpty()
        val text = posted.extras.getString(Notification.EXTRA_TEXT).orEmpty()

        assertEquals("🔔 5. Polski • s. 105", title)
        assertEquals("11:40–12:25 • Ostatnia lekcja dzisiaj", text)
    }
}
