@file:OptIn(ExperimentalLayoutApi::class)

package app.sutrika.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import app.sutrika.Day
import app.sutrika.ImportPlan
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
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
    suggestions: List<Item> = emptyList(),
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
                if (isNew && suggestions.isNotEmpty()) {
                    val q = name.trim().lowercase()
                    val shown = suggestions.filter { q.isEmpty() || it.name.lowercase().contains(q) }.take(8)
                    if (shown.isNotEmpty()) {
                        Text("Recent", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            shown.forEach { s ->
                                SuggestionChip(
                                    onClick = {
                                        name = s.name
                                        kcal = s.kcal?.fmt() ?: ""
                                        protein = s.proteinG?.fmt() ?: ""
                                        qty = s.qty?.fmt() ?: ""
                                        unit = s.unit ?: ""
                                        note = s.qtyNote ?: ""
                                    },
                                    label = { Text(s.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }
                    }
                }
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

private fun looksOff(item: Item): Boolean {
    val k = item.kcal ?: return false
    val p = item.proteinG ?: 0.0
    return k > 1500 || k < 0 || p < 0 || p * 4 > k * 1.05
}

@Composable
fun ImportPreviewDialog(plan: ImportPlan, onConfirm: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when (plan) {
        is ImportPlan.Items -> {
            var selected by remember(plan) {
                mutableStateOf(plan.items.map { it.id }.filter { it !in plan.duplicateIds }.toSet())
            }
            val chosen = plan.items.filter { it.id in selected }
            val label = if (plan.date == LocalDate.now()) "today" else plan.date.format(DateTimeFormatter.ofPattern("EEE d MMM"))
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Add to $label") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        plan.items.forEach { item ->
                            val on = item.id in selected
                            val flags = listOfNotNull(
                                if (item.id in plan.duplicateIds) "already logged" else null,
                                if (looksOff(item)) "check numbers" else null,
                            )
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    selected = if (on) selected - item.id else selected + item.id
                                },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = on, onCheckedChange = {
                                    selected = if (on) selected - item.id else selected + item.id
                                })
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val detail = listOfNotNull(
                                        periodLabel(item.period),
                                        item.qty?.let { q -> "${q.fmt()}${item.unit?.let { " $it" } ?: ""}" },
                                    ).joinToString(" · ")
                                    Text(detail, style = MaterialTheme.typography.bodySmall, color = muted)
                                    if (flags.isNotEmpty()) {
                                        Text(flags.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error)
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(item.kcal?.let { "${it.roundToInt()} kcal" } ?: "? kcal",
                                        style = MaterialTheme.typography.bodyMedium)
                                    item.proteinG?.let {
                                        Text("${it.fmt()} g", style = MaterialTheme.typography.bodySmall, color = muted)
                                    }
                                }
                            }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Text(
                            "${chosen.size} selected · ${chosen.sumOf { it.kcal ?: 0.0 }.roundToInt()} kcal · " +
                                "${chosen.sumOf { it.proteinG ?: 0.0 }.roundToInt()} g protein",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                },
                confirmButton = {
                    TextButton(enabled = selected.isNotEmpty(), onClick = { onConfirm(selected) }) { Text("Add") }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
            )
        }
        is ImportPlan.Log -> {
            val dates = plan.days.map { it.date }.sorted()
            val items = plan.days.sumOf { it.items.size }
            val lines = listOfNotNull(
                "${plan.days.size} day${if (plan.days.size == 1) "" else "s"}, ${dates.first()} to ${dates.last()}, $items food items.",
                if (plan.replaced > 0) "${plan.replaced} day${if (plan.replaced == 1) "" else "s"} you already have will be replaced." else null,
                if (plan.plan != null) "The file's plan and targets will be used." else null,
            )
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Import log") },
                text = { Text(lines.joinToString("\n\n")) },
                confirmButton = { TextButton(onClick = { onConfirm(emptySet()) }) { Text("Import") } },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
            )
        }
    }
}

@Composable
fun HealthCheckDialog(
    recs: List<app.sutrika.health.StepRec>,
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val fmt = DateTimeFormatter.ofPattern("HH:mm")
    val zone = java.time.ZoneId.systemDefault()
    var picked by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Health Connect today") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (recs.isEmpty()) Text("No step records today.")
                recs.groupBy { it.origin }.forEach { (origin, list) ->
                    val mins = list.map { java.time.Duration.between(it.start, it.end).toMinutes() }.sorted()
                    Row(
                        Modifier.fillMaxWidth().clickable { picked = origin; onPick(origin) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = picked == origin, onClick = { picked = origin; onPick(origin) })
                        Column(Modifier.weight(1f)) {
                            Text(origin, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${list.sumOf { it.count }} steps · ${list.size} records · typical ${mins[mins.size / 2].let { if (it < 1) "<1" else it.toString() }} min each",
                                style = MaterialTheme.typography.bodySmall, color = muted,
                            )
                        }
                    }
                }
                if (recs.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text("Latest records", style = MaterialTheme.typography.labelMedium, color = muted)
                    recs.sortedByDescending { it.start }.take(30).forEach {
                        Text(
                            "${it.start.atZone(zone).format(fmt)}–${it.end.atZone(zone).format(fmt)}  ${it.count}  ${it.origin.substringAfterLast('.')}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Text("Tap a source to use it as the watch.", style = MaterialTheme.typography.labelSmall, color = muted)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
