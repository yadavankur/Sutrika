package app.sutrika.health

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

const val FINE_RECORD_MIN = 5

data class MergedDay(
    val minutes: IntArray,
    val steps: Int,
    val phoneSteps: Int,
    val watchSteps: Int,
    val watchHours: Int,
)

private fun spread(
    s: Instant, e: Instant, perMs: Double, dayStart: Instant, slotMs: Long, slots: Int, into: DoubleArray,
) {
    var t = max(s.toEpochMilli(), dayStart.toEpochMilli())
    val end = min(e.toEpochMilli(), dayStart.toEpochMilli() + slotMs * slots)
    while (t < end) {
        val idx = ((t - dayStart.toEpochMilli()) / slotMs).toInt()
        val slotEnd = dayStart.toEpochMilli() + (idx + 1) * slotMs
        val upto = min(end, slotEnd)
        if (idx in 0 until slots) into[idx] += perMs * (upto - t)
        t = upto
    }
}

fun mergeDay(phone: IntArray, watchRecs: List<StepRec>, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): MergedDay {
    val dayStart = date.atStartOfDay(zone).toInstant()
    val wHour = DoubleArray(24)
    val wMin = DoubleArray(1440)
    val coarse = BooleanArray(24)
    watchRecs.forEach { r ->
        val ms = max(1L, Duration.between(r.start, r.end).toMillis())
        val perMs = r.count.toDouble() / ms
        spread(r.start, r.end, perMs, dayStart, 3_600_000L, 24, wHour)
        if (ms <= FINE_RECORD_MIN * 60_000L) {
            spread(r.start, r.end, perMs, dayStart, 60_000L, 1440, wMin)
        } else {
            val h = DoubleArray(24)
            spread(r.start, r.end, 1.0, dayStart, 3_600_000L, 24, h)
            h.forEachIndexed { i, v -> if (v > 0) coarse[i] = true }
        }
    }
    val out = IntArray(1440)
    var total = 0
    var watchHours = 0
    for (h in 0 until 24) {
        val range = h * 60 until h * 60 + 60
        val p = range.sumOf { phone[it] }
        val w = wHour[h].roundToInt()
        val useWatch = when {
            w == 0 -> false
            p == 0 -> true
            abs(p - w) <= 0.1 * max(p, w) -> true
            else -> w > p
        }
        if (useWatch) {
            watchHours++
            total += w
            if (!coarse[h]) range.forEach { out[it] = wMin[it].roundToInt() }
            else range.forEach { out[it] = phone[it] }
        } else {
            total += p
            range.forEach { out[it] = phone[it] }
        }
    }
    return MergedDay(out, total, phone.sum(), wHour.sum().roundToInt(), watchHours)
}
