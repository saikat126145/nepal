package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.GoogleDriveBackupManager
import com.example.export.ExportResult
import com.example.export.ReportExporter
import com.example.ui.components.AnimatedSplashOverlay
import com.example.ui.components.CreateBackupFolderDialog
import com.example.ui.components.ExportReadyDialog
import com.example.ui.components.PlayStoreUpdateDialog
import com.example.ui.screens.IndividualReportScreen
import com.example.ui.screens.MainLedgerScreen
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.SelectiveRestoreScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.YearlyHisabScreen
import com.example.ui.theme.NepalBaburKhataTheme
import com.example.ui.theme.RoyalNavy
import com.example.ui.viewmodel.KhataUiEvent
import com.example.ui.viewmodel.KhataViewModel
import com.example.update.AppUpdateManager
import com.example.update.RemoteAppVersion
import com.example.update.UpdateCheckWorker
import com.example.update.UpdateDownloadState
import com.example.update.UpdateNotificationHelper
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : FragmentActivity() {

    private val khataViewModel: KhataViewModel by viewModels()
    private var updateCheckTriggerCount by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        UpdateNotificationHelper.ensureNotificationChannel(this)
        UpdateCheckWorker.schedulePeriodicCheck(this)
        handleOAuthIntentIfPresent(intent)
        handleUpdateNotificationIntentIfPresent(intent)

        setContent {
            NepalBaburKhataTheme {
                val state by khataViewModel.uiState.collectAsStateWithLifecycle()
                val context = LocalContext.current

                var pendingExportDialog by remember { mutableStateOf<ExportResult?>(null) }
                var fileToSaveToDevice by remember { mutableStateOf<ExportResult?>(null) }
                var showSplash by rememberSaveable { mutableStateOf(true) }
                var availableUpdate by remember { mutableStateOf<RemoteAppVersion?>(null) }
                var updateDownloadState by remember { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
                var pendingInstallApkFile by remember { mutableStateOf<File?>(null) }
                var showNotificationPermissionRationale by rememberSaveable { mutableStateOf(false) }
                val updateScope = rememberCoroutineScope()

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ ->
                    // Preference already recorded before requesting so we ask only once
                }

                val installPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) {
                    val apkFile = pendingInstallApkFile
                    if (apkFile != null && apkFile.exists() && AppUpdateManager.canInstallPackages(context)) {
                        updateDownloadState = UpdateDownloadState.ReadyToInstall(apkFile)
                        khataViewModel.markLaunchingExternalActivity()
                        runCatching {
                            context.startActivity(AppUpdateManager.buildInstallApkIntent(context, apkFile))
                        }.onFailure { err ->
                            updateDownloadState = UpdateDownloadState.Error(
                                err.localizedMessage ?: "Unable to open installer"
                            )
                        }
                    }
                }

                // Google Drive Authorization Consent Launcher
                val driveConsentLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { activityResult ->
                    khataViewModel.handleDriveConsentResult(
                        context = context,
                        resultCode = activityResult.resultCode,
                        data = activityResult.data,
                    )
                }

                // SAF OpenDocumentTree Launcher for persistent local JSON backup folder
                val backupFolderLauncher = rememberLauncherForActivityResult(
                    contract = object : ActivityResultContracts.OpenDocumentTree() {
                        override fun createIntent(context: android.content.Context, input: android.net.Uri?): Intent {
                            return super.createIntent(context, input).apply {
                                addFlags(
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                                        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                                )
                            }
                        }
                    }
                ) { treeUri ->
                    if (treeUri != null) {
                        khataViewModel.onLocalBackupFolderSelected(treeUri)
                    }
                }

                // SAF OpenDocument Launcher for local JSON Restore
                val jsonOpenLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        }.onSuccess { content ->
                            if (!content.isNullOrBlank()) {
                                khataViewModel.restoreLocalJsonBackup(content, uri)
                            } else {
                                Toast.makeText(context, state.strings.toastJsonError, Toast.LENGTH_SHORT).show()
                            }
                        }.onFailure {
                            Toast.makeText(context, state.strings.toastJsonError, Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                // SAF CreateDocument Launcher for saving exported PDF / JPG / Excel / JSON
                val createDocumentLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("*/*")
                ) { uri ->
                    val source = fileToSaveToDevice
                    fileToSaveToDevice = null
                    if (uri != null && source != null) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                source.file.inputStream().use { input -> input.copyTo(out) }
                            }
                        }.onSuccess {
                            Toast.makeText(context, state.strings.reportReady, Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Save failed", Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_STOP -> {
                                if (!isChangingConfigurations) {
                                    khataViewModel.onAppStopped()
                                }
                            }
                            Lifecycle.Event.ON_START -> {
                                khataViewModel.onAppStarted()
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(Unit) {
                    khataViewModel.events.collect { event ->
                        when (event) {
                            is KhataUiEvent.Toast -> {
                                Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                            }
                            is KhataUiEvent.LaunchDriveConsent -> {
                                khataViewModel.markLaunchingExternalActivity()
                                val req = IntentSenderRequest.Builder(event.pendingIntent.intentSender).build()
                                driveConsentLauncher.launch(req)
                            }
                            is KhataUiEvent.ExportReady -> {
                                pendingExportDialog = event.result
                            }
                            is KhataUiEvent.LaunchLocalFolderPicker -> {
                                khataViewModel.markLaunchingExternalActivity()
                                val initialUri = state.settings.localBackupFolderUri
                                    .takeIf { it.isNotBlank() }
                                    ?.let { runCatching { android.net.Uri.parse(it) }.getOrNull() }
                                runCatching {
                                    backupFolderLauncher.launch(initialUri)
                                }.onFailure {
                                    Toast.makeText(context, state.strings.toastLocalFolderError, Toast.LENGTH_SHORT).show()
                                }
                            }
                            is KhataUiEvent.LaunchJsonFilePicker -> {
                                khataViewModel.markLaunchingExternalActivity()
                                jsonOpenLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                        }
                    }
                }

                if (state.pendingBackupFolderUri != null) {
                    CreateBackupFolderDialog(
                        strings = state.strings,
                        initialName = state.settings.localBackupSubfolderName
                            .ifBlank { com.example.backup.LocalFolderBackupManager.DEFAULT_SUBFOLDER_NAME },
                        onCreate = khataViewModel::confirmCreateBackupFolder,
                        onDismiss = khataViewModel::dismissCreateBackupFolder,
                    )
                }

                LaunchedEffect(updateCheckTriggerCount) {
                    val installedCode = AppUpdateManager.getInstalledVersionCode(context)
                    val found = AppUpdateManager.checkForUpdate(installedCode)
                    if (found != null) {
                        if (updateDownloadState !is UpdateDownloadState.Downloading) {
                            updateDownloadState = UpdateDownloadState.Idle
                        }
                        availableUpdate = found
                    }
                }

                LaunchedEffect(showSplash, state.isSettingsLoaded, state.isAppLocked, availableUpdate) {
                    if (!showSplash && state.isSettingsLoaded && !state.isAppLocked && availableUpdate == null) {
                        if (UpdateNotificationHelper.shouldAskNotificationPermissionOnce(context)) {
                            showNotificationPermissionRationale = true
                        }
                    }
                }

                if (showNotificationPermissionRationale && availableUpdate == null && !state.isAppLocked) {
                    AlertDialog(
                        onDismissRequest = {
                            UpdateNotificationHelper.markNotificationPermissionAsked(context)
                            showNotificationPermissionRationale = false
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        title = { Text(state.strings.notificationPermissionTitle) },
                        text = { Text(state.strings.notificationPermissionBody) },
                        confirmButton = {
                            Button(
                                onClick = {
                                    UpdateNotificationHelper.markNotificationPermissionAsked(context)
                                    showNotificationPermissionRationale = false
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        khataViewModel.markLaunchingExternalActivity()
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                modifier = Modifier.testTag("allow_update_notifications_button"),
                            ) {
                                Text(state.strings.notificationPermissionAllow)
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    UpdateNotificationHelper.markNotificationPermissionAsked(context)
                                    showNotificationPermissionRationale = false
                                },
                                modifier = Modifier.testTag("later_update_notifications_button"),
                            ) {
                                Text(state.strings.notificationPermissionLater)
                            }
                        },
                    )
                }

                pendingExportDialog?.let { res ->
                    ExportReadyDialog(
                        result = res,
                        strings = state.strings,
                        onDismiss = { pendingExportDialog = null },
                        onOpen = { item ->
                            khataViewModel.markLaunchingExternalActivity()
                            runCatching {
                                context.startActivity(ReportExporter.buildViewIntent(item))
                            }.onFailure {
                                context.startActivity(ReportExporter.buildShareIntent(context, item))
                            }
                        },
                        onShare = { item ->
                            khataViewModel.markLaunchingExternalActivity()
                            context.startActivity(ReportExporter.buildShareIntent(context, item))
                        },
                        onSaveToDevice = { item ->
                            khataViewModel.markLaunchingExternalActivity()
                            fileToSaveToDevice = item
                            pendingExportDialog = null
                            createDocumentLauncher.launch(item.fileName)
                        },
                    )
                }

                if (!showSplash && state.isSettingsLoaded && !state.isAppLocked) {
                    availableUpdate?.let { remote ->
                        PlayStoreUpdateDialog(
                            strings = state.strings,
                            currentVersionName = BuildConfig.VERSION_NAME,
                            remoteVersion = remote,
                            downloadState = updateDownloadState,
                            onUpdateClick = {
                                updateScope.launch {
                                    updateDownloadState = UpdateDownloadState.Downloading(0f, 0L, 0L)
                                    val result = AppUpdateManager.downloadApk(
                                        context = context,
                                        version = remote,
                                    ) { progress, downloaded, total ->
                                        updateScope.launch {
                                            updateDownloadState = UpdateDownloadState.Downloading(
                                                progress = progress,
                                                downloadedBytes = downloaded,
                                                totalBytes = total,
                                            )
                                        }
                                    }
                                    result.onSuccess { apkFile ->
                                        pendingInstallApkFile = apkFile
                                        if (AppUpdateManager.canInstallPackages(context)) {
                                            updateDownloadState = UpdateDownloadState.ReadyToInstall(apkFile)
                                            khataViewModel.markLaunchingExternalActivity()
                                            runCatching {
                                                context.startActivity(
                                                    AppUpdateManager.buildInstallApkIntent(context, apkFile)
                                                )
                                            }.onFailure { err ->
                                                updateDownloadState = UpdateDownloadState.Error(
                                                    err.localizedMessage ?: "Unable to open installer"
                                                )
                                            }
                                        } else {
                                            updateDownloadState = UpdateDownloadState.PermissionNeeded(apkFile)
                                        }
                                    }.onFailure { err ->
                                        updateDownloadState = UpdateDownloadState.Error(
                                            err.localizedMessage ?: "Download failed"
                                        )
                                    }
                                }
                            },
                            onInstallClick = {
                                val apkFile = (updateDownloadState as? UpdateDownloadState.ReadyToInstall)?.apkFile
                                    ?: pendingInstallApkFile
                                if (apkFile != null && apkFile.exists()) {
                                    if (AppUpdateManager.canInstallPackages(context)) {
                                        khataViewModel.markLaunchingExternalActivity()
                                        runCatching {
                                            context.startActivity(
                                                AppUpdateManager.buildInstallApkIntent(context, apkFile)
                                            )
                                        }.onFailure { err ->
                                            updateDownloadState = UpdateDownloadState.Error(
                                                err.localizedMessage ?: "Unable to open installer"
                                            )
                                        }
                                    } else {
                                        pendingInstallApkFile = apkFile
                                        updateDownloadState = UpdateDownloadState.PermissionNeeded(apkFile)
                                    }
                                }
                            },
                            onAllowInstallPermissionClick = {
                                khataViewModel.markLaunchingExternalActivity()
                                runCatching {
                                    installPermissionLauncher.launch(
                                        AppUpdateManager.buildUnknownSourcesSettingsIntent(context)
                                    )
                                }.onFailure { err ->
                                    updateDownloadState = UpdateDownloadState.Error(
                                        err.localizedMessage ?: "Unable to open settings"
                                    )
                                }
                            },
                            onDismiss = {
                                availableUpdate = null
                                updateDownloadState = UpdateDownloadState.Idle
                            },
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when {
                        !state.isSettingsLoaded -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(RoyalNavy)
                            )
                        }
                        state.isAppLocked -> {
                            PinLockScreen(
                                strings = state.strings,
                                errorMessage = state.pinErrorMessage,
                                fingerprintEnabled = state.settings.fingerprintEnabled,
                                signedInEmail = state.settings.signedInEmail,
                                hasRecoverySet = state.settings.hasRecoverySet,
                                recoveryQuestion = state.settings.recoveryQuestion,
                                isResettingPinAfterRecovery = state.isResettingPinAfterRecovery,
                                onClearError = khataViewModel::clearPinError,
                                onSubmitPin = khataViewModel::submitUnlockPin,
                                onFingerprintClick = {
                                    triggerFingerprintPrompt(
                                        title = state.strings.fingerprintPromptTitle,
                                        subtitle = state.strings.fingerprintPromptSubtitle,
                                        cancelText = state.strings.cancel,
                                        unavailableToast = state.strings.fingerprintUnavailableToast,
                                        failedToast = state.strings.fingerprintFailedToast,
                                    )
                                },
                                onVerifyViaGoogle = {
                                    khataViewModel.startGoogleVerificationForPinReset(this@MainActivity)
                                },
                                onVerifyRecoveryAnswer = khataViewModel::verifyRecoverySecret,
                                onRecoveryVerified = khataViewModel::beginPinResetAfterRecovery,
                                onCompleteRecoveryPinReset = khataViewModel::completeRecoveryPinReset,
                                onCancelRecoveryPinReset = khataViewModel::cancelRecoveryPinReset,
                                onBackMinimize = { moveTaskToBack(true) },
                            )
                        }
                        state.selectiveRestoreSession != null -> {
                            val session = state.selectiveRestoreSession!!
                            SelectiveRestoreScreen(
                                session = session,
                                strings = state.strings,
                                onClose = khataViewModel::closeSelectiveRestore,
                                onRestoreSelected = khataViewModel::restoreSelectedEntries,
                                onDeleteFromBackup = khataViewModel::deleteEntriesFromBackup,
                                onPickDifferentFile = if (!session.isFromDrive) {
                                    {
                                        khataViewModel.markLaunchingExternalActivity()
                                        jsonOpenLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                        state.showSettings -> {
                            SettingsScreen(
                                state = state,
                                onClose = khataViewModel::closeSettings,
                                onSignInWithGoogle = { act ->
                                    khataViewModel.signInWithGoogle(act)
                                },
                                onSignOutGoogle = { khataViewModel.signOutGoogle(context) },
                                onToggleAutoDriveBackup = khataViewModel::setAutoDriveBackup,
                                onBackupToDriveNow = { act -> khataViewModel.authorizeDriveAndBackup(act) },
                                onRestoreFromDrive = { act -> khataViewModel.authorizeDriveAndRestore(act) },
                                onExportJsonBackup = khataViewModel::exportLocalJsonBackup,
                                onSelectBackupFolder = khataViewModel::requestSelectBackupFolder,
                                onRestoreFromLocalAuto = khataViewModel::restoreFromLocalFolderOrPick,
                                onPickJsonRestoreFile = {
                                    khataViewModel.markLaunchingExternalActivity()
                                    jsonOpenLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                onClearAllData = khataViewModel::clearAllData,
                                onTogglePinLock = khataViewModel::setPinLockEnabled,
                                onToggleFingerprint = khataViewModel::setFingerprintEnabled,
                                onSavePin = khataViewModel::saveNewPin,
                                onVerifyCurrentPin = khataViewModel::verifyPinForSettings,
                                onSaveRecoverySecret = khataViewModel::saveRecoverySecret,
                            )
                        }
                        state.showYearlyHisab -> {
                            YearlyHisabScreen(
                                state = state,
                                onClose = khataViewModel::closeYearlyHisab,
                                onJumpToMonth = khataViewModel::jumpToMonthFromYearly,
                                onExportYear = khataViewModel::exportYearlyReport,
                            )
                        }
                        state.individualName != null -> {
                            IndividualReportScreen(
                                state = state,
                                onClose = khataViewModel::closeIndividualReport,
                                onSetViewTab = khataViewModel::setIndViewTab,
                                onSetRangeTab = khataViewModel::setIndRangeTab,
                                onExportIndividual = khataViewModel::exportIndividualReport,
                                onExportIndividualYearly = khataViewModel::exportIndividualYearlyReport,
                                onUpdateEntry = khataViewModel::updateEntry,
                                onDeleteEntry = khataViewModel::deleteEntry,
                            )
                        }
                        else -> {
                            MainLedgerScreen(
                                state = state,
                                onToggleLanguage = khataViewModel::toggleLanguage,
                                onSaveBackupNow = khataViewModel::saveToLocalFolderNow,
                                onOpenSettings = khataViewModel::openSettings,
                                onAddEntry = khataViewModel::addEntry,
                                onUpdateEntry = khataViewModel::updateEntry,
                                onDeleteEntry = khataViewModel::deleteEntry,
                                onSetFilterMode = khataViewModel::setMainFilterMode,
                                onSetFilterDate = khataViewModel::setMainFilterDate,
                                onSetFilterMonth = khataViewModel::setMainFilterMonth,
                                onSetSearchQuery = khataViewModel::setSearchQuery,
                                onOpenIndividual = khataViewModel::openIndividualReport,
                                onOpenYearlyHisab = khataViewModel::openYearlyHisab,
                                onExportMain = khataViewModel::exportMainReport,
                            )
                        }
                    }

                    if (showSplash) {
                        AnimatedSplashOverlay(
                            onFinished = { showSplash = false }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntentIfPresent(intent)
        handleUpdateNotificationIntentIfPresent(intent)
    }

    private fun handleOAuthIntentIfPresent(intent: Intent?) {
        val uri = intent?.data ?: return
        val expectedUriPrefix = GoogleDriveBackupManager.REDIRECT_URI.substringBefore(":/")
        if (uri.scheme == expectedUriPrefix && uri.path == "/oauth2redirect") {
            khataViewModel.handleBrowserOAuthRedirect(uri)
        }
    }

    private fun handleUpdateNotificationIntentIfPresent(intent: Intent?) {
        if (intent?.getBooleanExtra(UpdateNotificationHelper.EXTRA_TRIGGER_UPDATE_CHECK, false) == true) {
            intent.removeExtra(UpdateNotificationHelper.EXTRA_TRIGGER_UPDATE_CHECK)
            updateCheckTriggerCount += 1
        }
    }

    private fun triggerFingerprintPrompt(
        title: String,
        subtitle: String,
        cancelText: String,
        unavailableToast: String,
        failedToast: String,
    ) {
        val hasFingerprintHardware = packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        val biometricManager = BiometricManager.from(this)
        val canAuth = biometricManager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        if (!hasFingerprintHardware || canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(this, unavailableToast, Toast.LENGTH_SHORT).show()
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    khataViewModel.unlockViaBiometric()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    Toast.makeText(this@MainActivity, failedToast, Toast.LENGTH_SHORT).show()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        Toast.makeText(this@MainActivity, errString, Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(cancelText)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .build()

        prompt.authenticate(promptInfo)
    }
}
