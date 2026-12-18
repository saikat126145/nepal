package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NepalBaburKhataTheme {
                val viewModel: KhataViewModel = viewModel()
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val context = LocalContext.current

                var pendingExportDialog by remember { mutableStateOf<ExportResult?>(null) }
                var fileToSaveToDevice by remember { mutableStateOf<ExportResult?>(null) }

                // Google Drive Authorization Consent Launcher
                val driveConsentLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { activityResult ->
                    viewModel.handleDriveConsentResult(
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
                                viewModel.restoreLocalJsonBackup(content)
                            } else {
                                Toast.makeText(context, state.strings.toastJsonError, Toast.LENGTH_SHORT).show()
                            }
                        }.onFailure {
                            Toast.makeText(context, state.strings.toastJsonError, Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                // SAF CreateDocument Launcher for saving exported PDF / JPG / Excel / JSON to user-picked folder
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
                    viewModel.events.collect { event ->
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
                            onClose = viewModel::closeSettings,
                            onSaveGoogleClientId = viewModel::saveGoogleClientId,
                            onSignInWithGoogle = { clientId ->
                                viewModel.signInWithGoogle(context, clientId)
                            },
                            onSignOutGoogle = { viewModel.signOutGoogle(context) },
                            onAuthorizeDrive = { act -> viewModel.authorizeDriveOnly(act) },
                            onToggleAutoDriveBackup = viewModel::setAutoDriveBackup,
                            onBackupToDriveNow = { act -> viewModel.authorizeDriveAndBackup(act) },
                            onRestoreFromDrive = { act -> viewModel.authorizeDriveAndRestore(act) },
                            onExportJsonBackup = viewModel::exportLocalJsonBackup,
                            onPickJsonRestoreFile = {
                                jsonOpenLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onClearAllData = viewModel::clearAllData,
                        )
                    }
                    state.individualName != null -> {
                        IndividualReportScreen(
                            state = state,
                            onClose = viewModel::closeIndividualReport,
                            onSetViewTab = viewModel::setIndViewTab,
                            onSetRangeTab = viewModel::setIndRangeTab,
                            onExportIndividual = viewModel::exportIndividualReport,
                            onUpdateEntry = viewModel::updateEntry,
                            onDeleteEntry = viewModel::deleteEntry,
                        )
                    }
                    else -> {
                        MainLedgerScreen(
                            state = state,
                            onToggleLanguage = viewModel::toggleLanguage,
                            onOpenSettings = viewModel::openSettings,
                            onAddEntry = viewModel::addEntry,
                            onUpdateEntry = viewModel::updateEntry,
                            onDeleteEntry = viewModel::deleteEntry,
                            onSetFilterMode = viewModel::setMainFilterMode,
                            onSetFilterDate = viewModel::setMainFilterDate,
                            onSetFilterMonth = viewModel::setMainFilterMonth,
                            onSetSearchQuery = viewModel::setSearchQuery,
                            onOpenIndividual = viewModel::openIndividualReport,
                            onExportMain = viewModel::exportMainReport,
                        )
                    }
                }
            }
        }
    }
}
