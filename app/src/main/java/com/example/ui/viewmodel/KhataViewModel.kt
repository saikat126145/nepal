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
import com.example.backup.LocalFolderBackupManager
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettings
import com.example.data.local.SettingsPreferences
import com.example.data.model.LedgerEntry
import com.example.data.model.LedgerJsonCodec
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
enum class IndRangeTab { ALL, TODAY, MONTH, YEARLY }
enum class ExportScopeMode { DAY, MONTH }

data class SelectiveRestoreSession(
    val missingEntries: List<LedgerEntry>,
    val preselectedIds: Set<String> = emptySet(),
    val backupDateLabel: String,
    val sourceLabel: String,
    val isFromDrive: Boolean,
    val isFreshLoginPrompt: Boolean = false,
    val localBackupFileUri: Uri? = null,
    val isProcessing: Boolean = false,
)

sealed interface KhataUiEvent {
    data class Toast(val message: String, val isError: Boolean = false) : KhataUiEvent
    data class LaunchDriveConsent(val pendingIntent: PendingIntent) : KhataUiEvent
    data class ExportReady(val result: ExportResult) : KhataUiEvent
    data object LaunchLocalFolderPicker : KhataUiEvent
    data object LaunchJsonFilePicker : KhataUiEvent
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
    val showYearlyHisab: Boolean = false,
    val isSigningIn: Boolean = false,
    val isSyncingDrive: Boolean = false,
    val driveStatusNote: String? = null,
    val isSettingsLoaded: Boolean = false,
    val isAppLocked: Boolean = false,
    val pinErrorMessage: String? = null,
    val isResettingPinAfterRecovery: Boolean = false,
    val selectiveRestoreSession: SelectiveRestoreSession? = null,
    val pendingBackupFolderUri: Uri? = null,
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
                    IndRangeTab.ALL, IndRangeTab.YEARLY -> true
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
    private val showYearlyHisabFlow = MutableStateFlow(false)
    private val isSigningInFlow = MutableStateFlow(false)
    private val isSyncingDriveFlow = MutableStateFlow(false)
    private val driveStatusNoteFlow = MutableStateFlow<String?>(null)
    private val isSettingsLoadedFlow = MutableStateFlow(false)
    private val isAppLockedFlow = MutableStateFlow(false)
    private val pinErrorMessageFlow = MutableStateFlow<String?>(null)
    private val isResettingPinAfterRecoveryFlow = MutableStateFlow(false)
    private val selectiveRestoreSessionFlow = MutableStateFlow<SelectiveRestoreSession?>(null)
    private val pendingBackupFolderUriFlow = MutableStateFlow<Uri?>(null)
    private var suppressNextRelock = false
    private var isVerifyingGoogleForReset = false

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
            combine(searchQueryFlow, individualNameFlow, indViewFlow) { q, indName, indView -> Triple(q, indName, indView) },
            combine(indRangeFlow, showSettingsFlow, showYearlyHisabFlow) { indRange, showSettings, showYearly -> Triple(indRange, showSettings, showYearly) },
        ) { a, b ->
            ControlsBundle(a.first, a.second, a.third, b.first, b.second, b.third)
        }

        val authStatusFlow = combine(
            isSigningInFlow,
            isSyncingDriveFlow,
            driveStatusNoteFlow,
        ) { signingIn, syncing, note ->
            Triple(signingIn, syncing, note)
        }

        val dialogBundleFlow = combine(
            selectiveRestoreSessionFlow,
            pendingBackupFolderUriFlow,
        ) { restoreSession, folderUri ->
            restoreSession to folderUri
        }

        val lockStatusFlow = combine(
            isSettingsLoadedFlow,
            isAppLockedFlow,
            pinErrorMessageFlow,
            isResettingPinAfterRecoveryFlow,
            dialogBundleFlow,
        ) { loaded, locked, pinErr, resetting, dialogs ->
            LockBundle(loaded, locked, pinErr, resetting, dialogs.first, dialogs.second)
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
                showYearlyHisab = ctrl.showYearlyHisab,
                isSigningIn = auth.first,
                isSyncingDrive = auth.second,
                driveStatusNote = auth.third,
                isSettingsLoaded = lock.loaded,
                isAppLocked = lock.locked,
                pinErrorMessage = lock.pinError,
                isResettingPinAfterRecovery = lock.resettingPin,
                selectiveRestoreSession = lock.selectiveRestoreSession,
                pendingBackupFolderUri = lock.pendingBackupFolderUri,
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
        val showYearlyHisab: Boolean,
    )

    private data class LockBundle(
        val loaded: Boolean,
        val locked: Boolean,
        val pinError: String?,
        val resettingPin: Boolean,
        val selectiveRestoreSession: SelectiveRestoreSession?,
        val pendingBackupFolderUri: Uri?,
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

    fun openYearlyHisab() {
        showYearlyHisabFlow.value = true
    }

    fun closeYearlyHisab() {
        showYearlyHisabFlow.value = false
    }

    fun jumpToMonthFromYearly(yearMonth: String) {
        filterModeFlow.value = MainFilterMode.MONTH
        filterMonthFlow.value = yearMonth
        showYearlyHisabFlow.value = false
    }

    // ==================== LOCAL 6-DIGIT mPIN APP LOCK & RECOVERY ====================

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
        if (isSigningInFlow.value && !isCompletingBrowserOAuth) {
            isSigningInFlow.value = false
        }
    }

    private var isCompletingBrowserOAuth = false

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

    fun unlockViaBiometric() {
        pinErrorMessageFlow.value = null
        isAppLockedFlow.value = false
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

    fun setFingerprintEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFingerprintEnabled(enabled)
        }
    }

    fun saveNewPin(pin: String, enableLock: Boolean = true) {
        viewModelScope.launch {
            repository.setPin(pin, enableLock)
            _events.tryEmit(KhataUiEvent.Toast(strings().toastPinSaved))
        }
    }

    fun saveRecoverySecret(question: String, answer: String) {
        viewModelScope.launch {
            repository.setRecoverySecret(question, answer)
            _events.tryEmit(KhataUiEvent.Toast(strings().toastRecoverySaved))
        }
    }

    suspend fun verifyRecoverySecret(answer: String): Boolean = repository.verifyRecoverySecret(answer)

    fun beginPinResetAfterRecovery() {
        pinErrorMessageFlow.value = null
        isResettingPinAfterRecoveryFlow.value = true
        _events.tryEmit(KhataUiEvent.Toast(strings().recoveryVerifiedToast))
    }

    fun completeRecoveryPinReset(newPin: String) {
        viewModelScope.launch {
            repository.setPin(newPin, enableLock = true)
            isResettingPinAfterRecoveryFlow.value = false
            pinErrorMessageFlow.value = null
            isAppLockedFlow.value = false
            _events.tryEmit(KhataUiEvent.Toast(strings().toastPinSaved))
        }
    }

    fun cancelRecoveryPinReset() {
        isResettingPinAfterRecoveryFlow.value = false
    }

    fun startGoogleVerificationForPinReset(context: Context) {
        if (uiState.value.settings.signedInEmail.isBlank()) {
            _events.tryEmit(KhataUiEvent.Toast(strings().recoveryNoMethodHint, isError = true))
            return
        }
        isVerifyingGoogleForReset = true
        signInViaBrowserCustomTabs(context)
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
            triggerAutoLocalFolderBackupIfConfigured()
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
            triggerAutoLocalFolderBackupIfConfigured()
            triggerAutoDriveBackupIfEnabled()
        }
    }

    fun deleteEntry(id: String) {
        viewModelScope.launch {
            repository.deleteEntry(id)
            _events.tryEmit(KhataUiEvent.Toast(strings().toastDeleted))
            // Intentionally DO NOT auto-overwrite local or Google Drive JSON backups on delete,
            // so the deleted entry remains safely preserved inside the backup files for direct restore.
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAllEntries()
            _events.tryEmit(KhataUiEvent.Toast(strings().toastAllCleared))
            // Intentionally DO NOT auto-overwrite local or Google Drive JSON backups on clear-all.
        }
    }

    // ==================== LOCAL FOLDER AUTO-BACKUP & JSON RESTORE ====================

    fun requestSelectBackupFolder() {
        _events.tryEmit(KhataUiEvent.LaunchLocalFolderPicker)
    }

    fun onLocalBackupFolderSelected(treeUri: Uri) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val persisted = LocalFolderBackupManager.persistFolderPermission(ctx, treeUri)
            if (!persisted) {
                _events.tryEmit(KhataUiEvent.Toast(strings().toastLocalFolderError, isError = true))
                return@launch
            }
            // Show custom folder name dialog pre-filled with "Nepal Babur Khata Backup"
            pendingBackupFolderUriFlow.value = treeUri
        }
    }

    fun confirmCreateBackupFolder(rawSubfolderName: String) {
        val treeUri = pendingBackupFolderUriFlow.value ?: return
        val cleanName = LocalFolderBackupManager.sanitizeFolderName(rawSubfolderName)
        if (cleanName.isBlank()) {
            _events.tryEmit(KhataUiEvent.Toast(strings().createFolderEmptyError, isError = true))
            return
        }
        pendingBackupFolderUriFlow.value = null
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val displayName = LocalFolderBackupManager.resolveFolderDisplayName(ctx, treeUri, cleanName)
            repository.setLocalBackupFolder(treeUri.toString(), displayName, cleanName)

            val localEntries = repository.getAllEntriesOnce()
            LocalFolderBackupManager.writeMergedBackupJson(ctx, treeUri, localEntries, cleanName)
                .onSuccess { ts ->
                    repository.setLastLocalBackupMillis(ts)
                    _events.tryEmit(KhataUiEvent.Toast(strings().toastLocalFolderSelected))
                }
                .onFailure {
                    _events.tryEmit(KhataUiEvent.Toast(strings().toastLocalFolderError, isError = true))
                }
        }
    }

    fun dismissCreateBackupFolder() {
        pendingBackupFolderUriFlow.value = null
    }

    /**
     * Immediately merges current phone entries into `nepal_babur_khata_backup.json` inside the
     * custom-named subfolder (preserving any entries previously deleted locally).
     * If no folder is selected yet (or permission was revoked), opens the native folder picker.
     */
    fun saveToLocalFolderNow() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val snapshot = repository.getSettingsSnapshot()
            val uriStr = snapshot.localBackupFolderUri
            if (uriStr.isBlank()) {
                _events.tryEmit(KhataUiEvent.LaunchLocalFolderPicker)
                return@launch
            }
            val treeUri = Uri.parse(uriStr)
            if (!LocalFolderBackupManager.hasWritePermission(ctx, treeUri)) {
                _events.tryEmit(KhataUiEvent.Toast(strings().toastLocalFolderError, isError = true))
                _events.tryEmit(KhataUiEvent.LaunchLocalFolderPicker)
                return@launch
            }
            val localEntries = repository.getAllEntriesOnce()
            LocalFolderBackupManager.writeMergedBackupJson(
                ctx,
                treeUri,
                localEntries,
                snapshot.localBackupSubfolderName,
            )
                .onSuccess { ts ->
                    repository.setLastLocalBackupMillis(ts)
                    _events.tryEmit(KhataUiEvent.Toast(strings().toastLocalFolderSaved))
                }
                .onFailure {
                    _events.tryEmit(KhataUiEvent.Toast(strings().toastLocalFolderError, isError = true))
                }
        }
    }

    private suspend fun triggerAutoLocalFolderBackupIfConfigured() {
        val ctx = getApplication<Application>()
        val snapshot = repository.getSettingsSnapshot()
        val uriStr = snapshot.localBackupFolderUri
        if (uriStr.isBlank()) return
        val treeUri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return
        if (!LocalFolderBackupManager.hasWritePermission(ctx, treeUri)) return
        val localEntries = repository.getAllEntriesOnce()
        LocalFolderBackupManager.writeMergedBackupJson(
            ctx,
            treeUri,
            localEntries,
            snapshot.localBackupSubfolderName,
        )
            .onSuccess { ts ->
                repository.setLastLocalBackupMillis(ts)
            }
    }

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

    /**
     * One-Tap Automatic Local Restore: reads `<customSubfolderName>/nepal_babur_khata_backup.json`
     * (with default subfolder and root fallback) directly from the persisted folder and opens the
     * full-screen Selective Restore page showing only entries missing on the phone.
     * Falls back to the file picker only when no folder is configured or the file is missing.
     */
    fun restoreFromLocalFolderOrPick() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val snapshot = repository.getSettingsSnapshot()
            val uriStr = snapshot.localBackupFolderUri
            if (uriStr.isBlank()) {
                _events.tryEmit(KhataUiEvent.LaunchJsonFilePicker)
                return@launch
            }
            val treeUri = runCatching { Uri.parse(uriStr) }.getOrNull()
            if (treeUri == null || !LocalFolderBackupManager.hasWritePermission(ctx, treeUri)) {
                _events.tryEmit(KhataUiEvent.Toast(strings().toastBackupFileNotFoundFallback, isError = true))
                _events.tryEmit(KhataUiEvent.LaunchJsonFilePicker)
                return@launch
            }
            LocalFolderBackupManager.readBackupJson(
                ctx,
                treeUri,
                snapshot.localBackupSubfolderName,
            )
                .onSuccess { readResult ->
                    val parsed = runCatching { LedgerJsonCodec.parseBackup(readResult.rawJson) }.getOrNull()
                    if (parsed == null) {
                        _events.tryEmit(KhataUiEvent.Toast(strings().toastJsonError, isError = true))
                        return@onSuccess
                    }
                    val localEntries = repository.getAllEntriesOnce()
                    val missing = LedgerJsonCodec.findMissingEntries(parsed.entries, localEntries)
                    val dateMillis = readResult.lastModifiedMillis
                        .takeIf { it > 0L }
                        ?: parsed.updatedAtMillis
                    val dateLabel = if (dateMillis > 0L) DateUtil.formatDateTime(dateMillis) else ""
                    selectiveRestoreSessionFlow.value = SelectiveRestoreSession(
                        missingEntries = missing,
                        preselectedIds = emptySet(),
                        backupDateLabel = dateLabel,
                        sourceLabel = readResult.sourceLabel,
                        isFromDrive = false,
                        isFreshLoginPrompt = false,
                        localBackupFileUri = readResult.fileUri,
                    )
                }
                .onFailure {
                    _events.tryEmit(KhataUiEvent.Toast(strings().toastBackupFileNotFoundFallback, isError = true))
                    _events.tryEmit(KhataUiEvent.LaunchJsonFilePicker)
                }
        }
    }

    fun restoreLocalJsonBackup(rawJson: String, fileUri: Uri? = null) {
        viewModelScope.launch {
            val parsed = runCatching { LedgerJsonCodec.parseBackup(rawJson) }.getOrNull()
            if (parsed == null) {
                _events.tryEmit(KhataUiEvent.Toast(strings().toastJsonError, isError = true))
                return@launch
            }
            val localEntries = repository.getAllEntriesOnce()
            val missing = LedgerJsonCodec.findMissingEntries(parsed.entries, localEntries)
            val dateLabel = if (parsed.updatedAtMillis > 0L) {
                DateUtil.formatDateTime(parsed.updatedAtMillis)
            } else {
                ""
            }
            val sourceName = fileUri?.lastPathSegment
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?: LocalFolderBackupManager.BACKUP_FILE_NAME
            selectiveRestoreSessionFlow.value = SelectiveRestoreSession(
                missingEntries = missing,
                preselectedIds = emptySet(),
                backupDateLabel = dateLabel,
                sourceLabel = sourceName,
                isFromDrive = false,
                isFreshLoginPrompt = false,
                localBackupFileUri = fileUri,
            )
        }
    }

    fun restoreSelectedEntries(selectedIds: Set<String>) {
        val session = selectiveRestoreSessionFlow.value ?: return
        if (selectedIds.isEmpty()) {
            _events.tryEmit(KhataUiEvent.Toast(strings().toastSelectEntriesFirst, isError = true))
            return
        }
        val toRestore = session.missingEntries.filter { it.id in selectedIds }
        if (toRestore.isEmpty()) {
            _events.tryEmit(KhataUiEvent.Toast(strings().toastSelectEntriesFirst, isError = true))
            return
        }
        selectiveRestoreSessionFlow.value = session.copy(isProcessing = true)
        viewModelScope.launch {
            runCatching {
                repository.restoreSelectedEntries(toRestore)
            }.onSuccess { count ->
                val s = strings()
                val toast = if (s.langCode == "bn") {
                    "${DateUtil.toBengaliDigits(count.toString())}${s.toastSelectedRestoredSuffix}"
                } else {
                    "$count ${s.toastSelectedRestoredSuffix}"
                }
                if (session.isFromDrive) {
                    driveStatusNoteFlow.value = toast
                }
                selectiveRestoreSessionFlow.value = null
                _events.tryEmit(KhataUiEvent.Toast(toast))
            }.onFailure { err ->
                selectiveRestoreSessionFlow.value = session.copy(isProcessing = false)
                _events.tryEmit(KhataUiEvent.Toast(err.message ?: strings().toastJsonError, isError = true))
            }
        }
    }

    fun deleteEntriesFromBackup(idsToRemove: Set<String>) {
        val session = selectiveRestoreSessionFlow.value ?: return
        if (idsToRemove.isEmpty() || session.isProcessing) return
        val ctx = getApplication<Application>()
        selectiveRestoreSessionFlow.value = session.copy(isProcessing = true)
        viewModelScope.launch {
            val result: Result<Long> = if (session.isFromDrive) {
                val token = cachedDriveToken
                    ?: driveManager.getStoredOrRefreshedAccessToken(ctx)?.also { cachedDriveToken = it }
                if (token.isNullOrBlank()) {
                    Result.failure(IllegalStateException(strings().toastDriveReauthNeeded))
                } else {
                    driveManager.removeEntriesFromDriveBackup(ctx, token, idsToRemove)
                }
            } else {
                val fileUri = session.localBackupFileUri
                if (fileUri == null) {
                    Result.failure(IllegalStateException(strings().toastBackupReadOnlyError))
                } else {
                    LocalFolderBackupManager.removeEntriesFromLocalFile(ctx, fileUri, idsToRemove)
                }
            }

            result.onSuccess { updatedMillis ->
                val remaining = session.missingEntries.filterNot { it.id in idsToRemove }
                val remainingPreselected = session.preselectedIds - idsToRemove
                val currentSession = selectiveRestoreSessionFlow.value
                if (currentSession != null) {
                    selectiveRestoreSessionFlow.value = currentSession.copy(
                        missingEntries = remaining,
                        preselectedIds = remainingPreselected,
                        backupDateLabel = DateUtil.formatDateTime(updatedMillis),
                        isProcessing = false,
                    )
                }
                _events.tryEmit(KhataUiEvent.Toast(strings().toastDeletedFromBackup))
            }.onFailure { err ->
                val errMsg = err.message.orEmpty()
                if (session.isFromDrive && (errMsg.contains("401") || errMsg.contains("403"))) {
                    cachedDriveToken = null
                    driveManager.clearCachedTokens(ctx)
                }
                val currentSession = selectiveRestoreSessionFlow.value
                if (currentSession != null) {
                    selectiveRestoreSessionFlow.value = currentSession.copy(isProcessing = false)
                }
                val msg = when {
                    session.isFromDrive && errMsg.contains("403") -> strings().toastDriveReauthNeeded
                    !session.isFromDrive -> strings().toastBackupReadOnlyError
                    else -> err.localizedMessage ?: strings().toastBackupReadOnlyError
                }
                _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
            }
        }
    }

    fun closeSelectiveRestore() {
        selectiveRestoreSessionFlow.value = null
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
            DateUtil.formatDateDisplay(targetDateOrMonth, strings().langCode)
        } else {
            DateUtil.formatMonthDisplay(targetDateOrMonth, strings().langCode, full = true)
        }
        val title = "${strings().appTitle} ($periodLabel)"
        val baseFile = "NepalBaburKhata_$targetDateOrMonth"
        runReportExport(entries, format, title, baseFile)
    }

    fun exportYearlyReport(year: Int, format: ExportFormat) {
        val prefix = "$year-"
        val entries = uiState.value.entries.filter { it.date.startsWith(prefix) }
        if (entries.isEmpty()) {
            _events.tryEmit(KhataUiEvent.Toast(strings().toastNoDataForExport, isError = true))
            return
        }
        val yearLabel = DateUtil.formatYear(year, strings().langCode)
        val title = "${strings().appTitle} — ${strings().yearlyHisabTitle} $yearLabel"
        val baseFile = "NepalBaburKhata_Year_$year"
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

    fun exportIndividualYearlyReport(year: Int, format: ExportFormat) {
        val person = uiState.value.individualName ?: return
        val prefix = "$year-"
        val entries = uiState.value.entries.filter { it.name == person && it.date.startsWith(prefix) }
        if (entries.isEmpty()) {
            _events.tryEmit(KhataUiEvent.Toast(strings().toastNoDataForExport, isError = true))
            return
        }
        val yearLabel = DateUtil.formatYear(year, strings().langCode)
        val title = "$person — ${strings().yearlyHisabTitle} $yearLabel"
        val safeName = person.replace(Regex("[^a-zA-Z0-9_\\-\\u0980-\\u09FF]"), "_")
        val baseFile = "${safeName}_Yearly_$year"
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
                    ExportFormat.EXCEL -> ReportExporter.exportExcel(ctx, entries, s, "$baseFileName.xlsx", reportTitle = title)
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
     * Primary Google Sign-In + Drive Backup via Chrome Custom Tabs / external system browser
     * OAuth 2.0 PKCE flow with redirect back into MainActivity, avoiding native/WebView cancellation.
     */
    fun signInWithGoogle(activity: Activity, clientIdOverride: String? = null) {
        pendingDriveAction = PendingDriveAction.BACKUP
        signInViaBrowserCustomTabs(activity, clientIdOverride)
    }

    /**
     * Chrome Custom Tabs / external browser OAuth 2.0 PKCE sign-in + Drive appdata authorization.
     */
    fun signInViaBrowserCustomTabs(context: Context, clientIdOverride: String? = null) {
        markLaunchingExternalActivity()
        viewModelScope.launch {
            val clientId = (clientIdOverride ?: uiState.value.settings.googleClientId)
                .trim()
                .ifEmpty { com.example.data.local.DEFAULT_GOOGLE_CLIENT_ID }
            if (clientId != uiState.value.settings.googleClientId) {
                repository.setGoogleClientId(clientId)
            }
            isSigningInFlow.value = true
            driveStatusNoteFlow.value = null
            driveManager.launchChromeCustomTabsOAuth(context, clientId)
                .onFailure { err ->
                    isSigningInFlow.value = false
                    isVerifyingGoogleForReset = false
                    val msg = err.localizedMessage ?: "Could not launch browser OAuth"
                    driveStatusNoteFlow.value = msg
                    _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
                }
        }
    }

    fun handleBrowserOAuthRedirect(uri: Uri) {
        isCompletingBrowserOAuth = true
        viewModelScope.launch {
            isSigningInFlow.value = true
            val res = driveManager.completeBrowserOAuthRedirect(getApplication(), uri)
            isSigningInFlow.value = false
            isCompletingBrowserOAuth = false
            if (isVerifyingGoogleForReset) {
                isVerifyingGoogleForReset = false
                res.onSuccess { result ->
                    val connectedEmail = uiState.value.settings.signedInEmail
                    if (connectedEmail.isNotBlank() && result.account.email.equals(connectedEmail, ignoreCase = true)) {
                        cachedDriveToken = result.accessToken
                        beginPinResetAfterRecovery()
                    } else {
                        _events.tryEmit(KhataUiEvent.Toast(strings().recoveryGoogleMismatch, isError = true))
                    }
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Google verification failed"
                    _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
                }
                return@launch
            }
            res.onSuccess { result ->
                cachedDriveToken = result.accessToken
                repository.setSignedInAccount(result.account.email, result.account.displayName)
                repository.setDriveAuthorized(true)
                driveStatusNoteFlow.value = "${strings().signedInAs} ${result.account.email}"
                _events.tryEmit(KhataUiEvent.Toast("${strings().signedInAs} ${result.account.displayName}"))
                val action = pendingDriveAction
                pendingDriveAction = PendingDriveAction.AUTHORIZE_ONLY
                when (action) {
                    PendingDriveAction.RESTORE -> {
                        performDriveRestoreWithToken(result.accessToken)
                    }
                    PendingDriveAction.BACKUP -> {
                        if (hasNoRealLocalEntries()) {
                            val existingBackup = checkDriveAndPromptIfFound(result.accessToken)
                            if (!existingBackup) {
                                performDriveBackupWithToken(result.accessToken, showToast = true)
                            }
                        } else {
                            performDriveBackupWithToken(result.accessToken, showToast = true)
                        }
                    }
                    else -> {
                        if (hasNoRealLocalEntries()) {
                            val existingBackup = checkDriveAndPromptIfFound(result.accessToken)
                            if (!existingBackup && uiState.value.settings.autoDriveBackup) {
                                performDriveBackupWithToken(result.accessToken, showToast = false)
                            }
                        } else if (uiState.value.settings.autoDriveBackup) {
                            performDriveBackupWithToken(result.accessToken, showToast = false)
                        }
                    }
                }
            }.onFailure { err ->
                pendingDriveAction = PendingDriveAction.AUTHORIZE_ONLY
                val msg = err.localizedMessage ?: "Google Sign-In failed"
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
        viewModelScope.launch {
            val token = cachedDriveToken
                ?: driveManager.getStoredOrRefreshedAccessToken(getApplication())?.also { cachedDriveToken = it }
            if (!token.isNullOrBlank()) {
                performDriveBackupWithToken(token, showToast = true)
            } else {
                pendingDriveAction = PendingDriveAction.BACKUP
                signInViaBrowserCustomTabs(activity)
            }
        }
    }

    fun authorizeDriveAndRestore(activity: Activity) {
        viewModelScope.launch {
            val token = cachedDriveToken
                ?: driveManager.getStoredOrRefreshedAccessToken(getApplication())?.also { cachedDriveToken = it }
            if (!token.isNullOrBlank()) {
                performDriveRestoreWithToken(token)
            } else {
                pendingDriveAction = PendingDriveAction.RESTORE
                signInViaBrowserCustomTabs(activity)
            }
        }
    }

    fun authorizeDriveOnly(activity: Activity) {
        pendingDriveAction = PendingDriveAction.AUTHORIZE_ONLY
        signInViaBrowserCustomTabs(activity)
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
        val ctx = getApplication<Application>()
        isSyncingDriveFlow.value = true
        val localEntries = repository.getAllEntriesOnce()
        val uploadRes = driveManager.backupMergedEntriesToDrive(ctx, token, localEntries)
        isSyncingDriveFlow.value = false
        uploadRes.onSuccess { ts ->
            repository.setLastDriveBackupMillis(ts)
            driveStatusNoteFlow.value = strings().toastDriveBackupOk
            if (showToast) {
                _events.tryEmit(KhataUiEvent.Toast(strings().toastDriveBackupOk))
            }
        }.onFailure { err ->
            val errMsg = err.message.orEmpty()
            // Clear cached token on 401 or insufficient scope 403 (legacy drive.appdata -> drive.file)
            if (errMsg.contains("401") || errMsg.contains("403")) {
                cachedDriveToken = null
                driveManager.clearCachedTokens(ctx)
            }
            val msg = if (errMsg.contains("403")) {
                strings().toastDriveReauthNeeded
            } else {
                err.localizedMessage ?: "Drive backup failed"
            }
            driveStatusNoteFlow.value = msg
            if (showToast) {
                _events.tryEmit(KhataUiEvent.Toast(msg, isError = true))
            }
        }
    }

    private fun hasNoRealLocalEntries(): Boolean {
        val active = uiState.value.entries
        return active.isEmpty() || active.all { it.id.startsWith("demo") }
    }

    private suspend fun checkDriveAndPromptIfFound(token: String): Boolean {
        val ctx = getApplication<Application>()
        isSyncingDriveFlow.value = true
        val found = driveManager.fetchBackupIfExists(ctx, token)
        isSyncingDriveFlow.value = false
        if (found == null) return false

        val parsed = runCatching { LedgerJsonCodec.parseBackup(found.rawJson) }.getOrNull() ?: return false
        val localEntries = repository.getAllEntriesOnce()
        val missing = LedgerJsonCodec.findMissingEntries(parsed.entries, localEntries)
        if (missing.isEmpty()) return false

        val dateMillis = found.modifiedTimeMillis.takeIf { it > 0L } ?: parsed.updatedAtMillis
        val dateLabel = if (dateMillis > 0L) DateUtil.formatDateTime(dateMillis) else ""
        selectiveRestoreSessionFlow.value = SelectiveRestoreSession(
            missingEntries = missing,
            preselectedIds = missing.map { it.id }.toSet(),
            backupDateLabel = dateLabel,
            sourceLabel = found.sourceLabel,
            isFromDrive = true,
            isFreshLoginPrompt = true,
        )
        return true
    }

    private suspend fun performDriveRestoreWithToken(token: String) {
        val ctx = getApplication<Application>()
        isSyncingDriveFlow.value = true
        val downloadRes = driveManager.restoreJsonFromDrive(ctx, token)
        isSyncingDriveFlow.value = false
        downloadRes.onSuccess { readResult ->
            val parsed = runCatching { LedgerJsonCodec.parseBackup(readResult.rawJson) }.getOrNull()
            if (parsed == null) {
                _events.tryEmit(KhataUiEvent.Toast(strings().toastJsonError, isError = true))
                return@onSuccess
            }
            val localEntries = repository.getAllEntriesOnce()
            val missing = LedgerJsonCodec.findMissingEntries(parsed.entries, localEntries)
            val dateMillis = readResult.modifiedTimeMillis
                .takeIf { it > 0L }
                ?: parsed.updatedAtMillis
            val dateLabel = if (dateMillis > 0L) DateUtil.formatDateTime(dateMillis) else ""
            selectiveRestoreSessionFlow.value = SelectiveRestoreSession(
                missingEntries = missing,
                preselectedIds = emptySet(),
                backupDateLabel = dateLabel,
                sourceLabel = readResult.sourceLabel,
                isFromDrive = true,
                isFreshLoginPrompt = false,
            )
        }.onFailure { err ->
            val errMsg = err.message.orEmpty()
            if (errMsg.contains("401") || errMsg.contains("403")) {
                cachedDriveToken = null
                driveManager.clearCachedTokens(ctx)
            }
            val msg = if (errMsg.contains("403")) {
                strings().toastDriveReauthNeeded
            } else {
                err.localizedMessage ?: "Drive restore failed"
            }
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
            ?: driveManager.getStoredOrRefreshedAccessToken(getApplication())?.also { cachedDriveToken = it }
            ?: return
        performDriveBackupWithToken(token, showToast = false)
    }
}
