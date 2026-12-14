package app.sutrika.steps

import android.content.Context
import app.sutrika.Night
import app.sutrika.Plan
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object Nights {

    const val GRACE_MIN = 5L
    const val MIN_USE_MIN = 2L
    private val HM = DateTimeFormatter.ofPattern("HH:mm")

    fun key(now: LocalDateTime): LocalDate =
        if (now.hour < 7) now.toLocalDate().minusDays(1) else now.toLocalDate()

    private fun inWindow(now: LocalDateTime) = now.hour >= 18 || now.hour < 7

    fun bedtime(plan: Plan, d: LocalDate): LocalTime {
        val weekend = d.dayOfWeek == DayOfWeek.FRIDAY || d.dayOfWeek == DayOfWeek.SATURDAY
        val raw = if (weekend) plan.bedWeekend else plan.bedWeekday
        return runCatching { LocalTime.parse(raw) }.getOrElse { LocalTime.of(22, 30) }
    }

    private fun file(ctx: Context, d: LocalDate) = File(File(ctx.filesDir, "nights").apply { mkdirs() }, "$d.txt")

    @Synchronized
    fun record(ctx: Context, kind: Char, now: LocalDateTime = LocalDateTime.now()) {
        if (!inWindow(now)) return
        runCatching {
            file(ctx, key(now)).appendText("${now.withSecond(0).withNano(0)},$kind\n")
        }
    }

    fun result(ctx: Context, plan: Plan, d: LocalDate): Night? {
        val f = file(ctx, d)
        if (!f.exists()) return null
        val events = f.readLines().mapNotNull { line ->
            val p = line.split(',')
            val t = runCatching { LocalDateTime.parse(p[0]) }.getOrNull() ?: return@mapNotNull null
            t to (p.getOrNull(1)?.firstOrNull() ?: return@mapNotNull null)
        }.sortedBy { it.first }
        if (events.isEmpty()) return null

        val uses = mutableListOf<Pair<LocalDateTime, LocalDateTime>>()
        var start: LocalDateTime? = null
        var last: LocalDateTime? = null
        events.forEach { (t, k) ->
            when (k) {
                'U', 'T' -> { if (start == null) start = t; last = t }
                'O' -> { start?.let { uses += it to t }; start = null; last = null }
            }
        }
        start?.let { s -> uses += s to (last ?: s) }

        val bed = d.atTime(bedtime(plan, d))
        val end = d.plusDays(1).atTime(4, 0)
        val lastOn = uses
            .filter { Duration.between(it.first, it.second).toMinutes() >= MIN_USE_MIN }
            .filter { it.second.isAfter(bed) && it.first.isBefore(end) }
            .maxOfOrNull { if (it.second.isAfter(end)) end else it.second }
        val minutesOn = lastOn?.let { Duration.between(bed, it).toMinutes().coerceAtLeast(0) } ?: 0L
        return Night(
            bedtime = bed.toLocalTime().format(HM),
            phoneDownAt = (lastOn ?: bed).toLocalTime().format(HM),
            phoneDown = minutesOn <= GRACE_MIN,
            minutesOn = minutesOn.toInt(),
            coverage = null,
        )
    }

    fun finished(d: LocalDate, now: LocalDateTime = LocalDateTime.now()): Boolean =
        !now.isBefore(d.plusDays(1).atTime(4, 0))

    fun pending(ctx: Context): List<LocalDate> =
        File(ctx.filesDir, "nights").listFiles()
            ?.mapNotNull { runCatching { LocalDate.parse(it.name.removeSuffix(".txt")) }.getOrNull() }
            ?.filter { finished(it) }
            ?.sorted() ?: emptyList()
}
