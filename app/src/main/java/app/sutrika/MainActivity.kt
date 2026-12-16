package app.sutrika

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sutrika.ui.AddSheet
import app.sutrika.ui.CopyMealDialog
import app.sutrika.ui.ImportPreviewDialog
import app.sutrika.ui.ItemDialog
import app.sutrika.ui.MeScreen
import app.sutrika.ui.PasteDialog
import app.sutrika.ui.QuestsScreen
import app.sutrika.ui.Sk
import app.sutrika.ui.SutrikaTheme
import app.sutrika.ui.TodayScreen
import app.sutrika.ui.WeekScreen
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        app.sutrika.steps.startSteps(this)
        app.sutrika.admin.Owner.setup(this)
        setContent { SutrikaTheme { App() } }
    }
}

@Composable
fun App(vm: MainViewModel = viewModel()) {
    val ctx = LocalContext.current
    val date by vm.selected.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var addPeriod by remember { mutableStateOf<String?>(null) }
    var pastePeriod by remember { mutableStateOf<String?>(null) }
    var copyPeriod by remember { mutableStateOf<String?>(null) }
    var manual by remember { mutableStateOf<Item?>(null) }
    var importPlan by remember { mutableStateOf<ImportPlan?>(null) }
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_LONG).show()
    fun openDay(d: LocalDate) { vm.selected.value = d; tab = 0 }

    Scaffold(
        containerColor = Sk.Ink,
        bottomBar = { BottomNav(tab, { tab = it }, { addPeriod = periodForNow() }) },
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) {
                0 -> TodayScreen(vm, onAdd = { addPeriod = it ?: periodForNow() }, onQuests = { tab = 2 })
                1 -> WeekScreen(vm, onOpenDay = ::openDay, onMonth = { tab = 3 })
                2 -> QuestsScreen()
                else -> MeScreen(vm, onOpenDay = ::openDay)
            }
        }
    }

    addPeriod?.let { p ->
        AddSheet(
            vm = vm, date = date, initialPeriod = p,
            onDismiss = { addPeriod = null },
            onPaste = { per -> addPeriod = null; pastePeriod = per },
            onManual = { name, per -> addPeriod = null; manual = Item(name = name, period = per) },
            onCopy = { per -> addPeriod = null; copyPeriod = per },
        )
    }
    pastePeriod?.let {
        PasteDialog(
            onImport = { text ->
                val (plan, err) = vm.planImport(text, date)
                if (err != null) toast(err)
                importPlan = plan
                pastePeriod = null
            },
            onDismiss = { pastePeriod = null },
        )
    }
    importPlan?.let { p ->
        ImportPreviewDialog(
            plan = p,
            onConfirm = { sel -> toast(vm.applyImport(p, sel)); importPlan = null },
            onDismiss = { importPlan = null },
        )
    }
    copyPeriod?.let { p ->
        CopyMealDialog(vm, date, p) { msg -> msg?.let { toast(it) }; copyPeriod = null }
    }
    manual?.let { item ->
        ItemDialog(
            initial = item, isNew = true,
            onSave = { vm.saveItem(date, it); manual = null },
            onDelete = {}, onDismiss = { manual = null },
        )
    }
}

@Composable
private fun BottomNav(tab: Int, onTab: (Int) -> Unit, onAdd: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Sk.Bar).navigationBarsPadding().height(68.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavItem("Today", Icons.Filled.Home, tab == 0, Modifier.weight(1f)) { onTab(0) }
        NavItem("Week", Icons.Filled.DateRange, tab == 1, Modifier.weight(1f)) { onTab(1) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(
                Modifier.offset(y = (-10).dp).size(56.dp).clip(CircleShape).background(Sk.Food).clickable(onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Add, "Add food", tint = Sk.Ink, modifier = Modifier.size(28.dp)) }
        }
        NavItem("Quests", Icons.Filled.Star, tab == 2, Modifier.weight(1f)) { onTab(2) }
        NavItem("Me", Icons.Filled.Person, tab == 3, Modifier.weight(1f)) { onTab(3) }
    }
}

@Composable
private fun NavItem(label: String, icon: ImageVector, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = if (on) Sk.Food else Sk.Muted
    Column(
        modifier.clip(CircleShape).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, label, tint = c, modifier = Modifier.size(22.dp))
        Text(label, fontSize = 11.sp, color = c, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
    }
}
