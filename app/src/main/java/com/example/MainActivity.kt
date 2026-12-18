package com.example

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.GoogleDriveBackupManager
import com.example.export.ExportResult
import com.example.export.ReportExporter
import com.example.ui.components.ExportReadyDialog
import com.example.ui.screens.IndividualReportScreen
import com.example.ui.screens.MainLedgerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.NepalBaburKhataTheme
import com.example.ui.viewmodel.KhataUiEvent
import com.example.ui.viewmodel.KhataViewModel

class MainActivity : ComponentActivity() {

    private val khataViewModel: KhataViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        handleOAuthIntentIfPresent(intent)

        setContent {
            NepalBaburKhataTheme {
                val state by khataViewModel.uiState.collectAsStateWithLifecycle()
                val context = LocalContext.current

                var pendingExportDialog by remember { mutableStateOf<ExportResult?>(null) }
                var fileToSaveToDevice by remember { mutableStateOf<ExportResult?>(null) }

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

                // SAF OpenDocument Launcher for local JSON Restore
                val jsonOpenLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        }.onSuccess { content ->
                            if (!content.isNullOrBlank()) {
                                khataViewModel.restoreLocalJsonBackup(content)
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

                LaunchedEffect(Unit) {
                    khataViewModel.events.collect { event ->
                        when (event) {
                            is KhataUiEvent.Toast -> {
                                Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                            }
                            is KhataUiEvent.LaunchDriveConsent -> {
                                val req = IntentSenderRequest.Builder(event.pendingIntent.intentSender).build()
                                driveConsentLauncher.launch(req)
                            }
                            is KhataUiEvent.ExportReady -> {
                                pendingExportDialog = event.result
                            }
                        }
                    }
                }

                pendingExportDialog?.let { res ->
                    ExportReadyDialog(
                        result = res,
                        strings = state.strings,
                        onDismiss = { pendingExportDialog = null },
                        onOpen = { item ->
                            runCatching {
                                context.startActivity(ReportExporter.buildViewIntent(item))
                            }.onFailure {
                                context.startActivity(ReportExporter.buildShareIntent(context, item))
                            }
                        },
                        onShare = { item ->
                            context.startActivity(ReportExporter.buildShareIntent(context, item))
                        },
                        onSaveToDevice = { item ->
                            fileToSaveToDevice = item
                            pendingExportDialog = null
                            createDocumentLauncher.launch(item.fileName)
                        },
                    )
                }

                when {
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
                            onPickJsonRestoreFile = {
                                jsonOpenLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onClearAllData = khataViewModel::clearAllData,
                        )
                    }
                    state.individualName != null -> {
                        IndividualReportScreen(
                            state = state,
                            onClose = khataViewModel::closeIndividualReport,
                            onSetViewTab = khataViewModel::setIndViewTab,
                            onSetRangeTab = khataViewModel::setIndRangeTab,
                            onExportIndividual = khataViewModel::exportIndividualReport,
                            onUpdateEntry = khataViewModel::updateEntry,
                            onDeleteEntry = khataViewModel::deleteEntry,
                        )
                    }
                    else -> {
                        MainLedgerScreen(
                            state = state,
                            onToggleLanguage = khataViewModel::toggleLanguage,
                            onOpenSettings = khataViewModel::openSettings,
                            onAddEntry = khataViewModel::addEntry,
                            onUpdateEntry = khataViewModel::updateEntry,
                            onDeleteEntry = khataViewModel::deleteEntry,
                            onSetFilterMode = khataViewModel::setMainFilterMode,
                            onSetFilterDate = khataViewModel::setMainFilterDate,
                            onSetFilterMonth = khataViewModel::setMainFilterMonth,
                            onSetSearchQuery = khataViewModel::setSearchQuery,
                            onOpenIndividual = khataViewModel::openIndividualReport,
                            onExportMain = khataViewModel::exportMainReport,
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
    }

    private fun handleOAuthIntentIfPresent(intent: Intent?) {
        val uri = intent?.data ?: return
        val expectedUriPrefix = GoogleDriveBackupManager.REDIRECT_URI.substringBefore(":/")
        if (uri.scheme == expectedUriPrefix && uri.path == "/oauth2redirect") {
            khataViewModel.handleBrowserOAuthRedirect(uri)
        }
    }
}
