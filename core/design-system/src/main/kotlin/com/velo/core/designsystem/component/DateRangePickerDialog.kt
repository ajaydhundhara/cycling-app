package com.velo.core.designsystem.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Picks an inclusive range of calendar dates. Choosing only a start date selects that one day.
 *
 * The Material picker works in UTC milliseconds at midnight; converting with UTC keeps the chosen
 * calendar dates exact. Callers apply the dates in the user's zone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangePickerDialog(
    initial: Pair<LocalDate, LocalDate>?,
    title: String,
    confirmLabel: String,
    dismissLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (first: LocalDate, last: LocalDate) -> Unit,
) {
    fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    fun Long.date() = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initial?.first?.millis(),
        initialSelectedEndDateMillis = initial?.second?.millis(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            val start = pickerState.selectedStartDateMillis
            TextButton(enabled = start != null, onClick = {
                val first = start!!.date()
                onConfirm(first, pickerState.selectedEndDateMillis?.date() ?: first)
            }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel) } },
    ) {
        DateRangePicker(state = pickerState, title = { Text(title, Modifier.padding(16.dp)) })
    }
}
