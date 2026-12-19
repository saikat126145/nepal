package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.LedgerEntry
import com.example.export.ExportFormat
import com.example.ui.components.EditEntryDialog
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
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
import com.example.ui.viewmodel.IndRangeTab
import com.example.ui.viewmodel.IndViewTab
import com.example.ui.viewmodel.KhataUiState
import com.example.util.DateUtil
import com.example.util.KhataStrings
import com.example.util.MoneyUtil
import java.util.Locale

@Composable
fun IndividualReportScreen(
    state: KhataUiState,
    onClose: () -> Unit,
    onSetViewTab: (IndViewTab) -> Unit,
    onSetRangeTab: (IndRangeTab) -> Unit,
    onExportIndividual: (ExportFormat) -> Unit,
    onExportIndividualYearly: (Int, ExportFormat) -> Unit,
    onUpdateEntry: (LedgerEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
) {
    BackHandler(onBack = onClose)

    val s = state.strings
    val personName = state.individualName ?: ""
    val allPersonEntries = remember(state.entries, personName) {
        state.entries.filter { it.name == personName }
    }
    val initialYear = remember(personName, allPersonEntries) {
        allPersonEntries.mapNotNull { it.date.take(4).toIntOrNull() }.maxOrNull() ?: DateUtil.currentYear()
    }
    var selectedYear by remember(personName) { mutableIntStateOf(initialYear) }

    val isYearly = state.indRangeTab == IndRangeTab.YEARLY
    val entries = remember(state.filteredIndividualEntries, allPersonEntries, isYearly, selectedYear) {
        if (isYearly) {
            val prefix = "$selectedYear-"
            allPersonEntries.filter { it.date.startsWith(prefix) }
        } else {
            state.filteredIndividualEntries
        }
    }
    val totalInc = remember(entries) { entries.filter { it.type == "income" }.sumOf { it.amount } }
    val totalExp = remember(entries) { entries.filter { it.type == "expense" }.sumOf { it.amount } }
    val balance = totalInc - totalExp

    var editingEntry by remember { mutableStateOf<LedgerEntry?>(null) }
    var deletingEntry by remember { mutableStateOf<LedgerEntry?>(null) }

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
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("ind_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = s.cancel,
                                tint = Color.White,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = personName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = AmberGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = s.personalLedgerSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IndExportChip("Excel", EmeraldPrimary) {
                            if (isYearly) onExportIndividualYearly(selectedYear, ExportFormat.EXCEL)
                            else onExportIndividual(ExportFormat.EXCEL)
                        }
                        IndExportChip("PDF", RosePrimary) {
                            if (isYearly) onExportIndividualYearly(selectedYear, ExportFormat.PDF)
                            else onExportIndividual(ExportFormat.PDF)
                        }
                        IndExportChip("JPG", BluePrimary) {
                            if (isYearly) onExportIndividualYearly(selectedYear, ExportFormat.JPG)
                            else onExportIndividual(ExportFormat.JPG)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 680.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 980.dp)
                    .align(Alignment.TopCenter),
            ) {
                // Summary & Tabs Header Card
                Surface(
                    color = Color.White,
                    border = BorderStroke(1.dp, SlateBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SummaryCardsRow(
                            strings = s,
                            totalIncome = totalInc,
                            totalExpense = totalExp,
                            balance = balance,
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!isYearly) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = SlateBackground,
                                ) {
                                    Row(modifier = Modifier.padding(3.dp)) {
                                        IndSegmentChip(s.tabAll, state.indViewTab == IndViewTab.ALL) {
                                            onSetViewTab(IndViewTab.ALL)
                                        }
                                        IndSegmentChip(s.tabIncome, state.indViewTab == IndViewTab.INCOME) {
                                            onSetViewTab(IndViewTab.INCOME)
                                        }
                                        IndSegmentChip(s.tabExpense, state.indViewTab == IndViewTab.EXPENSE) {
                                            onSetViewTab(IndViewTab.EXPENSE)
                                        }
                                        IndSegmentChip(s.tabTLedger, state.indViewTab == IndViewTab.T_LEDGER) {
                                            onSetViewTab(IndViewTab.T_LEDGER)
                                        }
                                    }
                                }

                                Spacer(Modifier.width(8.dp))
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SlateBackground,
                            ) {
                                Row(modifier = Modifier.padding(3.dp)) {
                                    IndSegmentChip(s.rangeAll, state.indRangeTab == IndRangeTab.ALL) {
                                        onSetRangeTab(IndRangeTab.ALL)
                                    }
                                    IndSegmentChip(s.rangeToday, state.indRangeTab == IndRangeTab.TODAY) {
                                        onSetRangeTab(IndRangeTab.TODAY)
                                    }
                                    IndSegmentChip(s.rangeMonth, state.indRangeTab == IndRangeTab.MONTH) {
                                        onSetRangeTab(IndRangeTab.MONTH)
                                    }
                                    IndSegmentChip(s.yearlyHisabButton, state.indRangeTab == IndRangeTab.YEARLY) {
                                        onSetRangeTab(IndRangeTab.YEARLY)
                                    }
                                }
                            }
                        }
                    }
                }

                // Body
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isYearly) {
                        item(key = "ind_yearly_breakdown") {
                            IndividualYearlyBreakdownCard(
                                year = selectedYear,
                                entriesForYear = entries,
                                strings = s,
                                onPrevYear = { selectedYear -= 1 },
                                onNextYear = { selectedYear += 1 },
                                onExport = { fmt -> onExportIndividualYearly(selectedYear, fmt) },
                            )
                        }
                    } else if (state.indViewTab == IndViewTab.T_LEDGER) {
                        val incs = entries.filter { it.type == "income" }
                        val exps = entries.filter { it.type == "expense" }
                        if (isWide) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, SlateBorder),
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        IndTSide(
                                            title = s.tabIncome,
                                            sum = totalInc,
                                            isIncome = true,
                                            entries = incs,
                                            strings = s,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Box(modifier = Modifier.width(1.dp).background(SlateBorder))
                                        IndTSide(
                                            title = s.tabExpense,
                                            sum = totalExp,
                                            isIncome = false,
                                            entries = exps,
                                            strings = s,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        } else {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, SlateBorder),
                                ) {
                                    IndTSide(
                                        title = s.tabIncome,
                                        sum = totalInc,
                                        isIncome = true,
                                        entries = incs,
                                        strings = s,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, SlateBorder),
                                ) {
                                    IndTSide(
                                        title = s.tabExpense,
                                        sum = totalExp,
                                        isIncome = false,
                                        entries = exps,
                                        strings = s,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    } else {
                        val list = entries.filter {
                            when (state.indViewTab) {
                                IndViewTab.INCOME -> it.type == "income"
                                IndViewTab.EXPENSE -> it.type == "expense"
                                else -> true
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, SlateBorder),
                            ) {
                                if (list.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(32.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(s.noEntries, color = SlateTextMuted)
                                    }
                                } else {
                                    val showNote = list.any { it.note.isNotBlank() }
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(SlateSurfaceAlt)
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(s.colDate, style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary, modifier = Modifier.weight(1.1f))
                                            Text(s.colType, style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary, modifier = Modifier.weight(0.75f))
                                            if (showNote) {
                                                Text(s.colNote, style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary, modifier = Modifier.weight(1f))
                                            }
                                            Text(s.colAmount, style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                                            Spacer(Modifier.width(88.dp))
                                        }
                                        HorizontalDivider(color = SlateBorder)
                                        list.forEachIndexed { idx, entry ->
                                            val isInc = entry.type == "income"
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = DateUtil.formatDateDisplay(entry.date, s.langCode),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = SlateTextPrimary,
                                                    modifier = Modifier.weight(1.1f),
                                                )
                                                Box(modifier = Modifier.weight(0.75f)) {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = if (isInc) EmeraldSurface else RoseSurface,
                                                    ) {
                                                        Text(
                                                            text = if (isInc) s.typeIncomeTag else s.typeExpenseTag,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (isInc) EmeraldDark else RoseDark,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                }
                                                if (showNote) {
                                                    Text(
                                                        text = entry.note,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = SlateTextSecondary,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                                                    )
                                                }
                                                Text(
                                                    text = MoneyUtil.formatMoney(entry.amount),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (isInc) EmeraldPrimary else RosePrimary,
                                                    textAlign = TextAlign.End,
                                                    modifier = Modifier.weight(0.9f),
                                                )
                                                Row {
                                                    IconButton(onClick = { editingEntry = entry }) {
                                                        Icon(Icons.Default.Edit, contentDescription = s.editEntryTitle, tint = SlateTextSecondary, modifier = Modifier.size(18.dp))
                                                    }
                                                    IconButton(onClick = { deletingEntry = entry }) {
                                                        Icon(Icons.Default.Delete, contentDescription = s.delete, tint = RosePrimary, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                            if (idx < list.lastIndex) {
                                                HorizontalDivider(color = SlateSurfaceAlt)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IndExportChip(
    label: String,
    bgColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
    }
}

@Composable
private fun IndSegmentChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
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
private fun IndividualYearlyBreakdownCard(
    year: Int,
    entriesForYear: List<LedgerEntry>,
    strings: KhataStrings,
    onPrevYear: () -> Unit,
    onNextYear: () -> Unit,
    onExport: (ExportFormat) -> Unit,
) {
    val yearLabel = DateUtil.formatYear(year, strings.langCode)
    val monthsData = remember(year, entriesForYear) {
        (1..12).map { m ->
            val ym = String.format(Locale.US, "%04d-%02d", year, m)
            val list = entriesForYear.filter { it.date.startsWith(ym) }
            val inc = list.filter { it.type == "income" }.sumOf { it.amount }
            val exp = list.filter { it.type == "expense" }.sumOf { it.amount }
            Triple(ym, list.size, inc to exp)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Clean light-theme Year switcher + direct Yearly Export chips
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPrevYear,
                        modifier = Modifier.testTag("ind_yearly_prev_year"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous year",
                            tint = RoyalNavy,
                        )
                    }
                    Text(
                        text = "${strings.yearlyHisabTitle} $yearLabel",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = RoyalNavy,
                        maxLines = 1,
                    )
                    IconButton(
                        onClick = onNextYear,
                        modifier = Modifier.testTag("ind_yearly_next_year"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next year",
                            tint = RoyalNavy,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IndExportChip("Excel", EmeraldPrimary) { onExport(ExportFormat.EXCEL) }
                    IndExportChip("PDF", RosePrimary) { onExport(ExportFormat.PDF) }
                    IndExportChip("JPG", BluePrimary) { onExport(ExportFormat.JPG) }
                }
            }
        }

        // Sequential January → December month-by-month breakdown (light theme, zero black padding)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SlateSurfaceAlt)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings.colMonth,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = SlateTextSecondary,
                        maxLines = 1,
                        modifier = Modifier.weight(1.25f),
                    )
                    Text(
                        text = strings.typeIncomeTag,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = EmeraldDark,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(0.9f),
                    )
                    Text(
                        text = strings.typeExpenseTag,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = RoseDark,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(0.9f),
                    )
                    Text(
                        text = strings.balance,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = BluePrimary,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(0.95f),
                    )
                }
                HorizontalDivider(color = SlateBorder)

                monthsData.forEachIndexed { idx, (ym, count, totals) ->
                    val inc = totals.first
                    val exp = totals.second
                    val bal = inc - exp
                    val monthYearLabel = DateUtil.formatMonthDisplay(ym, strings.langCode, full = true)
                    val countLabel = if (strings.langCode == "en") {
                        "$count ${strings.entriesCountSuffix}"
                    } else {
                        "${DateUtil.toBengaliDigits(count.toString())} ${strings.entriesCountSuffix}"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (idx % 2 == 0) Color.White else SlateSurfaceAlt)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("ind_yearly_month_row_$ym"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1.25f)) {
                            Text(
                                text = monthYearLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (count > 0) RoyalNavy else SlateTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = countLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextMuted,
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = MoneyUtil.formatMoney(inc),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (inc > 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (inc > 0) EmeraldPrimary else SlateTextMuted,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.weight(0.9f),
                        )
                        Text(
                            text = MoneyUtil.formatMoney(exp),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (exp > 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (exp > 0) RosePrimary else SlateTextMuted,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.weight(0.9f),
                        )
                        Text(
                            text = MoneyUtil.formatMoney(bal),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (count > 0) FontWeight.ExtraBold else FontWeight.Normal,
                            color = when {
                                count == 0 -> SlateTextMuted
                                bal < 0 -> RoseDark
                                else -> BluePrimary
                            },
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.weight(0.95f),
                        )
                    }
                    if (idx < monthsData.lastIndex) {
                        HorizontalDivider(color = SlateBorder.copy(alpha = 0.7f))
                    }
                }
            }
        }
    }
}

@Composable
private fun IndTSide(
    title: String,
    sum: Double,
    isIncome: Boolean,
    entries: List<LedgerEntry>,
    strings: KhataStrings,
    modifier: Modifier = Modifier,
) {
    val hdrBg = if (isIncome) EmeraldPrimary else RosePrimary
    val amtClr = if (isIncome) EmeraldPrimary else RosePrimary
    val showNote = entries.any { it.note.isNotBlank() }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(hdrBg)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = Color.White)
            Text(MoneyUtil.formatMoney(sum), style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(strings.noEntries, style = MaterialTheme.typography.bodySmall, color = SlateTextMuted)
            }
        } else {
            entries.forEachIndexed { idx, entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = DateUtil.formatDateDisplay(entry.date, strings.langCode),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (showNote) {
                        Text(
                            text = entry.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1.1f).padding(horizontal = 4.dp),
                        )
                    }
                    Text(
                        text = MoneyUtil.formatMoney(entry.amount),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = amtClr,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.9f),
                    )
                }
                if (idx < entries.lastIndex) {
                    HorizontalDivider(color = SlateSurfaceAlt)
                }
            }
        }
    }
}
