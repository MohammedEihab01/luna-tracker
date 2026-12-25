package com.luna.cycletracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.luna.cycletracker.model.FlowIntensity
import com.luna.cycletracker.model.PeriodEntry
import com.luna.cycletracker.model.Symptom
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

private val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PeriodEditorSheet(
    initialEntry: PeriodEntry?,
    defaultStartDate: LocalDate = LocalDate.now(),
    onSave: (PeriodEntry) -> Unit,
    onDelete: ((PeriodEntry) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var startDate by remember { mutableStateOf(initialEntry?.startDate ?: defaultStartDate) }
    var isOngoing by remember { mutableStateOf(initialEntry?.isOngoing ?: false) }
    var endDate by remember {
        mutableStateOf(
            initialEntry?.endDate ?: (initialEntry?.startDate ?: defaultStartDate).plusDays(4)
        )
    }
    var flow by remember { mutableStateOf(initialEntry?.flow ?: FlowIntensity.MEDIUM) }
    var symptoms by remember { mutableStateOf(initialEntry?.symptoms ?: emptySet()) }
    var notes by remember { mutableStateOf(initialEntry?.notes ?: "") }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (initialEntry == null) "Log Period" else "Edit Period",
                style = MaterialTheme.typography.headlineSmall
            )

            // Date selection row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { showStartPicker = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Start", style = MaterialTheme.typography.labelSmall)
                        Text(startDate.format(shortDateFormatter), style = MaterialTheme.typography.bodySmall)
                    }
                }

                OutlinedButton(
                    onClick = { if (!isOngoing) showEndPicker = true },
                    enabled = !isOngoing,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("End", style = MaterialTheme.typography.labelSmall)
                        Text(
                            if (isOngoing) "Ongoing" else endDate.format(shortDateFormatter),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Still ongoing", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Leave the end date open until your period finishes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isOngoing,
                    onCheckedChange = { isOngoing = it }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Flow intensity", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FlowIntensity.entries.forEach { option ->
                        FilterChip(
                            selected = flow == option,
                            onClick = { flow = option },
                            label = { Text(option.label) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Symptoms", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Symptom.entries.forEach { sym ->
                        val selected = sym in symptoms
                        FilterChip(
                            selected = selected,
                            onClick = {
                                symptoms = if (selected) symptoms - sym else symptoms + sym
                            },
                            label = { Text(sym.label) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (initialEntry != null && onDelete != null) {
                    TextButton(onClick = {
                        onDelete(initialEntry)
                        onDismiss()
                    }) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Delete", color = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val safeEnd = if (isOngoing) {
                            null
                        } else if (endDate.isBefore(startDate)) {
                            startDate
                        } else {
                            endDate
                        }
                        val entry = PeriodEntry(
                            id = initialEntry?.id ?: UUID.randomUUID().toString(),
                            calendarEventId = initialEntry?.calendarEventId,
                            startDate = startDate,
                            endDate = safeEnd,
                            flow = flow,
                            symptoms = symptoms,
                            notes = notes.trim(),
                            isOngoing = isOngoing
                        )
                        onSave(entry)
                        onDismiss()
                    }
                ) {
                    Text("Save")
                }
            }
        }
    }

    if (showStartPicker) {
        LunaDatePickerDialog(
            initialDate = startDate,
            onDateSelected = { picked ->
                startDate = picked
                if (endDate.isBefore(picked)) endDate = picked
                showStartPicker = false
            },
            onDismiss = { showStartPicker = false }
        )
    }

    if (showEndPicker) {
        LunaDatePickerDialog(
            initialDate = endDate,
            onDateSelected = { picked ->
                endDate = if (picked.isBefore(startDate)) startDate else picked
                showEndPicker = false
            },
            onDismiss = { showEndPicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LunaDatePickerDialog(
    initialDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    // Material 3 DatePicker uses UTC midnight millis; always convert via ZoneOffset.UTC.
    val initialMillis = remember(initialDate) {
        initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val localDate = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                        onDateSelected(localDate)
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = pickerState)
    }
}
