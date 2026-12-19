package pl.zse.bydgoszcz.elektron.presentation.settings

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SESSION_EXPIRED
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SIGN_IN_AGAIN
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SYNC_WARNING
import pl.zse.bydgoszcz.elektron.presentation.calendar.FakeCalendarRepository

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class CalendarSectionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun onlyConfirmedExpiryChangesSettingsAndReauthenticationCanBeCancelled() {
        var requiresReauth by mutableStateOf(false)
        var accountChanges = 0
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    CalendarSection(
                        vulcanAccount = FakeCalendarRepository.account,
                        isRegistering = false,
                        calendarUrl = null,
                        isSyncing = false,
                        lastSyncEpochSeconds = null,
                        lastSyncError = "Nie udało się odświeżyć sesji przez błąd sieci.",
                        eduVulcanReauthRequired = requiresReauth,
                        onConnectEduVulcan = { accountChanges++ },
                        onDisconnectVulcan = { accountChanges++ },
                        onSetUrl = {},
                        onSync = {},
                        onClear = {}
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("Połączono").assertExists()
        compose.onNodeWithText(EDU_VULCAN_SYNC_WARNING).assertExists()
        compose.onNodeWithText(EDU_VULCAN_SIGN_IN_AGAIN).assertDoesNotExist()

        compose.runOnIdle { requiresReauth = true }

        compose.onNodeWithContentDescription("Połączono").assertDoesNotExist()
        compose.onNodeWithText(EDU_VULCAN_SESSION_EXPIRED, substring = true).assertExists()
        compose.onNodeWithText("Odnów sesję eduVULCAN").assertDoesNotExist()
        compose.onNodeWithText(EDU_VULCAN_SIGN_IN_AGAIN).performClick()
        compose.onNodeWithText("Odnów sesję eduVULCAN").assertExists()
        compose.onNodeWithText("Login lub e-mail eduVULCAN").assertDoesNotExist()
        compose.onNodeWithText("Hasło").assertDoesNotExist()
        compose.onNodeWithText("Anuluj").performClick()
        compose.onNodeWithText(EDU_VULCAN_SIGN_IN_AGAIN).assertExists()
        assertEquals(0, accountChanges)
    }
}
