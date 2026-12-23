package moe.susil.sonora.data.listentogether

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import moe.susil.sonora.MainActivity
import moe.susil.sonora.R

/** Explicit user-started hosting survives the screen going off even with an empty playback queue. */
internal class NearbyHostService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var lock: PowerManager.WakeLock? = null
    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(NotificationChannel(CHANNEL, "Nearby listening", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(getString(R.string.party_nearby_host_notification))
            .setContentText(getString(R.string.party_nearby_host_notification_body))
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(NOTIFICATION, notification)
        val power = getSystemService(PowerManager::class.java)
        lock = power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Sonora:NearbyHost")?.apply { setReferenceCounted(false) }
        scope.launch {
            while (isActive) {
                lock?.acquire(90_000)
                delay(60_000)
            }
        }
    }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_NOT_STICKY
    override fun onDestroy() {
        scope.cancel()
        lock?.let { if (it.isHeld) it.release() }
        lock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    companion object {
        private const val CHANNEL = "nearby_host"
        private const val NOTIFICATION = 41973
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, NearbyHostService::class.java))
        }
        fun stop(context: Context) {
            context.stopService(Intent(context, NearbyHostService::class.java))
        }
    }
}
