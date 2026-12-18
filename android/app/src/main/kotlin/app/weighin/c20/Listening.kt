package app.weighin.c20

import android.Manifest
import android.app.*
import android.bluetooth.BluetoothAdapter
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.util.Log
import androidx.compose.runtime.*
import java.time.*

class WindowReceiver: BroadcastReceiver() {
    override fun onReceive(c:Context, i:Intent) {
        if(i.action==BluetoothAdapter.ACTION_STATE_CHANGED) {
            when(i.getIntExtra(BluetoothAdapter.EXTRA_STATE,-1)) {
                BluetoothAdapter.STATE_OFF -> { Listening.disconnected(c); return }
                BluetoothAdapter.STATE_ON -> Unit
                else -> return
            }
        }
        Listening.sync(c,force = i.action == BluetoothAdapter.ACTION_STATE_CHANGED ||
            i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED)
    }
}

object Listening {
    var visible = false
    var plan by mutableStateOf(Schedule())
        private set
    var precise by mutableStateOf(false)
        private set
    var scan by mutableStateOf(ScanMode.OFF)
        private set
    var soundLimited by mutableStateOf(false)
        private set
    private var initialized = false
    private val handler = Handler(Looper.getMainLooper())
    private var timer: Runnable? = null

    fun permission(c:Context) = listOf(Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT)
        .all { c.checkSelfPermission(it)==PackageManager.PERMISSION_GRANTED }

    private fun load(c:Context) {
        if(initialized) return
        val prefs=c.getSharedPreferences("listening", Context.MODE_PRIVATE)
        plan=runCatching { Schedule(Mode.valueOf(prefs.getString("mode","SCHEDULED")!!),
            LocalTime.ofSecondOfDay(prefs.getInt("from",300)*60L),
            LocalTime.ofSecondOfDay(prefs.getInt("to",480)*60L)) }.getOrDefault(Schedule())
        initialized=true
    }
    fun save(c:Context,s:Schedule) {
        c.getSharedPreferences("listening",Context.MODE_PRIVATE).edit().putString("mode",s.mode.name)
            .putInt("from",s.start.toSecondOfDay()/60).putInt("to",s.end.toSecondOfDay()/60).apply()
        initialized=true
        plan=s
        sync(c)
    }
    fun inWindow(c:Context):Boolean {
        load(c)
        return plan.active(LocalTime.now())
    }
    private fun alarm(c:Context, now:ZonedDateTime, allowed:Boolean) {
        val manager=c.getSystemService(AlarmManager::class.java)
        val event=PendingIntent.getBroadcast(c,77,Intent(c,WindowReceiver::class.java),PendingIntent.FLAG_IMMUTABLE)
        precise=manager.canScheduleExactAlarms()
        timer?.let{handler.removeCallbacks(it)}
        timer=null
        val at=if(allowed) plan.next(now)?.toEpochMilli() else null
        if(at==null) { manager.cancel(event); return }
        if(visible) {
            // While the dashboard is open update it at the edge even without exact access.
            timer=Runnable { sync(c) }.also { handler.postDelayed(it,(at-System.currentTimeMillis()).coerceAtLeast(1)) }
        }
        if(precise) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,event)
                return
            } catch (_:SecurityException) { precise=false }
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,event)
    }
    fun disconnected(c:Context) {
        Scale.stopAll(c)
        scan=ScanMode.OFF
        c.stopService(Intent(c,ListenerService::class.java))
        if(plan.scanAt(LocalTime.now(),visible)!=ScanMode.OFF) Scale.problem="Turn on Bluetooth, then retry."
    }
    fun sync(context:Context,force:Boolean=false) {
        val c=context.applicationContext
        load(c)
        val now=ZonedDateTime.now()
        val allowed=permission(c)
        alarm(c,now,allowed)
        val target=if (allowed) plan.scanAt(now.toLocalTime(),visible) else ScanMode.OFF
        val service=Intent(c,ListenerService::class.java)
        val background=target==ScanMode.BACKGROUND
        if(target==ScanMode.OFF || force || scan!=target) {
            // Switch delivery mechanisms without discarding an in-progress weigh-in.
            Scale.stopAll(c)
            scan=ScanMode.OFF
        }
        soundLimited=false
        if(!background || !Sounds.enabled(c)) c.stopService(service)
        if(target==ScanMode.OFF) {
            Scale.problem=null
            Scale.idle()
            Log.d("WeighSchedule","Stopped • ${plan.mode}")
            return
        }
        if(scan!=target || Scale.problem!=null) {
            Scale.start(c,background)
            scan=if(Scale.problem==null) target else ScanMode.OFF
        }
        if(scan==ScanMode.OFF) { c.stopService(service); return }
        if(background && Sounds.enabled(c)) {
            try {
                c.startForegroundService(service)
            } catch(e:IllegalStateException) { soundLimited=true }
              catch(e:SecurityException) { soundLimited=true }
        }
        Log.d("WeighSchedule","Active • ${plan.mode} • $scan • exact=$precise")
    }
    fun hide(c:Context) {
        visible=false
        timer?.let { handler.removeCallbacks(it) }
        timer=null
        // Keep an existing in-window scan. Re-evaluate if a clock edge coincided with onStop.
        if(scan!=ScanMode.BACKGROUND || !inWindow(c)) sync(c)
    }
}
