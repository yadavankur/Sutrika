package app.sutrika

import android.content.Context
import app.sutrika.health.StepRec
import app.sutrika.steps.LEVELS
import app.sutrika.steps.analyse
import app.sutrika.steps.levelIndex
import app.sutrika.steps.mergedDay
import app.sutrika.steps.weekStart
import java.time.LocalDate

data class DayGoals(
    val date: LocalDate,
    val hasFood: Boolean,
    val eaten: Double,
    val budget: Double,
    val protein: Double,
    val food: Boolean?,
    val proteinHit: Boolean?,
    val walk: Boolean?,
    val walkMin: Int,
    val levelMin: Int,
    val steps: Int,
    val strength: Boolean,
    val sleep: Boolean?,
    val sleepHours: Double?,
    val weight: Double?,
    val phoneDown: Boolean?,
    val night: app.sutrika.Night?,
) {
    val hits: Int get() = listOf(food, proteinHit, walk, sleep).count { it == true } + if (strength) 1 else 0
}

fun goalsFor(ctx: Context, j: Journal, dates: List<LocalDate>, watch: Map<LocalDate, List<StepRec>>): List<DayGoals> {
    val levels = HashMap<LocalDate, Int>()
    val plan = j.plan
    return dates.map { d ->
        val day = j.day(d)
        val merged = mergedDay(ctx, d, watch)
        val best = analyse(merged.minutes).bestSteadyMin
        val lvl = LEVELS[levels.getOrPut(weekStart(d)) { levelIndex(ctx, d) }]
        val hasFood = day.items.isNotEmpty() || day.totals != null
        val eaten = day.eatenKcal()
        val budget = plan.budget(day)
        val protein = day.eatenProtein()
        val hours = day.sleep?.hours
        DayGoals(
            date = d,
            hasFood = hasFood,
            eaten = eaten,
            budget = budget,
            protein = protein,
            food = if (hasFood) eaten <= budget else null,
            proteinHit = if (hasFood) protein >= plan.proteinFloorG else null,
            walk = if (merged.steps > 0) best >= lvl else null,
            walkMin = best,
            levelMin = lvl,
            steps = merged.steps,
            strength = day.exercise.strength == true,
            sleep = hours?.let { it >= plan.sleepHours },
            sleepHours = hours,
            weight = day.weightKg,
            phoneDown = day.night?.phoneDown,
            night = day.night,
        )
    }
}
