package app.weighin.c20

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.bluetooth.le.*
import android.content.*
import android.os.*
import androidx.compose.runtime.*

class ScaleReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        if (!Listening.inWindow(context)) {
            if(Scale.background(context)) Listening.sync(context)
            return
        }
        if (!Scale.background(context)) return
        val error = intent.getIntExtra(BluetoothLeScanner.EXTRA_ERROR_CODE, 0)
        if (error != 0) { Scale.error(error); return }
        val notes = linkedSetOf<Ping>()
        intent.getParcelableArrayListExtra<ScanResult>(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT)
            ?.sortedBy { it.timestampNanos }?.forEach { notes.addAll(Scale.onFrame(context,it)) }
        if(notes.isNotEmpty() && Sounds.enabled(context)) {
            // Keep the process alive only for the duration of the confirmation.
            Sounds.play(context,notes.toList(),goAsync())
        }
    }
}

@SuppressLint("MissingPermission")
object Scale {
    private val session = Session()
    private val handler = Handler(Looper.getMainLooper())
    private fun prefs(c: Context) = c.getSharedPreferences("scale", Context.MODE_PRIVATE)
    fun background(c: Context) = prefs(c).getBoolean("background",false)
    var status by mutableStateOf("Listening for C20")
    var latest by mutableStateOf<Reading?>(null)
    var rows by mutableStateOf(listOf<Reading>())
    private var callback: ScanCallback? = null
    var problem by mutableStateOf<String?>(null)
    fun error(code:Int) { problem = "Scan error $code. Wait 30 seconds and retry." }
    private var loaded=false
    fun load(c: Context) {
        if(loaded) return
        loaded=true
        rows = c.savedRows()
    }
    fun restore(c: Context, incoming: List<Reading>): Int {
        load(c)
        val add = BackupFile.additions(rows,incoming)
        if (add.isEmpty()) return 0
        val edit = prefs(c).edit()
        add.forEach { edit.putString(it.time.toString(),it.stored()) }
        if (!edit.commit()) return -1
        rows = (rows + add).sortedByDescending { it.time }
        c.requestSync()
        return add.size
    }
    fun remove(c: Context, time: Long): Boolean {
        if (rows.none { it.time == time }) return false
        if (!prefs(c).edit().remove(time.toString()).commit()) return false
        rows = rows.withoutEntry(time)
        c.requestSync()
        if (session.reading?.time == time) {
            handler.removeCallbacks(expire)
            session.discard(time)
            latest = null
            status = session.status
        }
        return true
    }

    fun idle() {
        handler.removeCallbacks(expire)
        session.expire()
        status="Listening for C20"
        latest=null
    }
    private val expire = Runnable { session.expire(); status = session.status }

    fun onFrame(c: Context,result: ScanResult): List<Ping> {
        val notes=mutableListOf<Ping>()
        val record = result.scanRecord ?: return notes
        if (!record.deviceName.equals("eufy T9130",true)) return notes
        val ms = result.timestampNanos / 1000000
        val lag = (SystemClock.elapsedRealtime()-ms).coerceAtLeast(0)
        if(lag>60000) return notes
        val fields = record.manufacturerSpecificData ?: return notes
        for (i in 0 until fields.size()) {
            val packet = Frame.decode(fields.valueAt(i)) ?: continue
            val bg = background(c)
            if(packet.rawKg==0 && session.reading==null && status!="Settling") continue
            if(packet.stable && packet.rawKg!=0) load(c)
            val row = session.accept(result.device.address, packet, ms, System.currentTimeMillis()-lag,bg,rows.firstOrNull())
            if(row!=null) {
                val value = row.stored()
                if (!prefs(c).edit().putString(row.time.toString(),value).commit()) {
                    problem = "Storage error. Reading could not be saved."
                } else {
                    val old=rows.firstOrNull { it.time == row.time }
                    notes.addAll(row.newPings(old))
                    rows=if(old==null) listOf(row)+rows else rows.map { if(it.time==row.time) row else it }
                    c.requestSync(delay=22)
                }
            }
            status = session.status
            latest = session.reading
            if(!Listening.visible) continue
            handler.removeCallbacks(expire)
            handler.postDelayed(expire,if(packet.stable && packet.rawKg!=0) 21500L else 6500L)
        }
        return notes
    }

    private fun wake(c: Context) = PendingIntent.getBroadcast(c, 1, Intent(c,ScaleReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    private fun scanner(c: Context) = c.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner
    private val filters = listOf("eufy T9130","EUFY T9130","Eufy T9130").map {
        ScanFilter.Builder().setDeviceName(it).build()
    }
    fun stopAll(c:Context) {
        stop(c)
        if(background(c)) prefs(c).edit().putBoolean("background",false).apply()
        val pi=PendingIntent.getBroadcast(c,1,Intent(c,ScaleReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_MUTABLE)
        if(pi!=null) {
            runCatching { scanner(c)?.stopScan(pi) }
            pi.cancel()
        }
    }

    fun stop(c: Context) {
        val cb=callback ?: return
        callback=null
        runCatching { scanner(c)?.stopScan(cb) }
    }
    fun start(c: Context, screenOff: Boolean) {
        val ctx=c.applicationContext
        problem=null
        try {
            val ble=scanner(ctx)
            if(ble==null) { problem="Turn on Bluetooth, then retry."; return }
            if(screenOff) {
                stop(ctx)
                val request = wake(ctx)
                ble.stopScan(request)
                val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
                val code=ble.startScan(filters,settings,request)
                if (code!=0) { error(code); return }
                prefs(ctx).edit().putBoolean("background",true).commit()
            } else if(callback==null) {
                val cb=object: ScanCallback() {
                    override fun onScanResult(type: Int, result: ScanResult) {
                        if(callback !== this || !Listening.visible) return
                        val notes=onFrame(ctx,result)
                        if(notes.isNotEmpty()) Sounds.play(ctx,notes)
                    }
                    override fun onScanFailed(code:Int) {
                        if (callback !== this) return
                        callback=null
                        error(code)
                    }
                }
                ble.startScan(filters,ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),cb)
                callback=cb
            }
        } catch(e:SecurityException) { problem="Allow Nearby devices, then retry." }
          catch(e:IllegalStateException) { problem="Check Bluetooth, then retry." }
    }
}
