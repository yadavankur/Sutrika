package app.sutrika

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.UUID
import kotlin.math.max

val SutrikaJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
    prettyPrint = true
    isLenient = true
    coerceInputValues = true
}

@Serializable
data class Plan(
    val name: String = "Plan",
    val start: String = LocalDate.now().toString(),
    val days: Int = 49,
    @SerialName("kcal_min") val kcalMin: Int = 1800,
    @SerialName("kcal_max") val kcalMax: Int = 2000,
    @SerialName("protein_g") val proteinG: Int = 120,
    @SerialName("protein_floor_g") val proteinFloorG: Int = 100,
    @SerialName("walk_kcal_per_km") val walkKcalPerKm: Int = 50,
    @SerialName("strength_kcal") val strengthKcal: Int = 150,
    @SerialName("eat_back_pct") val eatBackPct: Int = 100,
    @SerialName("sleep_hours") val sleepHours: Double = 7.5,
    @SerialName("bed_weekday") val bedWeekday: String = "22:30",
    @SerialName("bed_weekend") val bedWeekend: String = "23:30",
    val strength: String = "",
    @SerialName("bed_changes") val bedChanges: List<BedChange> = emptyList(),
)

@Serializable
data class BedChange(
    val from: String,
    @SerialName("bed_weekday") val bedWeekday: String,
    @SerialName("bed_weekend") val bedWeekend: String,
)

@Serializable
data class Trip(
    val id: String = UUID.randomUUID().toString(),
    val from: String,
    val to: String,
)

@Serializable
data class Item(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val period: String = "",
    val qty: Double? = null,
    val unit: String? = null,
    @SerialName("qty_note") val qtyNote: String? = null,
    val kcal: Double? = null,
    @SerialName("protein_g") val proteinG: Double? = null,
    val source: String? = null,
    val counted: Boolean = true,
)

@Serializable
data class Exercise(
    val strength: Boolean? = null,
    @SerialName("walk_km") val walkKm: Double? = null,
)

@Serializable
data class Sleep(
    val hours: Double? = null,
    val score: Int? = null,
)

@Serializable
data class Totals(
    val kcal: Double? = null,
    @SerialName("protein_g") val proteinG: Double? = null,
)

@Serializable
data class Night(
    val bedtime: String? = null,
    @SerialName("phone_down_at") val phoneDownAt: String? = null,
    @SerialName("phone_down") val phoneDown: Boolean? = null,
    @SerialName("minutes_on_after_bedtime") val minutesOn: Int? = null,
    val coverage: Double? = null,
    @SerialName("in_bed_at") val inBedAt: String? = null,
    @SerialName("wake_at") val wakeAt: String? = null,
    val away: Boolean? = null,
    val gaps: List<String>? = null,
)

@Serializable
data class Day(
    val date: String,
    val items: List<Item> = emptyList(),
    val exercise: Exercise = Exercise(),
    val sleep: Sleep? = null,
    @SerialName("weight_kg") val weightKg: Double? = null,
    val notes: String? = null,
    val totals: Totals? = null,
    val night: Night? = null,
)

@Serializable
data class Journal(
    val schema: String = "sutrika.log/1",
    val plan: Plan = Plan(),
    val days: List<Day> = emptyList(),
    val trips: List<Trip> = emptyList(),
    val passes: List<LatePass> = emptyList(),
)

@Serializable
data class LatePass(
    val date: String,
    val reason: String,
    val minutes: Int = 60,
    val family: String? = null,
    val at: String = java.time.LocalDateTime.now().withNano(0).toString(),
)

fun Journal.passOn(d: LocalDate): LatePass? = passes.lastOrNull { it.date == d.toString() }

fun Journal.awayOn(d: LocalDate): Boolean = trips.any { t ->
    runCatching { !d.isBefore(LocalDate.parse(t.from)) && !d.isAfter(LocalDate.parse(t.to)) }.getOrDefault(false)
}


val PERIODS = listOf("morning", "brunch", "midday", "afternoon", "evening", "late_evening", "late_night")

fun periodOrder(p: String): Int = PERIODS.indexOf(p).let { if (it < 0) 99 else it }

fun periodLabel(p: String): String =
    if (p.isBlank()) "Other" else p.replace('_', ' ').replaceFirstChar { it.uppercase() }

fun periodForNow(now: LocalTime = LocalTime.now()): String = when (now.hour) {
    in 4..10 -> "morning"
    in 11..14 -> "midday"
    in 15..17 -> "afternoon"
    in 18..21 -> "evening"
    else -> "late_night"
}

