package br.com.a50os.hwcontrol.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import br.com.a50os.hwcontrol.MainActivity
import br.com.a50os.hwcontrol.data.UndervoltTestController

class HwSafetyService : Service() {

    companion object {
        private const val CHANNEL_ID = "a50_hwcontrol_uv_test"
        private const val NOTIFICATION_ID = 3201
        private const val ACTION_START = "br.com.a50os.hwcontrol.action.UV_START"
        private const val ACTION_UPDATE = "br.com.a50os.hwcontrol.action.UV_UPDATE"
        private const val ACTION_REVERT = "br.com.a50os.hwcontrol.action.UV_REVERT"
        private const val EXTRA_SECONDS = "seconds"

        fun start(context: Context) {
            val intent = Intent(context, HwSafetyService::class.java).apply { action = ACTION_START }
            runCatching { context.startForegroundService(intent) }
        }

        fun updateSeconds(context: Context, seconds: Int) {
            val intent = Intent(context, HwSafetyService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_SECONDS, seconds)
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, HwSafetyService::class.java)) }
        }
    }

    private lateinit var notifManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notifManager = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Teste de Estabilidade (Undervolt)",
            NotificationManager.IMPORTANCE_LOW
        )
        notifManager.createNotificationChannel(ch)
        val notif = buildNotification(30)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_UPDATE -> {
                val sec = intent.getIntExtra(EXTRA_SECONDS, 0)
                notifManager.notify(NOTIFICATION_ID, buildNotification(sec))
            }
            ACTION_REVERT -> {
                UndervoltTestController.revertTest(this)
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(secondsRemaining: Int): Notification {
        val openPi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val revertPi = PendingIntent.getService(
            this,
            1,
            Intent(this, HwSafetyService::class.java).apply { action = ACTION_REVERT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Teste de Undervolt ativo (${secondsRemaining}s)")
            .setContentText("Toque para confirmar ou será revertido automaticamente.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openPi)
            .addAction(0, "Reverter Agora", revertPi)
            .build()
    }
}
