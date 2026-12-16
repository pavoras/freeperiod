package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.freeperiod.shared.getString
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import org.jetbrains.compose.resources.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.datetime.LocalTime
import org.freeperiod.app.AppContainer
import org.freeperiod.app.summary.SummaryPdf
import org.freeperiod.app.summary.summaryRows
import org.freeperiod.engine.summary
import org.freeperiod.app.lock.lockAvailable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

private enum class SettingsPage { MAIN, APPEARANCE, BACKUP, PRIVACY, ABOUT, SUPPORT, SITUATION, REMINDERS, REMINDER_EDITOR, DAY_ENTRY, IMPORT, SUMMARY }

@Composable
fun SettingsRoute(container: AppContainer, dayEntryOnly: Boolean = false, home: Int = 0, onExit: () -> Unit = {}) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val model: SettingsViewModel = viewModel(factory = viewModelFactory {
        initializer { SettingsViewModel(container.repository, container.settings, { lockAvailable(appContext) }) { container.autoBackup.turnOff() } }
    })
    val backup: BackupViewModel = viewModel(factory = viewModelFactory {
        initializer { BackupViewModel(container.repository, container.backupIo, container.clock) }
    })
    val auto: AutoBackupViewModel = viewModel(factory = viewModelFactory {
        initializer { AutoBackupViewModel(container.autoBackup, container.settings) }
    })
    val autoState by auto.state.collectAsStateWithLifecycle()
    val tracking: TrackingSettingsViewModel = viewModel(factory = viewModelFactory {
        initializer { TrackingSettingsViewModel(container.repository) }
    })
    val trackingState by tracking.state.collectAsStateWithLifecycle()
    var editingReminderJson by rememberSaveable { mutableStateOf<String?>(null) }
    val editingReminder = remember(editingReminderJson) { editingReminderJson?.let { Json.decodeFromString<org.freeperiod.engine.Reminder>(it) } }
    fun editReminder(value: org.freeperiod.engine.Reminder) { editingReminderJson = Json.encodeToString(value) }
    val settings by model.state.collectAsStateWithLifecycle()
    val recovery by backup.state.collectAsStateWithLifecycle()
    val support by container.supporter.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val reminderAccess = rememberReminderAccess(container.notifications)
    // Opened from the day entry: only Customize day entry, and back returns there.
    var page by rememberSaveable { mutableStateOf(if (dayEntryOnly) SettingsPage.DAY_ENTRY else SettingsPage.MAIN) }
    var importStart by rememberSaveable { mutableStateOf<ImportStart?>(null) }
    var externalError by remember { mutableStateOf(false) }
    val back = { if (dayEntryOnly && page == SettingsPage.DAY_ENTRY) onExit() else page = when (page) { SettingsPage.REMINDER_EDITOR -> SettingsPage.REMINDERS; SettingsPage.IMPORT -> SettingsPage.BACKUP; else -> SettingsPage.MAIN }; backup.cancelRestore() }
    fun saveReminder(value: org.freeperiod.engine.Reminder) {
        if (value.enabled && trackingState.data.reminders.none { it.enabled }) reminderAccess.requestPermission()
        tracking.reminder(value)
    }
    BackHandler(page != SettingsPage.MAIN || dayEntryOnly, onBack = back)
    // Each new [home] (Settings tapped again in the bottom bar) returns to the overview; coming back to the tab doesn't.
    var homeSeen by rememberSaveable { mutableIntStateOf(home) }
    LaunchedEffect(home) {
        if (home != homeSeen) { homeSeen = home; page = SettingsPage.MAIN; backup.cancelRestore() }
    }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { backup.createdDocument(it) }
    val createCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { backup.createdDocument(it) }
    val createPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { backup.createdDocument(it) }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { backup.restoreDocument(it) }
    val chooseFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { auto.folderChosen(it?.toString()) }
    LaunchedEffect(auto) {
        auto.folderRequests.collect {
            try { chooseFolder.launch(null) }
            catch (_: ActivityNotFoundException) { auto.folderChosen(null) }
            catch (_: SecurityException) { auto.folderChosen(null) }
        }
    }
    LaunchedEffect(backup) {
        backup.documents.collect { request ->
            try {
                when (request) {
                    DocumentRequest.Open -> openBackup.launch(arrayOf("application/octet-stream", "*/*"))
                    is DocumentRequest.Create -> when (request.mime) {
                        "text/csv" -> createCsv.launch(request.filename)
                        "application/pdf" -> createPdf.launch(request.filename)
                        else -> createBackup.launch(request.filename)
                    }
                }
            } catch (_: ActivityNotFoundException) { backup.documentLaunchFailed() }
            catch (_: SecurityException) { backup.documentLaunchFailed() }
        }
    }
    fun openExternal(intent: Intent) {
        externalError = false
        try { context.startActivity(intent) }
        catch (_: ActivityNotFoundException) { externalError = true }
        catch (_: SecurityException) { externalError = true }
    }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    Surface(Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
        Column {
            if (trackingState.error) Text(stringResource(Res.string.error_storage))
            if (externalError) Text(stringResource(Res.string.settings_external_error))
            when (page) {
                // Keyed by [homeSeen]: Settings tapped again also scrolls the overview back to the top.
                SettingsPage.MAIN -> key(homeSeen) { Column {
                    RecoveryMessage(recovery)
                    SettingsScreen(settings, SettingsActions(
                        typicalLength = { model.setTypicalLength(it) }, paused = { model.setPaused(it) },
                        situation = { page = SettingsPage.SITUATION }, reminders = { page = SettingsPage.REMINDERS },
                        dayEntry = { page = SettingsPage.DAY_ENTRY },
                        appearance = { page = SettingsPage.APPEARANCE }, language = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                openExternal(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:${context.packageName}")))
                            }
                        }, backup = { page = SettingsPage.BACKUP }, csv = { backup.exportCsv() }, summary = { page = SettingsPage.SUMMARY },
                        privacy = { page = SettingsPage.PRIVACY }, about = { page = SettingsPage.ABOUT },
                        support = { page = SettingsPage.SUPPORT }, deleteAll = { model.deleteAllData() },
                        lockEnabled = { model.setLockEnabled(it) }, lockTimeout = { model.setLockTimeout(it) }),
                        recovery.busy || recovery.awaitingDocument, support)
                    // Earlier purchases count on every phone; Play needs a moment, so ask whenever Settings opens.
                    LaunchedEffect(Unit) { container.supporter.refresh() }
                } }
                SettingsPage.SITUATION -> SituationScreen(trackingState.data.situation, container.clock(), { tracking.situation(it) }, back,
                    onOfferReminder = { editReminder(it); page = SettingsPage.REMINDER_EDITOR },
                    extras = TrackingExtras(optionalCategories.filter { field ->
                            trackingState.data.overrides.any { it.key == "category:$field" && !it.hidden } }.toSet(),
                        { field, show -> tracking.showCategory(field, show) },
                        { on, hide -> tracking.painDiary(on, painDiaryCategories({ context.getString(it) }), hide) }))
                SettingsPage.REMINDERS -> RemindersScreen(trackingState.data.reminders, ::saveReminder,
                    { editReminder(it); page = SettingsPage.REMINDER_EDITOR }, {
                        editReminder(org.freeperiod.engine.Reminder(0, org.freeperiod.engine.ReminderKind.CUSTOM, null,
                            org.freeperiod.engine.Recurrence.Daily, LocalTime(20, 0), false))
                        page = SettingsPage.REMINDER_EDITOR
                    }, { tracking.deleteReminder(it) }, back, settings.device.explicitNotifications, { model.setExplicitNotifications(it) },
                    reminderAccess.available, { openExternal(reminderAccess.settingsIntent) })
                SettingsPage.REMINDER_EDITOR -> editingReminder?.let {
                    ReminderEditor(it, container.clock(), { value -> saveReminder(value); page = SettingsPage.REMINDERS }, back)
                } ?: RemindersScreen(trackingState.data.reminders, ::saveReminder, {}, {}, {}, back)
                SettingsPage.DAY_ENTRY -> DayEntrySettingsScreen(trackingState.data, container.clock(), back,
                    { key, hidden, order -> tracking.override(key, hidden, order) }, { tracking.reorder(it) },
                    { tracking.category(it) }, { tracking.archive(it) },
                    { name, icon, category, field -> tracking.item(name, icon, category, field,
                        context.getString(org.freeperiod.app.ui.day.builtInCategories.find { it.key == field }?.label ?: Res.string.entry_tags)) },
                    onRestore = { tracking.restore(it) }, onAppearance = { tracking.appearance(it) },
                    onEditItem = { tracking.editItem(it) }, onDeleteItem = { tracking.deleteItem(it) },
                    archive = ArchiveActions({ tracking.deleteCategory(it) }, { tracking.restoreItem(it) },
                        { tracking.deleteItemForever(it) }, { tracking.resetCustomization() }),
                    onChart = { category, on -> tracking.chart(category, on) },
                    onChoice = { field, single, name -> tracking.choice(field, single, name) })
                SettingsPage.APPEARANCE -> AppearanceScreen(settings.accent, { model.setAccent(it) }, back, trackingState.data.overrides,
                    settings.device.themeMode, { model.setThemeMode(it) })
                SettingsPage.BACKUP -> BackupScreen(recovery, { password, confirm -> backup.createBackup(password, confirm) },
                    backup::openRestore, { backup.decodeRestore(it) }, { backup.confirmRestore() }, backup::cancelRestore, back, onImport = { importStart = it; page = SettingsPage.IMPORT },
                    auto = autoState, autoActions = AutoBackupActions(auto::choose, auto::start, auto::backUpNow, auto::turnOff))
                SettingsPage.IMPORT -> ImportRoute(container, start = importStart) { page = SettingsPage.BACKUP }
                SettingsPage.SUMMARY -> SummaryScreen(recovery.busy || recovery.awaitingDocument, recovery.message, recovery.error, { months, notes ->
                    backup.exportSummary(months) { data, from, to ->
                        val facts = summary(data.periods, data.dayLogs, from, to)
                        SummaryPdf.render(facts, summaryRows(facts, data, { context.getString(it) }, notes), { context.getString(it) }, to, locale)
                    }
                }, back)
                SettingsPage.PRIVACY -> PrivacyScreen(back, { openExternal(Intent(Intent.ACTION_VIEW, Uri.parse(AppLinks.PRIVACY_URL))) },
                    purchases = container.supporter.libraryNotice != null)
                SettingsPage.ABOUT -> AboutScreen(version, back, { openExternal(Intent(Intent.ACTION_VIEW, Uri.parse(AppLinks.SOURCE_URL))) },
                    container.supporter.libraryNotice)
                SettingsPage.SUPPORT -> SupportScreen(support, back) { id -> activity?.let { container.supporter.buy(it, id) } }
            }
        }
    }
}
