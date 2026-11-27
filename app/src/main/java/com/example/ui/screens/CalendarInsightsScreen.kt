package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.AiReviewScope
import com.example.ai.AiUiState
import com.example.ai.JournalAiReview
import com.example.data.firebase.UiState
import com.example.data.model.JournalEntry
import com.example.data.model.JournalMood
import com.example.ui.components.AiJournalReviewCard
import com.example.ui.components.JournalEntryCard
import com.example.ui.components.obsidianAmbientGlow
import com.example.ui.viewmodel.JournalStats
import com.example.util.DateUtils
import java.util.Calendar

@Composable
fun CalendarInsightsScreen(
    entriesState: UiState<List<JournalEntry>>,
    stats: JournalStats,
    displayedMonth: Pair<Int, Int>,
    selectedDateKey: String,
    aiReflectionEnabled: Boolean,
    aiReviewScope: AiReviewScope,
    aiReviewState: AiUiState<JournalAiReview>,
    onSelectAiScope: (AiReviewScope) -> Unit,
    onGenerateAiReview: () -> Unit,
    onShiftMonth: (Int) -> Unit,
    onSelectDate: (String) -> Unit,
    onEntryClick: (JournalEntry) -> Unit,
    onBookmarkToggle: (JournalEntry) -> Unit,
    onWriteForDate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val allEntries = (entriesState as? UiState.Success)?.data ?: emptyList()
    val dayEntries = allEntries.filter { it.entryDateKey == selectedDateKey }
    val entriesInAiScopeCount = if (aiReviewScope.daysBack == null) {
        allEntries.size
    } else {
        val cutoffCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -(aiReviewScope.daysBack - 1))
        }
        val cutoffKey = DateUtils.dateKeyFromCalendar(
            cutoffCal.get(Calendar.YEAR),
            cutoffCal.get(Calendar.MONTH),
            cutoffCal.get(Calendar.DAY_OF_MONTH)
        )
        allEntries.count { it.entryDateKey >= cutoffKey }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .obsidianAmbientGlow(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isExpanded = maxWidth >= 840.dp
        val horizontalPadding = if (isExpanded) 32.dp else 16.dp

        if (isExpanded) {
            // Canonical List-Detail split on Expanded screens
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1280.dp)
                    .padding(horizontal = horizontalPadding, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        CalendarHeader()
                    }
                    item {
                        MonthCalendarCard(
                            displayedMonth = displayedMonth,
                            selectedDateKey = selectedDateKey,
                            activeDateKeys = stats.activeDateKeys,
                            onShiftMonth = onShiftMonth,
                            onSelectDate = onSelectDate
                        )
                    }
                    item {
                        InsightsSummaryCard(stats = stats)
                    }
                    if (aiReflectionEnabled) {
                        item {
                            AiJournalReviewCard(
                                selectedScope = aiReviewScope,
                                entriesInScopeCount = entriesInAiScopeCount,
                                reviewState = aiReviewState,
                                onSelectScope = onSelectAiScope,
                                onGenerateReview = onGenerateAiReview
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SelectedDayHeader(
                            selectedDateKey = selectedDateKey,
                            entryCount = dayEntries.size,
                            onWriteForDate = { onWriteForDate(selectedDateKey) }
                        )
                    }
                    if (dayEntries.isEmpty()) {
                        item {
                            EmptyDayCard(
                                selectedDateKey = selectedDateKey,
                                onWriteForDate = { onWriteForDate(selectedDateKey) }
                            )
                        }
                    } else {
                        items(dayEntries, key = { it.id }) { entry ->
                            JournalEntryCard(
                                entry = entry,
                                onClick = { onEntryClick(entry) },
                                onBookmarkToggle = { onBookmarkToggle(entry) }
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = 16.dp,
                    bottom = 112.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item { CalendarHeader() }
                item {
                    MonthCalendarCard(
                        displayedMonth = displayedMonth,
                        selectedDateKey = selectedDateKey,
                        activeDateKeys = stats.activeDateKeys,
                        onShiftMonth = onShiftMonth,
                        onSelectDate = onSelectDate
                    )
                }
                item {
                    SelectedDayHeader(
                        selectedDateKey = selectedDateKey,
                        entryCount = dayEntries.size,
                        onWriteForDate = { onWriteForDate(selectedDateKey) }
                    )
                }
                if (dayEntries.isEmpty()) {
                    item {
                        EmptyDayCard(
                            selectedDateKey = selectedDateKey,
                            onWriteForDate = { onWriteForDate(selectedDateKey) }
                        )
                    }
                } else {
                    items(dayEntries, key = { it.id }) { entry ->
                        JournalEntryCard(
                            entry = entry,
                            onClick = { onEntryClick(entry) },
                            onBookmarkToggle = { onBookmarkToggle(entry) }
                        )
                    }
                }
                item {
                    InsightsSummaryCard(stats = stats)
                }
                if (aiReflectionEnabled) {
                    item {
                        AiJournalReviewCard(
                            selectedScope = aiReviewScope,
                            entriesInScopeCount = entriesInAiScopeCount,
                            reviewState = aiReviewState,
                            onSelectScope = onSelectAiScope,
                            onGenerateReview = onGenerateAiReview
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarHeader() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.calendar_eyebrow),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(R.string.calendar_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MonthCalendarCard(
    displayedMonth: Pair<Int, Int>,
    selectedDateKey: String,
    activeDateKeys: Set<String>,
    onShiftMonth: (Int) -> Unit,
    onSelectDate: (String) -> Unit
) {
    val (year, month) = displayedMonth
    val cells = DateUtils.monthGridCells(year, month)
    val today = DateUtils.todayKey()
    val weekdayHeaders = listOf(
        stringResource(R.string.weekday_sun),
        stringResource(R.string.weekday_mon),
        stringResource(R.string.weekday_tue),
        stringResource(R.string.weekday_wed),
        stringResource(R.string.weekday_thu),
        stringResource(R.string.weekday_fri),
        stringResource(R.string.weekday_sat)
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = DateUtils.formatMonthYear(year, month),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { onShiftMonth(-1) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("calendar_prev_month")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.cd_previous_month),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { onShiftMonth(1) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("calendar_next_month")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.cd_next_month),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayHeaders.forEach { day ->
                    Text(
                        text = day,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            cells.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    week.forEach { cell ->
                        if (cell.dayOfMonth == null || cell.dateKey == null) {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                            )
                        } else {
                            val hasEntry = activeDateKeys.contains(cell.dateKey)
                            val isSelected = selectedDateKey == cell.dateKey
                            val isToday = today == cell.dateKey

                            val bgColor = when {
                                isSelected -> MaterialTheme.colorScheme.tertiary
                                hasEntry -> MaterialTheme.colorScheme.primary
                                isToday -> MaterialTheme.colorScheme.surfaceContainerHighest
                                else -> Color.Transparent
                            }
                            val textColor = when {
                                isSelected -> MaterialTheme.colorScheme.onTertiary
                                hasEntry -> MaterialTheme.colorScheme.onPrimary
                                isToday -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(CircleShape)
                                    .clickable { onSelectDate(cell.dateKey) }
                                    .testTag("calendar_day_${cell.dateKey}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .then(
                                            if (hasEntry && !isSelected) {
                                                Modifier.drawBehind {
                                                    drawCircle(
                                                        brush = Brush.radialGradient(
                                                            colors = listOf(
                                                                bgColor.copy(alpha = 0.45f),
                                                                Color.Transparent
                                                            )
                                                        ),
                                                        radius = size.minDimension * 0.72f
                                                    )
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clip(CircleShape)
                                        .background(bgColor)
                                ) {
                                    Text(
                                        text = cell.dayOfMonth.toString(),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (hasEntry || isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal,
                                        color = textColor
                                    )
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
private fun SelectedDayHeader(
    selectedDateKey: String,
    entryCount: Int,
    onWriteForDate: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = DateUtils.formatLongDate(selectedDateKey),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (entryCount == 1) {
                    stringResource(R.string.calendar_entries_one)
                } else {
                    stringResource(R.string.calendar_entries_many, entryCount)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedButton(
            onClick = onWriteForDate,
            shape = CircleShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.testTag("calendar_write_for_date_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.EditNote,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(stringResource(R.string.action_write))
        }
    }
}

@Composable
private fun EmptyDayCard(
    selectedDateKey: String,
    onWriteForDate: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.empty_day_title, DateUtils.formatShortDate(selectedDateKey)),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.empty_day_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InsightsSummaryCard(stats: JournalStats) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.insights_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricTile(
                    value = stringResource(R.string.streak_days_short, stats.currentStreak),
                    label = stringResource(R.string.metric_current_streak),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    value = stringResource(R.string.streak_days_short, stats.longestStreak),
                    label = stringResource(R.string.metric_best_streak),
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    value = stats.totalWords.toString(),
                    label = stringResource(R.string.metric_total_words),
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }

            if (stats.totalEntries > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    JournalMood.entries.forEach { mood ->
                        val count = stats.moodCounts[mood] ?: 0
                        val fraction = count.toFloat() / stats.totalEntries.toFloat()
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(mood.labelRes),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { fraction },
                                color = if (mood.usesTertiaryHighlight) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
