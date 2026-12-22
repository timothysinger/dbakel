package de.cologne.navigator.feature.journey.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerLayoutType
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import de.cologne.navigator.core.ui.format.CologneTimeZone
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

private val WEEKDAYS = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

/**
 * Tag (heute bis in 13 Tagen) und Uhrzeit wählen, in Kölner Zeit. Die Uhrzeit auf einem Ziffernblatt (erst Stunde,
 * dann Minute).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateTimeDialog(
    title: String,
    initial: Instant,
    onConfirm: (Instant) -> Unit,
    onDismiss: () -> Unit,
) {
    val zone = CologneTimeZone
    val start = initial.toLocalDateTime(zone)
    val today = Clock.System.now().toLocalDateTime(zone).date
    val days = remember(today) { (0 until 14).map { today.plus(it, DateTimeUnit.DAY) } }
    var day by remember { mutableStateOf(if (start.date < today) today else start.date) }
    val timeState = rememberTimePickerState(initialHour = start.hour, initialMinute = start.minute, is24Hour = true)
    val landscape = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }

    AlertDialog(
        onDismissRequest = onDismiss,
        // Im Querformat braucht die Uhr mehr Breite, als Dialoge sonst bekommen
        properties = DialogProperties(usePlatformDefaultWidth = !landscape),
        title = { Text(title) },
        text = {
            // Im Querformat und bei großer Schrift kann der Inhalt höher als der Dialog werden
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(0.dp)) {
                    items(days) { d ->
                        FilterChip(selected = d == day, onClick = { day = d }, label = { Text(d.label(today)) })
                    }
                }
                // Hochkant steht die Zeit über dem Ziffernblatt, im Querformat daneben
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(
                        state = timeState,
                        modifier = Modifier.testTag("clock"),
                        layoutType = if (landscape) TimePickerLayoutType.Horizontal else TimePickerLayoutType.Vertical,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(LocalDateTime(day, LocalTime(timeState.hour, timeState.minute)).toInstant(zone))
            }) { Text("Übernehmen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

private fun LocalDate.label(today: LocalDate): String = when (this) {
    today -> "Heute"
    today.plus(1, DateTimeUnit.DAY) -> "Morgen"
    else -> "${WEEKDAYS[dayOfWeek.ordinal]} %02d.%02d.".format(dayOfMonth, monthNumber)
}
