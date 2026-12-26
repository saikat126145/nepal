package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.unit.dp
import com.example.backup.LocalFolderBackupManager
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.RosePrimary
import com.example.ui.theme.RoyalNavy
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceAlt
import com.example.ui.theme.SlateTextSecondary
import com.example.util.KhataStrings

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
