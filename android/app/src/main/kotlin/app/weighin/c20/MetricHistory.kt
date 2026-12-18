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
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.*
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.*

internal val readHeart = HealthPermission.getReadPermission(HeartRateRecord::class)
internal val readFat = HealthPermission.getReadPermission(BodyFatRecord::class)

private suspend fun fetchSeries(client: HealthConnectClient, metric: Measure, filter: Schedule,
                                period: Int, full: Boolean, own: String): List<SourceHistory> {
    val end = Instant.now()
    val zone = ZoneId.systemDefault()
    val requested = if (period == 0) Instant.EPOCH else
        end.atZone(zone).toLocalDate().minusDays(period-1L).atStartOfDay(zone).toInstant()
    val start = if (full) requested else maxOf(requested,end.minus(30,ChronoUnit.DAYS))
    val series = HistorySeries(metric, filter, start,end,own,zone)
    val range = TimeRangeFilter.between(start,end)
    var token: String? = null
    do {
        currentCoroutineContext().ensureActive()
        token = if (metric==Measure.HEART) {
            val page = client.readRecords(ReadRecordsRequest(HeartRateRecord::class,range,
                pageSize=500,pageToken=token))
            for (record in page.records) {
                currentCoroutineContext().ensureActive()
                val source = record.metadata.dataOrigin.packageName
                for (sample in record.samples) series.add(source,sample.time,sample.beatsPerMinute.toDouble())
            }
            page.pageToken
        } else {
            val page = client.readRecords(ReadRecordsRequest(BodyFatRecord::class,range,
                pageSize=1000,pageToken=token))
            for (record in page.records) {
                series.add(record.metadata.dataOrigin.packageName,record.time,record.percentage.value)
            }
            page.pageToken
        }
    } while (!token.isNullOrBlank())
    return series.finish()
}

data class MetricView(
    val source: SourceHistory? = null,
    val label: String = "",
    val fill: Boolean = false,
    val enabled: Boolean = false,
    val panel: @Composable () -> Unit = {}
)

private fun sourceName(c: Context, source: String): String = runCatching {
    c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(source,0)).toString()
}.getOrDefault(when (source) {
    "com.google.android.apps.fitness" -> "Google Fit"
    "com.fitbit.FitbitMobile" -> "Google Health"
    "nl.appyhapps.healthsync" -> "Health Sync"
    else -> source
})

