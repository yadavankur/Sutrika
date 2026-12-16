package app.sutrika.ui

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.sutrika.Journal
import app.sutrika.day
import app.sutrika.MainViewModel
import app.sutrika.Rules
import app.sutrika.SavedLinks
import app.sutrika.bridge.Bridge
import app.sutrika.health.Health
import app.sutrika.steps.StepPrefs
import app.sutrika.steps.hasStepPermission
import app.sutrika.steps.nightLine
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
private fun CheckRow(label: String, ok: Boolean?, detail: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Box(
            Modifier.size(14.dp).clip(CircleShape).background(
                when (ok) { true -> Sk.Move; false -> Sk.Over; null -> Sk.Line },
            ),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, fontSize = 12.sp, color = Sk.Muted)
        }
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
fun SetupSection(vm: MainViewModel, journal: Journal, go: (String) -> Unit) {
    val ctx = LocalContext.current
    var bump by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2000); bump++ } }
    var hc by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(bump / 5) { hc = runCatching { Health.granted(ctx) }.getOrDefault(false) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { bump++ }
    val steps = bump >= 0 && StepPrefs.enabled(ctx) && hasStepPermission(ctx)
    val notif = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    val battery = pm.isIgnoringBatteryOptimizations(ctx.packageName)
    val owner = runCatching {
        (ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager).isDeviceOwnerApp(ctx.packageName)
    }.getOrDefault(false)
    val last = journal.day(LocalDate.now().minusDays(1)).night
    val folder = Bridge.folderLabel(ctx)

    Text("Green is done, red needs a tap. Grey is optional or not known yet.", fontSize = 13.sp, color = Sk.Muted)
    CheckRow("Step counting", steps, if (steps) "On, also tracks phone-down at night" else "Needed for walks and phone-down",
        if (steps) null else "Open") { go("steps") }
    CheckRow("Notifications", notif, if (notif) "Allowed" else "Needed for the morning report",
        if (notif) null else "Allow") { if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
    CheckRow("Battery: unrestricted", battery, if (battery) "Android won't stop the step service" else "Stops Android killing tracking at night",
        if (battery) null else "Fix") {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
        }.onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
    }
    CheckRow("Watch steps (Health Connect)", hc, when (hc) { true -> "Connected"; false -> "Not connected"; null -> "Checking…" },
        if (hc == true) null else "Open") { go("steps") }
    CheckRow("Last night", when {
        last == null -> null
        last.away == true -> true
        !last.gaps.isNullOrEmpty() -> false
        else -> true
    }, nightLine(last) ?: "No result yet")
    CheckRow("Device owner", if (owner) true else null, if (owner) "On" else "Off. Set once, during phone setup")
    CheckRow("Termux bridge", if (folder != null) true else null, folder ?: "Optional", if (folder == null) "Open" else null) { go("bridge") }
}

@Composable
fun TravelSection(vm: MainViewModel, journal: Journal, toast: (String) -> Unit) {
    val tomorrow = app.sutrika.steps.Nights.key(LocalDateTime.now()).plusDays(1).toString()
    var from by remember { mutableStateOf(tomorrow) }
    var to by remember { mutableStateOf(tomorrow) }
    val today = LocalDate.now()
    Text(
        "No phone-down tracking on these nights; they show as away, not missed. " +
            "Set at least one day ahead, ${Rules.WINDOW}. Ending a pause early works any time.",
        style = MaterialTheme.typography.bodyMedium,
    )
    if (journal.trips.isEmpty()) Text("No travel pauses", fontSize = 13.sp, color = Sk.Muted)
    journal.trips.forEach { t ->
        val started = runCatching { !LocalDate.parse(t.from).isAfter(today) }.getOrDefault(false)
        val over = runCatching { LocalDate.parse(t.to).isBefore(today.minusDays(1)) }.getOrDefault(false)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("${t.from} to ${t.to}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(if (over) "Finished" else if (started) "Active" else "Upcoming", fontSize = 12.sp, color = Sk.Muted)
            }
            if (!over) TextButton(onClick = { vm.endTrip(t.id); toast(if (started) "Pause ended, tracking from tonight" else "Pause cancelled") }) {
                Text(if (started) "End now" else "Cancel")
            }
        }
    }
    Text("New pause (first and last night away)", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(from, { from = it }, label = { Text("First night") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(to, { to = it }, label = { Text("Last night") }, singleLine = true, modifier = Modifier.weight(1f))
    }
    Button(onClick = { toast(vm.addTrip(from, to) ?: "Travel pause saved") }) { Text("Add pause") }
}

@Composable
fun SavedSection(vm: MainViewModel) {
    val ctx = LocalContext.current
    val saved by vm.saved.collectAsState()
    LaunchedEffect(Unit) { vm.refreshSaved() }
    Text(
        "At night, share a link to Sutrika (\"Save for tomorrow\" in the share menu). It waits here and in the morning report.",
        style = MaterialTheme.typography.bodyMedium,
    )
    if (saved.isEmpty()) Text("Nothing saved", fontSize = 13.sp, color = Sk.Muted)
    saved.reversed().forEach { s ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f).clickable { SavedLinks.open(ctx, s) }) {
                Text(s.text, fontSize = 14.sp, maxLines = 3)
                Text(s.at.replace('T', ' ').take(16), fontSize = 12.sp, color = Sk.Muted)
            }
            OutlinedButton(onClick = { vm.removeSaved(s.id) }) { Text("Done") }
        }
    }
}

