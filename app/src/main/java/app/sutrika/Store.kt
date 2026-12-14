package app.sutrika

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.io.File
import java.time.LocalDate

class Store(private val file: File) {

    fun load(): Journal {
        if (!file.exists()) return Journal()
        return runCatching { SutrikaJson.decodeFromString(Journal.serializer(), file.readText()) }
            .getOrElse {
                runCatching {
                    file.copyTo(File(file.parentFile, "sutrika-unreadable-${System.currentTimeMillis()}.json"))
                }
                Journal()
            }
    }

    fun save(journal: Journal) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(SutrikaJson.encodeToString(Journal.serializer(), journal))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }
}

sealed class ImportPlan {
    data class Items(val date: LocalDate, val items: List<Item>, val duplicateIds: Set<String>) : ImportPlan()
    data class Log(val days: List<Day>, val plan: Plan?, val replaced: Int) : ImportPlan()
}

object Importer {

    data class Result(val journal: Journal, val message: String)

    fun plan(journal: Journal, raw: String, date: LocalDate, defaultPeriod: String): ImportPlan {
        val el = SutrikaJson.parseToJsonElement(extractJson(raw))
        return when {
            el is JsonArray -> itemsPlan(journal, el.mapNotNull { item(it, defaultPeriod) }, date)
            el is JsonObject && el["days"] is JsonArray -> logPlan(journal, el)
            el is JsonObject && el["items"] is JsonArray -> {
                val d = el.str("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: date
                itemsPlan(journal, (el["items"] as JsonArray).mapNotNull { item(it, defaultPeriod) }, d)
            }
            el is JsonObject -> itemsPlan(journal, listOfNotNull(item(el, defaultPeriod)), date)
            else -> throw IllegalArgumentException("That isn't a list of food or a log")
        }
    }

    fun apply(journal: Journal, plan: ImportPlan, selected: Set<String>): Result = when (plan) {
        is ImportPlan.Items -> addItems(journal, plan.items.filter { it.id in selected }, plan.date)
        is ImportPlan.Log -> {
            val dates = plan.days.map { it.date }.toSet()
            val merged = (journal.days.filter { it.date !in dates } + plan.days).sortedBy { it.date }
            val msg = "Imported ${plan.days.size} day${if (plan.days.size == 1) "" else "s"}" +
                if (plan.plan != null) " and the plan" else ""
            Result(journal.copy(plan = plan.plan ?: journal.plan, days = merged), msg)
        }
    }

    private fun extractJson(raw: String): String {
        val start = raw.indexOfFirst { it == '{' || it == '[' }
        val end = raw.indexOfLast { it == '}' || it == ']' }
        require(start >= 0 && end > start) { "No JSON found" }
        return raw.substring(start, end + 1)
    }

    private fun itemsPlan(journal: Journal, items: List<Item>, date: LocalDate): ImportPlan.Items {
        require(items.isNotEmpty()) { "No food items found" }
        val existing = journal.day(date).items.map { it.name.trim().lowercase() to it.kcal }.toSet()
        val dups = items.filter { (it.name.trim().lowercase() to it.kcal) in existing }.map { it.id }.toSet()
        return ImportPlan.Items(date, items, dups)
    }

    private fun addItems(journal: Journal, items: List<Item>, date: LocalDate): Result {
        require(items.isNotEmpty()) { "Nothing selected" }
        val day = journal.day(date)
        val kcal = items.sumOf { it.kcal ?: 0.0 }
        val label = if (date == LocalDate.now()) "today" else date.toString()
        return Result(
            journal.withDay(day.copy(items = day.items + items)),
            "Added ${items.size} item${if (items.size == 1) "" else "s"} (${kcal.toInt()} kcal) to $label",
        )
    }

    private fun logPlan(journal: Journal, obj: JsonObject): ImportPlan.Log {
        val incoming = (obj["days"] as JsonArray).mapNotNull { parseDay(it) }
        require(incoming.isNotEmpty()) { "No days found in that log" }
        val withData = journal.days.filter { it.hasData() }.map { it.date }.toSet()
        val replaced = incoming.count { it.date in withData }
        val adopt = withData.isEmpty() && obj["plan"] is JsonObject
        return ImportPlan.Log(incoming, if (adopt) parsePlan(obj["plan"] as JsonObject, journal.plan) else null, replaced)
    }

    private fun parsePlan(o: JsonObject, base: Plan): Plan {
        val targets = o["targets"] as? JsonObject
        var kMin = base.kcalMin
        var kMax = base.kcalMax
        when (val k = o["kcal"] ?: targets?.get("kcal")) {
            is JsonArray -> {
                k.getOrNull(0)?.let { num(it)?.let { v -> kMin = v.toInt() } }
                k.getOrNull(1)?.let { num(it)?.let { v -> kMax = v.toInt() } }
            }
            is JsonPrimitive -> {
                val parts = Regex("\\d+").findAll(k.content).map { it.value.toInt() }.toList()
                if (parts.size >= 2) { kMin = parts[0]; kMax = parts[1] } else if (parts.size == 1) kMax = parts[0]
            }
            else -> {}
        }
        o.num("kcal_min")?.let { kMin = it.toInt() }
        o.num("kcal_max")?.let { kMax = it.toInt() }
        return base.copy(
            name = o.str("name") ?: base.name,
            start = (o.str("start") ?: o.str("day1"))?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess } ?: base.start,
            days = o.num("days")?.toInt() ?: base.days,
            kcalMin = kMin,
            kcalMax = kMax,
            proteinG = (o.num("protein_g") ?: targets?.num("protein_g"))?.toInt() ?: base.proteinG,
            proteinFloorG = (o.num("protein_floor_g") ?: targets?.num("protein_floor_g"))?.toInt() ?: base.proteinFloorG,
            walkKcalPerKm = o.num("walk_kcal_per_km")?.toInt() ?: base.walkKcalPerKm,
            strengthKcal = o.num("strength_kcal")?.toInt() ?: base.strengthKcal,
            strength = o.str("strength") ?: targets?.str("strength") ?: base.strength,
        )
    }

