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
import java.io.File
import java.time.LocalDate

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val store = Store(File(app.filesDir, "sutrika.json"))

    @OptIn(ExperimentalCoroutinesApi::class)
    private val writer = Dispatchers.IO.limitedParallelism(1)

    private val _journal = MutableStateFlow(store.load())
    val journal: StateFlow<Journal> = _journal.asStateFlow()

    val selected = MutableStateFlow(LocalDate.now())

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

    fun importText(raw: String, date: LocalDate): String = try {
        val result = Importer.apply(_journal.value, raw, date, periodForNow())
        update { result.journal }
        result.message
    } catch (e: Exception) {
        "Couldn't read that: ${e.message ?: "unknown error"}"
    }

    fun exportJson(): String = SutrikaJson.encodeToString(Journal.serializer(), _journal.value)
}
