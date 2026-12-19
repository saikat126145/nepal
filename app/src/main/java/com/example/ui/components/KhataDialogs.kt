package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.LedgerEntry
import com.example.export.ExportFormat
import com.example.export.ExportResult
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BlueBorder
import com.example.ui.theme.BlueDark
import com.example.ui.theme.BlueSurface
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.RoseDark
import com.example.ui.theme.RosePrimary
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.RoyalNavy
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceAlt
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.viewmodel.ExportScopeMode
import com.example.util.DateUtil
import com.example.util.KhataStrings
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KhataDatePickerDialog(
    initialIsoDate: String,
    onDismiss: () -> Unit,
    onConfirmIsoDate: (String) -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = DateUtil.isoToMillis(initialIsoDate)
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        onConfirmIsoDate(DateUtil.millisToIso(millis))
                    }
                    onDismiss()
                }
            ) {
                Text("OK", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = state)
    }
}

@Composable
fun MonthYearPickerDialog(
    initialYearMonth: String,
    langCode: String = "bn",
    onDismiss: () -> Unit,
    onConfirmYearMonth: (String) -> Unit,
) {
    val parts = initialYearMonth.split("-")
    val initYear = parts.getOrNull(0)?.toIntOrNull() ?: DateUtil.currentYear()
    val initMonth = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: 1

    var selectedYear by remember { mutableIntStateOf(initYear) }
    var selectedMonth by remember { mutableIntStateOf(initMonth) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            tonalElevation = 4.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedYear -= 1 }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous year")
                    }
                    Text(
                        text = DateUtil.formatYear(selectedYear, langCode),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = RoyalNavy,
                    )
                    IconButton(onClick = { selectedYear += 1 }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next year")
                    }
                }

                for (row in 0 until 4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (col in 0 until 3) {
                            val monthNum = row * 3 + col + 1
                            val isSelected = monthNum == selectedMonth
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedMonth = monthNum },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) RoyalNavy else SlateSurfaceAlt,
                                border = BorderStroke(1.dp, if (isSelected) RoyalNavy else SlateBorder),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                    Text(
                                        text = DateUtil.monthName(monthNum, langCode, full = false),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) AmberGold else SlateTextPrimary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val ym = String.format(Locale.US, "%04d-%02d", selectedYear, selectedMonth)
                            onConfirmYearMonth(ym)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalNavy, contentColor = AmberGold),
                    ) {
                        Text("OK")
                    }
                }
            }
        }
    }
}

@Composable
fun NoteModalDialog(
    initialNote: String,
    strings: KhataStrings,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onSave: (String) -> Unit,
) {
    var noteText by remember(initialNote) { mutableStateOf(initialNote) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings.noteModalTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = RoyalNavy,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = strings.cancel)
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = { Text(strings.notePlaceholder) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_modal_input"),
                    shape = RoundedCornerShape(14.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = {
                            onClear()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("clear_note_button"),
                    ) {
                        Text(strings.clearNote, color = SlateTextSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSave(noteText.trim())
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalNavy, contentColor = AmberGold),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("save_note_button"),
                    ) {
                        Text(strings.saveNote)
                    }
                }
            }
        }
    }
}

