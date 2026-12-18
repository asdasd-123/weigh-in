package app.weighin.c20

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Percentage
import androidx.work.*
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*

fun Context.sharing() = getSharedPreferences("sharing",Context.MODE_PRIVATE)
fun Context.savedRows() = storedRows(getSharedPreferences("scale",Context.MODE_PRIVATE).all)
fun Context.enabledTypes() = Export.entries.filter { sharing().contains(it.name) }.toSet()

private val Export.recordType get() = when (this) {
    Export.WEIGHT -> WeightRecord::class
    Export.FAT -> BodyFatRecord::class
    Export.PULSE -> HeartRateRecord::class
}
val Export.permission get() = HealthPermission.getWritePermission(recordType)

private val scaleDevice = Device(type=Device.TYPE_SCALE,manufacturer="eufy",model="T9130")

internal fun HealthSample.record(kind: Export, version: Long): Record {
    val start = Instant.ofEpochMilli(time)
    val zone = ZoneId.systemDefault().rules.getOffset(start)
    val meta = Metadata.autoRecorded(scaleDevice, kind.id(time), version)
    return when (kind) {
        Export.WEIGHT -> WeightRecord(start,zone,Mass.kilograms(value),meta)
        Export.FAT -> BodyFatRecord(start,zone,Percentage(value),meta)
        Export.PULSE -> HeartRateRecord(start,zone,start.plusSeconds(1),zone,
            listOf(HeartRateRecord.Sample(start,value.toLong())),meta)
    }
}

enum class Destination(val key: String) { HEALTH("health"), FILE("file") }

fun Context.requestSync(only: Destination? = null, delay: Long = 0) {
    val prefs = sharing()
    for (d in Destination.entries) {
        if (only != null && only != d) continue
        if (d == Destination.HEALTH && enabledTypes().isEmpty()) continue
        if (d == Destination.FILE && !prefs.contains("uri")) continue
        val request = OneTimeWorkRequestBuilder<SyncWork>()
            .setInitialDelay(delay,TimeUnit.SECONDS)
            .setInputData(workDataOf("destination" to d.name)).build()
        prefs.edit().putString(d.key,"Queued").apply()
        // Keep writes serial per destination. Each run rechecks the latest settings and history.
        WorkManager.getInstance(this).enqueueUniqueWork("weigh-"+d.key,
            ExistingWorkPolicy.APPEND_OR_REPLACE,request)
    }
}

class SyncWork(private val c: Context, params: WorkerParameters) : CoroutineWorker(c,params) {
    private val prefs = c.sharing()
    private val journal = c.getSharedPreferences("sent",Context.MODE_PRIVATE)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val d = Destination.valueOf(inputData.getString("destination")!!)
        val uri = prefs.getString("uri",null)
        val selected = c.enabledTypes()
        if ((d == Destination.FILE && uri == null) ||
            (d == Destination.HEALTH && selected.isEmpty())) return@withContext Result.success()
        fun status(s: String) {
            if (d == Destination.FILE && prefs.getString("uri",null) != uri) return
            if (d == Destination.HEALTH && c.enabledTypes() != selected) return
            prefs.edit().putString(d.key,s).apply()
        }
        try {
            val rows = c.savedRows()
            val stamp = java.text.SimpleDateFormat("d MMM, HH:mm",java.util.Locale.getDefault()).format(java.util.Date())
            if (d == Destination.FILE) {
                val snapshot = BackupFile.encode(rows)
                val fingerprint = snapshot.decodeToString().trimEnd().substringAfterLast(',')
                if (prefs.getString("uri",null) != uri) return@withContext Result.success()
                if (prefs.getString("written",null) != fingerprint) {
                    val file = Uri.parse(uri!!)
                    check(c.contentResolver.persistedUriPermissions.any { it.uri == file && it.isWritePermission })
                    c.contentResolver.openOutputStream(file,"wt")!!.use { it.write(snapshot) }
                    if (prefs.getString("uri",null) == uri) prefs.edit().putString("written",fingerprint).apply()
                }
                status("Saved to file · ${rows.size} entries · $stamp")
            } else {
                if (HealthConnectClient.getSdkStatus(c) != HealthConnectClient.SDK_AVAILABLE) {
                    status("Health Connect unavailable. Check for updates.")
                    return@withContext Result.success()
                }
                val client = HealthConnectClient.getOrCreate(c)
                val grants = client.permissionController.getGrantedPermissions()
                val allowed = selected.filter { it.permission in grants }
                for (type in allowed) syncType(client,type,rows)
                status(if (allowed.size < selected.size) "Missing permissions. Review access and retry."
                    else "Health Connect updated · $stamp")
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val retry = e !is SecurityException && runAttemptCount < 3
            status((if (d == Destination.FILE) "Couldn’t write backup." else "Health Connect sync failed.") +
                (if (retry) " Retrying…" else " Check access and try again."))
            if (retry) Result.retry() else Result.success()
        }
    }

    private suspend fun syncType(client: HealthConnectClient, type: Export, rows: List<Reading>) {
        val since = prefs.getLong(type.name,Long.MAX_VALUE)
        if (since == Long.MAX_VALUE) return
        val changes = planChanges(rows,type,since,readProfile(c),journal.all)
        for (batch in changes.remove.chunked(100)) {
            if (!prefs.contains(type.name)) return
            client.deleteRecords(type.recordType,emptyList(),batch)
            val edit = journal.edit()
            batch.forEach { edit.remove(it) }
            check(edit.commit())
        }
        for (batch in changes.write.chunked(100)) {
            if (!prefs.contains(type.name)) return
            val version = maxOf(System.currentTimeMillis(),journal.getLong("version",0)+1)
            // Mark attempts first so a deletion can clean up even if Android
            // stops this process after Health Connect accepts the records.
            val before = journal.edit().putLong("version",version)
            batch.forEach { before.putString(type.id(it.time),"pending") }
            check(before.commit())
            client.insertRecords(batch.map { it.record(type,version) })
            val after = journal.edit()
            batch.forEach { after.putString(type.id(it.time),it.value.toString()) }
            check(after.commit())
        }
    }
}

fun Context.stopBackup() {
    val uri = sharing().getString("uri",null) ?: return
    sharing().edit().remove("uri").remove("written").remove("file").apply()
    runCatching { contentResolver.releasePersistableUriPermission(Uri.parse(uri),
        Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
}
