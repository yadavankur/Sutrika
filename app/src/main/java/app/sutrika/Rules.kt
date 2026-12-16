package app.sutrika

import app.sutrika.steps.Nights
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object Rules {

    const val WINDOW = "06:00–18:00 (Fri–Sat until 20:00)"
    private val DAY = DateTimeFormatter.ofPattern("EEE d MMM")

    fun daytime(now: LocalDateTime = LocalDateTime.now()): Boolean {
        val weekend = now.dayOfWeek == DayOfWeek.FRIDAY || now.dayOfWeek == DayOfWeek.SATURDAY
        return now.hour >= 6 && now.hour < if (weekend) 20 else 18
    }

    fun minutes(raw: String): Int? = runCatching { LocalTime.parse(raw.trim()) }.getOrNull()?.let {
        val m = it.hour * 60 + it.minute
        if (it.hour < 12) m + 1440 else m
    }

    fun bedOn(plan: Plan, d: LocalDate, weekend: Boolean): String {
        val c = plan.bedChanges
            .withIndex()
            .filter { runCatching { !d.isBefore(LocalDate.parse(it.value.from)) }.getOrDefault(false) }
            .maxWithOrNull(compareBy<IndexedValue<BedChange>>({ it.value.from }, { it.index }))
            ?.value
        return if (c != null) (if (weekend) c.bedWeekend else c.bedWeekday)
        else (if (weekend) plan.bedWeekend else plan.bedWeekday)
    }

    fun upcoming(plan: Plan, now: LocalDateTime = LocalDateTime.now()): BedChange? {
        val tonight = Nights.key(now)
        return plan.bedChanges.lastOrNull { runCatching { LocalDate.parse(it.from).isAfter(tonight) }.getOrDefault(false) }
    }

    data class BedResult(val plan: Plan, val message: String)

    fun setBedtimes(plan: Plan, wd: String, we: String, now: LocalDateTime = LocalDateTime.now()): BedResult {
        val tonight = Nights.key(now)
        val next = tonight.plusDays(1)
        val day = daytime(now)
        var refused = false
        var delayed = false
        fun pick(new: String, weekend: Boolean): Pair<String, String> {
            val cur = bedOn(plan, tonight, weekend)
            val fut = bedOn(plan, next, weekend)
            val n = minutes(new) ?: return cur to fut
            val c = minutes(cur) ?: return new to new
            val f = minutes(fut) ?: return cur to new
            return when {
                n <= c -> new to new
                n <= f -> cur to new
                day -> { delayed = true; cur to new }
                else -> { refused = true; cur to fut }
            }
        }
        val (tWd, nWd) = pick(wd.trim(), false)
        val (tWe, nWe) = pick(we.trim(), true)
        val kept = plan.bedChanges.filter { runCatching { !LocalDate.parse(it.from).isAfter(tonight) }.getOrDefault(false) }
        val base = plan.copy(bedChanges = kept)
        val changes = kept.toMutableList()
        if (bedOn(base, tonight, false) != tWd || bedOn(base, tonight, true) != tWe) {
            changes += BedChange(tonight.toString(), tWd, tWe)
        }
        if (nWd != tWd || nWe != tWe) changes += BedChange(next.toString(), nWd, nWe)
        val msg = when {
            refused -> "Later bedtimes can only be set $WINDOW. Earlier changes saved."
            delayed -> "Later bedtime starts ${next.format(DAY)}. Earlier changes apply tonight."
            else -> "Bedtimes saved"
        }
        return BedResult(plan.copy(bedChanges = changes), msg)
    }

    fun tripError(j: Journal, from: LocalDate?, to: LocalDate?, now: LocalDateTime = LocalDateTime.now()): String? {
        val tomorrow = Nights.key(now).plusDays(1)
        return when {
            from == null || to == null -> "Dates should look like 2026-12-19"
            !daytime(now) -> "Travel pauses can only be set $WINDOW"
            from.isBefore(tomorrow) -> "A travel pause has to start tomorrow or later"
            to.isBefore(from) -> "The last night is before the first"
            to.isAfter(from.plusDays(60)) -> "Keep a pause to 60 nights or less"
            else -> null
        }
    }

    fun endTrip(j: Journal, id: String, now: LocalDateTime = LocalDateTime.now()): Journal {
        val tonight = Nights.key(now)
        val trips = j.trips.mapNotNull { t ->
            if (t.id != id) return@mapNotNull t
            val from = runCatching { LocalDate.parse(t.from) }.getOrNull() ?: return@mapNotNull null
            val last = tonight.minusDays(1)
            val to = runCatching { LocalDate.parse(t.to) }.getOrDefault(last)
            if (last.isBefore(from)) null else t.copy(to = (if (to.isBefore(last)) to else last).toString())
        }
        return j.copy(trips = trips)
    }

    const val PASS_MAX = 2.0
    const val PASS_WEEKLY = 0.5

    fun passBalance(j: Journal, epoch: LocalDate, today: LocalDate = LocalDate.now()): Double {
        var bal = PASS_MAX
        val used = j.passes.filter { it.family == null }.groupBy { it.date }
        var d = epoch
        while (!d.isAfter(today)) {
            if (d != epoch && d.dayOfWeek == DayOfWeek.MONDAY) bal = minOf(PASS_MAX, bal + PASS_WEEKLY)
            bal -= (used[d.toString()]?.size ?: 0)
            d = d.plusDays(1)
        }
        return bal
    }

    fun bedtimeTonight(plan: Plan, now: LocalDateTime = LocalDateTime.now()): LocalDateTime {
        val tonight = Nights.key(now)
        return tonight.atTime(Nights.bedtime(plan, tonight))
    }

    fun passError(j: Journal, reason: String, now: LocalDateTime = LocalDateTime.now()): String? {
        val tonight = Nights.key(now)
        return when {
            j.passOn(tonight) != null -> "Tonight already has a late pass"
            j.awayOn(tonight) -> "Tonight is a travel pause"
            !now.isBefore(bedtimeTonight(j.plan, now)) -> "Late passes have to be taken before bedtime"
            reason.trim().length < 10 -> "Write a reason (a few words)"
            else -> null
        }
    }
}
