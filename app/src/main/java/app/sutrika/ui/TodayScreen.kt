@file:OptIn(ExperimentalMaterial3Api::class)

package app.sutrika.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sutrika.Day
import app.sutrika.steps.LEVELS
import app.sutrika.steps.StepPrefs
import app.sutrika.steps.StepsInfo
import app.sutrika.steps.WEEK_GOAL
import app.sutrika.ImportPlan
import app.sutrika.earnedBoost
import app.sutrika.recentFoods
import app.sutrika.Item
import app.sutrika.MainViewModel
import app.sutrika.Plan
import app.sutrika.boost
import app.sutrika.budget
import app.sutrika.day
import app.sutrika.dayLabel
import app.sutrika.eatenKcal
import app.sutrika.eatenProtein
import app.sutrika.fmt
import app.sutrika.grouped
import app.sutrika.periodForNow
import app.sutrika.periodLabel
import app.sutrika.periodOrder
import app.sutrika.unknownCount
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val DAY_FORMAT = DateTimeFormatter.ofPattern("EEE d MMM")

@Composable
fun TodayScreen(vm: MainViewModel) {
    val journal by vm.journal.collectAsState()
    val date by vm.selected.collectAsState()
    val plan = journal.plan
    val day = journal.day(date)
    val today = LocalDate.now()
    val ctx = LocalContext.current

    var editing by remember { mutableStateOf<Item?>(null) }
    var adding by remember { mutableStateOf(false) }
    var pasting by remember { mutableStateOf(false) }
    var importPlan by remember { mutableStateOf<ImportPlan?>(null) }
    val tick by vm.tick.collectAsState()
    val watch by vm.watch.collectAsState()
    LaunchedEffect(date, tick) { vm.refreshWatch(date) }
    val steps = remember(date, tick, journal, watch) { vm.stepsInfo(date) }
    var editingStats by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 160.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.selected.value = date.minusDays(1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous day")
                    }
                    Column(
                        Modifier.weight(1f).clickable { vm.selected.value = today },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(if (date == today) "Today" else date.format(DAY_FORMAT), style = MaterialTheme.typography.titleLarge)
                        Text(plan.dayLabel(date), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { vm.selected.value = date.plusDays(1) }, enabled = date < today) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day")
                    }
                }
            }
            item { SummaryCard(plan, day) }
            item {
                StepsCard(
                    info = steps,
                    isToday = date == today,
                    stepsOn = StepPrefs.enabled(ctx),
                    walkLogged = day.exercise.walkKm != null,
                    onLogWalk = { km -> vm.updateDay(date) { it.copy(exercise = it.exercise.copy(walkKm = km)) } },
                )
            }
            item {
                StatsCard(
                    day = day,
                    onToggleStrength = { on -> vm.updateDay(date) { it.copy(exercise = it.exercise.copy(strength = on)) } },
                    onEdit = { editingStats = true },
                )
            }
            val groups = day.items.groupBy { it.period }.toList().sortedBy { periodOrder(it.first) }
            if (groups.isEmpty()) {
                item {
                    Text(
                        "Nothing logged yet. Tap + to add food, or paste the JSON Gemini gives you for a plate photo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
            groups.forEach { (period, items) ->
                item(key = "period_$period") { PeriodCard(period, items, onClick = { editing = it }) }
            }
        }

        Column(
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExtendedFloatingActionButton(
                onClick = { pasting = true },
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ) { Text("Paste JSON") }
            FloatingActionButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, "Add food") }
        }
    }

    if (adding) {
        ItemDialog(
            initial = Item(name = "", period = periodForNow()),
            isNew = true,
            suggestions = journal.recentFoods(),
            onSave = { vm.saveItem(date, it); adding = false },
            onDelete = {},
            onDismiss = { adding = false },
        )
    }
    editing?.let { item ->
        ItemDialog(
            initial = item,
            isNew = false,
            onSave = { vm.saveItem(date, it); editing = null },
            onDelete = { vm.deleteItem(date, item.id); editing = null },
            onDismiss = { editing = null },
        )
    }
    if (pasting) {
        PasteDialog(
            onImport = { text ->
                val (p, err) = vm.planImport(text, date)
                if (err != null) Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                importPlan = p
                pasting = false
            },
            onDismiss = { pasting = false },
        )
    }
    importPlan?.let { p ->
        ImportPreviewDialog(
            plan = p,
            onConfirm = { sel ->
                Toast.makeText(ctx, vm.applyImport(p, sel), Toast.LENGTH_LONG).show()
                importPlan = null
            },
            onDismiss = { importPlan = null },
        )
    }
    if (editingStats) {
        StatsDialog(
            day = day,
            onSave = { updated -> vm.updateDay(date) { updated }; editingStats = false },
            onDismiss = { editingStats = false },
        )
    }
}

