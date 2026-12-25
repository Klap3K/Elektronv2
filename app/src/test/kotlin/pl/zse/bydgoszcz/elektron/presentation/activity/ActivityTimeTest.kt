package pl.zse.bydgoszcz.elektron.presentation.activity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

class ActivityTimeTest {

    @Test
    fun acceptsCommonNotations() {
        assertEquals(LocalTime.of(16, 0), parseActivityTime("16:00"))
        assertEquals(LocalTime.of(8, 5), parseActivityTime(" 8:05 "))
        assertEquals(LocalTime.of(8, 30), parseActivityTime("8.30"))
        assertEquals(LocalTime.of(9, 0), parseActivityTime("9"))
    }

    @Test
    fun rejectsUnreadableTime() {
        listOf("", "25:00", "8:60", "8:5", "rano").forEach { assertNull(it, parseActivityTime(it)) }
    }
}
