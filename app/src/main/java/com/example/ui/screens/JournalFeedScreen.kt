package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firebase.UiState
import com.example.data.model.JournalEntry
import com.example.data.model.JournalMood
import com.example.ui.components.JournalEntryCard
import com.example.ui.components.StreakCalendarRibbon
import com.example.ui.components.UserAvatarButton
import com.example.ui.components.moodIcon
import com.example.ui.components.obsidianAmbientGlow
import com.example.ui.viewmodel.JournalStats
import com.example.util.DateUtils

@Composable
fun JournalFeedScreen(
    entriesState: UiState<List<JournalEntry>>,
    stats: JournalStats,
    displayName: String,
    photoUrl: String?,
    searchQuery: String,
    selectedMood: JournalMood?,
    bookmarkedOnly: Boolean,
    selectedDayFilter: String?,
    aiReflectionEnabled: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onMoodFilterSelect: (JournalMood?) -> Unit,
    onBookmarkFilterToggle: () -> Unit,
    onDayFilterToggle: (String) -> Unit,
    onClearAllFilters: () -> Unit,
    onEntryClick: (JournalEntry) -> Unit,
    onBookmarkToggle: (JournalEntry) -> Unit,
    onCreateNewEntry: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenAiReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val firstName = displayName.trim().split(" ").firstOrNull()?.takeIf { it.isNotBlank() }
    val hasActiveFilter = searchQuery.isNotBlank() ||
        selectedMood != null ||
        bookmarkedOnly ||
        selectedDayFilter != null

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .obsidianAmbientGlow(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isExpanded = maxWidth >= 840.dp
        val isMedium = maxWidth >= 600.dp
        val horizontalPadding = when {
            isExpanded -> 32.dp
            isMedium -> 24.dp
            else -> 16.dp
        }
        val columns = if (isExpanded) 2 else 1

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 16.dp,
                bottom = 112.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1280.dp)
                .testTag("journal_feed_grid")
        ) {
            item(span = { GridItemSpan(columns) }) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = DateUtils.formatLongDate(DateUtils.todayKey()),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val greetingText = stringResource(DateUtils.greetingResForHour())
                            val headerGreeting = if (firstName != null) {
                                stringResource(R.string.greeting_format, greetingText, firstName)
                            } else {
                                greetingText
                            }
                            Text(
                                text = headerGreeting,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        UserAvatarButton(
                            displayName = displayName,
                            photoUrl = photoUrl,
                            onClick = onOpenProfile
                        )
                    }

                    // Elevated Search Capsule
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.search_entries_placeholder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("journal_search_input")
                                )
                            }
                            AnimatedVisibility(visible = searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clear_search_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.cd_clear_search),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Streak & 7-Day Calendar Ribbon
                    StreakCalendarRibbon(
                        currentStreak = stats.currentStreak,
                        totalEntries = stats.totalEntries,
                        activeDateKeys = stats.activeDateKeys,
                        selectedDayFilter = selectedDayFilter,
                        onDayClick = onDayFilterToggle
                    )

                    if (aiReflectionEnabled && stats.totalEntries > 0) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(onClick = onOpenAiReview)
                                .testTag("feed_ai_review_shortcut")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.ai_review_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.ai_review_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Mood & Bookmark Filter Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val allSelected = selectedMood == null && !bookmarkedOnly
                        FilterCapsuleChip(
                            label = stringResource(R.string.filter_all),
                            selected = allSelected,
                            useTertiary = false,
                            leadingIcon = null,
                            onClick = {
                                onMoodFilterSelect(null)
                                if (bookmarkedOnly) onBookmarkFilterToggle()
                            },
                            testTag = "filter_chip_all"
                        )

                        FilterCapsuleChip(
                            label = stringResource(R.string.filter_bookmarked),
                            selected = bookmarkedOnly,
                            useTertiary = true,
                            leadingIcon = if (bookmarkedOnly) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            onClick = onBookmarkFilterToggle,
                            testTag = "filter_chip_bookmarked"
                        )

                        JournalMood.entries.forEach { mood ->
                            FilterCapsuleChip(
                                label = stringResource(mood.labelRes),
                                selected = selectedMood == mood,
                                useTertiary = mood.usesTertiaryHighlight,
                                leadingIcon = if (selectedMood == mood) Icons.Filled.Check else moodIcon(mood),
                                onClick = { onMoodFilterSelect(mood) },
                                testTag = "filter_chip_${mood.name.lowercase()}"
                            )
                        }
                    }
                }
            }

            when (entriesState) {
                is UiState.Loading -> {
                    item(span = { GridItemSpan(columns) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 64.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                is UiState.Error -> {
                    item(span = { GridItemSpan(columns) }) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.sync_error_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = entriesState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                is UiState.Success -> {
                    if (entriesState.data.isEmpty()) {
                        item(span = { GridItemSpan(columns) }) {
                            EmptyJournalStateCard(
                                isFiltered = hasActiveFilter,
                                onClearFilters = onClearAllFilters,
                                onCreateNewEntry = onCreateNewEntry
                            )
                        }
                    } else {
                        items(
                            items = entriesState.data,
                            key = { it.id }
                        ) { entry ->
                            JournalEntryCard(
                                entry = entry,
                                onClick = { onEntryClick(entry) },
                                onBookmarkToggle = { onBookmarkToggle(entry) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterCapsuleChip(
    label: String,
    selected: Boolean,
    useTertiary: Boolean,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector?,
    onClick: () -> Unit,
    testTag: String
) {
    val bgColor = when {
        selected && useTertiary -> MaterialTheme.colorScheme.tertiaryContainer
        selected -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val fgColor = when {
        selected && useTertiary -> MaterialTheme.colorScheme.onTertiaryContainer
        selected -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

    Surface(
        shape = CircleShape,
        color = bgColor,
        border = border,
        modifier = Modifier
            .height(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = fgColor
            )
        }
    }
}

@Composable
private fun EmptyJournalStateCard(
    isFiltered: Boolean,
    onClearFilters: () -> Unit,
    onCreateNewEntry: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!isFiltered) {
                Image(
                    painter = painterResource(id = R.drawable.img_night_sanctuary),
                    contentDescription = stringResource(R.string.cd_sanctuary_illustration),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(18.dp))
                )
            }

            Text(
                text = if (isFiltered) {
                    stringResource(R.string.empty_filtered_title)
                } else {
                    stringResource(R.string.empty_journal_title)
                },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (isFiltered) {
                    stringResource(R.string.empty_filtered_subtitle)
                } else {
                    stringResource(R.string.empty_journal_subtitle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (isFiltered) {
                OutlinedButton(
                    onClick = onClearFilters,
                    shape = CircleShape,
                    modifier = Modifier.testTag("clear_all_filters_button")
                ) {
                    Text(stringResource(R.string.action_clear_filters))
                }
            } else {
                Button(
                    onClick = onCreateNewEntry,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("empty_start_writing_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EditNote,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_start_writing))
                }
            }
        }
    }
}
