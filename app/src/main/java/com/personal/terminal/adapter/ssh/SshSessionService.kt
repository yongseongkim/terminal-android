package com.personal.terminal.adapter.ssh

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.personal.terminal.MainActivity
import com.personal.terminal.R
import com.personal.terminal.TerminalApp
import com.personal.terminal.domain.ssh.SshSessionManager

/**
 * 다른 앱으로 전환하거나 화면을 잠가도 활성 SSH TCP 소켓이 끊기지 않도록 유지하는 Foreground Service다.
 */
class SshSessionService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): SshSessionService = this@SshSessionService
    }

    private val binder = LocalBinder()

    private val sessionManager: SshSessionManager
        get() = (application as TerminalApp).container.sessionManager

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT_ALL -> {
                sessionManager.closeAllSessions()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val count = sessionManager.sessions.value.size
                if (count <= 0) {
                    stopForegroundCompat()
                    stopSelf()
                } else {
                    promoteForeground(count)
                }
            }
        }
        return START_STICKY
    }

    private fun promoteForeground(activeCount: Int) {
        val notification = buildNotification(activeCount)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun buildNotification(activeCount: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TERMINAL, true)
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val disconnectIntent = Intent(this, SshSessionService::class.java).apply {
            action = ACTION_DISCONNECT_ALL
        }
        val disconnectPending = PendingIntent.getService(
            this,
            1,
            disconnectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val text = if (activeCount == 1) {
            "1 active SSH session"
        } else {
            "$activeCount active SSH sessions"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_terminal)
            .setContentTitle("Terminal")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, "Disconnect All", disconnectPending)
            .build()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Active SSH Sessions",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps active SSH terminal connections alive in the background."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "ssh_active_sessions"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_UPDATE = "com.personal.terminal.action.UPDATE_SESSION_SERVICE"
        const val ACTION_DISCONNECT_ALL = "com.personal.terminal.action.DISCONNECT_ALL"
        const val EXTRA_OPEN_TERMINAL = "open_terminal"

        fun syncServiceState(context: Context, activeCount: Int) {
            val intent = Intent(context, SshSessionService::class.java).apply {
                action = ACTION_UPDATE
            }
            if (activeCount > 0) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } else {
                context.stopService(intent)
            }
        }
    }
}
