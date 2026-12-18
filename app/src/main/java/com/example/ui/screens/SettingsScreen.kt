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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberText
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
import com.example.ui.theme.SlateInputBorder
import com.example.ui.theme.SlateSurfaceAlt
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.viewmodel.KhataUiState
import com.example.util.DateUtil

@Composable
fun SettingsScreen(
    state: KhataUiState,
    onClose: () -> Unit,
    onSaveGoogleClientId: (String) -> Unit,
    onSignInWithGoogle: (String) -> Unit,
    onSignOutGoogle: () -> Unit,
    onAuthorizeDrive: (Activity) -> Unit,
    onToggleAutoDriveBackup: (Boolean) -> Unit,
    onBackupToDriveNow: (Activity) -> Unit,
    onRestoreFromDrive: (Activity) -> Unit,
    onExportJsonBackup: () -> Unit,
    onPickJsonRestoreFile: () -> Unit,
    onClearAllData: () -> Unit,
) {
    BackHandler(onBack = onClose)

    val s = state.strings
    val settings = state.settings
    val context = LocalContext.current
    val activity = context as? Activity

    var clientIdInput by remember(settings.googleClientId) {
        mutableStateOf(settings.googleClientId)
    }
    var showClearConfirm by remember { mutableStateOf(false) }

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
                // SECTION 1: Google Sign-In & Auto Google Drive Backup (drive.appdata)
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

                            // Editable GOOGLE_CLIENT_ID field
                            OutlinedTextField(
                                value = clientIdInput,
                                onValueChange = { clientIdInput = it },
                                label = { Text(s.googleClientIdLabel, fontWeight = FontWeight.Bold) },
                                placeholder = { Text(s.googleClientIdHint, style = MaterialTheme.typography.bodySmall) },
                                leadingIcon = {
                                    Icon(Icons.Default.Key, contentDescription = null, tint = RoyalNavy, modifier = Modifier.size(18.dp))
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = SlateSurfaceAlt,
                                    unfocusedContainerColor = SlateSurfaceAlt,
                                    focusedBorderColor = BluePrimary,
                                    unfocusedBorderColor = SlateInputBorder,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("google_client_id_input"),
                            )

                            OutlinedButton(
                                onClick = { onSaveGoogleClientId(clientIdInput) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("save_client_id_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, RoyalNavy),
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, tint = RoyalNavy, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(s.saveClientId, color = RoyalNavy, fontWeight = FontWeight.Bold)
                            }

                            HorizontalDivider(color = SlateBorder)

                            // Google Sign-In Status / Action
                            if (settings.signedInEmail.isBlank()) {
                                Button(
                                    onClick = { onSignInWithGoogle(clientIdInput) },
                                    enabled = !state.isSigningIn,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("google_sign_in_button"),
                                    shape = RoundedCornerShape(12.dp),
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
                                        Spacer(Modifier.width(8.dp))
                                    } else {
                                        Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text(s.signInWithGoogle, fontWeight = FontWeight.ExtraBold)
                                }
                            } else {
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
                                                    .size(38.dp)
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
                            }

                            // Drive Authorization Status Pill
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (settings.driveAuthorized) EmeraldSurface else AmberSoft,
                                border = BorderStroke(1.dp, if (settings.driveAuthorized) EmeraldBorder else AmberBorder),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = if (settings.driveAuthorized) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                        contentDescription = null,
                                        tint = if (settings.driveAuthorized) EmeraldDark else AmberText,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = if (settings.driveAuthorized) s.driveAuthorizedBadge else s.driveNotAuthorizedBadge,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (settings.driveAuthorized) EmeraldDark else AmberText,
                                    )
                                }
                            }

                            if (!settings.driveAuthorized && activity != null) {
                                OutlinedButton(
                                    onClick = { onAuthorizeDrive(activity) },
                                    enabled = !state.isSyncingDrive,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("authorize_drive_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, BluePrimary),
                                ) {
                                    Text(s.authorizeDrive, color = BluePrimary, fontWeight = FontWeight.Bold)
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
                                            .height(48.dp)
                                            .testTag("drive_backup_now_button"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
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
                                            Text(s.backupNow, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = { onRestoreFromDrive(activity) },
                                        enabled = !state.isSyncingDrive,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("drive_restore_button"),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                    ) {
                                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(s.restoreFromDrive, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }

                            if (settings.lastDriveBackupMillis > 0L) {
                                Text(
                                    text = "${s.lastSyncedPrefix} ${DateUtil.formatDateTime(settings.lastDriveBackupMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldDark,
                                    fontWeight = FontWeight.SemiBold,
                                )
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

                // SECTION 2: Local JSON Backup & Clear All Data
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

                            Button(
                                onClick = onExportJsonBackup,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("local_json_export_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(s.downloadJsonBackup, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = onPickJsonRestoreFile,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("local_json_restore_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(s.restoreJsonBackup, color = SlateTextPrimary, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = { showClearConfirm = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("clear_all_data_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RoseSurface,
                                    contentColor = RoseDark,
                                ),
                                border = BorderStroke(1.dp, RoseBorder),
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(s.clearAllData, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
