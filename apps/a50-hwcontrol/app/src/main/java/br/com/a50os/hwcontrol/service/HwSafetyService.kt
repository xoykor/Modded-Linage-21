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
        private const val ACTION_REVERT = "br.com.a50os.hwcontrol.action.UV_REVERT"

        fun start(context: Context) {
            val intent = Intent(context, HwSafetyService::class.java).apply { action = ACTION_START }
            runCatching { context.startForegroundService(intent) }
        }

        fun updateSeconds(context: Context, seconds: Int) {
            val appCtx = context.applicationContext
            runCatching {
                ensureChannel(appCtx)
                val nm = appCtx.getSystemService(NotificationManager::class.java)
                nm.notify(NOTIFICATION_ID, buildNotification(appCtx, seconds))
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, HwSafetyService::class.java)) }
        }

        private fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Teste de Estabilidade (Undervolt)",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(ch)
        }

        private fun buildNotification(context: Context, secondsRemaining: Int): Notification {
            val openPi = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val revertPi = PendingIntent.getService(
                context,
                1,
                Intent(context, HwSafetyService::class.java).apply { action = ACTION_REVERT },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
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

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        startForegroundCompat(buildNotification(this, 30))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startForegroundCompat(buildNotification(this, 30))
            ACTION_REVERT -> UndervoltTestController.revertTest(this)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundCompat(notif: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
    }
}