@Composable
private fun SummaryCard(plan: Plan, day: Day) {
    val eaten = day.eatenKcal()
    val budget = plan.budget(day)
    val boost = plan.boost(day)
    val earned = plan.earnedBoost(day)
    val protein = day.eatenProtein()
    val left = budget - eaten
    val scheme = MaterialTheme.colorScheme

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(eaten.roundToInt().grouped(), style = MaterialTheme.typography.headlineMedium)
                Text("  / ${budget.roundToInt().grouped()} kcal", style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 4.dp))
            }
            LinearProgressIndicator(
                progress = { (eaten / budget).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = if (eaten > budget) scheme.error else scheme.primary,
            )
            Text(
                if (left >= 0) "${left.roundToInt().grouped()} kcal left" else "${(-left).roundToInt().grouped()} kcal over",
                color = if (left < 0) scheme.error else scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Aim ${plan.kcalMin.grouped()}–${plan.kcalMax.grouped()}" + when {
                    earned <= 0 -> ""
                    boost < earned -> " · +${boost.roundToInt()} of ${earned.roundToInt()} earned from exercise"
                    else -> " · +${boost.roundToInt()} from exercise"
                },
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
            if (boost > 0) {
                val baseLeft = plan.kcalMax - eaten
                Text(
                    "Without exercise: " + if (baseLeft >= 0) "${baseLeft.roundToInt().grouped()} left"
                    else "${(-baseLeft).roundToInt().grouped()} over",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.Bottom) {
                Text("${protein.roundToInt()} g", style = MaterialTheme.typography.titleLarge)
                Text("  / ${plan.proteinG} g protein", style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 2.dp))
            }
            LinearProgressIndicator(
                progress = { (protein / plan.proteinG).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = when {
                    protein >= plan.proteinG -> scheme.primary
                    protein >= plan.proteinFloorG -> scheme.tertiary
                    else -> scheme.secondary
                },
            )
            Text(
                when {
                    protein >= plan.proteinG -> "Target hit"
                    protein >= plan.proteinFloorG -> "Floor of ${plan.proteinFloorG} g cleared"
                    else -> "${(plan.proteinFloorG - protein).roundToInt()} g to the ${plan.proteinFloorG} g floor"
                },
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )

            val unknown = day.unknownCount()
            if (unknown > 0) {
                Text("$unknown item${if (unknown == 1) "" else "s"} without kcal yet",
                    style = MaterialTheme.typography.bodySmall, color = scheme.tertiary)
            }
        }
    }
}

@Composable
private fun StatsCard(day: Day, onToggleStrength: (Boolean) -> Unit, onEdit: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Card(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = day.exercise.strength == true, onCheckedChange = onToggleStrength)
                Text("Strength done", modifier = Modifier.weight(1f))
                Text("Edit", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
            Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                StatLine("Walk", day.exercise.walkKm?.let { "${it.fmt()} km" })
                StatLine("Sleep", day.sleep?.let { s ->
                    listOfNotNull(s.hours?.let { "${it.fmt()} h" }, s.score?.let { "score $it" }).joinToString(" · ")
                })
                StatLine("Weight", day.weightKg?.let { "${it.fmt()} kg" })
                day.notes?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String?) {
    Row {
        Text(label, modifier = Modifier.width(72.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium)
        Text(value?.takeIf { it.isNotBlank() } ?: "–", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PeriodCard(period: String, items: List<Item>, onClick: (Item) -> Unit) {
    val counted = items.filter { it.counted }
    val kcal = counted.sumOf { it.kcal ?: 0.0 }
    val protein = counted.sumOf { it.proteinG ?: 0.0 }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(periodLabel(period), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("${kcal.roundToInt()} kcal · ${protein.roundToInt()} g", style = MaterialTheme.typography.labelMedium, color = muted)
            }
            items.forEach { item ->
                val detail = listOfNotNull(
                    item.qty?.let { q -> "${q.fmt()}${item.unit?.let { " $it" } ?: ""}" },
                    item.qtyNote?.takeIf { it.isNotBlank() },
                    if (!item.counted) "not counted" else null,
                ).joinToString(" · ")
                Row(
                    Modifier.fillMaxWidth().clickable { onClick(item) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.bodyLarge,
                            color = if (item.counted) Color.Unspecified else muted,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(item.kcal?.let { "${it.roundToInt()} kcal" } ?: "? kcal",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (item.kcal == null) MaterialTheme.colorScheme.tertiary else Color.Unspecified)
                        item.proteinG?.let { Text("${it.fmt()} g protein", style = MaterialTheme.typography.bodySmall, color = muted) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepsCard(
    info: StepsInfo,
    isToday: Boolean,
    stepsOn: Boolean,
    walkLogged: Boolean,
    onLogWalk: (Double) -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    if (!info.hasData) {
        if (isToday && !stepsOn) {
            Text(
                "Step counting is off. Turn it on in Settings to detect walks automatically.",
                style = MaterialTheme.typography.bodySmall, color = muted,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        return
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(info.day.steps.grouped(), style = MaterialTheme.typography.titleLarge)
                Text("  steps", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 2.dp))
            }
            Text(
                if (info.walked) "Walk counted: ${info.day.bestSteadyMin} min steady"
                else "Longest steady stretch: ${info.day.bestSteadyMin} of ${info.levelMin} min",
                color = if (info.walked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (info.watchSteps > 0) {
                Text(
                    "Phone ${info.phoneSteps.grouped()} · watch ${info.watchSteps.grouped()} · watch used for ${info.watchHours} h",
                    style = MaterialTheme.typography.bodySmall, color = muted,
                )
            }
            Text(
                "Week: ${info.weekDays}/$WEEK_GOAL walk days · level ${info.levelIndex + 1} of ${LEVELS.size} (${info.levelMin} min)",
                style = MaterialTheme.typography.bodySmall, color = muted,
            )
            if (info.walked && !walkLogged && info.walkKm > 0) {
                TextButton(onClick = { onLogWalk(info.walkKm) }, contentPadding = PaddingValues(0.dp)) {
                    Text("Log ${info.walkKm.fmt()} km walk")
                }
            }
        }
    }
}
