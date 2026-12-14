package app.sutrika.bridge

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import app.sutrika.Night
import app.sutrika.Store
import app.sutrika.SutrikaJson
import app.sutrika.day
import app.sutrika.eatenKcal
import app.sutrika.eatenProtein
import app.sutrika.budget
import app.sutrika.steps.WEEK_GOAL
import app.sutrika.steps.stepsInfo
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

object Bridge {

    private fun p(ctx: Context) = ctx.getSharedPreferences("sutrika", Context.MODE_PRIVATE)

    fun tree(ctx: Context): Uri? = p(ctx).getString("bridge_uri", null)?.let(Uri::parse)

    fun setTree(ctx: Context, uri: Uri) {
        ctx.contentResolver.takePersistableUriPermission(
            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        p(ctx).edit().putString("bridge_uri", uri.toString()).apply()
    }

    fun lastWrite(ctx: Context): Long = p(ctx).getLong("bridge_last", 0L)

    fun folderLabel(ctx: Context): String? = tree(ctx)?.lastPathSegment

    private fun dir(ctx: Context, name: String): DocumentFile? {
        val root = tree(ctx)?.let { DocumentFile.fromTreeUri(ctx, it) } ?: return null
        val found = root.findFile(name)
        return if (found != null && found.isDirectory) found else root.createDirectory(name)
    }

    fun sync(ctx: Context): Boolean = runCatching {
        if (tree(ctx) == null) return false
        val j = Store(File(ctx.filesDir, "sutrika.json")).load()
        val today = LocalDate.now()
        val day = j.day(today)
        val info = stepsInfo(ctx, today)
        val yesterday = stepsInfo(ctx, today.minusDays(1))
        val json = buildJsonObject {
            put("schema", "sutrika.today/1")
            put("date", today.toString())
            put("updated", LocalDateTime.now().withNano(0).toString())
            put("kcal_eaten", day.eatenKcal().toInt())
            put("kcal_budget", j.plan.budget(day).toInt())
            put("kcal_min", j.plan.kcalMin)
            put("protein_g", day.eatenProtein().toInt())
            put("protein_target", j.plan.proteinG)
            put("protein_floor", j.plan.proteinFloorG)
            put("food_items", day.items.size)
            put("strength", day.exercise.strength == true)
            day.sleep?.hours?.let { put("sleep_hours", it) }
            putJsonObject("walk") {
                put("date", today.toString())
                put("walked", info.walked)
                put("best_walk_min", info.day.bestSteadyMin)
                put("target_min", info.levelMin)
                put("week_walk_days", info.weekDays)
                put("week_goal", WEEK_GOAL)
                put("missed_yesterday", yesterday.hasData && !yesterday.walked)
                put("steps", info.day.steps)
            }
        }
        val out = dir(ctx, "outbox") ?: return false
        val f = out.findFile("today.json") ?: out.createFile("application/json", "today.json") ?: return false
        ctx.contentResolver.openOutputStream(f.uri, "wt")?.use { it.write(json.toString().toByteArray()) } ?: return false
        p(ctx).edit().putLong("bridge_last", System.currentTimeMillis()).apply()
        true
    }.getOrDefault(false)

    fun readNights(ctx: Context): List<Pair<LocalDate, Night>> = runCatching {
        if (tree(ctx) == null) return emptyList()
        val inbox = dir(ctx, "inbox") ?: return emptyList()
        val seen = p(ctx).getLong("bridge_inbox_seen", 0L)
        var newest = seen
        val out = mutableListOf<Pair<LocalDate, Night>>()
        inbox.listFiles().forEach { f ->
            val name = f.name ?: return@forEach
            val m = Regex("night-(\\d{4}-\\d{2}-\\d{2})\\.json").find(name) ?: return@forEach
            if (f.lastModified() <= seen) return@forEach
            val text = ctx.contentResolver.openInputStream(f.uri)?.bufferedReader()?.use { it.readText() } ?: return@forEach
            val night = runCatching { SutrikaJson.decodeFromString(Night.serializer(), text) }.getOrNull() ?: return@forEach
            out += LocalDate.parse(m.groupValues[1]) to night
            if (f.lastModified() > newest) newest = f.lastModified()
        }
        p(ctx).edit().putLong("bridge_inbox_seen", newest).apply()
        out
    }.getOrDefault(emptyList())

    fun resetInbox(ctx: Context) = p(ctx).edit().putLong("bridge_inbox_seen", 0L).apply()
}
