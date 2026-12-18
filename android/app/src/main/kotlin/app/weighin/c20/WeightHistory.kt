package app.weighin.c20

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.*

internal val readWeight = HealthPermission.getReadPermission(WeightRecord::class)
internal const val readHistory = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY

private suspend fun readWeights(client: HealthConnectClient, full: Boolean): List<ExternalWeight> {
    val end = Instant.now()
    val start = if (full) Instant.EPOCH else end.minus(30,ChronoUnit.DAYS)
    val result = mutableListOf<ExternalWeight>()
    var token: String? = null
    do {
        currentCoroutineContext().ensureActive()
        val page = client.readRecords(ReadRecordsRequest(
            recordType=WeightRecord::class,
            timeRangeFilter=TimeRangeFilter.between(start,end),
            pageSize=1000, pageToken=token
        ))
        page.records.forEach { r ->
            result += ExternalWeight(r.time.toEpochMilli(),r.weight.inKilograms,r.metadata.dataOrigin.packageName,r.metadata.id)
        }
        token = page.pageToken
    } while (!token.isNullOrBlank())
    return result
}

// Keep the effect outside LazyColumn so scrolling never initiates another read.
@Composable
fun WeightHistory(onShow: () -> Unit, active: Boolean,
                  content: @Composable (List<Reading>, @Composable () -> Unit, (LocalDate)->Unit) -> Unit) {
    val c = LocalContext.current
    val prefs = remember { c.getSharedPreferences("trends",Context.MODE_PRIVATE) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("external",false)) }
    var hidden by remember { mutableStateOf(prefs.getStringSet("excluded",null)?.toSet().orEmpty()) }
    var reviewing by remember { mutableStateOf(false) }
    var reviewDay by remember { mutableStateOf<LocalDate?>(null) }
    var foreground by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf<List<ExternalWeight>?>(null) }
    var limited by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val client = remember { runCatching {
        if (HealthConnectClient.getSdkStatus(c) == HealthConnectClient.SDK_AVAILABLE)
            HealthConnectClient.getOrCreate(c) else null
    }.getOrNull() }
    val supportsHistory = remember(client) {
        client?.features?.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }
    val request = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        previewing = !enabled
        refresh++
    }
    fun ask() {
        if (client == null) { message="Install or update Health Connect first."; return }
        val types = if (supportsHistory) setOf(readWeight,readHistory) else setOf(readWeight)
        request.launch(types)
    }
    fun setEnabled(show: Boolean) {
        prefs.edit().putBoolean("external",show).apply()
        enabled = show
        previewing = false
        if (!show) { loaded=null; message=""; limited=false }
    }
    LifecycleResumeEffect(Unit) {
        foreground=true
        onPauseOrDispose { foreground=false }
    }
    val want = active && (enabled || previewing)
    LaunchedEffect(want,foreground,refresh) {
        loaded=null
        busy=false
        if (!want || !foreground) return@LaunchedEffect
        if (client == null) { message="Health Connect unavailable."; return@LaunchedEffect }
        busy=true
        message=""
        try {
            val grants = client.permissionController.getGrantedPermissions()
            if (readWeight !in grants) {
                message="Allow Read weight in Health Connect → App permissions → Weigh In."
                previewing=false
            } else {
                limited = readHistory !in grants
                loaded = withContext(Dispatchers.IO) { readWeights(client,!limited) }
            }
        } catch (e: CancellationException) { throw e }
          catch (_: Exception) {
              message="Couldn’t load weight history. Check Health Connect access and retry."
              previewing=false
          } finally { busy=false }
    }
    val entries = remember(loaded,Scale.rows) {
        extraWeights(Scale.rows,loaded.orEmpty(),c.packageName,System.currentTimeMillis())
    }
    val rows = remember(entries,hidden) { entries.visibleWeights(hidden) }
    fun summary(): String {
        if (entries.isEmpty()) return "No additional weights found. Check that the original app has written weights to Health Connect."
        if (rows.isEmpty()) return "All external weights are hidden. Use Review to show them again."
        val date = DateTimeFormatter.ofPattern("d MMM yyyy")
        val range = rows.first().at().format(date) + " – " + rows.last().at().format(date)
        return "${rows.size} additional weights · $range"
    }
    fun cancel() { previewing=false; loaded=null }
    if (previewing && loaded != null) {
        AlertDialog(onDismissRequest={cancel()},title={Text("Weight history")},
            text={Text(summary() + (if (limited) "\n\nOnly the last 30 days were checked. Allow past data for older readings." else "") +
                "\n\nThese readings appear only in Trends. They stay out of History, Drive and sync exports.")},
            confirmButton={
                if (entries.isNotEmpty()) Button({ setEnabled(true); onShow() }) { Text("Show in Trends") }
                else TextButton({ cancel() }) { Text("Close") }
            },
            dismissButton={ if (entries.isNotEmpty()) TextButton({cancel()}) { Text("Cancel") } })
    }
    if (reviewing && enabled && loaded != null) {
        ReviewWeights(entries,hidden,reviewDay,{ reviewing=false }) { id ->
            val updated = if (id in hidden) hidden-id else hidden+id
            prefs.edit().putStringSet("excluded",updated).apply()
            hidden = updated
        }
    }
    content(if (enabled) rows else emptyList(), {
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Health Connect history",Modifier.weight(1f),fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                if (enabled) Switch(true,{setEnabled(false)})
                else TextButton({ask()},enabled=!busy) { Text("Preview") }
            }
            val note = when {
                busy -> "Loading weights…"
                message.isNotEmpty() -> message
                enabled && loaded != null -> summary()
                else -> "Read weights from other apps for this chart only."
            }
            Text(note,color=dim,fontSize=13.sp,lineHeight=17.sp)
            if (enabled && entries.isNotEmpty()) {
                TextButton({reviewDay=null; reviewing=true},contentPadding=PaddingValues(0.dp)) {
                    val count = entries.size-rows.size
                    Text("Review weights" + if (count>0) " · $count hidden" else "")
                }
            }
            if (limited && supportsHistory) Text("Limited to 30 days. Allow past data for older readings.",color=dim,fontSize=13.sp)
            if (message.isNotEmpty() || limited || (enabled && entries.isEmpty() && !busy)) {
                Row {
                    TextButton({ask()}) { Text("Review access") }
                    TextButton({runCatching { c.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
                        .onFailure { message="Open Health Connect in Android Settings." }}) { Text("Settings") }
                }
            }
        }
    }) { day -> reviewDay=day; reviewing=true }
}
