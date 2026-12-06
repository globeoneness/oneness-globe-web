package com.permguard.ui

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.permguard.data.AppEntry
import com.permguard.data.AppRepository
import com.permguard.data.SensitivePermissions
import com.permguard.engine.PermissionController
import com.permguard.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(pkg: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by ShizukuManager.status.collectAsState()
    val changes by PermissionController.changes.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    var app by remember { mutableStateOf<AppEntry?>(null) }
    var busy by remember { mutableStateOf(false) }
    val ready = status == ShizukuManager.Status.READY

    LaunchedEffect(pkg, changes, tick) {
        app = withContext(Dispatchers.IO) { AppRepository.entry(ctx, pkg) }
    }

    fun run(block: () -> Unit) {
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) { block() }
            busy = false
            tick++
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(app?.label ?: pkg) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { padding ->
        val a = app
        if (a == null) {
            LinearProgressIndicator(Modifier.padding(padding).fillMaxWidth())
            return@Scaffold
        }
        LazyColumn(contentPadding = padding) {
            item {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(a.pkg, 56.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.label, style = MaterialTheme.typography.titleLarge)
                            Text(a.pkg, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Guard this app")
                            Text(
                                if (a.critical) "Essential app (launcher, phone, SMS or keyboard): guarding may break it"
                                else "Auto-lock its permissions when you leave it",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(checked = a.guarded, onCheckedChange = { on ->
                            run {
                                AppRepository.setGuarded(ctx, a.pkg, on)
                                if (!on) PermissionController.restore(ctx, a.pkg, "no longer guarded")
                            }
                        })
                    }
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = ready && !busy && a.granted.isNotEmpty(), onClick = {
                            run { PermissionController.lock(ctx, a.pkg, "manual lock") }
                        }) { Text("Lock now") }
                        OutlinedButton(enabled = ready && !busy && a.locked.isNotEmpty(), onClick = {
                            run { PermissionController.restore(ctx, a.pkg, "manual restore") }
                        }) { Text("Restore (${a.locked.size})") }
                    }
                    if (!ready) Text(
                        "Connect Shizuku to change permissions.",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                }
                HorizontalDivider()
            }
            SensitivePermissions.groups.forEach { group ->
                val perms = group.perms.filter { it in a.requested }
                if (perms.isEmpty()) return@forEach
                item(key = "g_${group.id}") {
                    Text(
                        group.label, style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(perms, key = { it }) { perm ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(SensitivePermissions.shortName(perm))
                            if (perm in a.locked) Text(
                                "🔒 Turned off by Guard", style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(
                            checked = perm in a.granted,
                            enabled = ready && !busy,
                            onCheckedChange = { on -> run { PermissionController.setPermission(ctx, a.pkg, perm, on) } },
                        )
                    }
                }
            }
        }
    }
}