    private fun parseDay(el: JsonElement): Day? {
        val o = el as? JsonObject ?: return null
        val date = o.str("date")?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess } ?: return null

        val items = mutableListOf<Item>()
        (o["items"] as? JsonArray)?.forEach { e -> item(e, "")?.let { items += it } }
        (o["food"] as? JsonObject)?.forEach { (period, arr) ->
            (arr as? JsonArray)?.forEach { e -> item(e, normalisePeriod(period) ?: "")?.let { items += it } }
        }

        val ex = o["exercise"] as? JsonObject
        val exercise = Exercise(
            strength = (ex?.get("strength") as? JsonPrimitive)?.booleanOrNull,
            walkKm = ex?.num("walk_km"),
        )

        val sl = o["sleep"] as? JsonObject
        val sleep = sl?.let { Sleep(hours = it.num("hours"), score = it.num("score")?.toInt()) }
            ?.takeIf { it.hours != null || it.score != null }

        val notes = listOfNotNull(o.str("notes"), sl?.str("note"))
            .filter { it.isNotBlank() && it != "In progress" }
            .joinToString(". ")
            .ifBlank { null }

        val t = (o["totals"] ?: o["totals_so_far"]) as? JsonObject
        val totals = t?.let { Totals(it.num("kcal"), it.num("protein_g")) }

        return Day(date, items, exercise, sleep, o.num("weight_kg") ?: o.num("weight"), notes, totals)
    }

    private fun item(el: JsonElement, defaultPeriod: String): Item? {
        val o = el as? JsonObject ?: return null
        val name = (o.str("name") ?: o.str("item") ?: o.str("food"))?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return Item(
            name = name,
            period = normalisePeriod(o.str("period") ?: o.str("meal")) ?: defaultPeriod,
            qty = o.num("qty") ?: o.num("quantity"),
            unit = o.str("unit"),
            qtyNote = o.str("qty_note") ?: o.str("note"),
            kcal = o.num("kcal") ?: o.num("calories") ?: o.num("energy_kcal"),
            proteinG = o.num("protein_g") ?: o.num("protein"),
            source = o.str("source") ?: "estimate",
            counted = (o["counted"] as? JsonPrimitive)?.booleanOrNull ?: true,
        )
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

    private fun JsonObject.num(key: String): Double? = this[key]?.let { num(it) }

    private fun num(el: JsonElement): Double? {
        val p = el as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        return Regex("-?\\d+(\\.\\d+)?").find(p.content)?.value?.toDoubleOrNull()
    }
}
