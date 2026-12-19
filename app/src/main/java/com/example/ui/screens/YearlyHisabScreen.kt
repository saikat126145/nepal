package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.export.ExportFormat
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BlueBorder
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSurface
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
import com.example.ui.viewmodel.KhataUiState
import com.example.util.DateUtil
import com.example.util.KhataStrings
import com.example.util.MoneyUtil
import java.util.Locale

private data class YearSummary(
    val year: Int,
    val totalIncome: Double,
    val totalExpense: Double,
    val count: Int,
) {
    val balance: Double get() = totalIncome - totalExpense
}

private data class MonthSummary(
    val year: Int,
    val month: Int,
    val yearMonth: String,
    val totalIncome: Double,
    val totalExpense: Double,
    val count: Int,
) {
    val balance: Double get() = totalIncome - totalExpense
}

/**
 * Yearly Hisab (বাৎসরিক হিসাব) screen:
 * - Lists available years with totals for deposits (জমা), expenses (খরচ), and balance/due (বাকি).
 * - Tapping a year displays a clean sequential January → December breakdown (always showing the year beside every month).
 * - Tapping any month jumps directly into the main ledger filtered to that month.
 */
@Composable
fun YearlyHisabScreen(
    state: KhataUiState,
    onClose: () -> Unit,
    onJumpToMonth: (String) -> Unit,
    onExportYear: (Int, ExportFormat) -> Unit,
) {
    val s = state.strings
    var selectedYear by remember { mutableStateOf<Int?>(null) }

    BackHandler {
        if (selectedYear != null) selectedYear = null else onClose()
    }

    val yearSummaries = remember(state.entries) {
        val currentYr = DateUtil.currentYear()
        val grouped = state.entries.groupBy { entry ->
            entry.date.take(4).toIntOrNull() ?: currentYr
        }
        val years = (grouped.keys + currentYr).distinct().sortedDescending()
        years.map { yr ->
            val list = grouped[yr].orEmpty()
            YearSummary(
                year = yr,
                totalIncome = list.filter { it.type == "income" }.sumOf { it.amount },
                totalExpense = list.filter { it.type == "expense" }.sumOf { it.amount },
                count = list.size,
            )
        }
    }

    val activeYear = selectedYear
    val monthSummaries = remember(state.entries, activeYear) {
        if (activeYear == null) emptyList()
        else {
            (1..12).map { m ->
                val ym = String.format(Locale.US, "%04d-%02d", activeYear, m)
                val list = state.entries.filter { it.date.startsWith(ym) }
                MonthSummary(
                    year = activeYear,
                    month = m,
                    yearMonth = ym,
                    totalIncome = list.filter { it.type == "income" }.sumOf { it.amount },
                    totalExpense = list.filter { it.type == "expense" }.sumOf { it.amount },
                    count = list.size,
                )
            }
        }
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
                            onClick = {
                                if (selectedYear != null) selectedYear = null else onClose()
                            },
                            modifier = Modifier.testTag("yearly_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = s.cancel,
                                tint = Color.White,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeYear == null) {
                                    s.yearlyHisabTitle
                                } else {
                                    "${s.yearlyHisabTitle} ${DateUtil.formatYear(activeYear, s.langCode)}"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = AmberGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (activeYear == null) {
                                    s.yearlyHisabSubtitle
                                } else {
                                    "${DateUtil.formatYear(activeYear, s.langCode)} • ${s.monthBreakdownSuffix}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (activeYear != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            YearExportChip("Excel", EmeraldPrimary) { onExportYear(activeYear, ExportFormat.EXCEL) }
                            YearExportChip("PDF", RosePrimary) { onExportYear(activeYear, ExportFormat.PDF) }
                            YearExportChip("JPG", BluePrimary) { onExportYear(activeYear, ExportFormat.JPG) }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 860.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (activeYear == null) {
                    item {
                        Text(
                            text = s.selectYearHint,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = SlateTextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }

                    items(yearSummaries, key = { it.year }) { ys ->
                        YearOverviewCard(
                            summary = ys,
                            strings = s,
                            onClick = { selectedYear = ys.year },
                        )
                    }
                } else {
                    val activeSummary = yearSummaries.firstOrNull { it.year == activeYear }
                        ?: YearSummary(activeYear, 0.0, 0.0, 0)

                    item(key = "year_summary_header") {
                        SummaryCardsRow(
                            strings = s,
                            totalIncome = activeSummary.totalIncome,
                            totalExpense = activeSummary.totalExpense,
                            balance = activeSummary.balance,
                        )
                    }

                    // Sequential January → December month-by-month breakdown
                    item(key = "months_table_card") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, SlateBorder),
                            shadowElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(SlateSurfaceAlt)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = s.colMonth,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = SlateTextSecondary,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1.25f),
                                    )
                                    Text(
                                        text = s.typeIncomeTag,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = EmeraldDark,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        modifier = Modifier.weight(0.9f),
                                    )
                                    Text(
                                        text = s.typeExpenseTag,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = RoseDark,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        modifier = Modifier.weight(0.9f),
                                    )
                                    Text(
                                        text = s.balance,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = BluePrimary,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        modifier = Modifier.weight(0.95f),
                                    )
                                }
                                HorizontalDivider(color = SlateBorder)

                                monthSummaries.forEachIndexed { idx, ms ->
                                    val monthYearLabel = DateUtil.formatMonthDisplay(
                                        ym = ms.yearMonth,
                                        lang = s.langCode,
                                        full = true,
                                    )
                                    val countLabel = if (s.langCode == "en") {
                                        "${ms.count} ${s.entriesCountSuffix}"
                                    } else {
                                        "${DateUtil.toBengaliDigits(ms.count.toString())} ${s.entriesCountSuffix}"
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onJumpToMonth(ms.yearMonth) }
                                            .background(if (idx % 2 == 0) Color.White else SlateSurfaceAlt)
                                            .padding(horizontal = 12.dp, vertical = 12.dp)
                                            .testTag("yearly_month_row_${ms.yearMonth}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1.25f)) {
                                            Text(
                                                text = monthYearLabel,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (ms.count > 0) RoyalNavy else SlateTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = countLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SlateTextMuted,
                                            )
                                        }

                                        Text(
                                            text = MoneyUtil.formatMoney(ms.totalIncome),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (ms.totalIncome > 0) FontWeight.Bold else FontWeight.Normal,
                                            color = if (ms.totalIncome > 0) EmeraldPrimary else SlateTextMuted,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            modifier = Modifier.weight(0.9f),
                                        )
                                        Text(
                                            text = MoneyUtil.formatMoney(ms.totalExpense),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (ms.totalExpense > 0) FontWeight.Bold else FontWeight.Normal,
                                            color = if (ms.totalExpense > 0) RosePrimary else SlateTextMuted,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            modifier = Modifier.weight(0.9f),
                                        )
                                        Text(
                                            text = MoneyUtil.formatMoney(ms.balance),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (ms.count > 0) FontWeight.ExtraBold else FontWeight.Normal,
                                            color = when {
                                                ms.count == 0 -> SlateTextMuted
                                                ms.balance < 0 -> RoseDark
                                                else -> BluePrimary
                                            },
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            modifier = Modifier.weight(0.95f),
                                        )
                                    }

                                    if (idx < monthSummaries.lastIndex) {
                                        HorizontalDivider(color = SlateBorder.copy(alpha = 0.7f))
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(10.dp)) }
            }
        }
    }
}

