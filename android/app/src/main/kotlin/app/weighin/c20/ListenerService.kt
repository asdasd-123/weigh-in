package app.weighin.c20

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.os.IBinder

// The dashboard or a scheduled window starts the connected-device
// foreground service for audible Bluetooth feedback.
class ListenerService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Scale.background(this) || !Listening.inWindow(this) || !Sounds.enabled(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val channel="scale_listening"
        val manager=getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(channel,"Scale listener",NotificationManager.IMPORTANCE_LOW).apply {
            setSound(null,null)
            enableVibration(false)
            setShowBadge(false)
        })
        val open = PendingIntent.getActivity(this,0,
            Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val message=Notification.Builder(this,channel)
            .setSmallIcon(R.drawable.ic_scan)
            .setContentTitle("Listening for C20")
            .setContentText("Tap to manage listening hours and sounds.")
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(true)
            .build()
        try {
            startForeground(42,message,ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } catch (e: SecurityException) {
            Scale.problem="Please allow Nearby devices and reopen Weigh In."
            stopSelf()
        }
        return START_NOT_STICKY
    }
}
