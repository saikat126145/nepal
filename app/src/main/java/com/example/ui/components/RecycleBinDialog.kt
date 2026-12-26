package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.LedgerEntry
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
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceAlt
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.backup.LocalFolderBackupManager
import com.example.ui.viewmodel.BackupRestorePreview
import com.example.util.DateUtil
import com.example.util.KhataStrings
import com.example.util.MoneyUtil

/**
 * Clean pop-up dialog shown immediately after picking a parent folder via ACTION_OPEN_DOCUMENT_TREE,
 * allowing the user to name (or keep the default) subfolder for their JSON backup.
 */
@Composable
fun CreateBackupFolderDialog(
    strings: KhataStrings,
    initialName: String = LocalFolderBackupManager.DEFAULT_SUBFOLDER_NAME,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var folderName by remember(initialName) { mutableStateOf(initialName) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.CreateNewFolder,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = strings.createFolderDialogTitle,
                    color = RoyalNavy,
                    fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.createFolderDialogSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary,
                )
                OutlinedTextField(
                    value = folderName,
                    onValueChange = {
                        folderName = it
                        errorMessage = null
                    },
                    label = { Text(strings.createFolderNameLabel) },
                    placeholder = { Text(strings.createFolderNameHint) },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg -> { Text(msg, color = RosePrimary) } },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SlateSurfaceAlt,
                        unfocusedContainerColor = SlateSurfaceAlt,
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = SlateBorder,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_backup_folder_name_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sanitized = LocalFolderBackupManager.sanitizeFolderName(folderName)
                    if (sanitized.isBlank()) {
                        errorMessage = strings.createFolderEmptyError
                    } else {
                        onCreate(sanitized)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("create_backup_folder_confirm_button"),
            ) {
                Text(strings.createFolderConfirmButton, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(strings.cancel, color = SlateTextSecondary, fontWeight = FontWeight.Bold)
            }
        },
    )
}

/**
 * Confirmation dialog shown before One-Tap Automatic Restore (Local Folder or Google Drive)
 * overwrites current data, displaying date/time and active + Recycle Bin entry counts.
 */
@Composable
fun BackupRestoreConfirmDialog(
    preview: BackupRestorePreview,
    strings: KhataStrings,
    onConfirm: () -> Unit,
    onPickDifferentFile: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val dialogTitle = if (preview.isFreshLoginPrompt) {
        strings.driveBackupFoundTitle
    } else {
        strings.autoRestoreConfirmTitle
    }
    val dialogBody = if (preview.isFreshLoginPrompt) {
        strings.driveBackupFoundBody
    } else {
        strings.autoRestoreConfirmBody
    }
    val totalCount = preview.activeCount + preview.trashedCount

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Restore,
                    contentDescription = null,
                    tint = if (preview.isFromDrive) EmeraldPrimary else BluePrimary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = dialogTitle,
                    color = RoyalNavy,
                    fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = dialogBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary,
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (preview.isFromDrive) EmeraldSurface else BlueSurface,
                    border = BorderStroke(1.dp, if (preview.isFromDrive) EmeraldBorder else BlueBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = preview.sourceLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = RoyalNavy,
                        )
                        if (preview.backupDateLabel.isNotBlank()) {
                            Text(
                                text = "${strings.autoRestoreDateLabel} ${preview.backupDateLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextPrimary,
                            )
                        }
                        Text(
                            text = "${strings.autoRestoreTotalCountLabel} $totalCount",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = RoyalNavy,
                        )
                        Text(
                            text = "${strings.autoRestoreActiveCountLabel} ${preview.activeCount}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldDark,
                        )
                        Text(
                            text = "${strings.autoRestoreTrashCountLabel} ${preview.trashedCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary,
                        )
                    }
                }
                if (!preview.isFromDrive && onPickDifferentFile != null) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onPickDifferentFile()
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("restore_pick_different_from_dialog"),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) {
                        Text(
                            text = strings.chooseDifferentFileButton,
                            color = BluePrimary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("auto_restore_confirm_button"),
            ) {
                Text(strings.confirmRestoreButton, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(strings.cancel, color = SlateTextSecondary, fontWeight = FontWeight.Bold)
            }
        },
    )
}

