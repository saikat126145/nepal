package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import com.example.R
import com.example.data.model.LedgerEntry
import com.example.export.ExportFormat
import com.example.ui.components.EditEntryDialog
import com.example.ui.components.ExportScopeDialog
import com.example.ui.components.KhataDatePickerDialog
import com.example.ui.components.MonthYearPickerDialog
import com.example.ui.components.NoteModalDialog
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
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.viewmodel.ExportScopeMode
import com.example.ui.viewmodel.KhataUiState
import com.example.ui.viewmodel.MainFilterMode
import com.example.util.DateUtil
import com.example.util.KhataStrings
import com.example.util.MoneyUtil

@Composable
fun MainLedgerScreen(
    state: KhataUiState,
    onToggleLanguage: () -> Unit,
    onSaveBackupNow: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddEntry: (name: String, amount: Double, date: String, type: String, note: String) -> Unit,
    onUpdateEntry: (LedgerEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onSetFilterMode: (MainFilterMode) -> Unit,
    onSetFilterDate: (String) -> Unit,
    onSetFilterMonth: (String) -> Unit,
    onSetSearchQuery: (String) -> Unit,
    onOpenIndividual: (String) -> Unit,
    onOpenYearlyHisab: () -> Unit,
    onExportMain: (ExportFormat, ExportScopeMode, String) -> Unit,
) {
    val s = state.strings

    var entryName by remember { mutableStateOf("") }
    var entryAmount by remember { mutableStateOf("") }
    var entryDate by remember { mutableStateOf(DateUtil.todayIso()) }
    var entryType by remember { mutableStateOf("income") }
    var pendingNote by remember { mutableStateOf("") }

    var showEntryDatePicker by remember { mutableStateOf(false) }
    var showNoteModal by remember { mutableStateOf(false) }
    var showFilterDatePicker by remember { mutableStateOf(false) }
    var showFilterMonthPicker by remember { mutableStateOf(false) }
    var pendingExportFormat by remember { mutableStateOf<ExportFormat?>(null) }
    var editingEntry by remember { mutableStateOf<LedgerEntry?>(null) }
    var deletingEntry by remember { mutableStateOf<LedgerEntry?>(null) }

    if (showEntryDatePicker) {
        KhataDatePickerDialog(
            initialIsoDate = entryDate,
            onDismiss = { showEntryDatePicker = false },
            onConfirmIsoDate = { entryDate = it },
        )
    }

    if (showFilterDatePicker) {
        KhataDatePickerDialog(
            initialIsoDate = state.mainFilterDate,
            onDismiss = { showFilterDatePicker = false },
            onConfirmIsoDate = onSetFilterDate,
        )
    }

    if (showFilterMonthPicker) {
        MonthYearPickerDialog(
            initialYearMonth = state.mainFilterMonth,
            langCode = s.langCode,
            onDismiss = { showFilterMonthPicker = false },
            onConfirmYearMonth = onSetFilterMonth,
        )
    }

    if (showNoteModal) {
        NoteModalDialog(
            initialNote = pendingNote,
            strings = s,
            onDismiss = { showNoteModal = false },
            onClear = { pendingNote = "" },
            onSave = { pendingNote = it },
        )
    }

    pendingExportFormat?.let { fmt ->
        ExportScopeDialog(
            format = fmt,
            strings = s,
            onDismiss = { pendingExportFormat = null },
            onConfirm = { scope, target -> onExportMain(fmt, scope, target) },
        )
    }

    editingEntry?.let { target ->
        EditEntryDialog(
            entry = target,
            strings = s,
            onDismiss = { editingEntry = null },
            onSave = onUpdateEntry,
        )
    }

    deletingEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingEntry = null },
            title = { Text(s.deleteConfirmTitle, color = RoyalNavy, fontWeight = FontWeight.Bold) },
            text = { Text("${target.name} • ${MoneyUtil.formatMoney(target.amount)}\n${s.deleteConfirmBody}") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteEntry(target.id)
                        deletingEntry = null
                    }
                ) {
                    Text(s.delete, color = RosePrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingEntry = null }) {
                    Text(s.cancel)
                }
            },
        )
    }

    val filtered = state.filteredMainEntries
    val incomes = remember(filtered) { filtered.filter { it.type == "income" } }
    val expenses = remember(filtered) { filtered.filter { it.type == "expense" } }
    val totalInc = remember(incomes) { incomes.sumOf { it.amount } }
    val totalExp = remember(expenses) { expenses.sumOf { it.amount } }
    val balance = totalInc - totalExp

    Scaffold(
        containerColor = SlateBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            KhataTopHeader(
                strings = s,
                driveConnected = state.settings.signedInEmail.isNotBlank() && state.settings.driveAuthorized,
                localFolderLinked = state.settings.localBackupFolderUri.isNotBlank(),
                onToggleLanguage = onToggleLanguage,
                onSaveBackupNow = onSaveBackupNow,
                onOpenSettings = onOpenSettings,
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 680.dp

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1040.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 1. Entry Form Card
                item(key = "entry_card") {
                    EntryInputCard(
                        strings = s,
                        name = entryName,
                        onNameChange = { entryName = it },
                        suggestedNames = state.suggestedNames,
                        amountText = entryAmount,
                        onAmountChange = { entryAmount = it },
                        dateIso = entryDate,
                        onOpenDatePicker = { showEntryDatePicker = true },
                        hasNote = pendingNote.isNotBlank(),
                        onOpenNoteModal = { showNoteModal = true },
                        entryType = entryType,
                        onTypeChange = { entryType = it },
                        onSave = {
                            val parsed = entryAmount.toDoubleOrNull() ?: 0.0
                            onAddEntry(entryName, parsed, entryDate, entryType, pendingNote)
                            if (entryName.trim().isNotEmpty() && parsed > 0.0) {
                                entryName = ""
                                entryAmount = ""
                                pendingNote = ""
                            }
                        },
                    )
                }

                // 2. Summary 3-Card Row
                item(key = "summary_row") {
                    SummaryCardsRow(
                        strings = s,
                        totalIncome = totalInc,
                        totalExpense = totalExp,
                        balance = balance,
                    )
                }

                // 3. Filter & Export Toolbar
                item(key = "filter_export_toolbar") {
                    FilterAndExportBar(
                        strings = s,
                        filterMode = state.mainFilterMode,
                        filterDate = state.mainFilterDate,
                        filterMonth = state.mainFilterMonth,
                        searchQuery = state.searchQuery,
                        onSetFilterMode = onSetFilterMode,
                        onClickDate = { showFilterDatePicker = true },
                        onClickMonth = { showFilterMonthPicker = true },
                        onSearchChange = onSetSearchQuery,
                        onOpenYearlyHisab = onOpenYearlyHisab,
                        onClickExport = { fmt -> pendingExportFormat = fmt },
                    )
                }

                // 4. T-Shape Ledger
                if (isWide) {
                    item(key = "wide_t_ledger") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, SlateBorder),
                            shadowElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                LedgerColumnSection(
                                    title = s.incomeHeader,
                                    sum = totalInc,
                                    isIncome = true,
                                    entries = incomes,
                                    strings = s,
                                    onNameClick = onOpenIndividual,
                                    onEditClick = { editingEntry = it },
                                    onDeleteClick = { deletingEntry = it },
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .background(SlateBorder)
                                )
                                LedgerColumnSection(
                                    title = s.expenseHeader,
                                    sum = totalExp,
                                    isIncome = false,
                                    entries = expenses,
                                    strings = s,
                                    onNameClick = onOpenIndividual,
                                    onEditClick = { editingEntry = it },
                                    onDeleteClick = { deletingEntry = it },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                } else {
                    item(key = "income_ledger_card") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, SlateBorder),
                            shadowElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            LedgerColumnSection(
                                title = s.incomeHeader,
                                sum = totalInc,
                                isIncome = true,
                                entries = incomes,
                                strings = s,
                                onNameClick = onOpenIndividual,
                                onEditClick = { editingEntry = it },
                                onDeleteClick = { deletingEntry = it },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    item(key = "expense_ledger_card") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, SlateBorder),
                            shadowElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            LedgerColumnSection(
                                title = s.expenseHeader,
                                sum = totalExp,
                                isIncome = false,
                                entries = expenses,
                                strings = s,
                                onNameClick = onOpenIndividual,
                                onEditClick = { editingEntry = it },
                                onDeleteClick = { deletingEntry = it },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun KhataTopHeader(
    strings: KhataStrings,
    driveConnected: Boolean,
    localFolderLinked: Boolean,
    onToggleLanguage: () -> Unit,
    onSaveBackupNow: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(
        color = RoyalNavy,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo),
                    contentDescription = strings.appTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.appTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = AmberGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = strings.appSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFCBD5E1),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box {
                    IconButton(
                        onClick = onSaveBackupNow,
                        modifier = Modifier.testTag("header_save_backup_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = strings.headerSaveBackupDesc,
                            tint = AmberGold,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    if (localFolderLinked) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 8.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary)
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleLanguage)
                        .testTag("lang_toggle_button"),
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.15f),
                ) {
                    Text(
                        text = strings.langToggleLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }

                Box {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = strings.settingsTitle,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    if (driveConnected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 8.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryInputCard(
    strings: KhataStrings,
    name: String,
    onNameChange: (String) -> Unit,
    suggestedNames: List<String>,
    amountText: String,
    onAmountChange: (String) -> Unit,
    dateIso: String,
    onOpenDatePicker: () -> Unit,
    hasNote: Boolean,
    onOpenNoteModal: () -> Unit,
    entryType: String,
    onTypeChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    var showSuggestions by remember { mutableStateOf(false) }
    val filteredSuggestions = remember(name, suggestedNames) {
        if (name.isBlank()) suggestedNames.take(6)
        else suggestedNames.filter { it.contains(name, ignoreCase = true) && !it.equals(name, ignoreCase = true) }.take(6)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.dp, SlateBorder),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Row 1: Name + Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1.35f)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            onNameChange(it)
                            showSuggestions = true
                        },
                        placeholder = {
                            Text(
                                strings.nameHint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SlateSurfaceAlt,
                            unfocusedContainerColor = SlateSurfaceAlt,
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = SlateInputBorder,
                        ),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("entry_name_input"),
                    )

                    DropdownMenu(
                        expanded = showSuggestions && filteredSuggestions.isNotEmpty(),
                        onDismissRequest = { showSuggestions = false },
                        properties = PopupProperties(focusable = false),
                    ) {
                        filteredSuggestions.forEach { suggestion ->
                            DropdownMenuItem(
                                text = { Text(suggestion, fontWeight = FontWeight.SemiBold) },
                                onClick = {
                                    onNameChange(suggestion)
                                    showSuggestions = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = onAmountChange,
                    placeholder = {
                        Text(
                            strings.amountHint,
                            maxLines = 1,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SlateSurfaceAlt,
                        unfocusedContainerColor = SlateSurfaceAlt,
                        focusedBorderColor = BluePrimary,
                        unfocusedBorderColor = SlateInputBorder,
                    ),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("entry_amount_input"),
                )
            }

            // Row 2: Compact Date + Note button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenDatePicker)
                        .testTag("entry_date_button"),
                    shape = RoundedCornerShape(12.dp),
                    color = SlateSurfaceAlt,
                    border = BorderStroke(1.dp, SlateInputBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = strings.colDate,
                            tint = RoyalNavy,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = DateUtil.formatDateDisplay(dateIso, strings.langCode),
                            style = MaterialTheme.typography.labelLarge,
                            color = SlateTextPrimary,
                            maxLines = 1,
                        )
                    }
                }

                Box {
                    Surface(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenNoteModal)
                            .testTag("entry_note_button"),
                        shape = RoundedCornerShape(12.dp),
                        color = AmberSoft,
                        border = BorderStroke(1.dp, AmberBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.EditNote,
                                contentDescription = strings.noteLabel,
                                tint = AmberText,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = strings.noteLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberText,
                            )
                        }
                    }
                    if (hasNote) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary)
                        )
                    }
                }
            }

            // Row 3: Income Toggle + Expense Toggle + Save
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val isInc = entryType == "income"
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onTypeChange("income") }
                        .testTag("type_income_button"),
                    shape = RoundedCornerShape(12.dp),
                    color = if (isInc) EmeraldPrimary else EmeraldSurface,
                    border = BorderStroke(1.5.dp, if (isInc) EmeraldPrimary else EmeraldBorder),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            text = strings.incomeButton,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isInc) Color.White else EmeraldDark,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onTypeChange("expense") }
                        .testTag("type_expense_button"),
                    shape = RoundedCornerShape(12.dp),
                    color = if (!isInc) RosePrimary else RoseSurface,
                    border = BorderStroke(1.5.dp, if (!isInc) RosePrimary else RoseBorder),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            text = strings.expenseButton,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (!isInc) Color.White else RoseDark,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Button(
                    onClick = onSave,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("save_entry_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalNavy, contentColor = AmberGold),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                ) {
                    Text(
                        text = strings.saveButton,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
fun SummaryCardsRow(
    strings: KhataStrings,
    totalIncome: Double,
    totalExpense: Double,
    balance: Double,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SummaryStatCard(
            label = strings.totalIncome,
            value = MoneyUtil.formatMoney(totalIncome),
            bgColor = EmeraldSurface,
            borderColor = EmeraldBorder,
            labelColor = EmeraldDark,
            valueColor = EmeraldPrimary,
            modifier = Modifier.weight(1f),
        )
        SummaryStatCard(
            label = strings.totalExpense,
            value = MoneyUtil.formatMoney(totalExpense),
            bgColor = RoseSurface,
            borderColor = RoseBorder,
            labelColor = RoseDark,
            valueColor = RosePrimary,
            modifier = Modifier.weight(1f),
        )
        SummaryStatCard(
            label = strings.balance,
            value = MoneyUtil.formatMoney(balance),
            bgColor = BlueSurface,
            borderColor = BlueBorder,
            labelColor = BluePrimary,
            valueColor = BluePrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    bgColor: Color,
    borderColor: Color,
    labelColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun FilterAndExportBar(
    strings: KhataStrings,
    filterMode: MainFilterMode,
    filterDate: String,
    filterMonth: String,
    searchQuery: String,
    onSetFilterMode: (MainFilterMode) -> Unit,
    onClickDate: () -> Unit,
    onClickMonth: () -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenYearlyHisab: () -> Unit,
    onClickExport: (ExportFormat) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Filter pills (blending Yearly seamlessly with the light theme)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SlateBackground,
                ) {
                    Row(modifier = Modifier.padding(3.dp)) {
                        FilterTabChip(
                            label = strings.filterAll,
                            selected = filterMode == MainFilterMode.ALL,
                            onClick = { onSetFilterMode(MainFilterMode.ALL) },
                        )
                        FilterTabChip(
                            label = strings.filterDate,
                            selected = filterMode == MainFilterMode.DAY,
                            onClick = { onSetFilterMode(MainFilterMode.DAY) },
                        )
                        FilterTabChip(
                            label = strings.filterMonth,
                            selected = filterMode == MainFilterMode.MONTH,
                            onClick = { onSetFilterMode(MainFilterMode.MONTH) },
                        )
                        FilterTabChip(
                            label = strings.yearlyHisabButton,
                            selected = false,
                            onClick = onOpenYearlyHisab,
                            testTag = "open_yearly_hisab_button",
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                // Export buttons
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExportChipButton(
                        label = "Excel",
                        bgColor = EmeraldPrimary,
                        onClick = { onClickExport(ExportFormat.EXCEL) },
                        testTag = "export_excel_button",
                    )
                    ExportChipButton(
                        label = "PDF",
                        bgColor = RosePrimary,
                        onClick = { onClickExport(ExportFormat.PDF) },
                        testTag = "export_pdf_button",
                    )
                    ExportChipButton(
                        label = "JPG",
                        bgColor = BluePrimary,
                        onClick = { onClickExport(ExportFormat.JPG) },
                        testTag = "export_jpg_button",
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (filterMode == MainFilterMode.DAY) {
                    Surface(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onClickDate),
                        shape = RoundedCornerShape(10.dp),
                        color = SlateSurfaceAlt,
                        border = BorderStroke(1.dp, SlateInputBorder),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(
                                text = DateUtil.formatDateDisplay(filterDate, strings.langCode),
                                style = MaterialTheme.typography.labelLarge,
                                color = RoyalNavy,
                            )
                        }
                    }
                } else if (filterMode == MainFilterMode.MONTH) {
                    Surface(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onClickMonth),
                        shape = RoundedCornerShape(10.dp),
                        color = SlateSurfaceAlt,
                        border = BorderStroke(1.dp, SlateInputBorder),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(
                                text = DateUtil.formatMonthDisplay(filterMonth, strings.langCode, full = true),
                                style = MaterialTheme.typography.labelLarge,
                                color = RoyalNavy,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text(strings.searchHint, style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = SlateTextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SlateSurfaceAlt,
                        unfocusedContainerColor = SlateSurfaceAlt,
                        focusedBorderColor = BluePrimary,
                        unfocusedBorderColor = SlateInputBorder,
                    ),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("search_input"),
                )
            }
        }
    }
}

@Composable
private fun FilterTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    val baseModifier = Modifier
        .minimumInteractiveComponentSize()
        .height(36.dp)
        .clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onClick)
    Surface(
        modifier = if (testTag != null) baseModifier.testTag(testTag) else baseModifier,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) Color.White else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) SlateTextPrimary else SlateTextSecondary,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun ExportChipButton(
    label: String,
    bgColor: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun LedgerColumnSection(
    title: String,
    sum: Double,
    isIncome: Boolean,
    entries: List<LedgerEntry>,
    strings: KhataStrings,
    onNameClick: (String) -> Unit,
    onEditClick: (LedgerEntry) -> Unit,
    onDeleteClick: (LedgerEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val headerBg = if (isIncome) EmeraldPrimary else RosePrimary
    val subHeaderBg = if (isIncome) EmeraldSurface else RoseSurface
    val subHeaderText = if (isIncome) EmeraldDark else RoseDark
    val amountColor = if (isIncome) EmeraldPrimary else RosePrimary
    val showNoteColumn = remember(entries) { entries.any { it.note.isNotBlank() } }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBg)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
            Text(
                text = MoneyUtil.formatMoney(sum),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(subHeaderBg)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.colName,
                style = MaterialTheme.typography.labelSmall,
                color = subHeaderText,
                modifier = Modifier.weight(1.3f),
            )
            if (showNoteColumn) {
                Text(
                    text = strings.colNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = subHeaderText,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = strings.colAmount,
                style = MaterialTheme.typography.labelSmall,
                color = subHeaderText,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.9f),
            )
            Spacer(Modifier.width(88.dp))
        }

        HorizontalDivider(color = SlateBorder, thickness = 1.dp)

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 26.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = strings.noEntries,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextMuted,
                )
            }
        } else {
            entries.forEachIndexed { idx, entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1.3f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onNameClick(entry.name) }
                            .padding(vertical = 2.dp),
                    ) {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = RoyalNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = DateUtil.formatDateDisplay(entry.date, strings.langCode),
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextMuted,
                        )
                    }

                    if (showNoteColumn) {
                        Text(
                            text = entry.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                        )
                    }

                    Text(
                        text = MoneyUtil.formatMoney(entry.amount),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = amountColor,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(0.9f),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                    ) {
                        IconButton(onClick = { onEditClick(entry) }) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = strings.editEntryTitle,
                                tint = SlateTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(onClick = { onDeleteClick(entry) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = strings.delete,
                                tint = RosePrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                if (idx < entries.lastIndex) {
                    HorizontalDivider(color = SlateSurfaceAlt, thickness = 1.dp)
                }
            }
        }
    }
}
