package pl.zse.bydgoszcz.elektron.audit

import android.content.Context
import android.net.ConnectivityManager
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.ElektronActivity
import pl.zse.bydgoszcz.elektron.ElektronApplication

/**
 * Próba testu startu/cyklu życia bez urządzenia: Robolectric + prawdziwa aplikacja Hilt.
 * To nie zastępuje logcat z Androida, ale wykrywa crashe przy onCreate/recreate.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = ElektronApplication::class)
class IndependentStartupAuditTest {

    @Test
    fun `starts on clean state and survives activity recreation`() {
        ActivityScenario.launch(ElektronActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> assertFalse(activity.isFinishing) }
            scenario.recreate()
            scenario.onActivity { activity -> assertFalse(activity.isFinishing) }
        }
    }

    @Test
    fun `starts with no active network without crashing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(ConnectivityManager::class.java)
        shadowOf(cm).setActiveNetworkInfo(null)

        ActivityScenario.launch(ElektronActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> assertFalse(activity.isFinishing) }
        }
    }
}
