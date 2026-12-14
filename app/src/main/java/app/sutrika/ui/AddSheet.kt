@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.sutrika.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sutrika.Item
import app.sutrika.MainViewModel
import app.sutrika.PERIODS
import app.sutrika.day
import app.sutrika.fmt
import app.sutrika.periodLabel
import app.sutrika.periodOrder
import app.sutrika.recentFoods
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.roundToInt

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM")

@Composable
fun AddSheet(
    vm: MainViewModel,
    date: LocalDate,
    initialPeriod: String,
    onDismiss: () -> Unit,
    onPaste: (String) -> Unit,
    onManual: (String, String) -> Unit,
    onCopy: (String) -> Unit,
) {
    val journal by vm.journal.collectAsState()
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var period by remember { mutableStateOf(initialPeriod) }
    var q by remember { mutableStateOf("") }
    val all = remember(journal) { journal.recentFoods(300) }
    val query = q.trim().lowercase()
    val shown = if (query.isEmpty()) all.take(6) else all.filter { it.name.lowercase().contains(query) }.take(20)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Sk.Surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text("Add food", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (date != LocalDate.now()) Text("to ${date.format(DAY)}", fontSize = 13.sp, color = Sk.Food)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PERIODS.filter { it != "late_evening" }.forEach { p ->
                    FilterChip(
                        selected = period == p, onClick = { period = p }, label = { Text(periodLabel(p)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Sk.Food, selectedLabelColor = Sk.Ink),
                    )
                }
            }
            OutlinedTextField(
                value = q, onValueChange = { q = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text("Search your foods or type a new one") },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = Sk.Muted) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile("Photo to Gemini", Icons.Filled.Send, Sk.Food, Modifier.weight(1f)) {
                    clipboard.setText(AnnotatedString(GEMINI_PROMPT))
                    val launch = ctx.packageManager.getLaunchIntentForPackage("com.google.android.apps.bard")
                        ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com/app"))
                    runCatching { ctx.startActivity(launch) }
                    Toast.makeText(ctx, "Prompt copied. Paste it in Gemini with your photo, then copy its reply and use Paste JSON.", Toast.LENGTH_LONG).show()
                }
                Tile("Paste JSON", Icons.Filled.List, Sk.Protein, Modifier.weight(1f)) { onPaste(period) }
                Tile("Copy a meal", Icons.Filled.DateRange, Sk.Move, Modifier.weight(1f)) { onCopy(period) }
            }
            Column {
                Text(if (query.isEmpty()) "Recent, most logged first" else "Matches", fontSize = 13.sp, color = Sk.Muted,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
                if (shown.isEmpty()) Text(if (query.isEmpty()) "Foods you log show up here." else "No match yet.",
                    fontSize = 13.sp, color = Sk.Muted)
                shown.forEach { f ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(
                                f.qty?.let { q2 -> "${q2.fmt()}${f.unit?.let { " $it" } ?: ""}" },
                                f.kcal?.let { "${it.roundToInt()} kcal" },
                                f.proteinG?.let { "${it.fmt()} g protein" },
                            ).joinToString(" · "), fontSize = 12.sp, color = Sk.Muted)
                        }
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(Sk.Food).clickable {
                                vm.saveItem(date, f.copy(id = UUID.randomUUID().toString(), period = period, source = f.source ?: "manual"))
                                Toast.makeText(ctx, "Added ${f.name} to ${periodLabel(period).lowercase()}", Toast.LENGTH_SHORT).show()
                            },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Add, "Add ${f.name}", tint = Sk.Ink, modifier = Modifier.size(20.dp)) }
                    }
                }
            }
            Box(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, Sk.Line, RoundedCornerShape(14.dp))
                    .clickable { onManual(q.trim(), period) },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (query.isEmpty()) "Enter numbers myself" else "Add “${q.trim()}” with my own numbers",
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Tile(label: String, icon: ImageVector, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Sk.Surface2).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = tint)
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun CopyMealDialog(vm: MainViewModel, date: LocalDate, period: String, onDone: (String?) -> Unit) {
    val journal by vm.journal.collectAsState()
    val meals = remember(journal) {
        (1..21).map { date.minusDays(it.toLong()) }.flatMap { d ->
            journal.day(d).items.groupBy { it.period }.toList().sortedBy { periodOrder(it.first) }.map { Triple(d, it.first, it.second) }
        } + journal.day(date).items.groupBy { it.period }.filter { it.key != period }.map { Triple(date, it.key, it.value) }
    }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text("Copy a meal to ${periodLabel(period).lowercase()}") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (meals.isEmpty()) Text("No meals in the last three weeks.")
                meals.forEach { (d, p, items) ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                        vm.copyItems(date, period, items)
                        onDone("Copied ${items.size} item${if (items.size == 1) "" else "s"}")
                    }.padding(8.dp)) {
                        Text("${d.format(DAY)} · ${periodLabel(p)} · ${items.filter { it.counted }.sumOf { it.kcal ?: 0.0 }.roundToInt()} kcal",
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(items.joinToString(", ") { it.name }, fontSize = 12.sp, color = Sk.Muted, maxLines = 2)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel") } },
    )
}
