@file:OptIn(ExperimentalLayoutApi::class)

package app.sutrika.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.sutrika.Day
import app.sutrika.Item
import app.sutrika.PERIODS
import app.sutrika.Sleep
import app.sutrika.fmt
import app.sutrika.periodLabel
import app.sutrika.toNum

@Composable
fun NumField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
fun ItemDialog(
    initial: Item,
    isNew: Boolean,
    onSave: (Item) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var period by remember { mutableStateOf(initial.period) }
    var kcal by remember { mutableStateOf(initial.kcal?.fmt() ?: "") }
    var protein by remember { mutableStateOf(initial.proteinG?.fmt() ?: "") }
    var qty by remember { mutableStateOf(initial.qty?.fmt() ?: "") }
    var unit by remember { mutableStateOf(initial.unit ?: "") }
    var note by remember { mutableStateOf(initial.qtyNote ?: "") }
    var counted by remember { mutableStateOf(initial.counted) }

    val periods = if (period.isNotBlank() && period !in PERIODS) PERIODS + period else PERIODS

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add food" else "Edit food") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("What") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    periods.forEach { p ->
                        FilterChip(selected = period == p, onClick = { period = p }, label = { Text(periodLabel(p)) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("kcal", kcal, { kcal = it }, Modifier.weight(1f))
                    NumField("Protein g", protein, { protein = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Amount", qty, { qty = it }, Modifier.weight(1f))
                    OutlinedTextField(unit, { unit = it }, label = { Text("Unit") }, singleLine = true,
                        modifier = Modifier.weight(1f))
                }
                OutlinedTextField(note, { note = it }, label = { Text("Note") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Switch(checked = counted, onCheckedChange = { counted = it })
                    Text("Count towards totals")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            period = period,
                            kcal = kcal.toNum(),
                            proteinG = protein.toNum(),
                            qty = qty.toNum(),
                            unit = unit.trim().ifBlank { null },
                            qtyNote = note.trim().ifBlank { null },
                            counted = counted,
                            source = initial.source ?: "manual",
                        )
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun PasteDialog(onImport: (String) -> Unit, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste meal JSON") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Paste what Gemini gave you. A list of items, one item, or a full backup all work. " +
                        "Items go to the day you're looking at.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 280.dp),
                    placeholder = { Text("[ { \"name\": …, \"kcal\": …, \"protein_g\": … } ]") },
                )
                TextButton(onClick = { text = clipboard.getText()?.text ?: "" }) { Text("Paste from clipboard") }
            }
        },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onImport(text) }) { Text("Import") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun StatsDialog(day: Day, onSave: (Day) -> Unit, onDismiss: () -> Unit) {
    var walk by remember { mutableStateOf(day.exercise.walkKm?.fmt() ?: "") }
    var sleepHours by remember { mutableStateOf(day.sleep?.hours?.fmt() ?: "") }
    var sleepScore by remember { mutableStateOf(day.sleep?.score?.toString() ?: "") }
    var weight by remember { mutableStateOf(day.weightKg?.fmt() ?: "") }
    var notes by remember { mutableStateOf(day.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Day details") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Walk (km)", walk, { walk = it }, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Sleep (h)", sleepHours, { sleepHours = it }, Modifier.weight(1f))
                    NumField("Sleep score", sleepScore, { sleepScore = it }, Modifier.weight(1f))
                }
                NumField("Weight (kg)", weight, { weight = it }, Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val hours = sleepHours.toNum()
                val score = sleepScore.toNum()?.toInt()
                onSave(
                    day.copy(
                        exercise = day.exercise.copy(walkKm = walk.toNum()),
                        sleep = if (hours == null && score == null) null else Sleep(hours, score),
                        weightKg = weight.toNum(),
                        notes = notes.trim().ifBlank { null },
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
