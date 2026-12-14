package app.sutrika.steps

import android.content.Context
import app.sutrika.health.MergedDay
import app.sutrika.health.StepRec
import app.sutrika.health.mergeDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

val LEVELS = listOf(10, 15, 20, 30)
const val WEEK_GOAL = 5
const val MOVING = 60
const val BRISK = 95
const val STRIDE_M = 0.75

data class DayWalk(val steps: Int, val bestSteadyMin: Int, val bestSteps: Int)

data class StepsInfo(
    val day: DayWalk,
    val levelIndex: Int,
    val walked: Boolean,
    val weekDays: Int,
    val hasData: Boolean,
    val phoneSteps: Int = 0,
    val watchSteps: Int = 0,
    val watchHours: Int = 0,
) {
    val levelMin: Int get() = LEVELS[levelIndex]
    val walkKm: Double get() = Math.round(day.bestSteps * STRIDE_M / 100.0) / 10.0
}

fun analyse(m: IntArray): DayWalk {
    var best = 0
    var bestSteps = 0
    var i = 0
    while (i < m.size) {
        if (m[i] < MOVING) { i++; continue }
        var last = i
        var j = i
        while (j + 1 < m.size) {
            val n = j + 1
            if (m[n] >= MOVING) { last = n; j = n } else if (n - last <= 2) j = n else break
        }
        val len = last - i + 1
        val brisk = (i..last).count { m[it] >= BRISK }
        if (brisk >= 0.7 * len && len > best) {
            best = len
            bestSteps = (i..last).sumOf { m[it] }
        }
        i = last + 1
    }
    return DayWalk(m.sum(), best, bestSteps)
}

fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

fun levelIndex(ctx: Context, date: LocalDate): Int {
    val first = StepStore.dates(ctx).firstOrNull() ?: return 0
    var idx = 0
    var good = 0
    var empty = 0
    var w = weekStart(first)
    val current = weekStart(date)
    while (w.isBefore(current)) {
        val lvl = LEVELS[idx]
        val days = (0..6).count { analyse(StepStore.read(ctx, w.plusDays(it.toLong()))).bestSteadyMin >= lvl }
        when {
            days >= WEEK_GOAL -> { good++; empty = 0 }
            days <= 1 -> { empty++; good = 0 }
            else -> { good = 0; empty = 0 }
        }
        if (good >= 2 && idx < LEVELS.lastIndex) { idx++; good = 0 }
        if (empty >= 2 && idx > 0) { idx--; empty = 0 }
        w = w.plusWeeks(1)
    }
    return idx
}

fun mergedDay(ctx: Context, date: LocalDate, watch: Map<LocalDate, List<StepRec>>): MergedDay =
    mergeDay(StepStore.read(ctx, date), watch[date].orEmpty(), date)

fun stepsInfo(ctx: Context, date: LocalDate, watch: Map<LocalDate, List<StepRec>> = emptyMap()): StepsInfo {
    val m = mergedDay(ctx, date, watch)
    val d = analyse(m.minutes).copy(steps = m.steps)
    val idx = levelIndex(ctx, date)
    val lvl = LEVELS[idx]
    val ws = weekStart(date)
    val days = (0..6).map { ws.plusDays(it.toLong()) }
        .filter { !it.isAfter(date) }
        .count { it == date && d.bestSteadyMin >= lvl || it != date && analyse(mergedDay(ctx, it, watch).minutes).bestSteadyMin >= lvl }
    return StepsInfo(d, idx, d.bestSteadyMin >= lvl, days, m.steps > 0, m.phoneSteps, m.watchSteps, m.watchHours)
}
