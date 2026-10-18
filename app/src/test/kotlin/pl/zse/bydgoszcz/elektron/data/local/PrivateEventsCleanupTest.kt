package pl.zse.bydgoszcz.elektron.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivateEventsCleanupTest {
    @Test fun logoutCleanupRemovesOnlyDiaryEventsWithoutDependingOnNetwork() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val dao = db.schoolEventDao()
            fun event(id: String) = SchoolEventEntity(id, "test", null, "EXAM", null, 1L, null, null, null, "test")
            dao.upsertAll(listOf(event("vulcan_exam_1"), event("vulcan_2"), event("notif_eduvulcan_3"), event("ics_1"), event("vulcanXpublic")))
            dao.clearVulcanEvents()
            assertEquals(setOf("ics_1", "vulcanXpublic"), dao.getForRange(0, 2).map { it.id }.toSet())
        } finally {
            db.close()
        }
    }
}