fun normalisePeriod(raw: String?): String? {
    val p = raw?.trim()?.lowercase()?.replace(' ', '_')?.replace('-', '_') ?: return null
    if (p.isEmpty()) return null
    return when (p) {
        "breakfast" -> "morning"
        "lunch" -> "midday"
        "dinner" -> "evening"
        "snack", "snacks" -> "afternoon"
        "night", "late" -> "late_night"
        else -> p
    }
}


fun Day.itemKcal(): Double = items.filter { it.counted }.sumOf { it.kcal ?: 0.0 }
fun Day.itemProtein(): Double = items.filter { it.counted }.sumOf { it.proteinG ?: 0.0 }

fun Day.eatenKcal(): Double = max(totals?.kcal ?: 0.0, itemKcal())
fun Day.eatenProtein(): Double = max(totals?.proteinG ?: 0.0, itemProtein())
fun Day.unknownCount(): Int = items.count { it.counted && it.kcal == null }

fun Day.hasData(): Boolean =
    items.isNotEmpty() || exercise.strength == true || (exercise.walkKm ?: 0.0) > 0 ||
        sleep != null || weightKg != null || !notes.isNullOrBlank()

fun Plan.earnedBoost(day: Day): Double =
    (day.exercise.walkKm ?: 0.0) * walkKcalPerKm + if (day.exercise.strength == true) strengthKcal else 0

fun Plan.boost(day: Day): Double = earnedBoost(day) * eatBackPct.coerceIn(0, 100) / 100.0

fun Plan.budget(day: Day): Double = kcalMax + boost(day)

fun Plan.startDate(): LocalDate = runCatching { LocalDate.parse(start) }.getOrElse { LocalDate.now() }

fun Plan.dayNumber(date: LocalDate): Long = ChronoUnit.DAYS.between(startDate(), date) + 1

fun Plan.dayLabel(date: LocalDate): String {
    val n = dayNumber(date)
    return when {
        n < 1 -> "Plan starts in ${-n + 1} day${if (n == 0L) "" else "s"}"
        n <= days -> "Day $n of $days"
        else -> "Day $n · plan finished"
    }
}


fun Journal.day(date: LocalDate): Day = days.find { it.date == date.toString() } ?: Day(date.toString())

fun Journal.withDay(day: Day): Journal =
    copy(days = (days.filter { it.date != day.date } + day).sortedBy { it.date })


fun Double.fmt(): String =
    if (this % 1.0 == 0.0) this.toLong().toString() else String.format(java.util.Locale.US, "%.1f", this)

fun String.toNum(): Double? = trim().replace(',', '.').toDoubleOrNull()

fun Int.grouped(): String = String.format(java.util.Locale.US, "%,d", this)

fun Journal.recentFoods(limit: Int = 12): List<Item> =
    days.sortedByDescending { it.date }
        .flatMap { it.items.reversed() }
        .filter { it.kcal != null }
        .groupBy { it.name.trim().lowercase() }
        .map { (_, list) -> list.first() to list.size }
        .sortedByDescending { it.second }
        .take(limit)
        .map { it.first }

data class WeekStats(
    val start: LocalDate,
    val foodDays: Int,
    val avgKcal: Double,
    val avgProtein: Double,
    val floorDays: Int,
    val strengthDays: Int,
    val walkKm: Double,
    val avgSleep: Double?,
    val weight: Double?,
)

fun Journal.weeks(): List<WeekStats> =
    days.groupBy { LocalDate.parse(it.date).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
        .map { (start, ds) ->
            val food = ds.filter { it.items.isNotEmpty() || it.totals != null }
            val sleeps = ds.mapNotNull { it.sleep?.hours }
            WeekStats(
                start = start,
                foodDays = food.size,
                avgKcal = if (food.isEmpty()) 0.0 else food.sumOf { it.eatenKcal() } / food.size,
                avgProtein = if (food.isEmpty()) 0.0 else food.sumOf { it.eatenProtein() } / food.size,
                floorDays = food.count { it.eatenProtein() >= plan.proteinFloorG },
                strengthDays = ds.count { it.exercise.strength == true },
                walkKm = ds.sumOf { it.exercise.walkKm ?: 0.0 },
                avgSleep = if (sleeps.isEmpty()) null else sleeps.average(),
                weight = ds.sortedBy { it.date }.lastOrNull { it.weightKg != null }?.weightKg,
            )
        }
        .filter { it.foodDays > 0 || it.weight != null || it.strengthDays > 0 || it.walkKm > 0 || it.avgSleep != null }
        .sortedByDescending { it.start }