@Composable
fun metricHistory(metric: Measure, filter: Schedule, period: Int, today: LocalDate): MetricView {
    if (metric!=Measure.FAT && metric!=Measure.HEART) return MetricView()
    val c = LocalContext.current
    val settings = remember { c.getSharedPreferences("trends",Context.MODE_PRIVATE) }
    val id = "history_${metric.name}"
    val permission = if (metric==Measure.HEART) readHeart else readFat
    val client = remember {
        runCatching {
            if (HealthConnectClient.getSdkStatus(c)==HealthConnectClient.SDK_AVAILABLE)
                HealthConnectClient.getOrCreate(c) else null
        }.getOrNull()
    }
    val supported = remember(client) {
        client?.features?.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }
    var enabled by remember(id) { mutableStateOf(settings.getBoolean(id,false)) }
    var chosen by remember(id) { mutableStateOf(settings.getString(id+"_source",null)) }
    var fill by remember(id) { mutableStateOf(settings.getBoolean(id+"_fill",true)) }
    var foreground by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var sources by remember(id,filter,period,today) { mutableStateOf<List<SourceHistory>?>(null) }
    var limited by remember(id) { mutableStateOf(false) }
    var issue by remember(id) { mutableStateOf("") }
    fun enable(value: Boolean) {
        settings.edit().putBoolean(id,value).apply()
        enabled=value
        issue=""
        sources=null
        limited=false
    }
    val request = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        enable(true)
        refresh++
    }
    fun ask() {
        if (client==null) { issue="Install or update Health Connect."; return }
        request.launch(if (supported) setOf(permission,readHistory) else setOf(permission))
    }
    LifecycleResumeEffect(Unit) {
        foreground=true
        onPauseOrDispose { foreground=false }
    }
    LaunchedEffect(enabled,foreground,metric,refresh,period,filter,today) {
        sources=null
        if (!enabled || !foreground) return@LaunchedEffect
        if (client==null) { issue="Health Connect unavailable."; return@LaunchedEffect }
        issue=""
        try {
            val access = client.permissionController.getGrantedPermissions()
            if (permission !in access) {
                enable(false)
                issue="Allow reading ${metric.label.lowercase()} in Health Connect → App permissions → Weigh In."
                return@LaunchedEffect
            }
            limited = readHistory !in access
            sources = withContext(Dispatchers.IO) {
                fetchSeries(client,metric,filter,period,!limited,c.packageName)
            }
        } catch (e: CancellationException) { throw e }
          catch (_: Exception) { issue="History couldn’t load. Try a shorter date range or review access." }
    }
    val options = sources.orEmpty()
    val selected = options.find { it.source==chosen } ?: if (chosen==null) options.firstOrNull() else null
    val names = remember(options) { options.associate { it.source to sourceName(c,it.source) } }
    val name = names[selected?.source].orEmpty()
    var menu by remember(id) { mutableStateOf(false) }
    return MetricView(if (enabled) selected else null,name,fill,enabled) {
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Health Connect history",Modifier.weight(1f),fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                if (enabled) Switch(true,{enable(false)})
                else TextButton({ask()}) { Text("Connect") }
            }
            val note = when {
                issue.isNotEmpty() -> issue
                !enabled -> "Read ${metric.label.lowercase()} from other apps for this chart only."
                sources==null -> "Loading ${metric.label.lowercase()} history…"
                options.isEmpty() -> "No other app shared ${metric.label.lowercase()} for these dates. Try All or check the source app’s write access."
                selected==null -> "The previous source has no data for these dates. Choose another source."
                selected.days.isEmpty() -> "Readings found outside trend hours. Try All day."
                metric==Measure.HEART -> "Daily average of heart rate samples in trend hours. This can include exercise."
                else -> "Recorded percentages from this source. Estimates can differ between devices."
            }
            Text(note,color=dim,fontSize=13.sp,lineHeight=17.sp)
            if (enabled) {
                if (options.size>1 || (selected==null && options.isNotEmpty())) Box {
                    OutlinedButton({menu=true}) { Text(if (selected==null) "Choose source" else "Source · $name ▾") }
                    DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                        options.forEach { source ->
                            DropdownMenuItem(text={Text("${names[source.source]} · ${source.days.size} days")},onClick={
                                chosen=source.source
                                settings.edit().putString(id+"_source",chosen).apply()
                                menu=false
                            })
                        }
                    }
                } else if (selected!=null) Text("Source · $name",color=accent,fontSize=14.sp)
                ChoiceRow(listOf("Source only","Fill gaps"),if(fill) "Fill gaps" else "Source only") {
                    fill=it=="Fill gaps"
                    settings.edit().putBoolean(id+"_fill",fill).apply()
                }
                Text(when {
                    !fill -> "Source only excludes readings saved by Weigh In."
                    selected==null || selected.days.isEmpty() -> "Showing available Weigh In readings."
                    else -> "Weigh In takes priority. Other days use $name."
                },color=dim,fontSize=13.sp,lineHeight=17.sp)
            }
            if (limited && enabled) Text("Only the past 30 days are available.",fontSize=13.sp,color=dim)
            if (issue.isNotEmpty() || limited || (enabled && sources?.isEmpty()==true)) Row {
                TextButton({ if (limited || !enabled) ask() else refresh++ }) {
                    Text(if (limited || !enabled) "Review access" else "Retry")
                }
                TextButton({runCatching { c.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
                    .onFailure {issue="Open Health Connect from Android Settings."}}) { Text("Settings") }
            }
        }
    }
}