@Composable
fun EditEntryDialog(
    entry: LedgerEntry,
    strings: KhataStrings,
    onDismiss: () -> Unit,
    onSave: (LedgerEntry) -> Unit,
) {
    var name by remember(entry.id) { mutableStateOf(entry.name) }
    var amountText by remember(entry.id) {
        val clean = if (entry.amount % 1.0 == 0.0) entry.amount.toLong().toString() else entry.amount.toString()
        mutableStateOf(clean)
    }
    var dateIso by remember(entry.id) { mutableStateOf(entry.date) }
    var typeRaw by remember(entry.id) { mutableStateOf(entry.type) }
    var note by remember(entry.id) { mutableStateOf(entry.note) }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        KhataDatePickerDialog(
            initialIsoDate = dateIso,
            onDismiss = { showDatePicker = false },
            onConfirmIsoDate = { dateIso = it },
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings.editEntryTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = RoyalNavy,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = strings.cancel)
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.colName) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(strings.colAmount) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text("${strings.colDate}: ${DateUtil.formatDateDisplay(dateIso, strings.langCode)}", color = SlateTextPrimary)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val isInc = typeRaw == "income"
                    Button(
                        onClick = { typeRaw = "income" },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isInc) EmeraldPrimary else EmeraldSurface,
                            contentColor = if (isInc) Color.White else EmeraldDark,
                        ),
                    ) {
                        Text(strings.typeIncomeTag, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { typeRaw = "expense" },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (!isInc) RosePrimary else RoseSurface,
                            contentColor = if (!isInc) Color.White else RoseDark,
                        ),
                    ) {
                        Text(strings.typeExpenseTag, fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(strings.noteLabel) },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        val parsed = amountText.toDoubleOrNull() ?: 0.0
                        onSave(
                            entry.copy(
                                name = name.trim(),
                                amount = parsed,
                                date = dateIso,
                                type = typeRaw,
                                note = note.trim(),
                            )
                        )
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("update_entry_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalNavy, contentColor = AmberGold),
                ) {
                    Text(strings.updateButton, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
fun ExportScopeDialog(
    format: ExportFormat,
    strings: KhataStrings,
    onDismiss: () -> Unit,
    onConfirm: (ExportScopeMode, String) -> Unit,
) {
    var mode by remember { mutableStateOf(ExportScopeMode.DAY) }
    var selectedDate by remember { mutableStateOf(DateUtil.todayIso()) }
    var selectedMonth by remember { mutableStateOf(DateUtil.currentMonthIso()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showMonthPicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        KhataDatePickerDialog(
            initialIsoDate = selectedDate,
            onDismiss = { showDatePicker = false },
            onConfirmIsoDate = { selectedDate = it },
        )
    }
    if (showMonthPicker) {
        MonthYearPickerDialog(
            initialYearMonth = selectedMonth,
            langCode = strings.langCode,
            onDismiss = { showMonthPicker = false },
            onConfirmYearMonth = { selectedMonth = it },
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${format.name} ${strings.exportTitleSuffix}",
                        style = MaterialTheme.typography.titleMedium,
                        color = RoyalNavy,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = strings.cancel)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val isDay = mode == ExportScopeMode.DAY
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { mode = ExportScopeMode.DAY },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isDay) BlueSurface else SlateSurfaceAlt,
                        border = BorderStroke(2.dp, if (isDay) BlueDark else SlateBorder),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = strings.exportSingleDay,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isDay) BlueDark else SlateTextSecondary,
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { mode = ExportScopeMode.MONTH },
                        shape = RoundedCornerShape(12.dp),
                        color = if (!isDay) BlueSurface else SlateSurfaceAlt,
                        border = BorderStroke(2.dp, if (!isDay) BlueDark else SlateBorder),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = strings.exportFullMonth,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (!isDay) BlueDark else SlateTextSecondary,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (mode == ExportScopeMode.DAY) strings.pickDateLabel else strings.pickMonthLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = SlateTextSecondary,
                    )
                    OutlinedButton(
                        onClick = {
                            if (mode == ExportScopeMode.DAY) showDatePicker = true
                            else showMonthPicker = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text(
                            text = if (mode == ExportScopeMode.DAY) {
                                DateUtil.formatDateDisplay(selectedDate, strings.langCode)
                            } else {
                                DateUtil.formatMonthDisplay(selectedMonth, strings.langCode, full = true)
                            },
                            color = SlateTextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Button(
                    onClick = {
                        val target = if (mode == ExportScopeMode.DAY) selectedDate else selectedMonth
                        onConfirm(mode, target)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_export_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalNavy, contentColor = AmberGold),
                ) {
                    Text(strings.downloadButton, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
fun ExportReadyDialog(
    result: ExportResult,
    strings: KhataStrings,
    onDismiss: () -> Unit,
    onOpen: (ExportResult) -> Unit,
    onShare: (ExportResult) -> Unit,
    onSaveToDevice: (ExportResult) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = strings.reportReady,
                style = MaterialTheme.typography.titleMedium,
                color = RoyalNavy,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = result.fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary,
                )
                Button(
                    onClick = { onSaveToDevice(result) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalNavy, contentColor = AmberGold),
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.saveToDevice)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onShare(result) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.shareReport, maxLines = 1)
                    }
                    if (result.format == ExportFormat.PDF || result.format == ExportFormat.JPG || result.format == ExportFormat.EXCEL) {
                        OutlinedButton(
                            onClick = { onOpen(result) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open", maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}
