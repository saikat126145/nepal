package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.LedgerEntry
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BluePrimary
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
import com.example.ui.theme.SlateSurfaceAlt
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.viewmodel.SelectiveRestoreSession
import com.example.util.DateUtil
import com.example.util.KhataStrings
import com.example.util.MoneyUtil

@Composable
fun SelectiveRestoreScreen(
    session: SelectiveRestoreSession,
    strings: KhataStrings,
    onClose: () -> Unit,
    onRestoreSelected: (Set<String>) -> Unit,
    onDeleteFromBackup: (Set<String>) -> Unit,
    onPickDifferentFile: (() -> Unit)?,
) {
    BackHandler(onBack = onClose)

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedIds by remember(session.sourceLabel, session.backupDateLabel) {
        mutableStateOf(session.preselectedIds)
    }
    var pendingDeleteIds by remember { mutableStateOf<Set<String>?>(null) }

    // Keep selection synced whenever entries are removed from backup
    LaunchedEffect(session.missingEntries) {
        val validIds = session.missingEntries.mapTo(HashSet(session.missingEntries.size)) { it.id }
        val pruned = selectedIds.intersect(validIds)
        if (pruned.size != selectedIds.size) {
            selectedIds = pruned
        }
    }

    val filteredEntries by remember(session.missingEntries, searchQuery) {
        derivedStateOf {
            if (searchQuery.isBlank()) {
                session.missingEntries
            } else {
                session.missingEntries.filter { entry ->
                    DateUtil.matchesEntrySearch(
                        query = searchQuery,
                        name = entry.name,
                        note = entry.note,
                        isoDate = entry.date,
                    )
                }
            }
        }
    }

    val allVisibleSelected by remember(filteredEntries, selectedIds) {
        derivedStateOf {
            filteredEntries.isNotEmpty() && filteredEntries.all { it.id in selectedIds }
        }
    }

    pendingDeleteIds?.let { ids ->
        val count = ids.size
        AlertDialog(
            onDismissRequest = { pendingDeleteIds = null },
            containerColor = Color.White,
            title = {
                Text(
                    text = strings.deleteFromBackupConfirmTitle,
                    color = RoseDark,
                    fontWeight = FontWeight.ExtraBold,
                )
            },
            text = {
                Text(
                    text = if (count == 1) {
                        val target = session.missingEntries.firstOrNull { it.id == ids.first() }
                        val header = if (target != null) {
                            "${target.name} • ${MoneyUtil.formatMoney(target.amount)} • ${
                                DateUtil.formatDateDisplay(target.date, strings.langCode)
                            }\n\n"
                        } else {
                            ""
                        }
                        header + strings.deleteFromBackupConfirmBody
                    } else {
                        "($count) ${strings.deleteFromBackupConfirmBody}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteIds = null
                        onDeleteFromBackup(ids)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RosePrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("confirm_delete_from_backup_button"),
                ) {
                    Text(strings.delete, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteIds = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(strings.cancel, color = SlateTextSecondary, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    Scaffold(
        containerColor = SlateBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(color = RoyalNavy, shadowElevation = 4.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("restore_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.cancel,
                                tint = Color.White,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        ) {
                            Text(
                                text = if (session.isFreshLoginPrompt) {
                                    strings.driveBackupFoundTitle
                                } else {
                                    strings.selectiveRestoreTitle
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = AmberGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append(session.sourceLabel)
                                    if (session.backupDateLabel.isNotBlank()) {
                                        append(" • ")
                                        append(session.backupDateLabel)
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!session.isFromDrive && onPickDifferentFile != null) {
                            IconButton(
                                onClick = onPickDifferentFile,
                                modifier = Modifier.testTag("restore_pick_different_top_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = strings.chooseDifferentFileButton,
                                    tint = AmberGold,
                                )
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (session.missingEntries.isNotEmpty()) {
                Surface(
                    color = Color.White,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, SlateBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    pendingDeleteIds = selectedIds.toSet()
                                }
                            },
                            enabled = selectedIds.isNotEmpty() && !session.isProcessing,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selectedIds.isNotEmpty() && !session.isProcessing) RoseBorder else SlateBorder,
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseDark),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("restore_delete_selected_from_backup_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteForever,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = strings.deleteFromBackupButton,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Button(
                            onClick = { onRestoreSelected(selectedIds.toSet()) },
                            enabled = selectedIds.isNotEmpty() && !session.isProcessing,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.15f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("restore_selected_button"),
                        ) {
                            if (session.isProcessing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Restore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (selectedIds.isNotEmpty()) {
                                        "${strings.restoreSelectedButton} (${selectedIds.size})"
                                    } else {
                                        strings.restoreSelectedButton
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .align(Alignment.TopCenter),
            ) {
                // Search Bar + Select All header
                Surface(color = Color.White, shadowElevation = 1.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = strings.selectiveRestoreSearchHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = SlateTextSecondary,
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.testTag("restore_clear_search_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = strings.clearNote,
                                            tint = SlateTextSecondary,
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SlateSurfaceAlt,
                                unfocusedContainerColor = SlateSurfaceAlt,
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = SlateBorder,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("restore_search_input"),
                        )

                        if (session.missingEntries.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clickable(enabled = filteredEntries.isNotEmpty() && !session.isProcessing) {
                                            val visibleIds = filteredEntries.map { it.id }.toSet()
                                            selectedIds = if (allVisibleSelected) {
                                                selectedIds - visibleIds
                                            } else {
                                                selectedIds + visibleIds
                                            }
                                        }
                                        .padding(end = 12.dp)
                                        .testTag("restore_select_all_row"),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = allVisibleSelected,
                                        onCheckedChange = { checked ->
                                            val visibleIds = filteredEntries.map { it.id }.toSet()
                                            selectedIds = if (checked) {
                                                selectedIds + visibleIds
                                            } else {
                                                selectedIds - visibleIds
                                            }
                                        },
                                        enabled = filteredEntries.isNotEmpty() && !session.isProcessing,
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = EmeraldPrimary,
                                            uncheckedColor = SlateTextSecondary,
                                        ),
                                        modifier = Modifier.testTag("restore_select_all_checkbox"),
                                    )
                                    Text(
                                        text = strings.selectAllLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = RoyalNavy,
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = SlateSurfaceAlt,
                                    border = BorderStroke(1.dp, SlateBorder),
                                ) {
                                    Text(
                                        text = "${selectedIds.size} / ${session.missingEntries.size} ${strings.selectiveRestoreMissingCountLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = SlateTextPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = SlateBorder)

                when {
                    session.missingEntries.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = strings.selectiveRestoreEmptyTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RoyalNavy,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = strings.selectiveRestoreEmptyBody,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SlateTextSecondary,
                                    textAlign = TextAlign.Center,
                                )
                                if (!session.isFromDrive && onPickDifferentFile != null) {
                                    OutlinedButton(
                                        onClick = onPickDifferentFile,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .padding(top = 6.dp)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("restore_empty_pick_different_button"),
                                    ) {
                                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(strings.chooseDifferentFileButton, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Button(
                                    onClick = onClose,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalNavy),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("restore_empty_done_button"),
                                ) {
                                    Text(strings.cancel, color = AmberGold, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    filteredEntries.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = strings.selectiveRestoreNoMatches,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SlateTextMuted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(filteredEntries, key = { it.id }) { entry ->
                                val isChecked = entry.id in selectedIds
                                SelectiveRestoreRow(
                                    entry = entry,
                                    isChecked = isChecked,
                                    isProcessing = session.isProcessing,
                                    strings = strings,
                                    onToggle = {
                                        selectedIds = if (isChecked) {
                                            selectedIds - entry.id
                                        } else {
                                            selectedIds + entry.id
                                        }
                                    },
                                    onDeleteSingle = {
                                        pendingDeleteIds = setOf(entry.id)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectiveRestoreRow(
    entry: LedgerEntry,
    isChecked: Boolean,
    isProcessing: Boolean,
    strings: KhataStrings,
    onToggle: () -> Unit,
    onDeleteSingle: () -> Unit,
) {
    val isInc = entry.type == "income"
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isChecked) EmeraldSurface else Color.White,
        border = BorderStroke(1.dp, if (isChecked) EmeraldBorder else SlateBorder),
        shadowElevation = if (isChecked) 1.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isProcessing, onClick = onToggle)
            .testTag("restore_entry_card_${entry.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = isChecked,
                onCheckedChange = { onToggle() },
                enabled = !isProcessing,
                colors = CheckboxDefaults.colors(
                    checkedColor = EmeraldPrimary,
                    uncheckedColor = SlateTextSecondary,
                ),
                modifier = Modifier.testTag("restore_checkbox_${entry.id}"),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = RoyalNavy,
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

                if (entry.note.isNotBlank()) {
                    Text(
                        text = "${strings.noteLandLabel} ${entry.note}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = DateUtil.formatDateDisplay(entry.date, strings.langCode),
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = MoneyUtil.formatMoney(entry.amount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isInc) EmeraldDark else RoseDark,
                    )
                }
            }

            IconButton(
                onClick = onDeleteSingle,
                enabled = !isProcessing,
                modifier = Modifier.testTag("restore_delete_backup_${entry.id}"),
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = strings.deleteSingleFromBackupDesc,
                    tint = RosePrimary,
                )
            }
        }
    }
}