@Composable
private fun YearOverviewCard(
    summary: YearSummary,
    strings: KhataStrings,
    onClick: () -> Unit,
) {
    val yearLabel = DateUtil.formatYear(summary.year, strings.langCode)
    val countText = if (strings.langCode == "en") {
        "${summary.count} ${strings.entriesCountSuffix}"
    } else {
        "${DateUtil.toBengaliDigits(summary.count.toString())} ${strings.entriesCountSuffix}"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("yearly_card_${summary.year}"),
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BlueSurface,
                        border = BorderStroke(1.dp, BlueBorder),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = BluePrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = yearLabel,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = RoyalNavy,
                        )
                        Text(
                            text = countText,
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = SlateTextSecondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniStatPill(
                    label = strings.typeIncomeTag,
                    value = MoneyUtil.formatMoney(summary.totalIncome),
                    bgColor = EmeraldSurface,
                    textColor = EmeraldDark,
                    modifier = Modifier.weight(1f),
                )
                MiniStatPill(
                    label = strings.typeExpenseTag,
                    value = MoneyUtil.formatMoney(summary.totalExpense),
                    bgColor = RoseSurface,
                    textColor = RoseDark,
                    modifier = Modifier.weight(1f),
                )
                MiniStatPill(
                    label = strings.balanceDue,
                    value = MoneyUtil.formatMoney(summary.balance),
                    bgColor = BlueSurface,
                    textColor = BluePrimary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MiniStatPill(
    label: String,
    value: String,
    bgColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun YearExportChip(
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
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
        }
    }
}
