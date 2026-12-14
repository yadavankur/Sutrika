package app.sutrika.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sutrika.DayGoals
import app.sutrika.MainViewModel
import app.sutrika.fmt
import app.sutrika.grouped
import app.sutrika.steps.WEEK_GOAL
import app.sutrika.steps.weekStart
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val DM = DateTimeFormatter.ofPattern("d MMM")
private val D = DateTimeFormatter.ofPattern("EEE d")

@Composable
fun WeekScreen(vm: MainViewModel, onOpenDay: (LocalDate) -> Unit, onMonth: () -> Unit) {
    val journal by vm.journal.collectAsState()
    val tick by vm.tick.collectAsState()
    val watch by vm.watch.collectAsState()
    val plan = journal.plan
    val today = LocalDate.now()
    var startStr by rememberSaveable { mutableStateOf(weekStart(today).toString()) }
    val start = LocalDate.parse(startStr)
    val isCurrent = start == weekStart(today)
    val days = remember(start) { (0..6).map { start.plusDays(it.toLong()) } }
    val prevDays = remember(start) { (0..6).map { start.minusWeeks(1).plusDays(it.toLong()) } }
    LaunchedEffect(start, tick) { vm.refreshWatch(start.minusWeeks(1), start.plusDays(6)) }
    val goals = remember(start, journal, watch, tick) { vm.goals(days) }
    val prev = remember(start, journal, watch, tick) { vm.goals(prevDays) }

    fun walkDays(l: List<DayGoals>) = l.count { it.walk == true }
    fun floorDays(l: List<DayGoals>) = l.count { it.proteinHit == true }
    fun avgKcal(l: List<DayGoals>) = l.filter { it.hasFood && it.date != today }.let { f -> if (f.isEmpty()) null else f.sumOf { it.eaten } / f.size }
    fun sleepNights(l: List<DayGoals>) = l.count { it.sleep == true }
    fun delta(a: Int, b: Int, unit: String) = when {
        a > b -> "+${a - b} on last week"
        a < b -> "${a - b} on last week"
        else -> "same as last week"
    }.let { if (unit.isEmpty()) it else it }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScreenTitle(if (isCurrent) "This week" else "Week of ${start.format(DM)}",
                "Mon ${start.format(DM)} – Sun ${start.plusDays(6).format(DM)}", Modifier.weight(1f))
            IconButton(onClick = { startStr = start.minusWeeks(1).toString() }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous week", tint = Sk.Text)
            }
            IconButton(onClick = { startStr = start.plusWeeks(1).toString() }, enabled = !isCurrent) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next week", tint = if (isCurrent) Sk.Dim else Sk.Text)
            }
        }
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(Sk.Surface).padding(4.dp)) {
            Box(Modifier.weight(1f).height(40.dp).clip(CircleShape).background(Sk.Line), contentAlignment = Alignment.Center) {
                Text("Week", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            Box(Modifier.weight(1f).height(40.dp).clip(CircleShape).clickable(onClick = onMonth), contentAlignment = Alignment.Center) {
                Text("Month", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Sk.Muted)
            }
        }

        val logged = goals.count { it.hasFood }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Score("Walk days", "${walkDays(goals)} / $WEEK_GOAL", delta(walkDays(goals), walkDays(prev), ""), Sk.Move, Modifier.weight(1f))
            Score("Protein floor days", "${floorDays(goals)} / $logged", delta(floorDays(goals), floorDays(prev), ""), Sk.Protein, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val a = avgKcal(goals); val b = avgKcal(prev)
            Score("Average eaten", a?.roundToInt()?.grouped() ?: "–",
                if (a != null && b != null) "kcal a day · ${if (a >= b) "+" else "−"}${kotlin.math.abs(a - b).roundToInt()}" else "kcal a day, full days",
                Sk.Food, Modifier.weight(1f))
            Score("Sleep target nights", "${sleepNights(goals)} / 7", delta(sleepNights(goals), sleepNights(prev), ""), Sk.Sleep, Modifier.weight(1f))
        }

        Panel {
            PanelTitle("Day by day", "tap a day to open it")
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(3f))
                goals.forEach { d ->
                    Text(d.date.dayOfWeek.name.take(1), fontSize = 12.sp, color = if (d.date == today) Sk.Food else Sk.Muted,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            val rows: List<Pair<String, (DayGoals) -> Pair<Boolean?, Color>>> = listOf(
                "Food in budget" to { d -> d.food to Sk.Food },
                "Protein floor" to { d -> d.proteinHit to Sk.Protein },
                "Steady walk" to { d -> d.walk to Sk.Move },
                "Strength" to { d -> (if (d.strength) true else null) to Sk.Move },
                "Sleep ${plan.sleepHours.fmt()} h+" to { d -> d.sleep to Sk.Sleep },
                "Phone down" to { d -> d.phoneDown to Sk.Sleep },
            )
            rows.forEach { (label, f) ->
                Box(Modifier.fillMaxWidth().height(1.dp).background(Sk.Line))
                Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, fontSize = 13.sp, modifier = Modifier.weight(3f))
                    goals.forEach { d ->
                        val (v, c) = f(d)
                        Box(Modifier.weight(1f).height(36.dp).clickable(enabled = !d.date.isAfter(today)) { onOpenDay(d.date) },
                            contentAlignment = Alignment.Center) {
                            Cell(v, c, d.date == today, d.date.isAfter(today))
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
                Legend("Hit") { Cell(true, Sk.Food, false, false, 10.dp) }
                Legend("Missed") { Cell(false, Sk.Food, false, false, 10.dp) }
                Legend("No data") { Cell(null, Sk.Food, false, false, 10.dp) }
                Legend("Today") { Cell(false, Sk.Food, true, false, 10.dp) }
            }
        }

        Panel {
            PanelTitle("Calories", "line = ${plan.kcalMax.grouped()} target")
            val max = maxOf(goals.maxOf { it.eaten }, plan.kcalMax * 1.2)
            Box(Modifier.fillMaxWidth().height(130.dp)) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                    goals.forEach { d ->
                        Column(Modifier.weight(1f).clickable(enabled = !d.date.isAfter(today)) { onOpenDay(d.date) },
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            val h = (110 * d.eaten / max).toFloat()
                            Box(Modifier.fillMaxWidth().height(h.dp.coerceAtLeast(2.dp)).clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(when { d.date == today -> Sk.Dim; d.eaten > d.budget -> Sk.Over; d.hasFood -> Sk.Food; else -> Sk.Line }))
                            Text(d.date.dayOfWeek.name.take(1), fontSize = 11.sp, color = Sk.Muted, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                    val y = size.height - (size.height * plan.kcalMax / max).toFloat()
                    drawLine(Sk.Muted, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                }
            }
            val over = goals.count { it.hasFood && it.eaten > it.budget && it.date != today }
            if (over > 0) Text("Over budget on $over day${if (over == 1) "" else "s"}", fontSize = 12.sp, color = Sk.Over)
        }

        WeightPanel(journal.days.filter { it.weightKg != null }.sortedBy { it.date }.map { LocalDate.parse(it.date) to it.weightKg!! })

        Panel {
            PanelTitle("Days")
            goals.filter { !it.date.isAfter(today) }.reversed().forEach { d ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onOpenDay(d.date) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(d.date.format(D), fontSize = 14.sp, modifier = Modifier.width(72.dp))
                    Text(if (d.hasFood) "${d.eaten.roundToInt().grouped()} kcal · ${d.protein.roundToInt()} g" else "no food logged",
                        fontSize = 13.sp, color = Sk.Muted, modifier = Modifier.weight(1f))
                    Text("${d.steps.grouped()} steps", fontSize = 12.sp, color = Sk.Muted)
                }
            }
        }
    }
}

@Composable
private fun Spacer(modifier: Modifier) = Box(modifier)

@Composable
private fun Score(label: String, value: String, delta: String, color: Color, modifier: Modifier) {
    Panel(modifier) {
        Text(label, fontSize = 12.sp, color = Sk.Muted)
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = color)
        Text(delta, fontSize = 12.sp, color = Sk.Muted)
    }
}

@Composable
private fun Cell(v: Boolean?, c: Color, today: Boolean, future: Boolean, size: androidx.compose.ui.unit.Dp = 16.dp) {
    when {
        future -> Box(Modifier.size(size))
        v == true -> Box(Modifier.size(size).clip(CircleShape).background(c))
        today -> Box(Modifier.size(size).border(2.dp, Sk.Muted, CircleShape))
        v == false -> Box(Modifier.size(size).border(2.dp, Sk.Dim, CircleShape))
        else -> Box(Modifier.width(size * 0.75f).height(3.dp).clip(CircleShape).background(Sk.Line))
    }
}

@Composable
private fun Legend(label: String, mark: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        mark()
        Text(" $label", fontSize = 11.sp, color = Sk.Muted)
    }
}

@Composable
fun WeightPanel(points: List<Pair<LocalDate, Double>>) {
    Panel {
        val last = points.lastOrNull()
        PanelTitle("Weight", last?.let { "${it.second.fmt()} kg" } ?: "no weigh-ins yet")
        if (points.size >= 2) {
            val lo = points.minOf { it.second }
            val hi = points.maxOf { it.second }
            val range = (hi - lo).takeIf { it > 0 } ?: 1.0
            val first = points.first().first.toEpochDay()
            val span = (points.last().first.toEpochDay() - first).coerceAtLeast(1)
            Canvas(Modifier.fillMaxWidth().height(90.dp).padding(vertical = 8.dp)) {
                val pts = points.map { (d, w) ->
                    Offset((d.toEpochDay() - first).toFloat() / span * size.width, size.height - ((w - lo) / range).toFloat() * size.height)
                }
                val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
                drawPath(path, Sk.Sleep, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                pts.forEach { drawCircle(Sk.Sleep, 3.dp.toPx(), it) }
            }
            val change = points.last().second - points.first().second
            Text("${lo.fmt()}–${hi.fmt()} kg · ${if (change > 0) "+" else ""}${change.fmt()} kg since ${points.first().first.format(DM)}",
                fontSize = 12.sp, color = Sk.Muted)
        } else {
            Text("Log weigh-ins from Today to see the trend.", fontSize = 12.sp, color = Sk.Muted)
        }
    }
}
