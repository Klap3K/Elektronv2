package pl.zse.bydgoszcz.elektron.data.repository

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Regresja P1-1: DataStore `calendar_preferences` → `calendar_prefs` bez migracji pliku. */
class CalendarPreferencesMigrationTest {

    private val dir: File = Files.createTempDirectory("calendar-prefs-migration").toFile()

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun copiesLegacyStoreWhenNewStoreIsMissing() {
        val payload = byteArrayOf(1, 2, 3)
        val legacy = File(dir, "calendar_preferences.preferences_pb").apply { writeBytes(payload) }
        val current = File(dir, "calendar_prefs.preferences_pb")

        assertTrue(migrateLegacyCalendarPreferences(dir))
        assertTrue(current.exists())
        assertArrayEquals(payload, current.readBytes())
        assertFalse(legacy.exists())
    }

    @Test
    fun replacesEmptyStoreLeftByBrokenUpgrade() {
        val payload = byteArrayOf(4, 5)
        val legacy = File(dir, "calendar_preferences.preferences_pb").apply { writeBytes(payload) }
        val current = File(dir, "calendar_prefs.preferences_pb").apply { writeBytes(ByteArray(0)) }

        assertTrue(migrateLegacyCalendarPreferences(dir))
        assertArrayEquals(payload, current.readBytes())
        assertFalse(legacy.exists())
    }

    @Test
    fun neverOverwritesStoreThatAlreadyHasData() {
        File(dir, "calendar_preferences.preferences_pb").writeBytes(byteArrayOf(9))
        val current = File(dir, "calendar_prefs.preferences_pb").apply { writeBytes(byteArrayOf(7, 7, 7)) }

        assertFalse(migrateLegacyCalendarPreferences(dir))
        assertArrayEquals(byteArrayOf(7, 7, 7), current.readBytes())
    }

    @Test
    fun doesNothingWhenLegacyStoreIsAbsent() {
        assertFalse(migrateLegacyCalendarPreferences(dir))
        assertFalse(File(dir, "calendar_prefs.preferences_pb").exists())
    }
}