private fun scanQr(ctx: Context, onResult: (String?) -> Unit) {
    val opts = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE)
        .build()
    com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx, opts).startScan()
        .addOnSuccessListener { onResult(it.rawValue) }
        .addOnFailureListener { onResult(null) }
        .addOnCanceledListener { onResult(null) }
}

@Composable
fun FamilySection(toast: (String) -> Unit) {
    val ctx = LocalContext.current
    var state by remember { mutableStateOf(app.sutrika.Guardians.load(ctx)) }
    fun reload() { state = app.sutrika.Guardians.load(ctx) }
    var step by remember { mutableStateOf<String?>(null) }
    var replacing by remember { mutableStateOf<String?>(null) }
    var scanned by remember { mutableStateOf<app.sutrika.GuardianQr?>(null) }
    var code1 by remember { mutableStateOf("") }
    var code2 by remember { mutableStateOf("") }
    val gs = state.guardians
    val day = Rules.daytime()

    Text(
        "Family codes unlock a late pass when you've run out, and approve changes to the codes themselves. " +
            "Each guardian keeps two entries in an authenticator app: pass and admin. Sutrika never shows their secrets.",
        style = MaterialTheme.typography.bodyMedium,
    )
    if (gs.isEmpty()) Text("No guardians yet", fontSize = 13.sp, color = Sk.Muted)
    gs.forEach { g ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(g.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Added ${g.added.replace('T', ' ').take(16)}", fontSize = 12.sp, color = Sk.Muted)
            }
            if (gs.size == app.sutrika.Guardians.MAX && step == null) TextButton(onClick = {
                if (!day) toast("Guardian changes only ${Rules.WINDOW}") else { replacing = g.id; code1 = ""; step = "approve" }
            }) { Text("Replace") }
        }
    }
    state.resetAt?.let { r ->
        Text("Full reset takes effect ${r.replace('T', ' ').take(16)}", color = Sk.Over, fontSize = 13.sp)
        OutlinedButton(onClick = { app.sutrika.Guardians.cancelReset(ctx); reload() }) { Text("Cancel reset") }
    }

    when (step) {
        null -> {
            if (gs.size < app.sutrika.Guardians.MAX) Button(onClick = {
                when {
                    !day -> toast("Guardians can only be added ${Rules.WINDOW}")
                    gs.isEmpty() -> { replacing = null; step = "scan" }
                    else -> { replacing = null; code1 = ""; step = "approve" }
                }
            }) { Text(if (gs.isEmpty()) "Add first guardian" else "Add second guardian") }
            Text("Guardian setup page (they open it on their own phone):", fontSize = 13.sp, color = Sk.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val i = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "Sutrika guardian setup: ${app.sutrika.Guardians.PAGE}")
                    }
                    ctx.startActivity(Intent.createChooser(i, "Send setup page"))
                }) { Text("Send link") }
            }
            if (gs.isNotEmpty() && state.resetAt == null) TextButton(onClick = {
                if (!day) toast("Reset can only be started ${Rules.WINDOW}") else { app.sutrika.Guardians.startReset(ctx); reload() }
            }) { Text("All guardian phones lost? Start a 3-day reset", color = Sk.Muted) }
        }
        "approve" -> {
            val other = gs.firstOrNull { it.id != replacing }
            Text("${other?.name ?: "The other guardian"}: read out your current ADMIN code.", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(code1, { code1 = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("Admin code") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (app.sutrika.Guardians.useAdmin(ctx, code1, except = replacing) != null) { reload(); step = "scan" }
                    else toast("That code didn't work. Ask for the current one.")
                }) { Text("Approve") }
                OutlinedButton(onClick = { step = null }) { Text("Cancel") }
            }
        }
        "scan" -> {
            Text("On the guardian's phone, open the setup page, add both entries to their authenticator app, then show the QR for Sutrika.",
                fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    scanQr(ctx) { raw ->
                        val qr = app.sutrika.Guardians.parse(raw)
                        if (qr == null) toast(if (raw == null) "Scan cancelled" else "That isn't a Sutrika guardian code")
                        else { scanned = qr; code1 = ""; code2 = ""; step = "confirm" }
                    }
                }) { Text("Scan QR") }
                OutlinedButton(onClick = { step = null }) { Text("Cancel") }
            }
        }
        "confirm" -> {
            val qr = scanned
            Text("${qr?.name}: read out both codes from your authenticator app.", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(code1, { code1 = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("Pass code") },
                    singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(code2, { code2 = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("Admin code") },
                    singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (qr != null && app.sutrika.Guardians.confirms(qr, code1, code2)) {
                        app.sutrika.Guardians.add(ctx, qr, replacing)
                        reload(); scanned = null; step = null
                        toast("${qr.name} is set up")
                    } else toast("Codes don't match. Check both entries were added, then try again.")
                }) { Text("Confirm") }
                OutlinedButton(onClick = { scanned = null; step = null }) { Text("Cancel") }
            }
        }
    }
}
