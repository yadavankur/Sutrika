package app.sutrika.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sutrika.MainViewModel
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy")
private val SHADES = listOf(Color(0xFF222631), Color(0xFF3D3320), Color(0xFF6B5326), Color(0xFFA47A2E), Color(0xFFD69E3C), Color(0xFFF5B748))

private val SECTIONS = listOf(
    Triple("setup", "Setup checklist", "What's on, what still needs a tap"),
    Triple("plan", "Plan and targets", "Calories, protein, sleep, bedtimes, plan length"),
    Triple("travel", "Travel pause", "Nights away, set a day ahead"),
    Triple("saved", "Saved for tomorrow", "Links you parked at night"),
    Triple("family", "Family codes", "Guardians who can unlock a late pass"),
    Triple("steps", "Watch and steps", "Health Connect, phone step counter, step files"),
    Triple("bridge", "Termux bridge", "Share today with the nag daemon, get night results"),
    Triple("gemini", "Gemini prompt", "Copy the plate-photo prompt"),
    Triple("backup", "Backup and import", "Save, share, import logs"),
    Triple("about", "About Sutrika", "Version and build"),
)

@Composable
fun MeScreen(vm: MainViewModel, onOpenDay: (LocalDate) -> Unit) {
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    val current = section
    if (current != null) {
        BackHandler { section = null }
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                IconButton(onClick = { section = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Sk.Text) }
                Text(SECTIONS.first { it.first == current }.second, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            SettingsScreen(vm, current) { section = it }
        }
        return
    }

    val journal by vm.journal.collectAsState()
    val tick by vm.tick.collectAsState()
    val watch by vm.watch.collectAsState()
    val today = LocalDate.now()
    var monthStr by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val month = YearMonth.parse(monthStr)
    val dates = remember(month) { (1..month.lengthOfMonth()).map { month.atDay(it) } }
    LaunchedEffect(month) { vm.refreshWatch(month.atDay(1), month.atEndOfMonth()) }
    val goals = remember(month, journal, watch, tick) { vm.goals(dates.filter { !it.isAfter(today) }) }
    val lead = month.atDay(1).dayOfWeek.value - 1

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("Me")
        Panel {
            Text("Level and XP arrive with the game update", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            val logged = journal.days.count { it.items.isNotEmpty() || it.totals != null }
            val weighIns = journal.days.count { it.weightKg != null }
            val strength = journal.days.count { it.exercise.strength == true }
            Text("Days logged $logged · Weigh-ins $weighIns · Strength days $strength", fontSize = 13.sp, color = Sk.Muted)
        }
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(month.format(MONTH), fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { monthStr = month.minusMonths(1).toString() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month", tint = Sk.Text)
                }
                val last = month >= YearMonth.from(today)
                IconButton(onClick = { monthStr = month.plusMonths(1).toString() }, enabled = !last) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month", tint = if (last) Sk.Dim else Sk.Text)
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                    Text(it, fontSize = 11.sp, color = Sk.Muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            val cells = List(lead) { null } + dates
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0 until 7).forEach { i ->
                        val d = week.getOrNull(i)
                        val g = d?.let { dd -> goals.firstOrNull { it.date == dd } }
                        val future = d != null && d.isAfter(today)
                        val shade = if (g == null) Color.Transparent else SHADES[g.hits.coerceIn(0, 5)]
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(shade)
                                .then(if (d == today) Modifier.border(2.dp, Sk.Text, RoundedCornerShape(10.dp)) else Modifier)
                                .clickable(enabled = d != null && !future) { d?.let(onOpenDay) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (d != null) Text("${d.dayOfMonth}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = when { future -> Sk.Dim; (g?.hits ?: 0) >= 4 -> Sk.Ink; else -> Sk.Text })
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Goals hit: 0 ", fontSize = 11.sp, color = Sk.Muted)
                SHADES.forEach { Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(it)) }
                Text(" 5", fontSize = 11.sp, color = Sk.Muted)
            }
            Text("Food in budget, protein floor, steady walk, strength, sleep target.", fontSize = 11.sp, color = Sk.Muted)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Sk.Surface)) {
            SECTIONS.forEachIndexed { i, (key, title, sub) ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Sk.Line))
                Row(Modifier.fillMaxWidth().clickable { section = key }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(sub, fontSize = 12.sp, color = Sk.Muted)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Sk.Muted)
                }
            }
        }
    }
}
