package com.example.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.CredentialFallbackException
import com.example.auth.DriveAuthOutcome
import com.example.auth.GoogleAccountInfo
import com.example.auth.GoogleDriveBackupManager
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettings
import com.example.data.local.SettingsPreferences
import com.example.data.model.LedgerEntry
import com.example.data.repository.LedgerRepository
import com.example.export.ExportFormat
import com.example.export.ExportResult
import com.example.export.ReportExporter
import com.example.util.DateUtil
import com.example.util.I18n
import com.example.util.KhataStrings
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MainFilterMode { ALL, DAY, MONTH }
enum class IndViewTab { ALL, INCOME, EXPENSE, T_LEDGER }
enum class IndRangeTab { ALL, TODAY, MONTH }
enum class ExportScopeMode { DAY, MONTH }

sealed interface KhataUiEvent {
    data class Toast(val message: String, val isError: Boolean = false) : KhataUiEvent
    data class LaunchDriveConsent(val pendingIntent: PendingIntent) : KhataUiEvent
    data class ExportReady(val result: ExportResult) : KhataUiEvent
}

data class KhataUiState(
    val entries: List<LedgerEntry> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val strings: KhataStrings = I18n.bn,
    val mainFilterMode: MainFilterMode = MainFilterMode.ALL,
    val mainFilterDate: String = DateUtil.todayIso(),
    val mainFilterMonth: String = DateUtil.currentMonthIso(),
    val searchQuery: String = "",
    val individualName: String? = null,
    val indViewTab: IndViewTab = IndViewTab.ALL,
    val indRangeTab: IndRangeTab = IndRangeTab.ALL,
    val showSettings: Boolean = false,
    val isSigningIn: Boolean = false,
    val isSyncingDrive: Boolean = false,
    val driveStatusNote: String? = null,
    val isSettingsLoaded: Boolean = false,
    val isAppLocked: Boolean = false,
    val pinErrorMessage: String? = null,
) {
    val suggestedNames: List<String>
        get() = entries.map { it.name }.distinct()

    val filteredMainEntries: List<LedgerEntry>
        get() {
            val q = searchQuery.trim().lowercase()
            return entries.filter { entry ->
                val matchesDate = when (mainFilterMode) {
                    MainFilterMode.ALL -> true
                    MainFilterMode.DAY -> entry.date == mainFilterDate
                    MainFilterMode.MONTH -> entry.date.startsWith(mainFilterMonth)
                }
                val matchesQuery = q.isEmpty() ||
                    entry.name.lowercase().contains(q) ||
                    entry.note.lowercase().contains(q)
                matchesDate && matchesQuery
            }
        }

    val filteredIndividualEntries: List<LedgerEntry>
        get() {
            val target = individualName ?: return emptyList()
            val today = DateUtil.todayIso()
            val month = DateUtil.currentMonthIso()
            return entries.filter { entry ->
                if (entry.name != target) return@filter false
                when (indRangeTab) {
                    IndRangeTab.ALL -> true
                    IndRangeTab.TODAY -> entry.date == today
                    IndRangeTab.MONTH -> entry.date.startsWith(month)
                }
            }
        }
}

class KhataViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: LedgerRepository
    private val driveManager = GoogleDriveBackupManager()

    private val filterModeFlow = MutableStateFlow(MainFilterMode.ALL)
    private val filterDateFlow = MutableStateFlow(DateUtil.todayIso())
    private val filterMonthFlow = MutableStateFlow(DateUtil.currentMonthIso())
    private val searchQueryFlow = MutableStateFlow("")
    private val individualNameFlow = MutableStateFlow<String?>(null)
    private val indViewFlow = MutableStateFlow(IndViewTab.ALL)
    private val indRangeFlow = MutableStateFlow(IndRangeTab.ALL)
    private val showSettingsFlow = MutableStateFlow(false)
    private val isSigningInFlow = MutableStateFlow(false)
    private val isSyncingDriveFlow = MutableStateFlow(false)
    private val driveStatusNoteFlow = MutableStateFlow<String?>(null)
    private val isSettingsLoadedFlow = MutableStateFlow(false)
    private val isAppLockedFlow = MutableStateFlow(false)
    private val pinErrorMessageFlow = MutableStateFlow<String?>(null)
    private var suppressNextRelock = false

    private enum class PendingDriveAction { AUTHORIZE_ONLY, SIGN_IN_AND_AUTHORIZE, BACKUP, RESTORE }
    private var pendingDriveAction = PendingDriveAction.AUTHORIZE_ONLY
    private var cachedDriveToken: String? = null

    private val _events = MutableSharedFlow<KhataUiEvent>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    val uiState: StateFlow<KhataUiState>

    init {
        val db = AppDatabase.getInstance(application)
        val prefs = SettingsPreferences(application)
        repository = LedgerRepository(db.ledgerDao(), prefs)

        val coreFlow = combine(
            repository.entriesFlow,
            repository.settingsFlow,
            filterModeFlow,
            filterDateFlow,
            filterMonthFlow,
        ) { entries, settings, mode, date, month ->
            CoreBundle(entries, settings, mode, date, month)
        }

        val uiControlsFlow = combine(
            searchQueryFlow,
            individualNameFlow,
            indViewFlow,
            indRangeFlow,
            showSettingsFlow,
        ) { query, indName, indView, indRange, showSettings ->
            ControlsBundle(query, indName, indView, indRange, showSettings)
        }

        val authStatusFlow = combine(
            isSigningInFlow,
            isSyncingDriveFlow,
            driveStatusNoteFlow,
        ) { signingIn, syncing, note ->
            Triple(signingIn, syncing, note)
        }

        val lockStatusFlow = combine(
            isSettingsLoadedFlow,
            isAppLockedFlow,
            pinErrorMessageFlow,
        ) { loaded, locked, pinErr ->
            Triple(loaded, locked, pinErr)
        }

        uiState = combine(coreFlow, uiControlsFlow, authStatusFlow, lockStatusFlow) { core, ctrl, auth, lock ->
            KhataUiState(
                entries = core.entries,
                settings = core.settings,
                strings = I18n.of(core.settings.language),
                mainFilterMode = core.mode,
                mainFilterDate = core.date,
                mainFilterMonth = core.month,
                searchQuery = ctrl.query,
                individualName = ctrl.indName,
                indViewTab = ctrl.indView,
                indRangeTab = ctrl.indRange,
                showSettings = ctrl.showSettings,
                isSigningIn = auth.first,
                isSyncingDrive = auth.second,
                driveStatusNote = auth.third,
                isSettingsLoaded = lock.first,
                isAppLocked = lock.second,
                pinErrorMessage = lock.third,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = KhataUiState()
        )

        viewModelScope.launch {
            val initialSettings = repository.getSettingsSnapshot()
            if (initialSettings.pinLockEnabled && initialSettings.hasPinSet) {
                isAppLockedFlow.value = true
            }
            isSettingsLoadedFlow.value = true
            repository.seedInitialDataIfNeeded()
        }
    }

    private data class CoreBundle(
        val entries: List<LedgerEntry>,
        val settings: AppSettings,
        val mode: MainFilterMode,
        val date: String,
        val month: String,
    )

    private data class ControlsBundle(
        val query: String,
        val indName: String?,
        val indView: IndViewTab,
        val indRange: IndRangeTab,
        val showSettings: Boolean,
    )

    private fun strings(): KhataStrings = uiState.value.strings

    fun toggleLanguage() {
        viewModelScope.launch {
            val next = if (uiState.value.settings.language == "bn") "en" else "bn"
            repository.setLanguage(next)
        }
    }

    fun openSettings() {
        showSettingsFlow.value = true
    }

    fun closeSettings() {
        showSettingsFlow.value = false
    }

    // ==================== LOCAL 4-DIGIT PIN APP LOCK ====================

    fun markLaunchingExternalActivity() {
        suppressNextRelock = true
    }

    fun onAppStopped() {
        if (suppressNextRelock) {
            return
        }
        val settings = uiState.value.settings
        if (settings.pinLockEnabled && settings.hasPinSet) {
            pinErrorMessageFlow.value = null
            isAppLockedFlow.value = true
        }
    }

    fun onAppStarted() {
        suppressNextRelock = false
    }

    fun clearPinError() {
        pinErrorMessageFlow.value = null
    }

    fun submitUnlockPin(pin: String) {
        viewModelScope.launch {
            if (repository.verifyPin(pin)) {
                pinErrorMessageFlow.value = null
                isAppLockedFlow.value = false
            } else {
                pinErrorMessageFlow.value = strings().pinWrongError
            }
        }
    }

    fun setPinLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPinLockEnabled(enabled)
            _events.tryEmit(
                KhataUiEvent.Toast(
                    if (enabled) strings().toastPinEnabled else strings().toastPinDisabled
                )
            )
        }
    }

    fun saveNewPin(pin: String, enableLock: Boolean = true) {
        viewModelScope.launch {
            repository.setPin(pin, enableLock)
            _events.tryEmit(KhataUiEvent.Toast(strings().toastPinSaved))
        }
    }

    suspend fun verifyPinForSettings(pin: String): Boolean = repository.verifyPin(pin)

    fun setMainFilterMode(mode: MainFilterMode) {
        filterModeFlow.value = mode
    }

    fun setMainFilterDate(iso: String) {
        filterDateFlow.value = iso
    }

    fun setMainFilterMonth(ym: String) {
        filterMonthFlow.value = ym
    }

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun openIndividualReport(name: String) {
        individualNameFlow.value = name
        indViewFlow.value = IndViewTab.ALL
        indRangeFlow.value = IndRangeTab.ALL
    }

    fun closeIndividualReport() {
        individualNameFlow.value = null
    }

    fun setIndViewTab(tab: IndViewTab) {
        indViewFlow.value = tab
    }

    fun setIndRangeTab(tab: IndRangeTab) {
        indRangeFlow.value = tab
    }

    fun addEntry(name: String, amount: Double, date: String, type: String, note: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || amount <= 0.0) {
            _events.tryEmit(KhataUiEvent.Toast(strings().toastInvalidEntry, isError = true))
            return
        }
        viewModelScope.launch {
            val entry = LedgerEntry(
                name = cleanName,
                type = type,
                amount = amount,
                date = date.ifBlank { DateUtil.todayIso() },
                note = note.trim(),
                createdAt = System.currentTimeMillis(),
            )
            repository.addEntry(entry)
            _events.tryEmit(KhataUiEvent.Toast(strings().toastSaved))
            triggerAutoDriveBackupIfEnabled()
        }
    }

    fun updateEntry(entry: LedgerEntry) {
        if (entry.name.isBlank() || entry.amount <= 0.0) {
            _events.tryEmit(KhataUiEvent.Toast(strings().toastInvalidEntry, isError = true))
            return
        }
        viewModelScope.launch {
            repository.updateEntry(entry.copy(name = entry.name.trim(), note = entry.note.trim()))
            _events.tryEmit(KhataUiEvent.Toast(strings().toastUpdated))
            triggerAutoDriveBackupIfEnabled()
        }
    }

    fun deleteEntry(id: String) {
        viewModelScope.launch {
            repository.deleteEntry(id)
            _events.tryEmit(KhataUiEvent.Toast(strings().toastDeleted))
            triggerAutoDriveBackupIfEnabled()
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAllEntries()
            _events.tryEmit(KhataUiEvent.Toast(strings().toastAllCleared))
            triggerAutoDriveBackupIfEnabled()
        }
    }

    // ==================== LOCAL JSON BACKUP & RESTORE ====================

    fun exportLocalJsonBackup() {
        viewModelScope.launch {
            runCatching {
                val json = repository.exportAllToJson()
                val fileName = "nepal_babur_khata_backup_${DateUtil.todayIso()}.json"
                ReportExporter.exportJson(getApplication(), json, fileName)
            }.onSuccess { res ->
                _events.tryEmit(KhataUiEvent.ExportReady(res))
            }.onFailure { err ->
                _events.tryEmit(KhataUiEvent.Toast(err.message ?: strings().toastJsonError, isError = true))
            }
        }
    }

    fun restoreLocalJsonBackup(rawJson: String) {
        viewModelScope.launch {
            runCatching {
                repository.replaceAllFromJson(rawJson)
            }.onSuccess {
                _events.tryEmit(KhataUiEvent.Toast(strings().toastJsonRestored))
                triggerAutoDriveBackupIfEnabled()
            }.onFailure {
                _events.tryEmit(KhataUiEvent.Toast(strings().toastJsonError, isError = true))
            }
        }
    }

    // ==================== REPORT EXPORTS (EXCEL, PDF, JPG) ====================

    fun exportMainReport(format: ExportFormat, scopeMode: ExportScopeMode, targetDateOrMonth: String) {
        val entries = uiState.value.entries.filter { e ->
            if (scopeMode == ExportScopeMode.DAY) e.date == targetDateOrMonth
            else e.date.startsWith(targetDateOrMonth)
        }
        if (entries.isEmpty()) {
            _events.tryEmit(KhataUiEvent.Toast(strings().toastNoDataForExport, isError = true))
            return
        }
        val periodLabel = if (scopeMode == ExportScopeMode.DAY) {
            DateUtil.formatDateDisplay(targetDateOrMonth)
        } else {
            DateUtil.formatMonthDisplay(targetDateOrMonth)
        }
        val title = "${strings().appTitle} ($periodLabel)"
        val baseFile = "NepalBaburKhata_$targetDateOrMonth"
        runReportExport(entries, format, title, baseFile)
    }

    fun exportIndividualReport(format: ExportFormat) {
        val person = uiState.value.individualName ?: return
        val entries = uiState.value.filteredIndividualEntries
        if (entries.isEmpty()) {
            _events.tryEmit(KhataUiEvent.Toast(strings().toastNoDataForExport, isError = true))
            return
        }
        val title = "$person — ${strings().personalLedgerSubtitle}"
        val safeName = person.replace(Regex("[^a-zA-Z0-9_\\-\\u0980-\\u09FF]"), "_")
        val baseFile = "${safeName}_Report"
        runReportExport(entries, format, title, baseFile)
    }

    private fun runReportExport(
        entries: List<LedgerEntry>,
        format: ExportFormat,
        title: String,
        baseFileName: String,
    ) {
        val ctx = getApplication<Application>()
        val s = strings()
        viewModelScope.launch {
            runCatching {
                when (format) {
                    ExportFormat.EXCEL -> ReportExporter.exportExcel(ctx, entries, s, "$baseFileName.xlsx")
                    ExportFormat.PDF -> ReportExporter.exportPdf(ctx, entries, title, s, "$baseFileName.pdf")
                    ExportFormat.JPG -> ReportExporter.exportJpg(ctx, entries, title, s, "$baseFileName.jpg")
                    ExportFormat.JSON -> error("Use exportLocalJsonBackup for JSON")
                }
            }.onSuccess { result ->
                _events.tryEmit(KhataUiEvent.ExportReady(result))
            }.onFailure { err ->
                _events.tryEmit(KhataUiEvent.Toast(err.message ?: "Export failed", isError = true))
            }
        }
    }

    // ==================== GOOGLE SIGN-IN & DRIVE APPDATA BACKUP ====================

    fun getAppSigningSha1(context: Context): String = driveManager.getAppSigningSha1(context)

    fun saveGoogleClientId(clientId: String) {
        viewModelScope.launch {
            repository.setGoogleClientId(clientId)
            _events.tryEmit(KhataUiEvent.Toast(strings().toastClientIdSaved))
        }
    }

    /**
     * Unified one-tap Google Sign-In + Drive Backup:
     * 1. Tries Jetpack Credential Manager with the built-in GOOGLE_CLIENT_ID, then authorizes Drive.
     * 2. Falls back to Play Services AuthorizationClient (openid + email + profile + drive.appdata).
     * 3. If native Play Services auth is unavailable/cancelled on device, falls back to Chrome Custom Tabs PKCE.
     */
    fun signInWithGoogle(activity: Activity, clientIdOverride: String? = null) {
        markLaunchingExternalActivity()
        viewModelScope.launch {
            val clientId = (clientIdOverride ?: uiState.value.settings.googleClientId)
                .trim()
                .ifEmpty { com.example.data.local.DEFAULT_GOOGLE_CLIENT_ID }

            isSigningInFlow.value = true
            driveStatusNoteFlow.value = null

            val res = driveManager.signInWithGoogle(activity, clientId)
            res.onSuccess { info ->
                repository.setSignedInAccount(info.email, info.displayName)
                driveStatusNoteFlow.value = "${strings().signedInAs} ${info.email}"
                // Immediately authorize Drive appDataFolder and back up
                pendingDriveAction = PendingDriveAction.BACKUP
                val authRes = driveManager.authorizeDriveAppData(
                    activity = activity,
                    includeIdentityScopes = false,
                )
                isSigningInFlow.value = false
                authRes.onSuccess { outcome ->
                    when (outcome) {
                        is DriveAuthOutcome.Granted -> {
                            cachedDriveToken = outcome.accessToken
                            repository.setDriveAuthorized(true)
                            handlePostDriveAuthorization(outcome.accessToken)
                        }
                        is DriveAuthOutcome.NeedsConsent -> {
                            _events.tryEmit(KhataUiEvent.LaunchDriveConsent(outcome.pendingIntent))
                        }
                    }
                }.onFailure {
                    // Fallback to Chrome Custom Tabs PKCE if Drive AuthorizationClient fails
                    driveManager.launchChromeCustomTabsOAuth(activity, clientId)
                        .onFailure { browserErr ->
                            val msg = browserErr.localizedMessage ?: "Google Sign-In failed"
                            driveStatusNoteFlow.value = msg
                            _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
                        }
                }
            }.onFailure { err ->
                if (err is CredentialFallbackException) {
                    pendingDriveAction = PendingDriveAction.SIGN_IN_AND_AUTHORIZE
                    val authRes = driveManager.authorizeDriveAppData(
                        activity = activity,
                        includeIdentityScopes = true,
                    )
                    authRes.onSuccess { outcome ->
                        isSigningInFlow.value = false
                        when (outcome) {
                            is DriveAuthOutcome.Granted -> {
                                cachedDriveToken = outcome.accessToken
                                repository.setDriveAuthorized(true)
                                handlePostDriveAuthorization(outcome.accessToken)
                            }
                            is DriveAuthOutcome.NeedsConsent -> {
                                _events.tryEmit(KhataUiEvent.LaunchDriveConsent(outcome.pendingIntent))
                            }
                        }
                    }.onFailure {
                        // Seamless fallback to Chrome Custom Tabs PKCE OAuth
                        driveManager.launchChromeCustomTabsOAuth(activity, clientId)
                            .onSuccess {
                                isSigningInFlow.value = false
                            }
                            .onFailure { browserErr ->
                                isSigningInFlow.value = false
                                val msg = browserErr.localizedMessage ?: "Google Sign-In failed"
                                driveStatusNoteFlow.value = msg
                                _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
                            }
                    }
                } else {
                    isSigningInFlow.value = false
                    val msg = err.localizedMessage ?: "Google Sign-In failed"
                    driveStatusNoteFlow.value = msg
                    _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
                }
            }
        }
    }

    /**
     * Chrome Custom Tabs / external browser OAuth 2.0 PKCE sign-in + Drive appdata authorization.
     */
    fun signInViaBrowserCustomTabs(context: Context, clientIdOverride: String? = null) {
        viewModelScope.launch {
            val clientId = (clientIdOverride ?: uiState.value.settings.googleClientId).trim()
            if (clientId.isEmpty()) {
                _events.tryEmit(KhataUiEvent.Toast(strings().toastClientIdRequired, isError = true))
                return@launch
            }
            if (clientId != uiState.value.settings.googleClientId) {
                repository.setGoogleClientId(clientId)
            }
            isSigningInFlow.value = true
            driveStatusNoteFlow.value = null
            driveManager.launchChromeCustomTabsOAuth(context, clientId)
                .onFailure { err ->
                    isSigningInFlow.value = false
                    val msg = err.localizedMessage ?: "Could not launch browser OAuth"
                    driveStatusNoteFlow.value = msg
                    _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
                }
        }
    }

    fun handleBrowserOAuthRedirect(uri: Uri) {
        viewModelScope.launch {
            isSigningInFlow.value = true
            val res = driveManager.completeBrowserOAuthRedirect(uri)
            isSigningInFlow.value = false
            res.onSuccess { result ->
                cachedDriveToken = result.accessToken
                repository.setSignedInAccount(result.account.email, result.account.displayName)
                repository.setDriveAuthorized(true)
                driveStatusNoteFlow.value = "${strings().signedInAs} ${result.account.email}"
                _events.tryEmit(KhataUiEvent.Toast("${strings().signedInAs} ${result.account.displayName}"))
                if (uiState.value.settings.autoDriveBackup) {
                    performDriveBackupWithToken(result.accessToken, showToast = false)
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Browser OAuth failed"
                driveStatusNoteFlow.value = msg
                _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
            }
        }
    }

    fun signOutGoogle(context: Context) {
        viewModelScope.launch {
            driveManager.signOut(context)
            cachedDriveToken = null
            repository.clearSignedInAccount()
            driveStatusNoteFlow.value = null
            _events.tryEmit(KhataUiEvent.Toast(strings().signOut))
        }
    }

    fun setAutoDriveBackup(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoDriveBackup(enabled)
        }
    }

    fun authorizeDriveAndBackup(activity: Activity) {
        val cached = cachedDriveToken
        if (!cached.isNullOrBlank()) {
            viewModelScope.launch { performDriveBackupWithToken(cached, showToast = true) }
            return
        }
        pendingDriveAction = PendingDriveAction.BACKUP
        requestDriveAuth(activity)
    }

    fun authorizeDriveAndRestore(activity: Activity) {
        val cached = cachedDriveToken
        if (!cached.isNullOrBlank()) {
            viewModelScope.launch { performDriveRestoreWithToken(cached) }
            return
        }
        pendingDriveAction = PendingDriveAction.RESTORE
        requestDriveAuth(activity)
    }

    fun authorizeDriveOnly(activity: Activity) {
        pendingDriveAction = PendingDriveAction.AUTHORIZE_ONLY
        requestDriveAuth(activity)
    }

    private fun requestDriveAuth(activity: Activity) {
        markLaunchingExternalActivity()
        viewModelScope.launch {
            isSyncingDriveFlow.value = true
            val res = driveManager.authorizeDriveAppData(activity)
            res.onSuccess { outcome ->
                when (outcome) {
                    is DriveAuthOutcome.Granted -> {
                        cachedDriveToken = outcome.accessToken
                        repository.setDriveAuthorized(true)
                        handlePostDriveAuthorization(outcome.accessToken)
                    }
                    is DriveAuthOutcome.NeedsConsent -> {
                        isSyncingDriveFlow.value = false
                        _events.tryEmit(KhataUiEvent.LaunchDriveConsent(outcome.pendingIntent))
                    }
                }
            }.onFailure { err ->
                isSyncingDriveFlow.value = false
                val msg = err.localizedMessage ?: "Drive authorization failed"
                driveStatusNoteFlow.value = msg
                _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
            }
        }
    }

    fun handleDriveConsentResult(context: Context, resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK) {
            isSigningInFlow.value = false
            isSyncingDriveFlow.value = false
            val msg = "Google authorization cancelled. You can also try '${strings().signInViaBrowser}'."
            driveStatusNoteFlow.value = msg
            _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
            return
        }
        viewModelScope.launch {
            isSyncingDriveFlow.value = true
            val tokenRes = driveManager.extractTokenFromIntent(context, data)
            tokenRes.onSuccess { token ->
                cachedDriveToken = token
                repository.setDriveAuthorized(true)
                handlePostDriveAuthorization(token)
            }.onFailure { err ->
                isSyncingDriveFlow.value = false
                val msg = err.localizedMessage ?: "Drive authorization failed"
                driveStatusNoteFlow.value = msg
                _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
            }
        }
    }

    private suspend fun handlePostDriveAuthorization(token: String) {
        when (pendingDriveAction) {
            PendingDriveAction.SIGN_IN_AND_AUTHORIZE -> {
                val info = driveManager.fetchUserInfo(token).getOrElse {
                    GoogleAccountInfo(email = "Google Account", displayName = "Google User")
                }
                repository.setSignedInAccount(info.email, info.displayName)
                isSyncingDriveFlow.value = false
                driveStatusNoteFlow.value = "${strings().signedInAs} ${info.email}"
                _events.tryEmit(KhataUiEvent.Toast("${strings().signedInAs} ${info.displayName}"))
                if (uiState.value.settings.autoDriveBackup) {
                    performDriveBackupWithToken(token, showToast = false)
                }
            }
            PendingDriveAction.AUTHORIZE_ONLY -> {
                isSyncingDriveFlow.value = false
                driveStatusNoteFlow.value = strings().driveAuthorizedBadge
                _events.tryEmit(KhataUiEvent.Toast(strings().driveAuthorizedBadge))
                if (uiState.value.settings.autoDriveBackup) {
                    performDriveBackupWithToken(token, showToast = false)
                }
            }
            PendingDriveAction.BACKUP -> {
                performDriveBackupWithToken(token, showToast = true)
            }
            PendingDriveAction.RESTORE -> {
                performDriveRestoreWithToken(token)
            }
        }
    }

    private suspend fun performDriveBackupWithToken(token: String, showToast: Boolean) {
        isSyncingDriveFlow.value = true
        val json = repository.exportAllToJson()
        val uploadRes = driveManager.backupJsonToDrive(token, json)
        isSyncingDriveFlow.value = false
        uploadRes.onSuccess { ts ->
            repository.setLastDriveBackupMillis(ts)
            driveStatusNoteFlow.value = strings().toastDriveBackupOk
            if (showToast) {
                _events.tryEmit(KhataUiEvent.Toast(strings().toastDriveBackupOk))
            }
        }.onFailure { err ->
            // Clear cached token if rejected (e.g., expired 401)
            if (err.message?.contains("401") == true) {
                cachedDriveToken = null
            }
            val msg = err.localizedMessage ?: "Drive backup failed"
            driveStatusNoteFlow.value = msg
            if (showToast) {
                _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
            }
        }
    }

    private suspend fun performDriveRestoreWithToken(token: String) {
        isSyncingDriveFlow.value = true
        val downloadRes = driveManager.restoreJsonFromDrive(token)
        downloadRes.onSuccess { rawJson ->
            runCatching {
                repository.replaceAllFromJson(rawJson)
            }.onSuccess {
                isSyncingDriveFlow.value = false
                driveStatusNoteFlow.value = strings().toastDriveRestoreOk
                _events.tryEmit(KhataUiEvent.Toast(strings().toastDriveRestoreOk))
            }.onFailure { err ->
                isSyncingDriveFlow.value = false
                _events.tryEmit(KhataUiEvent.Toast(err.message ?: strings().toastJsonError, isError = true))
            }
        }.onFailure { err ->
            if (err.message?.contains("401") == true) {
                cachedDriveToken = null
            }
            isSyncingDriveFlow.value = false
            val msg = err.localizedMessage ?: "Drive restore failed"
            driveStatusNoteFlow.value = msg
            _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
        }
    }

    private suspend fun triggerAutoDriveBackupIfEnabled() {
        val snapshot = repository.getSettingsSnapshot()
        if (snapshot.signedInEmail.isBlank() || !snapshot.driveAuthorized || !snapshot.autoDriveBackup) {
            return
        }
        val token = cachedDriveToken
            ?: driveManager.getSilentDriveAccessToken(getApplication())?.also { cachedDriveToken = it }
            ?: return
        performDriveBackupWithToken(token, showToast = false)
    }
}
