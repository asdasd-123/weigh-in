package app.weighin.c20

import android.content.*
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import kotlinx.coroutines.*

class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(),color=fog,contentColor=ink) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement=Arrangement.spacedBy(18.dp)) {
                        Text("Weigh In privacy",fontSize=26.sp,fontWeight=FontWeight.Bold)
                        Text("Weigh In stores readings and your optional profile on this device. It has no account or advertising service.")
                        Text("You can allow Weigh In to write weight, heart rate or estimated body fat with timestamps to Health Connect. Google Health and other apps you authorise can copy these values.")
                        Text("For Trends, you can separately allow reading weight, heart rate, body fat and older history. Weigh In reads only the selected chart’s metric while open. External readings stay in memory for the chart. They are excluded from exports, backups and local deletion.")
                        Text("Disable sharing on the Sync tab or revoke access in Health Connect. Previously exported data can remain. Delete entries while connected to remove our records for enabled types.")
                        Text("File backup is separate. The file contains all recorded measurements and times in plain text. Only select a private location. Disconnecting leaves the file in place.")
                        Button({finish()}) { Text("Close") }
                    }
                }
            }
        }
    }
}

@Composable
fun SyncPage(profile: Profile?, edit: () -> Unit) {
    val c = LocalContext.current
    val prefs = remember { c.sharing() }
    var state by remember { mutableStateOf<Map<String,*>>(prefs.all) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p,_ -> state = p.all }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement=Arrangement.spacedBy(14.dp)) {
        HealthPanel(state,profile,edit)
        BackupPanel(state)
        TextButton({c.startActivity(Intent(c,PrivacyActivity::class.java))}) { Text("How Weigh In uses your data") }
    }
}

@Composable
private fun HealthPanel(state: Map<String,*>, profile: Profile?, edit: () -> Unit) {
    val c = LocalContext.current
    val active = Export.entries.filter { state.containsKey(it.name) }
    var choices by rememberSaveable {
        mutableStateOf<List<String>>(active.ifEmpty { listOf(Export.WEIGHT,Export.PULSE) }.map { it.name })
    }
    var confirm by remember { mutableStateOf(false) }
    val prefs = c.sharing()
    val access = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        val editor = prefs.edit()
        val now = System.currentTimeMillis()
        val accepted = Export.entries.filter { it.name in choices && it.permission in granted }
        for (type in Export.entries) {
            if (type in accepted) editor.putLong(type.name,prefs.getLong(type.name,now))
            else editor.remove(type.name)
        }
        editor.putString("health",if (accepted.isEmpty()) "No access granted. Check Health Connect permissions." else "Queued").apply()
        c.requestSync(Destination.HEALTH)
    }
    if (confirm) AlertDialog(onDismissRequest={confirm=false},
        title={Text("Include existing history?")},
        text={Text("Send eligible measurements from all ${Scale.rows.size} weigh-ins, including outside trend hours, for ${active.joinToString { it.title }}. Review test or visitor readings first. Restored history will also be included.")},
        confirmButton={Button({
            val editor = prefs.edit()
            active.forEach { editor.putLong(it.name,0L) }
            editor.apply()
            c.requestSync(Destination.HEALTH)
            confirm=false
        }) { Text("Include history") }},
        dismissButton={ TextButton({confirm=false}) { Text("Cancel") } })
    Column(card,verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Text("Google Health",fontSize=21.sp,fontWeight=FontWeight.Bold)
        Text("Via Health Connect  ·  " + if (active.isEmpty()) "Off" else "On",color=accent,fontWeight=FontWeight.Medium)
        Text("Share new weigh-ins, including outside trend hours. Other apps with Health Connect access can also read them.",color=dim)
        val available = HealthConnectClient.getSdkStatus(c) == HealthConnectClient.SDK_AVAILABLE
        if (!available) Text("Install or update Health Connect to enable syncing.",color=dim)
        Export.entries.forEach { type ->
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Checkbox(type.name in choices,onCheckedChange={ checked ->
                    choices=if (checked) choices+type.name else choices-type.name
                })
                Text(type.title)
            }
        }
        if (Export.FAT.name in choices) {
            Text("Only eligible readings with impedance and a profile get a body fat estimate. Profile changes update eligible estimates.",color=dim,fontSize=14.sp)
            if (profile==null) TextButton(edit) { Text("Set profile") }
        }
        Button(onClick={
            access.launch(Export.entries.filter { it.name in choices }.mapTo(mutableSetOf()) { it.permission })
        },enabled=available && choices.isNotEmpty()) {
            Text(if (active.isEmpty()) "Connect to Health Connect" else "Apply permissions")
        }
        if (active.isNotEmpty()) {
            Text("Enabled · "+active.joinToString { it.title },color=accent,fontSize=14.sp)
            if (active.any { state[it.name] != 0L }) {
                OutlinedButton({confirm=true}) { Text("Include older weigh-ins") }
            } else Text("Includes existing history",color=dim)
            Row {
                TextButton({ c.requestSync(Destination.HEALTH) }) { Text("Sync now") }
                TextButton({
                    val editor = prefs.edit()
                    Export.entries.forEach { editor.remove(it.name) }
                    editor.putString("health","Off. Existing copies may remain.").apply()
                }) { Text("Stop sharing") }
            }
        }
        (state["health"] as? String)?.let { Text(it,color=accent,fontSize=14.sp) }
        HorizontalDivider()
        Text("In Google Health, open Connections → Partner apps and enable Health Connect access for the same measurements.",fontSize=14.sp,color=dim)
        Text("To see past readings, open Weight, Heart rate or Body fat in Trends and enable Health Connect history for that chart.",fontSize=14.sp,color=dim)
        TextButton({
            runCatching { c.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
                .onFailure { prefs.edit().putString("health","Open Health Connect from Android Settings.").apply() }
        }) { Text("Health Connect settings") }
    }
}

