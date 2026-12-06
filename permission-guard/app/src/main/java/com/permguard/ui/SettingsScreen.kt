package com.permguard.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.permguard.data.Prefs
import com.permguard.data.SensitivePermissions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    var restore by remember { mutableStateOf(Prefs.restoreOnOpen) }
    var grace by remember { mutableStateOf(Prefs.graceSeconds) }
    var screenOff by remember { mutableStateOf(Prefs.lockOnScreenOff) }
    var disabled by remember { mutableStateOf(Prefs.disabledGroups) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Settings") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Section("When I open a locked app")
            Choice(!restore, "Ask me every time (recommended)",
                "Permissions stay off. When the app needs one, Android asks you and you tap Allow. " +
                    "They're turned off again after you leave the app.") {
                restore = false; Prefs.restoreOnOpen = false
            }
            Choice(restore, "Give its permissions back automatically",
                "No prompts. The app may need a moment or a restart to notice.") {
                restore = true; Prefs.restoreOnOpen = true
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Section("Wait after leaving an app")
            Text(
                "Android closes an app when its permission is removed, so a short wait avoids " +
                    "killing apps you're quickly switching between.",
                style = MaterialTheme.typography.bodySmall,
            )
            listOf(5 to "5 seconds", 15 to "15 seconds", 30 to "30 seconds", 60 to "1 minute", 300 to "5 minutes")
                .forEach { (s, label) ->
                    Choice(grace == s, label, null) { grace = s; Prefs.graceSeconds = s }
                }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Also lock when the screen turns off")
                    Text("Locks the app that was open too.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = screenOff, onCheckedChange = { screenOff = it; Prefs.lockOnScreenOff = it })
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Section("Permissions to auto-lock")
            SensitivePermissions.groups.forEach { g ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        disabled = if (g.id in disabled) disabled - g.id else disabled + g.id
                        Prefs.disabledGroups = disabled
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = g.id !in disabled, onCheckedChange = null)
                    Text(g.label, Modifier.padding(start = 8.dp))
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text(
                "Notes\n" +
                    "• Without root, Shizuku stops when the phone restarts. Open Shizuku and start it again " +
                    "after each reboot. Apps that are already locked stay locked until then.\n" +
                    "• Apps that work in the background (music, navigation, fitness, messengers) can stop " +
                    "working or delay notifications while locked. Turn off \"Guard\" for those apps.\n" +
                    "• Notification permission is never touched.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Section(title: String) =
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 4.dp))

@Composable
private fun Choice(selected: Boolean, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 8.dp)) {
            Text(title)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}
