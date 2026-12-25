package pl.zse.bydgoszcz.elektron.presentation.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import pl.zse.bydgoszcz.elektron.domain.model.EduVulcanSession
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalSwissColors
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_CACHED_DATA_AVAILABLE
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SESSION_EXPIRED
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SIGN_IN_AGAIN
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SYNC_WARNING
import pl.zse.bydgoszcz.elektron.presentation.calendar.EduVulcanLoginDialog
import pl.zse.bydgoszcz.elektron.presentation.common.GroupedSection
import pl.zse.bydgoszcz.elektron.service.EduVulcanAppBridge
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun CalendarSection(
    vulcanAccount: VulcanAccount?,
    isRegistering: Boolean,
    calendarUrl: String?,
    isSyncing: Boolean,
    lastSyncEpochSeconds: Long?,
    lastSyncError: String?,
    eduVulcanReauthRequired: Boolean,
    attendanceTargetPercent: Int = 75,
    onSetAttendanceTargetPercent: (Int) -> Unit = {},
    onConnectEduVulcan: (EduVulcanSession) -> Unit,
    onDisconnectVulcan: () -> Unit,
    onSetUrl: (String?) -> Unit,
    onSync: () -> Unit,
    onClear: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reauthAccount = vulcanAccount?.takeIf { it.isEduVulcan && eduVulcanReauthRequired }

    var showEduVulcanLoginDialog by remember { mutableStateOf(false) }
    var loginReauthAccount by remember { mutableStateOf<VulcanAccount?>(null) }
    var showGradesDialog by remember { mutableStateOf(false) }
    var showExamsDialog by remember { mutableStateOf(false) }
    var showTargetThresholdDialog by remember { mutableStateOf(false) }
    var showAppBridgeDialog by remember { mutableStateOf(false) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var confirmDisconnect by remember { mutableStateOf(false) }

    var isAppInstalled by remember { mutableStateOf(EduVulcanAppBridge.isEduVulcanAppInstalled(context)) }
    var isBridgeEnabled by remember { mutableStateOf(EduVulcanAppBridge.isNotificationBridgeEnabled(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAppInstalled = EduVulcanAppBridge.isEduVulcanAppInstalled(context)
                isBridgeEnabled = EduVulcanAppBridge.isNotificationBridgeEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    GroupedSection(
        title = "Dziennik eduVULCAN (Oceny, Sprawdziany, Frekwencja)",
        icon = Icons.Outlined.CalendarMonth,
        footer = "Zaloguj się swoim loginem i hasłem do eduVULCAN lub włącz przechwytywanie danych z zainstalowanej na telefonie aplikacji eduVULCAN. Oceny, sprawdziany, prace klasowe, kartkówki i frekwencja trafią bezpośrednio do aplikacji."
    ) {
        val isConnected = vulcanAccount != null

        if (isConnected) {
            val loginInfo = vulcanAccount.loginUsername.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
            ActionRow(
                label = "Uczeń: ${vulcanAccount.pupilName}",
                supporting = "${vulcanAccount.schoolName} (${vulcanAccount.symbol})$loginInfo",
                trailing = {
                    Icon(
                        imageVector = if (reauthAccount != null) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle,
                        contentDescription = if (reauthAccount != null) null else "Połączono",
                        tint = if (reauthAccount != null) LocalSwissColors.current.signal else LocalSwissColors.current.safe,
                        modifier = Modifier.size(20.dp)
                    )
                }
            )

            RowDivider()

            val syncLabel = if (isSyncing) "Trwa synchronizacja z eduVULCAN…" else "Synchronizuj oceny, sprawdziany i frekwencję"
            val lastSyncFormatted = lastSyncEpochSeconds?.let {
                val instant = Instant.ofEpochSecond(it)
                val formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
                    .withZone(ZoneId.systemDefault())
                "Ostatnie pobranie danych: " + formatter.format(instant)
            }

            if (reauthAccount != null) {
                Text(
                    text = "$EDU_VULCAN_SESSION_EXPIRED $EDU_VULCAN_CACHED_DATA_AVAILABLE",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalSwissColors.current.signal,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                ActionRow(
                    label = if (isRegistering) "Odnawianie sesji eduVULCAN…" else EDU_VULCAN_SIGN_IN_AGAIN,
                    supporting = lastSyncFormatted,
                    enabled = !isRegistering && !isSyncing,
                    trailingChevron = !isRegistering,
                    onClick = {
                        loginReauthAccount = reauthAccount
                        showEduVulcanLoginDialog = true
                    }
                )
            } else {
                ActionRow(
                    label = syncLabel,
                    supporting = lastSyncFormatted,
                    enabled = !isSyncing && !isRegistering,
                    trailing = if (isSyncing) {
                        @Composable { CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp) }
                    } else null,
                    onClick = onSync
                )
            }

            RowDivider()
            ActionRow(
                label = "Sprawdziany, prace klasowe i zadania domowe",
                supporting = "Przeglądaj wszystkie zaimportowane sprawdziany, prace klasowe, kartkówki i zadania",
                trailingChevron = true,
                onClick = { showExamsDialog = true }
            )

            RowDivider()
            ActionRow(
                label = "Oceny i średnia (Import ocen z eduVULCAN)",
                supporting = "Przeglądaj zaimportowane oceny cząstkowe, wagi i średnie",
                trailingChevron = true,
                onClick = { showGradesDialog = true }
            )

            RowDivider()
            ActionRow(
                label = "Zmień konto / wybierz inny profil",
                trailingChevron = true,
                enabled = !isRegistering && !isSyncing,
                onClick = { showEduVulcanLoginDialog = true }
            )

            RowDivider()
            ActionRow(
                label = "Odłącz konto eduVULCAN",
                destructive = true,
                enabled = !isRegistering,
                onClick = { confirmDisconnect = true }
            )
        } else {
            ActionRow(
                label = if (isRegistering) "Łączenie z kontem eduVULCAN…" else "Zaloguj się do eduVULCAN (Login i Hasło)",
                supporting = "Pobierz oceny, sprawdziany, prace klasowe, kartkówki, zadania domowe i frekwencję",
                enabled = !isRegistering,
                trailingChevron = !isRegistering,
                trailing = if (isRegistering) {
                    @Composable { CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp) }
                } else null,
                onClick = { showEduVulcanLoginDialog = true }
            )

            RowDivider()
            ActionRow(
                label = "Sprawdziany, prace klasowe i zadania domowe",
                supporting = "Przeglądaj zaimportowane sprawdziany, prace klasowe, kartkówki i zadania",
                trailingChevron = true,
                onClick = { showExamsDialog = true }
            )

            RowDivider()
            ActionRow(
                label = "Oceny i średnia (Import ocen)",
                supporting = "Zaimportuj oceny z dziennika eduVULCAN lub oblicz średnią",
                trailingChevron = true,
                onClick = { showGradesDialog = true }
            )
        }

        // Integracja z zainstalowaną aplikacją eduVULCAN na urządzeniu
        RowDivider()
        val bridgeSupporting = when {
            isBridgeEnabled && isAppInstalled -> "Aktywne • aplikacja eduVULCAN wykryta na urządzeniu"
            isBridgeEnabled -> "Aktywne • nasłuchiwanie powiadomień z aplikacji eduVULCAN"
            isAppInstalled -> "Wykryto aplikację eduVULCAN na telefonie – kliknij, aby połączyć"
            else -> "Zaciągaj nowe wpisy z zalogowanej aplikacji eduVULCAN na urządzeniu"
        }

        ActionRow(
            label = "Zaciągaj dane z aplikacji eduVULCAN na telefonie",
            supporting = bridgeSupporting,
            trailing = {
                Icon(
                    imageVector = if (isBridgeEnabled) Icons.Outlined.NotificationsActive else Icons.Outlined.PhoneAndroid,
                    contentDescription = null,
                    tint = if (isBridgeEnabled) LocalSwissColors.current.safe else LocalSwissColors.current.inkMuted,
                    modifier = Modifier.size(20.dp)
                )
            },
            onClick = { showAppBridgeDialog = true }
        )

        RowDivider()
        ActionRow(
            label = "Docelowy próg frekwencji: ${attendanceTargetPercent}%",
            supporting = "Wskaźnik i ostrzeżenia Strażnika Frekwencji (zalecane: 75%, min: 50%)",
            trailingChevron = true,
            onClick = { showTargetThresholdDialog = true }
        )

        // Sekcja alternatywna iCal
        RowDivider()
        val hasUrl = !calendarUrl.isNullOrBlank()
        val urlDisplay = if (hasUrl) {
            val short = calendarUrl.removePrefix("https://").removePrefix("http://").removePrefix("webcal://")
            if (short.length > 35) short.take(32) + "…" else short
        } else {
            "Opcjonalny link subskrypcyjny (.ics)"
        }

        ActionRow(
            label = "Alternatywny link kalendarza iCal",
            supporting = urlDisplay,
            trailingChevron = true,
            onClick = { showUrlDialog = true }
        )

        if (lastSyncError != null && reauthAccount == null) {
            Text(
                text = EDU_VULCAN_SYNC_WARNING,
                style = MaterialTheme.typography.bodySmall,
                color = LocalSwissColors.current.signal,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        if (hasUrl && !isConnected) {
            RowDivider()
            ActionRow(
                label = "Wyczyść konfigurację i wydarzenia",
                destructive = true,
                onClick = onClear
            )
        }
    }

    // Odłączenie kasuje też własne oceny, których nie da się pobrać ponownie.
    if (confirmDisconnect) {
        AlertDialog(
            onDismissRequest = { confirmDisconnect = false },
            title = { Text("Odłączyć konto eduVULCAN?") },
            text = { Text("Z telefonu zostaną usunięte oceny (także dodane ręcznie), sprawdziany i frekwencja. Dane w dzienniku eduVULCAN się nie zmienią.") },
            confirmButton = {
                TextButton(onClick = { confirmDisconnect = false; onDisconnectVulcan() }) {
                    Text("Odłącz", color = LocalSwissColors.current.signal)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text("Anuluj") } }
        )
    }

    // --- Dialog sprawdzianów, prac klasowych i zadań domowych ---
    if (showExamsDialog) {
        pl.zse.bydgoszcz.elektron.presentation.calendar.ExamsDialog(
            onDismiss = { showExamsDialog = false }
        )
    }

    // --- Dialog ocen ---
    if (showGradesDialog) {
        pl.zse.bydgoszcz.elektron.presentation.grades.GradesDialog(
            onDismiss = { showGradesDialog = false }
        )
    }

    // --- Dialog docelowego progu frekwencji ---
    if (showTargetThresholdDialog) {
        AlertDialog(
            onDismissRequest = { showTargetThresholdDialog = false },
            title = { Text("Docelowy próg frekwencji") },
            text = {
                Column {
                    Text(
                        "Wybierz minimalny docelowy procent obecności. Strażnik Frekwencji na bieżąco oblicza bezpieczny zapas godzin lub liczbę godzin do odrobienia.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    listOf(50, 60, 70, 75, 80, 85, 90).forEach { pct ->
                        val label = when (pct) {
                            50 -> "50% (ustawowy minimalny)"
                            75 -> "75% (zalecany bezpieczny)"
                            else -> "$pct%"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSetAttendanceTargetPercent(pct)
                                    showTargetThresholdDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = attendanceTargetPercent == pct,
                                onClick = {
                                    onSetAttendanceTargetPercent(pct)
                                    showTargetThresholdDialog = false
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTargetThresholdDialog = false }) {
                    Text("Zamknij")
                }
            }
        )
    }

    if (showEduVulcanLoginDialog) {
        EduVulcanLoginDialog(
            onDismiss = {
                showEduVulcanLoginDialog = false
                loginReauthAccount = null
            },
            onSessionConnected = { session ->
                showEduVulcanLoginDialog = false
                loginReauthAccount = null
                onConnectEduVulcan(session)
            },
            initialUsername = vulcanAccount?.loginUsername.orEmpty(),
            reauthenticateAccount = loginReauthAccount
        )
    }

    // --- Dialog mostka z zainstalowaną aplikacją eduVULCAN na telefonie ---
    if (showAppBridgeDialog) {
        AlertDialog(
            onDismissRequest = { showAppBridgeDialog = false },
            title = { Text("Integracja z aplikacją eduVULCAN na telefonie") },
            text = {
                Column {
                    Text(
                        text = if (isAppInstalled) {
                            "✅ Wykryto zainstalowaną oficjalną aplikację eduVULCAN na Twoim telefonie."
                        } else {
                            "ℹ️ Jeśli masz na telefonie zalogowaną oficjalną aplikację eduVULCAN, Elektron-Vulcan może automatycznie przechwytywać z niej nowe wpisy."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Jak to działa?\n" +
                            "1. Włącz uprawnienie „Synchronizacja z aplikacji eduVULCAN” w ustawieniach dostępu do powiadomień.\n" +
                            "2. Gdy oficjalna aplikacja eduVULCAN wyświetli powiadomienie o nowym sprawdzianie, kartkówce, zadaniu lub nieobecności, Elektron-Vulcan automatycznie zapisze je w Twoim planie lekcji i terminarzu.\n" +
                            "3. Aby pobrać pełną historię sprawdzianów i frekwencji od razu, zaloguj się także loginem i hasłem powyżej.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalSwissColors.current.inkSecondary
                    )
                    if (isAppInstalled) {
                        Spacer(Modifier.height(10.dp))
                        TextButton(
                            onClick = {
                                EduVulcanAppBridge.openInstalledEduVulcanApp(context)
                            }
                        ) {
                            Text("Otwórz zainstalowaną aplikację eduVULCAN")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAppBridgeDialog = false
                        EduVulcanAppBridge.openNotificationAccessSettings(context)
                    }
                ) {
                    Text(if (isBridgeEnabled) "Ustawienia dostępu (Aktywne)" else "Włącz dostęp do powiadomień")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAppBridgeDialog = false }) {
                    Text("Zamknij")
                }
            }
        )
    }

    // --- Dialog linku iCal ---
    if (showUrlDialog) {
        var inputUrl by remember { mutableStateOf(calendarUrl.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            title = { Text("Subskrypcja kalendarza iCal") },
            text = {
                Column {
                    Text(
                        "Wklej link subskrypcyjny kalendarza (.ics) lub adres z zewnętrznego terminarza:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = inputUrl,
                        onValueChange = { inputUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("https://... lub webcal://...") },
                        singleLine = false,
                        maxLines = 3
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showUrlDialog = false
                    onSetUrl(inputUrl.trim().takeIf { it.isNotBlank() })
                }) {
                    Text("Zapisz")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) {
                    Text("Anuluj")
                }
            }
        )
    }
}
