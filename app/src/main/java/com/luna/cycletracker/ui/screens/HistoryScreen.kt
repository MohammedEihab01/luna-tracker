package com.luna.cycletracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luna.cycletracker.domain.CyclePredictor
import com.luna.cycletracker.model.AppMode
import com.luna.cycletracker.model.PeriodEntry
import com.luna.cycletracker.ui.MainUiState
import com.luna.cycletracker.ui.theme.PaperCard
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
private val entryDateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    state: MainUiState,
    onEditEntry: (PeriodEntry) -> Unit,
    onAddEntryForDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val isPartnerMode = state.appMode == AppMode.PARTNER_VIEW_ONLY
    val canViewDetails = !isPartnerMode || state.partnerShowDetails
    val today = remember { LocalDate.now() }

    var visibleMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var readOnlyEntryDialog by remember { mutableStateOf<PeriodEntry?>(null) }

    val markers = remember(visibleMonth, state.periods, state.prediction, today) {
        CyclePredictor.getMonthDayMarkers(visibleMonth, state.periods, state.prediction, today)
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            // Interactive Monthly Calendar Card
            item {
                PaperCard(contentPadding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { visibleMonth = visibleMonth.minusMonths(1) }) {
                            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month")
                        }
                        Text(
                            text = visibleMonth.format(monthFormatter),
                            style = MaterialTheme.typography.titleLarge
                        )
                        IconButton(onClick = { visibleMonth = visibleMonth.plusMonths(1) }) {
                            Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month")
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // Day-of-week headers (Sun..Sat)
                    val weekDays = listOf("S", "M", "T", "W", "T", "F", "S")
                    Row(modifier = Modifier.fillMaxWidth()) {
                        weekDays.forEach { d ->
                            Text(
                                text = d,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    val firstOfMonth = visibleMonth.atDay(1)
                    val leadingEmpty = firstOfMonth.dayOfWeek.value % 7 // Sunday = 0
                    val totalDays = visibleMonth.lengthOfMonth()
                    val totalCells = ((leadingEmpty + totalDays + 6) / 7) * 7

                    for (row in 0 until totalCells / 7) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            for (col in 0 until 7) {
                                val cellIndex = row * 7 + col
                                val dayNum = cellIndex - leadingEmpty + 1
                                if (dayNum in 1..totalDays) {
                                    val date = visibleMonth.atDay(dayNum)
                                    val marker = markers[date] ?: CyclePredictor.DayMarker.NONE
                                    val isToday = date == today

                                    CalendarDayCell(
                                        day = dayNum,
                                        marker = marker,
                                        isToday = isToday,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            val matching = state.periods.firstOrNull { entry ->
                                                val end = entry.endDate ?: if (entry.isOngoing) today else entry.startDate
                                                !date.isBefore(entry.startDate) && !date.isAfter(end)
                                            }
                                            if (matching != null) {
                                                if (isPartnerMode) readOnlyEntryDialog = matching
                                                else onEditEntry(matching)
                                            } else if (!isPartnerMode && !date.isAfter(today)) {
                                                onAddEntryForDate(date)
                                            }
                                        }
                                    )
                                } else {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }

                    Spacer(Modifier.height(10.dp))

                    // Legend
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendDot("Logged", MaterialTheme.colorScheme.primary)
                        LegendDot("Predicted", MaterialTheme.colorScheme.primaryContainer, border = true)
                        LegendDot("Est. Ovulatory", MaterialTheme.colorScheme.tertiary)
                    }
                }
            }

            // Stats Card
            item {
                PaperCard(contentPadding = 16.dp) {
                    Text(
                        text = "Cycle Summary",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatChip(
                            label = "Avg Cycle",
                            value = state.stats.averageCycleLength?.let { "%.1fd".format(it) } ?: "—",
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = "Avg Period",
                            value = state.stats.averagePeriodDuration?.let { "%.1fd".format(it) } ?: "—",
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = "Variation",
                            value = state.stats.cycleStdDev?.let { "±%.1fd".format(it) } ?: "—",
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = "Logged",
                            value = "${state.stats.totalPeriodsLogged}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // History Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Period History",
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (isPartnerMode) {
                        Text(
                            text = "View only",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FilledTonalButton(
                            onClick = { onAddEntryForDate(today) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Add Past", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            if (state.periods.isEmpty()) {
                item {
                    PaperCard(contentPadding = 20.dp) {
                        Text(
                            text = if (isPartnerMode) {
                                "No logged periods available yet."
                            } else {
                                "No historical periods yet. Tap the + button to add your past cycles."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(state.periods, key = { it.id }) { entry ->
                    PaperCard(
                        contentPadding = 16.dp,
                        onClick = {
                            if (isPartnerMode) readOnlyEntryDialog = entry
                            else onEditEntry(entry)
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val rangeText = if (entry.isOngoing) {
                                    "${entry.startDate.format(entryDateFormatter)} – Ongoing"
                                } else if (entry.endDate != null && entry.endDate != entry.startDate) {
                                    "${entry.startDate.format(entryDateFormatter)} – ${entry.endDate.format(entryDateFormatter)}"
                                } else {
                                    entry.startDate.format(entryDateFormatter)
                                }
                                Text(
                                    text = rangeText,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "${entry.durationDays(today)} day${if (entry.durationDays(today) == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (canViewDetails) {
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "${entry.flow.label} flow",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                entry.symptoms.forEach { sym ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = sym.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            if (entry.notes.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = entry.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    readOnlyEntryDialog?.let { entry ->
        AlertDialog(
            onDismissRequest = { readOnlyEntryDialog = null },
            title = { Text("Period Entry (View Only)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Start: ${entry.startDate.format(entryDateFormatter)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = if (entry.isOngoing) "End: Ongoing"
                        else "End: ${(entry.endDate ?: entry.startDate).format(entryDateFormatter)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (canViewDetails) {
                        Text("Flow: ${entry.flow.label}", style = MaterialTheme.typography.bodyMedium)
                        if (entry.symptoms.isNotEmpty()) {
                            Text(
                                "Symptoms: ${entry.symptoms.joinToString(", ") { it.label }}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (entry.notes.isNotBlank()) {
                            Text("Notes: ${entry.notes}", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Text(
                            "Flow, symptoms, and notes are kept private by the cycle owner.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { readOnlyEntryDialog = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun CalendarDayCell(
    day: Int,
    marker: CyclePredictor.DayMarker,
    isToday: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor = when (marker) {
        CyclePredictor.DayMarker.LOGGED_PERIOD -> MaterialTheme.colorScheme.primary
        CyclePredictor.DayMarker.PREDICTED_PERIOD -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = when (marker) {
        CyclePredictor.DayMarker.LOGGED_PERIOD -> MaterialTheme.colorScheme.onPrimary
        CyclePredictor.DayMarker.PREDICTED_PERIOD -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderMod = when {
        isToday -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
        marker == CyclePredictor.DayMarker.PREDICTED_PERIOD ->
            Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), CircleShape)
        else -> Modifier
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(CircleShape)
            .background(bgColor)
            .then(borderMod)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = day.toString(),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isToday || marker == CyclePredictor.DayMarker.LOGGED_PERIOD) {
                    FontWeight.SemiBold
                } else FontWeight.Normal,
                color = textColor
            )
            if (marker == CyclePredictor.DayMarker.OVULATORY_WINDOW) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary)
                )
            }
        }
    }
}

@Composable
private fun LegendDot(
    label: String,
    color: androidx.compose.ui.graphics.Color,
    border: Boolean = false
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
                .then(
                    if (border) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    else Modifier
                )
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
