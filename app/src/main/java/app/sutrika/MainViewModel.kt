package app.sutrika

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import app.sutrika.health.Health
import app.sutrika.health.StepRec
import app.sutrika.steps.StepsInfo
import app.sutrika.steps.weekStart
import java.io.File
import java.time.LocalDate

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val store = Store(File(app.filesDir, "sutrika.json"))

    @OptIn(ExperimentalCoroutinesApi::class)
    private val writer = Dispatchers.IO.limitedParallelism(1)

    private val _journal = MutableStateFlow(store.load())
    val journal: StateFlow<Journal> = _journal.asStateFlow()

    val selected = MutableStateFlow(LocalDate.now())

    val tick = MutableStateFlow(0)

    val saved = MutableStateFlow<List<SavedLink>>(emptyList())

    init {
        viewModelScope.launch {
            while (true) {
                pullNights()
                refreshSaved()
                kotlinx.coroutines.delay(60_000)
                tick.value++
            }
        }
    }

    val watch = MutableStateFlow<Map<LocalDate, List<StepRec>>>(emptyMap())
    val watchConnected = MutableStateFlow(false)

    fun stepsInfo(date: LocalDate): StepsInfo =
        app.sutrika.steps.stepsInfo(getApplication<Application>(), date, watch.value)

    fun refreshWatch(date: LocalDate) = refreshWatch(weekStart(date), date)

    fun refreshWatch(from: LocalDate, toDate: LocalDate) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val ok = runCatching { Health.granted(ctx) }.getOrDefault(false)
            watchConnected.value = ok
            if (!ok) return@launch
            val date = if (toDate.isAfter(LocalDate.now())) LocalDate.now() else toDate
            if (date.isBefore(from)) return@launch
            val origin = Health.watchOrigin(ctx)
            val recs = runCatching { Health.steps(ctx, from, date) }.getOrNull() ?: return@launch
            val mine = recs.filter { it.origin == origin }
            val zone = java.time.ZoneId.systemDefault()
            val map = watch.value.toMutableMap()
            var d = from
            while (!d.isAfter(date)) {
                val s = d.atStartOfDay(zone).toInstant()
                val e = d.plusDays(1).atStartOfDay(zone).toInstant()
                map[d] = mine.filter { it.end.isAfter(s) && it.start.isBefore(e) }
                d = d.plusDays(1)
            }
            watch.value = map
        }
    }

    suspend fun watchRecordsToday(): List<StepRec> {
        val ctx = getApplication<Application>()
        if (!Health.granted(ctx)) return emptyList()
        return Health.steps(ctx, LocalDate.now(), LocalDate.now())
    }

    private fun update(f: (Journal) -> Journal) {
        val next = f(_journal.value)
        _journal.value = next
        viewModelScope.launch(writer) {
            store.save(next)
            app.sutrika.bridge.Bridge.sync(getApplication<Application>())
        }
    }

    fun pullNights() {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val plan = _journal.value.plan
            val j = _journal.value
            val found = app.sutrika.steps.Nights.pending(ctx)
                .filter { j.day(it).night == null }
                .mapNotNull { d -> app.sutrika.steps.Nights.result(ctx, plan, d, j.awayOn(d), j.passOn(d)?.minutes ?: 0)?.let { d to it } }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                found.forEach { (d, n) -> if (_journal.value.day(d).night == null) updateDay(d) { it.copy(night = n) } }
            }
        }
    }

    fun syncBridge() {
        viewModelScope.launch(writer) { app.sutrika.bridge.Bridge.sync(getApplication<Application>()) }
    }

    fun updateDay(date: LocalDate, f: (Day) -> Day) = update { it.withDay(f(it.day(date))) }

    fun saveItem(date: LocalDate, item: Item) = updateDay(date) { d ->
        if (d.items.any { it.id == item.id }) d.copy(items = d.items.map { if (it.id == item.id) item else it })
        else d.copy(items = d.items + item)
    }

    fun deleteItem(date: LocalDate, id: String) = updateDay(date) { d -> d.copy(items = d.items.filter { it.id != id }) }

    fun setPlan(plan: Plan) = update { it.copy(plan = plan) }

    fun setBedtimes(wd: String, we: String): String {
        val r = Rules.setBedtimes(_journal.value.plan, wd, we)
        update { it.copy(plan = r.plan) }
        return r.message
    }

    fun addTrip(from: String, to: String): String? {
        val f = runCatching { LocalDate.parse(from.trim()) }.getOrNull()
        val t = runCatching { LocalDate.parse(to.trim()) }.getOrNull()
        Rules.tripError(_journal.value, f, t)?.let { return it }
        update { it.copy(trips = (it.trips + Trip(from = f.toString(), to = t.toString())).sortedBy { x -> x.from }) }
        return null
    }

    fun endTrip(id: String) = update { Rules.endTrip(it, id) }

    fun passEpoch(): LocalDate {
        val p = getApplication<Application>().getSharedPreferences("sutrika", android.content.Context.MODE_PRIVATE)
        val raw = p.getString("pass_epoch", null)
        return runCatching { LocalDate.parse(raw) }.getOrElse {
            val now = LocalDate.now()
            p.edit().putString("pass_epoch", now.toString()).apply()
            now
        }
    }

    fun passBalance(): Double = Rules.passBalance(_journal.value, passEpoch())

    fun takePass(reason: String, familyCode: String): String {
        val j = _journal.value
        Rules.passError(j, reason)?.let { return it }
        val tonight = app.sutrika.steps.Nights.key(java.time.LocalDateTime.now())
        var family: String? = null
        if (passBalance() < 1.0) {
            if (familyCode.isBlank()) return "No passes left this week. A family pass code unlocks one."
            val g = Guardians.usePass(getApplication<Application>(), familyCode) ?: return "That code didn't work. Ask for the current one."
            family = g.name
        }
        update { it.copy(passes = it.passes + LatePass(date = tonight.toString(), reason = reason.trim(), family = family)) }
        return "Late pass taken: bedtime tonight is 60 min later"
    }


    fun refreshSaved() {
        viewModelScope.launch(Dispatchers.IO) { saved.value = SavedLinks.list(getApplication<Application>()) }
    }

    fun removeSaved(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            SavedLinks.remove(getApplication<Application>(), id)
            saved.value = SavedLinks.list(getApplication<Application>())
        }
    }

    fun goals(dates: List<LocalDate>): List<DayGoals> =
        goalsFor(getApplication<Application>(), _journal.value, dates, watch.value)

    fun copyItems(date: LocalDate, period: String, items: List<Item>) = updateDay(date) { d ->
        d.copy(items = d.items + items.map { it.copy(id = java.util.UUID.randomUUID().toString(), period = period) })
    }

    fun planImport(raw: String, date: LocalDate): Pair<ImportPlan?, String?> = try {
        Importer.plan(_journal.value, raw, date, periodForNow()) to null
    } catch (e: Exception) {
        null to "Couldn't read that: ${e.message ?: "unknown error"}"
    }

    fun applyImport(plan: ImportPlan, selected: Set<String>): String = try {
        val result = Importer.apply(_journal.value, plan, selected)
        update { result.journal }
        result.message
    } catch (e: Exception) {
        e.message ?: "Import failed"
    }

    fun exportJson(): String = SutrikaJson.encodeToString(Journal.serializer(), _journal.value)
}
