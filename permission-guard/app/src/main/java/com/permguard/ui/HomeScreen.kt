package com.permguard.ui

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.permguard.data.AppEntry
import com.permguard.data.AppRepository
import com.permguard.data.Prefs
import com.permguard.engine.GuardService
import com.permguard.engine.PermissionController
import com.permguard.shizuku.ShizukuManager
import com.permguard.shizuku.ShizukuManager.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun hasUsageAccess(ctx: Context): Boolean {
    val ops = ctx.getSystemService(AppOpsManager::class.java)
    return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) ==
        AppOpsManager.MODE_ALLOWED
}

private fun ignoresBattery(ctx: Context) =
    ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

private fun hasNotifications(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
    ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpenApp: (String) -> Unit, onSettings: () -> Unit, onLog: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val status by ShizukuManager.status.collectAsState()
    val changes by PermissionController.changes.collectAsState()
    val resume by Ui.resumeTick.collectAsState()
    var localTick by remember { mutableIntStateOf(0) }

    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var showSystem by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var autoLock by remember { mutableStateOf(Prefs.autoLock) }

    LaunchedEffect(changes, resume, localTick) {
        apps = withContext(Dispatchers.IO) { AppRepository.load(ctx) }
    }

    fun work(label: (Int) -> String, block: () -> Int) {
        busy = true
        scope.launch {
            val n = withContext(Dispatchers.IO) { block() }
            busy = false
            localTick++
            snackbar.showSnackbar(label(n))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Permission Guard") },
                actions = {
                    IconButton(onClick = onLog) { Icon(Icons.AutoMirrored.Filled.List, "Activity log") }
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Settings") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item(key = "setup") {
                SetupCard(status, resume + localTick) { localTick++ }
            }
            item(key = "auto") {
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Auto-lock", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Turn off permissions ${Prefs.graceSeconds}s after I leave an app" +
                                        if (Prefs.restoreOnOpen) ", give them back when I open it"
                                        else ". Apps ask me again every time I use them",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Switch(checked = autoLock, onCheckedChange = {
                                autoLock = it
                                Prefs.autoLock = it
                                if (it) GuardService.start(ctx) else GuardService.stop(ctx)
                            })
                        }
                        Spacer(Modifier.padding(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = status == Status.READY && !busy,
                                onClick = { work({ "Turned off $it permissions" }) { PermissionController.lockAll(ctx) } },
                            ) { Text("Lock all now") }
                            OutlinedButton(
                                enabled = status == Status.READY && !busy,
                                onClick = { work({ "Gave back $it permissions" }) { PermissionController.restoreAll(ctx) } },
                            ) { Text("Restore all") }
                        }
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                }
            }
            item(key = "filter") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        placeholder = { Text("Search apps") },
                    )
                    FilterChip(
                        selected = showSystem, onClick = { showSystem = !showSystem },
                        label = { Text("Show system apps") },
                    )
                }
            }
            val list = apps
            if (list == null) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
            } else {
                val filtered = list.filter {
                    (showSystem || !it.isSystem) &&
                        (query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true))
                }
                items(filtered, key = { it.pkg }) { app ->
                    AppRow(app, onClick = { onOpenApp(app.pkg) }, onGuardChange = { on ->
                        scope.launch(Dispatchers.IO) {
                            AppRepository.setGuarded(ctx, app.pkg, on)
                            // Stop guarding = give back what Guard took away.
                            if (!on) PermissionController.restore(ctx, app.pkg, "no longer guarded")
                            withContext(Dispatchers.Main) { localTick++ }
                        }
                    })
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: AppEntry, onClick: () -> Unit, onGuardChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.pkg)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            val parts = buildList {
                add(if (app.granted.isEmpty()) "No sensitive permissions on" else "${app.granted.size} on")
                if (app.locked.isNotEmpty()) add("🔒 ${app.locked.size} locked")
                if (app.critical) add("essential")
                if (app.isSystem) add("system")
            }
            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = app.guarded, onCheckedChange = onGuardChange)
    }
}

@Composable
private fun SetupCard(status: Status, tick: Int, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Re-evaluated whenever tick changes (resume / after an action).
    val usage = remember(tick) { hasUsageAccess(ctx) }
    val battery = remember(tick) { ignoresBattery(ctx) }
    val notif = remember(tick) { hasNotifications(ctx) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onChanged() }

    if (status == Status.READY && usage && battery && notif) {
        Card(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        ) {
            Text("✅ Setup complete: Shizuku connected", Modifier.padding(16.dp))
        }
        return
    }

    fun viaShizuku(vararg cmd: String, fallback: Intent) {
        if (ShizukuManager.isReady) {
            scope.launch(Dispatchers.IO) {
                ShizukuManager.exec(*cmd)
                withContext(Dispatchers.Main) { onChanged() }
            }
        } else {
            runCatching { ctx.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Setup", style = MaterialTheme.typography.titleMedium)

            val (shizukuText, shizukuButton) = when (status) {
                Status.NOT_INSTALLED -> "Shizuku is not installed" to "Install"
                Status.NOT_RUNNING -> "Shizuku is not running (start it after every reboot)" to "Open Shizuku"
                Status.NO_PERMISSION -> "Shizuku needs to allow this app" to "Allow"
                Status.CONNECTING -> "Connecting to Shizuku…" to null
                Status.READY -> "Shizuku connected" to null
            }
            SetupRow(status == Status.READY, "1. $shizukuText", shizukuButton) {
                when (status) {
                    Status.NOT_INSTALLED -> runCatching {
                        ctx.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${ShizukuManager.SHIZUKU_PACKAGE}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }.onFailure {
                        ctx.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    Status.NOT_RUNNING -> ctx.packageManager
                        .getLaunchIntentForPackage(ShizukuManager.SHIZUKU_PACKAGE)?.let(ctx::startActivity)
                    Status.NO_PERMISSION -> ShizukuManager.requestPermission()
                    else -> Unit
                }
            }
            SetupRow(usage, "2. Usage access (to see which app is open)", "Grant") {
                viaShizuku(
                    "appops", "set", ctx.packageName, "GET_USAGE_STATS", "allow",
                    fallback = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                )
            }
            SetupRow(battery, "3. Keep running in background", "Allow") {
                viaShizuku(
                    "cmd", "deviceidle", "whitelist", "+${ctx.packageName}",
                    fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                )
            }
            if (Build.VERSION.SDK_INT >= 33) {
                SetupRow(notif, "4. Status notification", "Allow") {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }
}

@Composable
private fun SetupRow(done: Boolean, text: String, button: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text((if (done) "✅ " else "⚠️ ") + text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        if (!done && button != null) TextButton(onClick = onClick) { Text(button) }
    }
}
