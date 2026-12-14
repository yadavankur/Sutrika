@file:OptIn(ExperimentalMaterial3Api::class)

package app.sutrika.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.sutrika.Day
import app.sutrika.MainViewModel
import app.sutrika.budget
import app.sutrika.dayNumber
import app.sutrika.eatenKcal
import app.sutrika.eatenProtein
import app.sutrika.fmt
import app.sutrika.grouped
import app.sutrika.hasData
import app.sutrika.WeekStats
import app.sutrika.weeks
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val ROW_FORMAT = DateTimeFormatter.ofPattern("EEE d MMM yyyy")
private val SHORT_FORMAT = DateTimeFormatter.ofPattern("d MMM")

@Composable
fun HistoryScreen(vm: MainViewModel, onOpenDay: () -> Unit) {
    val journal by vm.journal.collectAsState()
    val plan = journal.plan
    val days = journal.days.filter { it.hasData() }.sortedByDescending { it.date }
    val weights = journal.days.filter { it.weightKg != null }.sortedBy { it.date }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text("History", style = MaterialTheme.typography.headlineSmall) }
        if (weights.size >= 2) item { WeightChart(weights) }
        val weeks = journal.weeks()
        if (weeks.isNotEmpty()) item { WeeksCard(weeks.take(8), plan.proteinFloorG) }
        if (days.isEmpty()) {
            item { Text("No days logged yet.", color = muted) }
        }
        items(days, key = { it.date }) { d ->
            val date = LocalDate.parse(d.date)
            val kcal = d.eatenKcal()
            val over = kcal > plan.budget(d)
            Card(
                onClick = { vm.selected.value = date; onOpenDay() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(date.format(ROW_FORMAT), style = MaterialTheme.typography.titleSmall)
                            val n = plan.dayNumber(date)
                            if (n in 1..plan.days) Text("Day $n", style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${kcal.roundToInt().grouped()} kcal",
                                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                            Text("${d.eatenProtein().roundToInt()} g protein", style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                    }
                    val extras = listOfNotNull(
                        if (d.exercise.strength == true) "Strength ✓" else null,
                        d.exercise.walkKm?.takeIf { it > 0 }?.let { "Walk ${it.fmt()} km" },
                        d.sleep?.hours?.let { "Sleep ${it.fmt()} h" },
                        d.weightKg?.let { "${it.fmt()} kg" },
                    )
                    if (extras.isNotEmpty()) {
                        Text(extras.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = muted,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WeightChart(weights: List<Day>) {
    val values = weights.mapNotNull { it.weightKg }
    val lo = values.min()
    val hi = values.max()
    val range = (hi - lo).takeIf { it > 0 } ?: 1.0
    val line = MaterialTheme.colorScheme.primary
    val avgLine = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val first = LocalDate.parse(weights.first().date)
    val last = LocalDate.parse(weights.last().date)

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row {
                Text("Weight", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                val change = values.last() - values.first()
                Text(
                    "${values.last().fmt()} kg (${if (change > 0) "+" else ""}${change.fmt()})",
                    style = MaterialTheme.typography.labelMedium, color = muted,
                )
            }
            Canvas(Modifier.fillMaxWidth().height(120.dp).padding(vertical = 12.dp)) {
                val span = (last.toEpochDay() - first.toEpochDay()).toFloat().coerceAtLeast(1f)
                val points = weights.map { d ->
                    val x = (LocalDate.parse(d.date).toEpochDay() - first.toEpochDay()) / span * size.width
                    val y = size.height - ((d.weightKg!! - lo) / range).toFloat() * size.height
                    Offset(x, y)
                }
                val path = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x, it.y) }
                }
                if (weights.size >= 3) {
                    val avgPath = Path()
                    weights.forEachIndexed { i, d ->
                        val day = LocalDate.parse(d.date)
                        val window = weights.filter {
                            val t = LocalDate.parse(it.date)
                            !t.isAfter(day) && t.isAfter(day.minusDays(7))
                        }.mapNotNull { it.weightKg }
                        val y = size.height - ((window.average() - lo) / range).toFloat() * size.height
                        if (i == 0) avgPath.moveTo(points[i].x, y) else avgPath.lineTo(points[i].x, y)
                    }
                    drawPath(avgPath, avgLine, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                }
                drawPath(path, line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                points.forEach { drawCircle(line, radius = 3.dp.toPx(), center = it) }
            }
            Row {
                Text(first.format(SHORT_FORMAT), style = MaterialTheme.typography.labelSmall, color = muted,
                    modifier = Modifier.weight(1f))
                Text("${lo.fmt()}–${hi.fmt()} kg", style = MaterialTheme.typography.labelSmall, color = muted,
                    modifier = Modifier.weight(1f))
                Text(last.format(SHORT_FORMAT), style = MaterialTheme.typography.labelSmall, color = muted)
            }
        }
    }
}

@Composable
private fun WeeksCard(weeks: List<WeekStats>, floor: Int) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Weeks", style = MaterialTheme.typography.titleSmall)
            weeks.forEachIndexed { i, w ->
                val prev = weeks.getOrNull(i + 1)
                Column {
                    Row {
                        Text("Week of ${w.start.format(SHORT_FORMAT)}", style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f))
                        if (w.foodDays > 0) {
                            Text("${w.avgKcal.roundToInt().grouped()} kcal · ${w.avgProtein.roundToInt()} g",
                                style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    val bits = listOfNotNull(
                        if (w.foodDays > 0) "${w.foodDays} day${if (w.foodDays == 1) "" else "s"} logged" else null,
                        if (w.foodDays > 0) "floor ${w.floorDays}/${w.foodDays}" else null,
                        if (w.strengthDays > 0) "strength ${w.strengthDays}" else null,
                        if (w.walkKm > 0) "walk ${w.walkKm.fmt()} km" else null,
                        w.avgSleep?.let { "sleep ${it.fmt()} h" },
                        w.weight?.let { kg ->
                            val d = prev?.weight?.let { kg - it }
                            "${kg.fmt()} kg" + (d?.let { " (${if (it > 0) "+" else ""}${it.fmt()})" } ?: "")
                        },
                    )
                    Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
            Text("Averages are per logged day. Floor = days at ${floor} g protein or more.",
                style = MaterialTheme.typography.labelSmall, color = muted)
        }
    }
}
