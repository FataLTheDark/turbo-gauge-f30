package com.turbogauge.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.turbogauge.app.R

/**
 * Servizio in foreground che mantiene attiva la connessione WebSocket
 * verso l'ESP32 anche quando l'utente naviga su altre app della radio.
 * La logica di connessione vera e propria vive in TurboGaugeWebSocketClient,
 * gestito dal ViewModel; questo servizio serve solo a evitare che il
 * sistema uccida il processo mentre l'app è in background.
 */
class ConnectionForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "turbo_gauge_connection"
        private const val NOTIFICATION_ID = 1
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        return START_STICKY
    }

    private fun buildNotification(): Notification {
        createChannelIfNeeded()
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.connection_notification_title))
            .setContentText(getString(R.string.connection_notification_text))
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .build()
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Connessione Turbo Gauge",
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
    }
}