/**
 * Safe-delete Recycle Bin modal allowing one-tap restore or confirmed permanent deletion.
 */
@Composable
fun RecycleBinDialog(
    trashedEntries: List<LedgerEntry>,
    strings: KhataStrings,
    onRestoreEntry: (String) -> Unit,
    onPermanentDeleteEntry: (String) -> Unit,
    onEmptyRecycleBin: () -> Unit,
    onDismiss: () -> Unit,
) {
    var pendingPermDelete by remember { mutableStateOf<LedgerEntry?>(null) }
    var showEmptyConfirm by remember { mutableStateOf(false) }

    pendingPermDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingPermDelete = null },
            containerColor = Color.White,
            title = {
                Text(
                    text = strings.permDeleteConfirmTitle,
                    color = RoseDark,
                    fontWeight = FontWeight.ExtraBold,
                )
            },
            text = {
                Text("${target.name} • ${MoneyUtil.formatMoney(target.amount)}\n${strings.permDeleteConfirmBody}")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onPermanentDeleteEntry(target.id)
                        pendingPermDelete = null
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(strings.permDeleteButton, color = RosePrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingPermDelete = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(strings.cancel)
                }
            },
        )
    }

    if (showEmptyConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyConfirm = false },
            containerColor = Color.White,
            title = {
                Text(
                    text = strings.emptyTrashConfirmTitle,
                    color = RoseDark,
                    fontWeight = FontWeight.ExtraBold,
                )
            },
            text = { Text(strings.emptyTrashConfirmBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEmptyRecycleBin()
                        showEmptyConfirm = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(strings.emptyTrashButton, color = RosePrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEmptyConfirm = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(strings.cancel)
                }
            },
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, SlateBorder),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = null,
                            tint = RoyalNavy,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "${strings.recycleBinTitle} (${trashedEntries.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = RoyalNavy,
                            )
                            Text(
                                text = strings.recycleBinSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextSecondary,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("recycle_bin_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.cancel,
                            tint = SlateTextSecondary,
                        )
                    }
                }

                HorizontalDivider(color = SlateBorder)

                if (trashedEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 44.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.recycleBinEmpty,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateTextMuted,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(trashedEntries, key = { it.id }) { entry ->
                            val isInc = entry.type == "income"
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SlateSurfaceAlt,
                                border = BorderStroke(1.dp, SlateBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = entry.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = SlateTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (isInc) EmeraldSurface else RoseSurface,
                                                border = BorderStroke(1.dp, if (isInc) EmeraldBorder else RoseBorder),
                                            ) {
                                                Text(
                                                    text = if (isInc) strings.typeIncomeTag else strings.typeExpenseTag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isInc) EmeraldDark else RoseDark,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${MoneyUtil.formatMoney(entry.amount)} • ${DateUtil.formatDateDisplay(entry.date, strings.langCode)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isInc) EmeraldDark else RoseDark,
                                        )
                                        if (entry.note.isNotBlank()) {
                                            Text(
                                                text = entry.note,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SlateTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (entry.deletedAt > 0L) {
                                            Text(
                                                text = "${strings.deletedOnPrefix} ${DateUtil.formatDateTime(entry.deletedAt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SlateTextMuted,
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { onRestoreEntry(entry.id) },
                                        modifier = Modifier.testTag("recycle_restore_${entry.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.RestoreFromTrash,
                                            contentDescription = strings.restoreEntryButton,
                                            tint = EmeraldPrimary,
                                        )
                                    }

                                    IconButton(
                                        onClick = { pendingPermDelete = entry },
                                        modifier = Modifier.testTag("recycle_perm_delete_${entry.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteForever,
                                            contentDescription = strings.permDeleteButton,
                                            tint = RosePrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = SlateBorder)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showEmptyConfirm = true },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("empty_recycle_bin_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RoseBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseDark),
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.emptyTrashButton, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalNavy),
                        ) {
                            Text(strings.cancel, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
