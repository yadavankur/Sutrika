package app.sutrika.steps

import android.content.Context
import java.io.File
import java.time.LocalDate

const val MAX_MINUTE = 300

object StepStore {

    private fun dir(ctx: Context) = File(ctx.filesDir, "steps").apply { mkdirs() }

    private fun file(ctx: Context, date: LocalDate) = File(dir(ctx), "$date.csv")

    fun read(ctx: Context, date: LocalDate): IntArray {
        val a = IntArray(1440)
        val f = file(ctx, date)
        if (!f.exists()) return a
        runCatching {
            f.forEachLine { line ->
                val p = line.split(',')
                val m = p.getOrNull(0)?.toIntOrNull()
                val s = p.getOrNull(1)?.toIntOrNull()
                if (m != null && s != null && m in 0..1439 && s in 1..MAX_MINUTE) a[m] += s
            }
        }
        return a
    }

    @Synchronized
    fun write(ctx: Context, date: LocalDate, a: IntArray) {
        val sb = StringBuilder()
        a.forEachIndexed { i, v -> if (v > 0) sb.append(i).append(',').append(v).append('\n') }
        val f = file(ctx, date)
        val t = File(f.parentFile, f.name + ".tmp")
        t.writeText(sb.toString())
        if (!t.renameTo(f)) {
            f.delete()
            t.renameTo(f)
        }
    }

    fun dates(ctx: Context): List<LocalDate> =
        dir(ctx).listFiles()
            ?.filter { it.name.endsWith(".csv") }
            ?.mapNotNull { runCatching { LocalDate.parse(it.name.removeSuffix(".csv")) }.getOrNull() }
            ?.sorted()
            ?: emptyList()

    fun importSteplog(ctx: Context, name: String, text: String): LocalDate? {
        val date = Regex("\\d{4}-\\d{2}-\\d{2}").find(name)?.value
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val a = read(ctx, date)
        var any = false
        text.lineSequence().forEach { line ->
            val p = line.split(',')
            val hm = p.getOrNull(0)?.trim()?.split(':') ?: return@forEach
            val h = hm.getOrNull(0)?.toIntOrNull() ?: return@forEach
            val m = hm.getOrNull(1)?.toIntOrNull() ?: return@forEach
            val s = p.getOrNull(2)?.trim()?.toIntOrNull() ?: return@forEach
            val i = h * 60 + m
            if (i in 0..1439 && s in 1..MAX_MINUTE) {
                a[i] = maxOf(a[i], s)
                any = true
            }
        }
        if (!any) return null
        write(ctx, date, a)
        return date
    }
}
