package app.sutrika.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sutrika.DayGoals
import app.sutrika.Item
import app.sutrika.MainViewModel
import app.sutrika.Plan
import app.sutrika.day
import app.sutrika.dayLabel
import app.sutrika.fmt
import app.sutrika.awayOn
import app.sutrika.passOn
import app.sutrika.grouped
import app.sutrika.periodLabel
import app.sutrika.periodOrder
import app.sutrika.recentFoods
import app.sutrika.steps.StepPrefs
import app.sutrika.steps.weekStart
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val LONG = DateTimeFormatter.ofPattern("EEE d MMM")
private val BASE_PERIODS = listOf("morning", "midday", "afternoon", "evening")

fun ringColor(g: DayGoals, plan: Plan): Color = when {
    !g.hasFood -> Sk.Line
    g.eaten > g.budget -> Sk.Over
    g.eaten >= plan.kcalMin -> Sk.Move
    else -> Sk.Food
}

@Composable
fun TodayScreen(vm: MainViewModel, onAdd: (String?) -> Unit, onQuests: () -> Unit) {
    val journal by vm.journal.collectAsState()
    val date by vm.selected.collectAsState()
    val tick by vm.tick.collectAsState()
    val watch by vm.watch.collectAsState()
    val plan = journal.plan
    val day = journal.day(date)
    val today = LocalDate.now()
    val ctx = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(date, tick) { vm.refreshWatch(date) }
    val ws = weekStart(date)
    val week = remember(ws) { (0..6).map { ws.plusDays(it.toLong()) } }
    val goals = remember(ws, journal, watch, tick) { vm.goals(week) }
    val g = goals.first { it.date == date }
    val steps = remember(date, journal, watch, tick) { vm.stepsInfo(date) }

    var editing by remember { mutableStateOf<Item?>(null) }
    var editingStats by remember { mutableStateOf(false) }
    val open = remember { mutableStateListOf<String>() }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle(
                    if (date == today) "Today" else date.format(LONG),
                    "${if (date == today) date.format(LONG) + " · " else ""}${plan.dayLabel(date)}",
                    Modifier.weight(1f).clickable { vm.selected.value = today },
                )
                IconButton(onClick = { vm.selected.value = date.minusWeeks(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous week", tint = Sk.Text)
                }
                IconButton(
                    onClick = { vm.selected.value = minOf(date.plusWeeks(1), today) },
                    enabled = weekStart(today).isAfter(ws),
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next week",
                        tint = if (weekStart(today).isAfter(ws)) Sk.Text else Sk.Dim)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                goals.forEach { d ->
                    val future = d.date.isAfter(today)
                    val sel = d.date == date
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (sel) Sk.Surface2 else Color.Transparent)
                            .clickable(enabled = !future) { vm.selected.value = d.date }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(d.date.dayOfWeek.name.take(1), fontSize = 11.sp, color = Sk.Muted)
                        Ring((d.eaten / d.budget).toFloat(), ringColor(d, plan), 32.dp, 4.dp)
                        Text("${d.date.dayOfMonth}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = if (future) Sk.Dim else Sk.Text)
                    }
                }
            }
        }
        item {
            Panel {
                Row(Modifier.fillMaxWidth()) {
                    RingStat("Food", (g.eaten / g.budget).toFloat(), if (g.eaten > g.budget) Sk.Over else Sk.Food,
                        "${g.eaten.roundToInt().grouped()} / ${g.budget.roundToInt().grouped()}\nkcal", Modifier.weight(1f))
                    RingStat("Protein", (g.protein / plan.proteinG).toFloat(), Sk.Protein,
                        "${g.protein.roundToInt()} / ${plan.proteinG} g\nfloor ${plan.proteinFloorG}", Modifier.weight(1f))
                    RingStat("Walk", g.walkMin.toFloat() / g.levelMin, Sk.Move,
                        "${g.walkMin} / ${g.levelMin} min\n${g.steps.grouped()} steps", Modifier.weight(1f)) { editingStats = true }
                    RingStat("Sleep", ((g.sleepHours ?: 0.0) / plan.sleepHours).toFloat(), Sk.Sleep,
                        "${g.sleepHours?.fmt() ?: "–"} / ${plan.sleepHours.fmt()} h\n${if (g.sleepHours == null) "tap to log" else "logged"}",
                        Modifier.weight(1f)) { editingStats = true }
                }
                val boost = g.budget - plan.kcalMax
                val left = g.budget - g.eaten
                Text(
                    (if (left >= 0) "${left.roundToInt().grouped()} kcal left" else "${(-left).roundToInt().grouped()} kcal over") +
                        (if (boost > 0) " · includes +${boost.roundToInt()} from exercise" else "") +
                        (if (steps.watchSteps > 0) " · watch used ${steps.watchHours} h" else ""),
                    fontSize = 12.sp, color = if (left < 0) Sk.Over else Sk.Muted,
                )
                if (steps.walked && day.exercise.walkKm == null && steps.walkKm > 0) {
                    TextButton(onClick = { vm.updateDay(date) { it.copy(exercise = it.exercise.copy(walkKm = steps.walkKm)) } },
                        contentPadding = PaddingValues(0.dp)) { Text("Walk counted · log ${steps.walkKm.fmt()} km to add it to your budget", color = Sk.Move) }
                }
                if (!steps.hasData && date == today && !StepPrefs.enabled(ctx)) {
                    Text("Step counting is off. Turn it on in Me › Watch and steps.", fontSize = 12.sp, color = Sk.Muted)
                }
            }
        }
        if (date == today) item { MorningReport(vm, journal) }
        if (date == today) item { TonightPanel(vm, journal) }
        item { MiniQuests(g, plan, date == today, journal.day(date.minusDays(1)).night, onQuests) }
        item {
            Panel {
                PanelTitle("Food", "${g.eaten.roundToInt().grouped()} eaten · ${(g.budget - g.eaten).roundToInt().coerceAtLeast(0).grouped()} left")
                val periods = (BASE_PERIODS + day.items.map { it.period }).distinct().sortedBy { periodOrder(it) }
                periods.forEach { p ->
                    val items = day.items.filter { it.period == p }
                    val counted = items.filter { it.counted }
                    val expanded = p in open
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Sk.Line))
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = items.isNotEmpty()) { if (expanded) open.remove(p) else open.add(p) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(periodLabel(p), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (items.isEmpty()) "Nothing yet" else items.joinToString(", ") { it.name },
                                fontSize = 13.sp, color = Sk.Muted, maxLines = if (expanded) 3 else 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (items.isNotEmpty()) {
                            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(horizontal = 8.dp)) {
                                Text("${counted.sumOf { it.kcal ?: 0.0 }.roundToInt()} kcal", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text("${counted.sumOf { it.proteinG ?: 0.0 }.roundToInt()} g", fontSize = 12.sp, color = Sk.Protein)
                            }
                        }
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(Sk.Surface2).clickable { onAdd(p) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Add, "Add to ${periodLabel(p)}", tint = Sk.Text, modifier = Modifier.size(18.dp)) }
                    }
                    if (expanded) {
                        items.forEach { item ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { editing = item }
                                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, fontSize = 14.sp, color = if (item.counted) Sk.Text else Sk.Muted)
                                    val detail = listOfNotNull(
                                        item.qty?.let { q -> "${q.fmt()}${item.unit?.let { " $it" } ?: ""}" },
                                        item.qtyNote, if (!item.counted) "not counted" else null,
                                    ).joinToString(" · ")
                                    if (detail.isNotEmpty()) Text(detail, fontSize = 12.sp, color = Sk.Muted)
                                }
                                Text(item.kcal?.let { "${it.roundToInt()}" } ?: "?", fontSize = 13.sp,
                                    color = if (item.kcal == null) Sk.Food else Sk.Text, modifier = Modifier.padding(end = 56.dp))
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Panel(Modifier.weight(1f), onClick = { editingStats = true }) {
                    Text("Weight", fontSize = 12.sp, color = Sk.Muted)
                    Text(day.weightKg?.let { "${it.fmt()} kg" } ?: "Log weigh-in", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                Panel(Modifier.weight(1f), onClick = {
                    vm.updateDay(date) { it.copy(exercise = it.exercise.copy(strength = it.exercise.strength != true)) }
                }) {
                    Text("Strength", fontSize = 12.sp, color = Sk.Muted)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (g.strength) Icon(Icons.Filled.Check, null, tint = Sk.Move, modifier = Modifier.size(18.dp))
                        Text(if (g.strength) " Done" else "Tap when done", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        if (!day.notes.isNullOrBlank()) {
            item { Panel(onClick = { editingStats = true }) { Text(day.notes ?: "", fontSize = 13.sp, color = Sk.Muted) } }
        }
    }

    editing?.let { item ->
        ItemDialog(
            initial = item, isNew = false,
            onSave = { vm.saveItem(date, it); editing = null },
            onDelete = { vm.deleteItem(date, item.id); editing = null },
            onDismiss = { editing = null },
        )
    }
    if (editingStats) {
        StatsDialog(day = day, onSave = { u -> vm.updateDay(date) { u }; editingStats = false }, onDismiss = { editingStats = false })
    }
}

@Composable
private fun RingStat(label: String, f: Float, color: Color, sub: String, modifier: Modifier, onClick: (() -> Unit)? = null) {
    Column(
        (if (onClick != null) modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick) else modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Ring(f, color, 64.dp, 7.dp) {
            Text("${(f.coerceAtLeast(0f) * 100).roundToInt()}%", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(sub, fontSize = 11.sp, color = Sk.Muted, textAlign = TextAlign.Center, lineHeight = 14.sp)
    }
}

@Composable
private fun MiniQuests(g: DayGoals, plan: Plan, isToday: Boolean, lastNight: app.sutrika.Night?, onQuests: () -> Unit) {
    val nightLine = lastNight?.takeIf { it.away != true }?.let { n ->
        Triple("Phone down last night", n.phoneDown == true,
            when (n.phoneDown) { null -> "couldn't check"; false -> "on ${n.minutesOn ?: 0} min after bedtime"; else -> "done" })
    }
    val list = listOfNotNull(
        nightLine,
        Triple("Protein floor, ${plan.proteinFloorG} g", g.proteinHit == true,
            "${(plan.proteinFloorG - g.protein).roundToInt().coerceAtLeast(0)} g to go"),
        Triple("Steady walk, ${g.levelMin} min", g.walk == true, "${(g.levelMin - g.walkMin).coerceAtLeast(0)} min to go"),
        Triple("Strength", g.strength, if (isToday) "tap the tile below" else "not logged"),
        Triple("Sleep ${plan.sleepHours.fmt()} h", g.sleep == true, if (g.sleepHours == null) "log it" else "${g.sleepHours.fmt()} h"),
    )
    val done = list.count { it.second }
    Panel(onClick = onQuests) {
        PanelTitle("Quests", "$done of ${list.size}", Sk.Food)
        Bar(done.toFloat() / list.size, Sk.Food)
        val openOnes = list.filter { !it.second }
        if (openOnes.isEmpty()) Text("All done for the day", fontSize = 13.sp, color = Sk.Move)
        else Text("Still open", fontSize = 12.sp, color = Sk.Muted)
        openOnes.forEach { q ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(16.dp).clip(CircleShape).background(Sk.Line))
                Spacer(Modifier.width(10.dp))
                Text(q.first, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(q.third, fontSize = 12.sp, color = Sk.Muted)
            }
        }
        Text("XP, streaks and chests arrive with the game update", fontSize = 12.sp, color = Sk.Muted)
    }
}


@Composable
private fun MorningReport(vm: MainViewModel, journal: app.sutrika.Journal) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val saved by vm.saved.collectAsState()
    val now = java.time.LocalDateTime.now()
    val today = now.toLocalDate()
    val night = journal.day(today.minusDays(1)).night
    val upcoming = app.sutrika.Rules.upcoming(journal.plan)
    val trip = journal.trips.firstOrNull { t ->
        runCatching { !java.time.LocalDate.parse(t.to).isBefore(today) }.getOrDefault(false)
    }
    val family = remember(now.hour) { runCatching { app.sutrika.Guardians.recent(ctx) }.getOrDefault(emptyList()) }
    val resetAt = remember(now.hour) { runCatching { app.sutrika.Guardians.load(ctx).resetAt }.getOrNull() }
    val lastPass = journal.passOn(today.minusDays(1))
    val lines = listOfNotNull(
        if (now.hour < 12) app.sutrika.steps.nightLine(night) else null,
        if (now.hour < 12) lastPass?.let { "Late pass last night: ${it.reason}" + (it.family?.let { f -> " (unlocked by $f)" } ?: "") } else null,
        resetAt?.let { "Family codes reset on ${it.replace('T', ' ').take(16)}" },
    ) + family.map { it.text } + listOfNotNull(
        upcoming?.let { "Bedtime from ${it.from}: Sun–Thu ${it.bedWeekday}, Fri–Sat ${it.bedWeekend}" },
        trip?.let { "Travel pause ${it.from} to ${it.to}" },
    )
    if (lines.isEmpty() && saved.isEmpty()) return
    Panel {
        PanelTitle(if (now.hour < 12) "Morning report" else "Notes", if (saved.isEmpty()) "" else "${saved.size} saved")
        lines.forEach { Text(it, fontSize = 14.sp) }
        saved.reversed().take(5).forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(s.text, fontSize = 13.sp, color = Sk.Protein, maxLines = 2,
                    modifier = Modifier.weight(1f).clickable { app.sutrika.SavedLinks.open(ctx, s) })
                TextButton(onClick = { vm.removeSaved(s.id) }) { Text("Done") }
            }
        }
    }
}

