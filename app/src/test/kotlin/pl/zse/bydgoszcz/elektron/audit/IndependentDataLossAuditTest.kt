package pl.zse.bydgoszcz.elektron.audit

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.AesGcmCredentialCipher
import pl.zse.bydgoszcz.elektron.data.local.AttendanceDao
import pl.zse.bydgoszcz.elektron.data.local.AttendanceEntity
import pl.zse.bydgoszcz.elektron.data.local.GradeDao
import pl.zse.bydgoszcz.elektron.data.local.GradeEntity
import pl.zse.bydgoszcz.elektron.data.local.SchoolEventDao
import pl.zse.bydgoszcz.elektron.data.local.SchoolEventEntity
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanWebAuthenticator
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.VulcanApiClient
import pl.zse.bydgoszcz.elektron.data.repository.CalendarRepositoryImpl
import pl.zse.bydgoszcz.elektron.domain.model.EduVulcanSession
import pl.zse.bydgoszcz.elektron.work.NotificationSink

/**
 * Niezależny audyt utraty danych: odpowiedź 200 z pustym lub złym ciałem listy
 * jest w kliencie sukcesem z zerem wydarzeń, a repozytorium nadpisuje magazyn.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IndependentDataLossAuditTest {

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val contextJson = """{"uczniowie":[{"key":"student-key-1","idDziennik":42,"uczen":"Jan Kowalski"}]}"""

    private class FakeEventDao : SchoolEventDao {
        val items = mutableListOf<SchoolEventEntity>()
        private val flow = MutableStateFlow<List<SchoolEventEntity>>(emptyList())
        override fun observeForDate(dateEpochDay: Long): Flow<List<SchoolEventEntity>> = flow
        override fun observeForRange(fromDay: Long, toDay: Long): Flow<List<SchoolEventEntity>> = flow
        override fun observeUpcoming(fromDay: Long, limit: Int): Flow<List<SchoolEventEntity>> = flow
        override suspend fun getForRange(fromDay: Long, toDay: Long): List<SchoolEventEntity> = items.toList()
        override suspend fun upsertAll(items: List<SchoolEventEntity>) {
            this.items.removeAll { e -> items.any { it.id == e.id } }
            this.items.addAll(items)
            flow.value = this.items.toList()
        }
        override suspend fun clear() {
            items.clear()
            flow.value = emptyList()
        }
        override suspend fun clearVulcanEvents() {
            items.removeAll { it.id.startsWith("vulcan_") || it.id.startsWith("eduvulcan_") || it.id.startsWith("notif_eduvulcan_") }
            flow.value = items.toList()
        }
        override suspend fun clearApiEvents() {
            items.removeAll { it.id.startsWith("vulcan_") || it.id.startsWith("eduvulcan_") }
            flow.value = items.toList()
        }
        override suspend fun clearIcalEvents() {
            items.removeAll { !it.id.startsWith("vulcan_") && !it.id.startsWith("eduvulcan_") && !it.id.startsWith("notif_eduvulcan_") }
            flow.value = items.toList()
        }
        override suspend fun deleteOlderThan(beforeDay: Long) {
            items.removeAll { it.dateEpochDay < beforeDay }
            flow.value = items.toList()
        }
    }

    private class FakeAttendanceDao : AttendanceDao {
        private val flow = MutableStateFlow<List<AttendanceEntity>>(emptyList())
        override fun getAll(): Flow<List<AttendanceEntity>> = flow
        override suspend fun upsertAll(stats: List<AttendanceEntity>) { flow.value = stats }
        override suspend fun clear() { flow.value = emptyList() }
    }

    private class FakeGradeDao : GradeDao {
        private val items = mutableListOf<GradeEntity>()
        private val flow = MutableStateFlow<List<GradeEntity>>(emptyList())
        override fun observeAll(): Flow<List<GradeEntity>> = flow
        override suspend fun getAll(): List<GradeEntity> = items.toList()
        override suspend fun upsertAll(grades: List<GradeEntity>) {
            items.removeAll { e -> grades.any { it.id == e.id } }
            items.addAll(grades)
            flow.value = items.toList()
        }
        override suspend fun upsert(grade: GradeEntity) {
            items.removeAll { it.id == grade.id }
            items.add(grade)
            flow.value = items.toList()
        }
        override suspend fun deleteById(id: String) { items.removeAll { it.id == id }; flow.value = items.toList() }
        override suspend fun clear() { items.clear(); flow.value = emptyList() }
        override suspend fun replaceAll(grades: List<GradeEntity>) { items.clear(); items.addAll(grades); flow.value = items.toList() }
    }

    private class NoOpSink : NotificationSink {
        override suspend fun postSubstitution(sub: pl.zse.bydgoszcz.elektron.domain.model.Substitution, originalSubject: String?) = Unit
        override suspend fun postAnnouncement(ann: pl.zse.bydgoszcz.elektron.domain.model.Announcement) = Unit
        override suspend fun postGeneric(title: String, body: String, deepLink: String?) = Unit
    }

    private fun response(req: Request, code: Int, body: String): Response = Response.Builder()
        .request(req).protocol(Protocol.HTTP_1_1).code(code).message("AUDIT")
        .body(body.toResponseBody(jsonType))
        .build()

    private fun newRepository(mode: AtomicReference<String>): Pair<CalendarRepositoryImpl, FakeEventDao> = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val eventDao = FakeEventDao()
        val okHttp = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val req = chain.request()
            val path = req.url.encodedPath
            when {
                path.endsWith("/api/Context") -> response(req, 200, contextJson)
                path.endsWith("/api/SprawdzianyZadaniaDomowe") -> when (mode.get()) {
                    "EMPTY" -> response(req, 200, "")
                    "WRONG_SHAPE" -> response(req, 200, """{"sprawdzianyZadaniaDomowe":null}""")
                    "VALID_EMPTY" -> response(req, 200, "[]")
                    else -> response(
                        req, 200,
                        """[{"id":1,"data":"2026-12-10","przedmiotNazwa":"Matematyka","typ":1}]"""
                    )
                }
                path.contains("Szczegoly") -> response(req, 200, "{}")
                path.endsWith("/api/Przedmioty") -> response(req, 200, "[]")
                path.endsWith("/api/OkresyKlasyfikacyjne") -> response(req, 200, "[]")
                else -> response(req, 404, "")
            }
        }).build()

        val repo = CalendarRepositoryImpl(
            context = context,
            schoolEventDao = eventDao,
            attendanceDao = FakeAttendanceDao(),
            gradeDao = FakeGradeDao(),
            okHttp = okHttp,
            vulcanApiClient = VulcanApiClient(okHttp),
            eduVulcanAuthenticator = EduVulcanWebAuthenticator(context),
            notificationSink = NoOpSink()
        )
        repo.credentialCipher = AesGcmCredentialCipher { SecretKeySpec(ByteArray(16) { 7 }, "AES") }
        // Uwaga: repo.clear() celowo nie jest wołane - w Robolectric blokuje wątek główny
        // (withContext(Dispatchers.Main) wewnątrz clear()), a runBlocking czeka na ten sam wątek.
        val session = EduVulcanSession(
            domain = "eduvulcan.pl",
            symbol = "bydgoszcz",
            studentKey = "student-key-1",
            idDziennik = 42,
            pupilName = "Jan Kowalski",
            schoolName = "ZSE",
            className = "4TP",
            cookiesHeader = "@scope=uczen.eduvulcan.pl|/bydgoszcz|1; EfebSso=token1"
        )
        val connected = repo.connectEduVulcan(session)
        assertTrue("connect failed: ${connected.exceptionOrNull()}", connected.isSuccess)
        assertEquals("Baza powinna mieć wydarzenie po pierwszym synku", 1, eventDao.items.size)
        repo to eventDao
    }

    @Test
    fun `empty 200 event response must not erase stored exams`() = runBlocking {
        val mode = AtomicReference("INITIAL")
        val (repo, dao) = newRepository(mode)

        mode.set("EMPTY")
        val res = repo.sync()
        assertTrue("sync failed: ${res.exceptionOrNull()}", res.isSuccess)
        assertEquals(
            "Po 200 z pustym ciałem poprzednie wydarzenia zniknęły z bazy",
            1,
            dao.items.size
        )
    }

    @Test
    fun `structurally wrong 200 event response must not erase stored exams`() = runBlocking {
        val mode = AtomicReference("INITIAL")
        val (repo, dao) = newRepository(mode)

        mode.set("WRONG_SHAPE")
        val res = repo.sync()
        assertTrue("sync failed: ${res.exceptionOrNull()}", res.isSuccess)
        assertEquals(
            "Po 200 z nieoczekiwaną strukturą JSON poprzednie wydarzenia zniknęły z bazy",
            1,
            dao.items.size
        )
    }

    @Test
    fun `valid empty event list is allowed to clear stored exams`() = runBlocking {
        val mode = AtomicReference("INITIAL")
        val (repo, dao) = newRepository(mode)

        mode.set("VALID_EMPTY")
        val res = repo.sync()
        assertTrue("sync failed: ${res.exceptionOrNull()}", res.isSuccess)
        assertEquals("Poprawna pusta lista oznacza brak wydarzeń", 0, dao.items.size)
    }
}
