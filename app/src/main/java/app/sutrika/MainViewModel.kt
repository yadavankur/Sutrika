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
import app.sutrika.steps.StepsInfo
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

    init {
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(60_000)
                tick.value++
            }
        }
    }

    fun stepsInfo(date: LocalDate): StepsInfo = app.sutrika.steps.stepsInfo(getApplication<Application>(), date)

    private fun update(f: (Journal) -> Journal) {
        val next = f(_journal.value)
        _journal.value = next
        viewModelScope.launch(writer) { store.save(next) }
    }

    fun updateDay(date: LocalDate, f: (Day) -> Day) = update { it.withDay(f(it.day(date))) }

    fun saveItem(date: LocalDate, item: Item) = updateDay(date) { d ->
        if (d.items.any { it.id == item.id }) d.copy(items = d.items.map { if (it.id == item.id) item else it })
        else d.copy(items = d.items + item)
    }

    fun deleteItem(date: LocalDate, id: String) = updateDay(date) { d -> d.copy(items = d.items.filter { it.id != id }) }

    fun setPlan(plan: Plan) = update { it.copy(plan = plan) }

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
