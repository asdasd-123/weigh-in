package app.weighin.c20

import android.content.Context
import android.content.BroadcastReceiver
import android.media.*
import android.util.Log
import java.util.concurrent.Executors

object Sounds {
    private val audio = Executors.newSingleThreadExecutor()
    private fun options(c:Context) = c.getSharedPreferences("sounds",Context.MODE_PRIVATE)
    fun enabled(c:Context) = options(c).getBoolean("enabled",true)
    fun loud(c:Context) = options(c).getBoolean("loud",true)
    fun setLoud(c:Context,on:Boolean) = options(c).edit().putBoolean("loud",on).apply()
    fun alarms(c:Context) = options(c).getBoolean("alarms",false)
    fun setEnabled(c:Context,on:Boolean) = options(c).edit().putBoolean("enabled",on).apply()
    fun setAlarms(c:Context,on:Boolean) = options(c).edit().putBoolean("alarms",on).apply()

    fun play(c:Context, notes:List<Ping>, pending:BroadcastReceiver.PendingResult?=null) {
        val context=c.applicationContext
        audio.execute {
            try {
                if (notes.isEmpty() || !enabled(context)) return@execute
                val alarm = alarms(context)
                val manager=context.getSystemService(AudioManager::class.java)
                if (!alarm && manager.ringerMode != AudioManager.RINGER_MODE_NORMAL) return@execute
                val pcm=bell(notes,loud(context))
                val track=AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder()
                        .setUsage(if(alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setSampleRate(RATE).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size*2).build()
                try {
                    check(track.write(pcm,0,pcm.size)==pcm.size)
                    track.play()
                    Thread.sleep(420L*notes.size+130L)
                    Log.d("C20Sound","played=$notes alarm=$alarm frames=${track.playbackHeadPosition}")
                } finally { track.release() }
            } catch (e:Exception) {
                Log.w("C20Sound","Audio did not complete",e)
            } finally { pending?.finish() }
        }
    }
}
