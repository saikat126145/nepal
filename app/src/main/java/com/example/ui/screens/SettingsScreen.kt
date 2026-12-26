package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.RecycleBinDialog
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BlueBorder
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSurface
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseDark
import com.example.ui.theme.RosePrimary
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.RoyalNavy
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.viewmodel.KhataUiState
import com.example.util.DateUtil

@Composable
fun SettingsScreen(
    state: KhataUiState,
    onClose: () -> Unit,
    onSignInWithGoogle: (Activity) -> Unit,
    onSignOutGoogle: () -> Unit,
    onToggleAutoDriveBackup: (Boolean) -> Unit,
    onBackupToDriveNow: (Activity) -> Unit,
    onRestoreFromDrive: (Activity) -> Unit,
    onExportJsonBackup: () -> Unit,
    onSelectBackupFolder: () -> Unit,
    onRestoreFromLocalAuto: () -> Unit,
    onPickJsonRestoreFile: () -> Unit,
    onRestoreFromTrash: (String) -> Unit,
    onPermanentDeleteEntry: (String) -> Unit,
    onEmptyRecycleBin: () -> Unit,
    onClearAllData: () -> Unit,
    onTogglePinLock: (Boolean) -> Unit,
    onToggleFingerprint: (Boolean) -> Unit,
    onSavePin: (String, Boolean) -> Unit,
    onVerifyCurrentPin: suspend (String) -> Boolean,
    onSaveRecoverySecret: (question: String, answer: String) -> Unit,
) {
    BackHandler(onBack = onClose)

    val s = state.strings
    val settings = state.settings
    val context = LocalContext.current
    val activity = context as? Activity

    var showClearConfirm by remember { mutableStateOf(false) }
    var showRecycleBin by remember { mutableStateOf(false) }
    var pinSetupMode by remember { mutableStateOf<PinSetupMode?>(null) }
    var showRecoverySetup by remember { mutableStateOf(false) }

    if (showRecycleBin) {
        RecycleBinDialog(
            trashedEntries = state.trashedEntries,
            strings = s,
            onRestoreEntry = onRestoreFromTrash,
            onPermanentDeleteEntry = onPermanentDeleteEntry,
            onEmptyRecycleBin = onEmptyRecycleBin,
            onDismiss = { showRecycleBin = false },
        )
    }

    pinSetupMode?.let { mode ->
        PinSetupDialog(
            mode = mode,
            strings = s,
            onVerifyCurrentPin = onVerifyCurrentPin,
            onPinConfirmed = { newPin ->
                onSavePin(newPin, true)
                pinSetupMode = null
            },
            onDismiss = { pinSetupMode = null },
        )
    }

    if (showRecoverySetup) {
        RecoverySetupDialog(
            strings = s,
            currentQuestion = settings.recoveryQuestion,
            hasRecoverySet = settings.hasRecoverySet,
            onSave = onSaveRecoverySecret,
            onDismiss = { showRecoverySetup = false },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(s.clearAllConfirmTitle, color = RoyalNavy, fontWeight = FontWeight.Bold) },
            text = { Text(s.clearAllConfirmBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAllData()
                        showClearConfirm = false
                    }
                ) {
                    Text(s.confirm, color = RosePrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(s.cancel)
                }
            }
        )
    }

    Scaffold(
        containerColor = SlateBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(color = RoyalNavy, shadowElevation = 4.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = s.cancel,
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = s.settingsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = AmberGold,
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // SECTION 1: Simple Google Sign-In & Auto Google Drive Backup
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, SlateBorder),
                        shadowElevation = 1.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudUpload,
                                    contentDescription = null,
                                    tint = BluePrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = s.googleBackupSection,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RoyalNavy,
                                )
                            }

                            if (settings.signedInEmail.isBlank()) {
                                if (activity != null) {
                                    Button(
                                        onClick = { onSignInWithGoogle(activity) },
                                        enabled = !state.isSigningIn,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("google_sign_in_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = RoyalNavy,
                                            contentColor = AmberGold,
                                        ),
                                    ) {
                                        if (state.isSigningIn) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = AmberGold,
                                            )
                                            Spacer(Modifier.width(10.dp))
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.AccountCircle,
                                                contentDescription = null,
                                                modifier = Modifier.size(22.dp),
                                            )
                                            Spacer(Modifier.width(10.dp))
                                        }
                                        Text(
                                            text = s.signInWithGoogle,
                                            style = MaterialTheme.typography.labelLarge.copy(lineHeight = 20.sp),
                                            fontWeight = FontWeight.ExtraBold,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            } else {
                                // Signed-in Gmail card
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = BlueSurface,
                                    border = BorderStroke(1.dp, BlueBorder),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(RoyalNavy),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = settings.signedInName.firstOrNull()?.uppercase() ?: "G",
                                                    color = AmberGold,
                                                    fontWeight = FontWeight.ExtraBold,
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = settings.signedInName.ifBlank { settings.signedInEmail },
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = RoyalNavy,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = settings.signedInEmail,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SlateTextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = onSignOutGoogle,
                                            modifier = Modifier.testTag("google_sign_out_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                                contentDescription = s.signOut,
                                                tint = RosePrimary,
                                            )
                                        }
                                    }
                                }

                                // Auto Drive Backup Toggle
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text(
                                            text = s.autoDriveBackupLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = SlateTextPrimary,
                                        )
                                        Text(
                                            text = s.autoDriveBackupDesc,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateTextSecondary,
                                        )
                                    }
                                    Switch(
                                        checked = settings.autoDriveBackup,
                                        onCheckedChange = onToggleAutoDriveBackup,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = EmeraldPrimary,
                                        ),
                                        modifier = Modifier.testTag("auto_drive_backup_switch"),
                                    )
                                }

                                // Backup Now & Restore from Drive
                                if (activity != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Button(
                                            onClick = { onBackupToDriveNow(activity) },
                                            enabled = !state.isSyncingDrive,
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("drive_backup_now_button"),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        ) {
                                            if (state.isSyncingDrive) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = Color.White,
                                                )
                                            } else {
                                                Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = s.backupNow,
                                                    style = MaterialTheme.typography.labelMedium.copy(lineHeight = 16.sp),
                                                    textAlign = TextAlign.Center,
                                                )
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = { onRestoreFromDrive(activity) },
                                            enabled = !state.isSyncingDrive,
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("drive_restore_button"),
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        ) {
                                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = s.restoreFromDrive,
                                                style = MaterialTheme.typography.labelMedium.copy(lineHeight = 16.sp),
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                }

                                if (settings.driveAuthorized) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = EmeraldSurface,
                                        border = BorderStroke(1.dp, EmeraldBorder),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CloudDone,
                                                contentDescription = null,
                                                tint = EmeraldDark,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = if (settings.lastDriveBackupMillis > 0L) {
                                                    "${s.lastSyncedPrefix} ${DateUtil.formatDateTime(settings.lastDriveBackupMillis)}"
                                                } else {
                                                    s.driveAuthorizedBadge
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = EmeraldDark,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }

                            state.driveStatusNote?.let { note ->
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary,
                                )
                            }
                        }
                    }
                }

                // SECTION 2: App Lock & 4-Digit PIN
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, SlateBorder),
                        shadowElevation = 1.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = RoyalNavy,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = s.appLockSection,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RoyalNavy,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                ) {
                                    Text(
                                        text = s.appLockToggleLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SlateTextPrimary,
                                    )
                                    Text(
                                        text = if (settings.pinLockEnabled) s.appLockEnabledDesc else s.appLockDisabledDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (settings.pinLockEnabled) EmeraldDark else SlateTextSecondary,
                                    )
                                }
                                Switch(
                                    checked = settings.pinLockEnabled,
                                    onCheckedChange = { wantEnabled ->
                                        if (wantEnabled && !settings.hasPinSet) {
                                            pinSetupMode = PinSetupMode.SET_NEW
                                        } else {
                                            onTogglePinLock(wantEnabled)
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = EmeraldPrimary,
                                    ),
                                    modifier = Modifier.testTag("app_lock_switch"),
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    pinSetupMode = if (settings.hasPinSet) {
                                        PinSetupMode.CHANGE_EXISTING
                                    } else {
                                        PinSetupMode.SET_NEW
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("change_pin_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                border = BorderStroke(1.dp, SlateBorder),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = null,
                                    tint = RoyalNavy,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (settings.hasPinSet) s.changePinButton else s.setPinButton,
                                    color = RoyalNavy,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            // Fingerprint Unlock Toggle (NO Face Lock)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Fingerprint,
                                        contentDescription = s.fingerprintToggleLabel,
                                        tint = RoyalNavy,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column {
                                        Text(
                                            text = s.fingerprintToggleLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = SlateTextPrimary,
                                        )
                                        Text(
                                            text = s.fingerprintToggleDesc,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateTextSecondary,
                                        )
                                    }
                                }
                                Switch(
                                    checked = settings.fingerprintEnabled,
                                    onCheckedChange = onToggleFingerprint,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = EmeraldPrimary,
                                    ),
                                    modifier = Modifier.testTag("fingerprint_unlock_switch"),
                                )
                            }

                            // Recovery Code / Security Question Setup
                            OutlinedButton(
                                onClick = { showRecoverySetup = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("setup_recovery_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (settings.hasRecoverySet) EmeraldBorder else SlateBorder,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = if (settings.hasRecoverySet) EmeraldDark else RoyalNavy,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = s.recoverySetupButton,
                                    color = if (settings.hasRecoverySet) EmeraldDark else RoyalNavy,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            Text(
                                text = if (settings.hasRecoverySet) s.recoverySavedBadge else s.recoveryNotSetBadge,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (settings.hasRecoverySet) EmeraldDark else SlateTextSecondary,
                            )
                        }
                    }
                }

                // SECTION 3: Local JSON Backup & Clear All Data
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, SlateBorder),
                        shadowElevation = 1.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = s.localBackupSection,
                                style = MaterialTheme.typography.titleMedium,
                                color = RoyalNavy,
                            )

                            val hasLocalFolder = settings.localBackupFolderUri.isNotBlank()
                            if (hasLocalFolder) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = EmeraldSurface,
                                    border = BorderStroke(1.dp, EmeraldBorder),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.FolderOpen,
                                            contentDescription = null,
                                            tint = EmeraldDark,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = "${s.localFolderSelectedPrefix} ${settings.localBackupFolderName.ifBlank { "Selected Folder" }}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = EmeraldDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = s.localFolderAutoDesc,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SlateTextSecondary,
                                            )
                                            if (settings.lastLocalBackupMillis > 0L) {
                                                Text(
                                                    text = "${s.lastSyncedPrefix} ${DateUtil.formatDateTime(settings.lastLocalBackupMillis)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = EmeraldDark,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = s.localFolderNotSelectedHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary,
                                )
                            }

                            Button(
                                onClick = onSelectBackupFolder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("select_backup_folder_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (hasLocalFolder) RoyalNavy else EmeraldPrimary,
                                    contentColor = if (hasLocalFolder) AmberGold else Color.White,
                                ),
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (hasLocalFolder) s.changeBackupFolderButton else s.selectBackupFolderButton,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            Button(
                                onClick = onExportJsonBackup,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("local_json_export_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(s.downloadJsonBackup, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            }

                            OutlinedButton(
                                onClick = onRestoreFromLocalAuto,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("local_json_restore_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(s.restoreJsonBackup, color = SlateTextPrimary, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            }

                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(
                                    onClick = onPickJsonRestoreFile,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("local_json_pick_different_button"),
                                ) {
                                    Text(
                                        text = s.chooseDifferentFileButton,
                                        color = BluePrimary,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            // Recycle Bin (Safe Delete)
                            OutlinedButton(
                                onClick = { showRecycleBin = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("open_recycle_bin_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (state.trashedEntries.isNotEmpty()) BlueBorder else SlateBorder,
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = null,
                                    tint = RoyalNavy,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${s.recycleBinTitle} (${state.trashedEntries.size})",
                                    color = RoyalNavy,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            Button(
                                onClick = { showClearConfirm = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("clear_all_data_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RoseSurface,
                                    contentColor = RoseDark,
                                ),
                                border = BorderStroke(1.dp, RoseBorder),
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(s.clearAllData, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}
