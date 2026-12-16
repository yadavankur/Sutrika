package app.sutrika.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import app.sutrika.BuildConfig
import app.sutrika.MainViewModel
import app.sutrika.ImportPlan
import app.sutrika.bridge.Bridge
import app.sutrika.fmt
import app.sutrika.toNum
import app.sutrika.health.Health
import app.sutrika.health.StepRec
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.health.connect.client.PermissionController
import kotlinx.coroutines.launch
import app.sutrika.steps.StepPrefs
import app.sutrika.steps.StepStore
import app.sutrika.steps.hasStepPermission
import app.sutrika.steps.startSteps
import app.sutrika.steps.stopSteps
import android.Manifest
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import java.time.LocalDate

const val GEMINI_PROMPT = """Estimate the food in this photo. Reply with JSON only, no other text: an array with one object per food, like
[{"name": "Dal", "qty": 200, "unit": "g", "qty_note": "1 bowl", "kcal": 160, "protein_g": 9, "period": "evening", "source": "estimate"}]
"unit" is g, ml or count. "period" is one of morning, brunch, midday, afternoon, evening, late_night. Judge portion sizes from the plate and cutlery."""

@Composable
fun SettingsScreen(vm: MainViewModel, section: String, go: (String) -> Unit = {}) {
    val journal by vm.journal.collectAsState()
    val plan = journal.plan
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

    var name by remember(plan) { mutableStateOf(plan.name) }
    var start by remember(plan) { mutableStateOf(plan.start) }
    var length by remember(plan) { mutableStateOf(plan.days.toString()) }
    var kMin by remember(plan) { mutableStateOf(plan.kcalMin.toString()) }
    var kMax by remember(plan) { mutableStateOf(plan.kcalMax.toString()) }
    var protein by remember(plan) { mutableStateOf(plan.proteinG.toString()) }
    var floor by remember(plan) { mutableStateOf(plan.proteinFloorG.toString()) }
    var walkKcal by remember(plan) { mutableStateOf(plan.walkKcalPerKm.toString()) }
    var strengthKcal by remember(plan) { mutableStateOf(plan.strengthKcal.toString()) }
    var strength by remember(plan) { mutableStateOf(plan.strength) }
    var eatBack by remember(plan) { mutableStateOf(plan.eatBackPct.toString()) }
    var sleepH by remember(plan) { mutableStateOf(plan.sleepHours.fmt()) }
    val tonight = app.sutrika.steps.Nights.key(java.time.LocalDateTime.now())
    var bedWd by remember(plan) { mutableStateOf(app.sutrika.Rules.bedOn(plan, tonight, false)) }
    var bedWe by remember(plan) { mutableStateOf(app.sutrika.Rules.bedOn(plan, tonight, true)) }
    var importPlan by remember { mutableStateOf<ImportPlan?>(null) }
    var stepsOn by remember { mutableStateOf(StepPrefs.enabled(ctx)) }
    var folderLabel by remember { mutableStateOf(Bridge.folderLabel(ctx)) }
    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { Bridge.setTree(ctx, uri) }
                .onSuccess { folderLabel = Bridge.folderLabel(ctx); vm.syncBridge(); vm.pullNights(); toast("Folder set") }
                .onFailure { toast("Couldn't use that folder: ${it.message}") }
        }
    }
    val scope = rememberCoroutineScope()
    var hcConnected by remember { mutableStateOf(false) }
    var hcCheck by remember { mutableStateOf<List<StepRec>?>(null) }
    LaunchedEffect(Unit) { hcConnected = runCatching { Health.granted(ctx) }.getOrDefault(false) }
    val hcLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { got ->
        hcConnected = got.containsAll(Health.PERMS)
        toast(if (hcConnected) "Health Connect connected" else "Steps permission not granted")
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasStepPermission(ctx)) {
            StepPrefs.setEnabled(ctx, true)
            stepsOn = true
            startSteps(ctx)
            toast("Step counting on")
        } else {
            toast("Sutrika needs the Physical activity permission to count steps")
        }
    }
    val stepFilesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        var days = 0
        uris.forEach { uri ->
            val name = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: ""
            val text = runCatching {
                ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull() ?: ""
            if (StepStore.importSteplog(ctx, name, text) != null) days++
        }
        if (uris.isNotEmpty()) toast(if (days > 0) "Imported steps for $days day${if (days == 1) "" else "s"}" else "No step data found in those files")
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(vm.exportJson().toByteArray()) }
            }.onSuccess { toast("Backup saved") }.onFailure { toast("Couldn't save: ${it.message}") }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (text.isNullOrBlank()) toast("Couldn't read that file") else {
                val (p, err) = vm.planImport(text, LocalDate.now())
                if (err != null) toast(err)
                importPlan = p
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (section == "plan") {
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(start, { start = it }, label = { Text("Start (YYYY-MM-DD)") }, singleLine = true,
                modifier = Modifier.weight(2f))
            NumField("Days", length, { length = it }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("kcal from", kMin, { kMin = it }, Modifier.weight(1f))
            NumField("kcal to", kMax, { kMax = it }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("Protein g", protein, { protein = it }, Modifier.weight(1f))
            NumField("Protein floor g", floor, { floor = it }, Modifier.weight(1f))
        }
        Text("Exercise adds to the day's budget:", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("kcal per km walked", walkKcal, { walkKcal = it }, Modifier.weight(1f))
            NumField("kcal per strength day", strengthKcal, { strengthKcal = it }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("Eat back % of exercise", eatBack, { eatBack = it }, Modifier.weight(1f))
            NumField("Sleep target h", sleepH, { sleepH = it }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(bedWd, { bedWd = it }, label = { Text("Bedtime Sun–Thu") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(bedWe, { bedWe = it }, label = { Text("Bedtime Fri–Sat") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        val upcoming = app.sutrika.Rules.upcoming(plan)
        Text(
            (if (upcoming != null) "From ${upcoming.from}: Sun–Thu ${upcoming.bedWeekday}, Fri–Sat ${upcoming.bedWeekend}. " else "") +
                "Earlier bedtimes apply tonight. Later ones only ${app.sutrika.Rules.WINDOW}, from tomorrow.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(strength, { strength = it }, label = { Text("Strength routine") },
            modifier = Modifier.fillMaxWidth())

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val startOk = runCatching { LocalDate.parse(start.trim()) }.isSuccess
                val bedOk = runCatching { java.time.LocalTime.parse(bedWd.trim()); java.time.LocalTime.parse(bedWe.trim()) }.isSuccess
                if (!startOk) {
                    toast("Start date should look like 2026-12-14")
                } else if (!bedOk) {
                    toast("Bedtimes should look like 22:30")
                } else {
                vm.setPlan(
                    plan.copy(
                        name = name.trim().ifBlank { "Plan" },
                        start = start.trim(),
                        days = length.toIntOrNull()?.coerceAtLeast(1) ?: plan.days,
                        kcalMin = kMin.toIntOrNull() ?: plan.kcalMin,
                        kcalMax = kMax.toIntOrNull() ?: plan.kcalMax,
                        proteinG = protein.toIntOrNull()?.coerceAtLeast(1) ?: plan.proteinG,
                        proteinFloorG = floor.toIntOrNull() ?: plan.proteinFloorG,
                        walkKcalPerKm = walkKcal.toIntOrNull() ?: plan.walkKcalPerKm,
                        strengthKcal = strengthKcal.toIntOrNull() ?: plan.strengthKcal,
                        strength = strength.trim(),
                        eatBackPct = eatBack.toIntOrNull()?.coerceIn(0, 100) ?: plan.eatBackPct,
                        sleepHours = sleepH.toNum() ?: plan.sleepHours,
                    )
                )
                toast(vm.setBedtimes(bedWd.trim(), bedWe.trim()))
                }
            }) { Text("Save plan") }
            OutlinedButton(onClick = {
                vm.setPlan(plan.copy(start = LocalDate.now().toString()))
                toast("New plan starts today")
            }) { Text("Restart from today") }
        }

        }

        if (section == "steps") {
        Text("Phone steps", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Count steps in the background")
                Text(
                    "Uses the phone's step counter. Shows a silent notification while running.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = stepsOn, onCheckedChange = { on ->
                if (on) {
                    val perms = buildList {
                        if (Build.VERSION.SDK_INT >= 29) add(Manifest.permission.ACTIVITY_RECOGNITION)
                        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (perms.isEmpty()) {
                        StepPrefs.setEnabled(ctx, true); stepsOn = true; startSteps(ctx)
                    } else permLauncher.launch(perms.toTypedArray())
                } else {
                    StepPrefs.setEnabled(ctx, false)
                    stepsOn = false
                    stopSteps(ctx)
                }
            })
        }
        OutlinedButton(onClick = { stepFilesLauncher.launch(arrayOf("text/*", "*/*")) }) {
            Text("Import step files (steplog CSV)")
        }

        Text("Watch steps", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        Text(
            if (!Health.available(ctx)) "Health Connect isn't available on this phone."
            else if (hcConnected) "Connected. Watch source: ${Health.watchOrigin(ctx)}"
            else "Reads your watch's steps from Health Connect and merges them with the phone's, hour by hour.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (Health.available(ctx) && !hcConnected) {
                Button(onClick = { hcLauncher.launch(Health.PERMS) }) { Text("Connect") }
            }
            if (hcConnected) {
                OutlinedButton(onClick = {
                    scope.launch {
                        hcCheck = runCatching { vm.watchRecordsToday() }.getOrElse {
                            toast("Couldn't read Health Connect: ${it.message}"); null
                        }
                    }
                }) { Text("Check today's data") }
            }
        }

        }

        if (section == "bridge") {
            val label = folderLabel
            Text(
                "Pick a folder in your phone storage, for example a new folder called Sutrika. " +
                    "Sutrika keeps outbox/today.json there up to date for the nag daemon. Phone-down nights are tracked by the app itself.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                if (label == null) "No folder chosen yet." else "Folder: $label",
                style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            )
            if (label != null && label.startsWith("primary:")) {
                Text("In Termux: ~/storage/shared/${label.removePrefix("primary:")}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val last = Bridge.lastWrite(ctx)
            if (last > 0) {
                Text("Last written: " + java.text.SimpleDateFormat("EEE HH:mm", java.util.Locale.getDefault()).format(java.util.Date(last)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val nights = journal.days.count { it.night != null }
            Text("Nights tracked: $nights", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { treeLauncher.launch(null) }) { Text(if (label == null) "Choose folder" else "Change folder") }
                if (label != null) OutlinedButton(onClick = {
                    vm.syncBridge(); toast("Synced")
                }) { Text("Sync now") }
            }
        }

        if (section == "setup") SetupSection(vm, journal, go)
        if (section == "travel") TravelSection(vm, journal, ::toast)
        if (section == "saved") SavedSection(vm)
        if (section == "family") FamilySection(::toast)

        if (section == "gemini") {
        Text(
            "Copy this prompt, send it to Gemini with a plate photo, then copy its reply and use Paste JSON on the Today screen.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(onClick = {
            clipboard.setText(AnnotatedString(GEMINI_PROMPT))
            toast("Prompt copied")
        }) { Text("Copy Gemini prompt") }

        Text(GEMINI_PROMPT, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (section == "backup") {
        Text(
            "Data is stored on this phone only. Imported days are merged in.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { exportLauncher.launch("sutrika-backup-${LocalDate.now()}.json") }) { Text("Save backup") }
            OutlinedButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, vm.exportJson())
                }
                ctx.startActivity(Intent.createChooser(send, "Share backup"))
            }) { Text("Share") }
        }
        OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
            Text("Import from file")
        }

        }

        if (section == "about") {
        Text(
            "Sutrika ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text("Data stays on this phone.", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        val owner = runCatching {
            (ctx.getSystemService(android.content.Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager)
                .isDeviceOwnerApp(ctx.packageName)
        }.getOrDefault(false)
        Text("Device owner: " + if (owner) "on" else "off", style = MaterialTheme.typography.bodyMedium)
        }
    }

    importPlan?.let { p ->
        ImportPreviewDialog(
            plan = p,
            onConfirm = { sel -> toast(vm.applyImport(p, sel)); importPlan = null },
            onDismiss = { importPlan = null },
        )
    }
    hcCheck?.let { recs ->
        HealthCheckDialog(
            recs = recs,
            current = Health.watchOrigin(ctx),
            onPick = { Health.setWatchOrigin(ctx, it); toast("Watch source set") },
            onDismiss = { hcCheck = null },
        )
    }
}
