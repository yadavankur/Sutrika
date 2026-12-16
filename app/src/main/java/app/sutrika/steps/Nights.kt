package app.sutrika.steps

import android.content.Context
import app.sutrika.Night
import app.sutrika.Plan
import app.sutrika.Rules
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Nights {

    const val GRACE_MIN = 5L
    const val MIN_USE_MIN = 2L
    const val GAP_MIN = 15L
    const val UNSURE_MIN = 10L
    private val HM = DateTimeFormatter.ofPattern("HH:mm")

    fun key(now: LocalDateTime): LocalDate =
        if (now.hour < 7) now.toLocalDate().minusDays(1) else now.toLocalDate()

    private fun inWindow(now: LocalDateTime) = now.hour >= 18 || now.hour < 7

    fun bedtime(plan: Plan, d: LocalDate): LocalTime {
        val weekend = d.dayOfWeek == DayOfWeek.FRIDAY || d.dayOfWeek == DayOfWeek.SATURDAY
        val raw = Rules.bedOn(plan, d, weekend)
        return runCatching { LocalTime.parse(raw) }.getOrElse { LocalTime.of(22, 30) }
    }

    private fun file(ctx: Context, d: LocalDate) = File(File(ctx.filesDir, "nights").apply { mkdirs() }, "$d.txt")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("sutrika", Context.MODE_PRIVATE)

    fun alive(ctx: Context) {
        prefs(ctx).edit().putLong("last_alive", System.currentTimeMillis()).apply()
    }

    @Synchronized
    fun record(ctx: Context, kind: Char, now: LocalDateTime = LocalDateTime.now()) {
        alive(ctx)
        if (!inWindow(now)) return
        runCatching {
            file(ctx, key(now)).appendText("${now.withSecond(0).withNano(0)},$kind\n")
        }
    }

    @Synchronized
    fun serviceStarted(ctx: Context, now: LocalDateTime = LocalDateTime.now()) {
        val last = prefs(ctx).getLong("last_alive", 0L)
        alive(ctx)
        if (last <= 0L) return
        val from = Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDateTime()
        if (Duration.between(from, now).toMinutes() < GAP_MIN || from.isAfter(now)) return
        var d = from.toLocalDate().minusDays(1)
        while (!d.isAfter(now.toLocalDate())) {
            val s = d.atTime(18, 0)
            val e = d.plusDays(1).atTime(7, 0)
            if (from.isBefore(e) && now.isAfter(s)) {
                val g = if (from.isAfter(s)) from else s
                val r = if (now.isBefore(e)) now else e
                runCatching {
                    file(ctx, d).appendText("${g.withSecond(0).withNano(0)},G\n${r.withSecond(0).withNano(0)},S\n")
                }
            }
            d = d.plusDays(1)
        }
    }

    fun result(ctx: Context, plan: Plan, d: LocalDate, away: Boolean, extra: Int = 0, now: LocalDateTime = LocalDateTime.now()): Night? {
        val bed = d.atTime(bedtime(plan, d)).plusMinutes(extra.toLong())
        if (away) return Night(bedtime = bed.toLocalTime().format(HM), away = true)
        val f = file(ctx, d)
        if (!f.exists()) return null
        val events = f.readLines().mapNotNull { line ->
            val p = line.split(',')
            val t = runCatching { LocalDateTime.parse(p[0]) }.getOrNull() ?: return@mapNotNull null
            t to (p.getOrNull(1)?.firstOrNull() ?: return@mapNotNull null)
        }.sortedBy { it.first }
        if (events.isEmpty()) return null
        val end = d.plusDays(1).atTime(4, 0)
        val alive = Instant.ofEpochMilli(prefs(ctx).getLong("last_alive", 0L)).atZone(ZoneId.systemDefault()).toLocalDateTime()
        val closed = !now.isBefore(end) && (!alive.isBefore(end) || !now.isBefore(d.plusDays(1).atTime(12, 0)))
        if (!closed) return null

        val uses = mutableListOf<Pair<LocalDateTime, LocalDateTime>>()
        val gaps = mutableListOf<Pair<LocalDateTime, LocalDateTime>>()
        var start: LocalDateTime? = null
        var last: LocalDateTime? = null
        var gapStart: LocalDateTime? = null
        events.forEach { (t, k) ->
            when (k) {
                'U', 'T' -> { if (start == null) start = t; last = t }
                'O' -> { start?.let { uses += it to t }; start = null; last = null }
                'G' -> {
                    start?.let { s -> uses += s to (last ?: s) }
                    start = null; last = null
                    if (gapStart == null) gapStart = t
                }
                'S' -> { gapStart?.let { gaps += it to t }; gapStart = null }
            }
        }
        start?.let { s -> uses += s to (last ?: s) }
        gapStart?.let { gaps += it to end }

        val lastOn = uses
            .filter { Duration.between(it.first, it.second).toMinutes() >= MIN_USE_MIN }
            .filter { it.second.isAfter(bed) && it.first.isBefore(end) }
            .maxOfOrNull { if (it.second.isAfter(end)) end else it.second }
        val minutesOn = lastOn?.let { Duration.between(bed, it).toMinutes().coerceAtLeast(0) } ?: 0L

        val span = Duration.between(bed, end).toMinutes().coerceAtLeast(1)
        val blind = gaps.sumOf { (a, b) ->
            val s = if (a.isAfter(bed)) a else bed
            val e = if (b.isBefore(end)) b else end
            Duration.between(s, e).toMinutes().coerceAtLeast(0)
        }
        val evening = d.atTime(18, 0)
        val shown = gaps.filter { it.second.isAfter(evening) && it.first.isBefore(end) }
            .map { "${it.first.toLocalTime().format(HM)}–${it.second.toLocalTime().format(HM)}" }
        val down = minutesOn <= GRACE_MIN
        return Night(
            bedtime = bed.toLocalTime().format(HM),
            phoneDownAt = (lastOn ?: bed).toLocalTime().format(HM),
            phoneDown = if (!down) false else if (blind > UNSURE_MIN) null else true,
            minutesOn = minutesOn.toInt(),
            coverage = ((span - blind).toDouble() / span).coerceIn(0.0, 1.0),
            gaps = shown.ifEmpty { null },
        )
    }

    fun pending(ctx: Context, now: LocalDateTime = LocalDateTime.now()): List<LocalDate> =
        File(ctx.filesDir, "nights").listFiles()
            ?.mapNotNull { runCatching { LocalDate.parse(it.name.removeSuffix(".txt")) }.getOrNull() }
            ?.filter { !now.isBefore(it.plusDays(1).atTime(4, 0)) }
            ?.sorted() ?: emptyList()
}