@Composable
private fun BackupPanel(state: Map<String,*>) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<List<Reading>?>(null) }
    val linked = state["uri"] != null
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            message="Saving…"
            try {
                withContext(Dispatchers.IO) {
                    val snapshot = BackupFile.encode(c.savedRows())
                    c.contentResolver.openOutputStream(uri,"w")!!.use { it.write(snapshot) }
                }
                message="Snapshot written. Check your chosen folder to confirm upload."
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { message="Couldn’t write snapshot. Try another location." }
        }
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                c.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                c.sharing().edit().putString("uri",uri.toString()).remove("written").apply()
                c.requestSync(Destination.FILE)
                message=""
            }.onFailure { message="Couldn’t keep write access. Choose another location." }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            message="Checking backup…"
            try {
                val rows = withContext(Dispatchers.IO) {
                    c.contentResolver.openInputStream(uri)!!.use { BackupFile.decode(it) }
                }
                val extra = BackupFile.additions(Scale.rows,rows)
                if (extra.isEmpty()) message="No new entries in this backup."
                else { pending=extra; message="" }
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { message="Couldn’t verify this backup. History is unchanged." }
        }
    }
    pending?.let { rows ->
        AlertDialog(onDismissRequest={pending=null},title={Text("Restore ${rows.size} weigh-ins?")},
            text={Text("Existing entries are kept. This may bring back deleted readings. Restored entries are included in linked backups and any enabled history sharing.")},
            confirmButton={Button({
                val count = Scale.restore(c,rows)
                message=if (count < 0) "Restore failed." else "Restored $count weigh-ins."
                pending=null
            }) { Text("Restore") }},
            dismissButton={TextButton({pending=null}) { Text("Cancel") }})
    }
    Column(card,verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("Drive backup",fontSize=21.sp,fontWeight=FontWeight.Bold)
        Text(if (linked) "Automatic file updates on" else "Off",color=accent,fontWeight=FontWeight.Medium)
        Text("Choose a private folder in Google Drive using the file picker. The same CSV updates after changes, including deletions. It contains all recorded measurements and times in plain text. Your profile stays here.",color=dim)
        if (linked) {
            val provider = Uri.parse(state["uri"].toString()).authority
            val name = provider?.let { c.packageManager.resolveContentProvider(it,0)?.loadLabel(c.packageManager)?.toString() }
            Text("Linked via " + (name ?: provider.orEmpty()),fontSize=14.sp)
            Text(state["file"]?.toString() ?: "Waiting for first backup",color=accent)
            Text("Check Drive to confirm upload.",color=dim,fontSize=14.sp)
            Row {
                OutlinedButton({
                    c.sharing().edit().remove("written").apply()
                    c.requestSync(Destination.FILE)
                }) { Text("Back up now") }
                TextButton({ c.stopBackup(); message="File kept. Automatic updates stopped." }) { Text("Disconnect") }
            }
        } else Button({create.launch("Weigh-In-backup.csv")}) { Text("Set up automatic backup") }
        TextButton({export.launch("Weigh-In-${java.time.LocalDate.now()}.csv")}) { Text("Save a one-off copy") }
        OutlinedButton({open.launch(arrayOf("*/*"))}) { Text("Restore from backup") }
        if (message.isNotEmpty()) Text(message,color=accent)
    }
}
