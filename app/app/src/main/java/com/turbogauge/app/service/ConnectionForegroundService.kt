package com.turbogauge.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.turbogauge.app.R
import com.turbogauge.app.net.TurboGaugeConnectionManager

/**
 * Servizio in foreground che mantiene attivo il collegamento Bluetooth
 * all'ELM327 anche quando l'utente naviga su altre app della radio:
 * MainActivity si limita a leggerne lo stato via StateFlow.
 */
class ConnectionForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "turbo_gauge_connection"
        private const val NOTIFICATION_ID = 1

        /** Avvia (o tiene vivo) il servizio. */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, ConnectionForegroundService::class.java))
        }
    }

    override fun onCreate() {
        super.onCreate()
        TurboGaugeConnectionManager.init(applicationContext)
        TurboGaugeConnectionManager.start()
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
        // minSdk 26: i canali di notifica esistono sempre.
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Connessione Turbo Gauge", NotificationManager.IMPORTANCE_LOW)
        )
    }
}