@Composable
private fun TonightPanel(vm: MainViewModel, journal: app.sutrika.Journal) {
    val now = java.time.LocalDateTime.now()
    val tonight = app.sutrika.steps.Nights.key(now)
    val bed = app.sutrika.Rules.bedtimeTonight(journal.plan, now)
    val pass = journal.passOn(tonight)
    val away = journal.awayOn(tonight)
    if (away || (now.hour in 7..11 && pass == null)) return
    var asking by remember { mutableStateOf(false) }
    val balance = vm.passBalance()
    val hm = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
    Panel {
        PanelTitle("Tonight", "${balance.fmt()} late pass${if (balance == 1.0) "" else "es"} left")
        if (pass != null) {
            Text("Bedtime ${bed.plusMinutes(pass.minutes.toLong()).format(hm)} (late pass)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(pass.reason + (pass.family?.let { " · unlocked by $it" } ?: ""), fontSize = 12.sp, color = Sk.Muted)
        } else {
            Text("Bedtime ${bed.format(hm)}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (now.isBefore(bed)) TextButton(onClick = { asking = true }, contentPadding = PaddingValues(0.dp)) {
                Text("Take a late pass (+60 min)", color = Sk.Food)
            }
        }
    }
    if (asking) LatePassDialog(vm, balance < 1.0) { asking = false }
}

@Composable
private fun LatePassDialog(vm: MainViewModel, needCode: Boolean, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var reason by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Late pass") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bedtime moves 60 minutes later tonight. Your reason shows in tomorrow's morning report.", fontSize = 13.sp)
                androidx.compose.material3.OutlinedTextField(reason, { reason = it }, label = { Text("Why tonight?") })
                if (needCode) {
                    Text("No passes left this week. Call a family member for their current pass code.", fontSize = 13.sp, color = Sk.Food)
                    androidx.compose.material3.OutlinedTextField(code, { code = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Family pass code") }, singleLine = true)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val msg = vm.takePass(reason, code)
                android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                if (msg.startsWith("Late pass taken")) onClose()
            }) { Text("Take pass") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
