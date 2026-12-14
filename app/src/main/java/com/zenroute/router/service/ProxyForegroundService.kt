package com.zenroute.router.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import com.zenroute.router.MainActivity
import com.zenroute.router.R
import com.zenroute.router.ZenRouteApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ProxyForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as ZenRouteApp
        if (intent?.action == ACTION_STOP) {
            app.proxyServer.stop()
            requestTileRefresh()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val settings = app.appPrefs.settings.value
        val notification = buildNotification(
            status = "Starting on :${settings.port}...",
            served = app.routerEngine.snapshot.value.totalRequestsServed
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        serviceScope.launch(Dispatchers.IO) {
            val startRes = runCatching {
                app.proxyServer.start(settings.port, settings.lanEnabled)
            }
            withContext(Dispatchers.Main.immediate) {
                startRes.onSuccess {
                    requestTileRefresh()
                }.onFailure { err ->
                    app.routerEngine.setServerRunning(
                        running = false,
                        port = settings.port,
                        lanEnabled = settings.lanEnabled,
                        statusOverride = "Port ${settings.port} unavailable: ${err.message?.take(48) ?: "bind failed"}"
                    )
                    requestTileRefresh()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }

        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            app.routerEngine.snapshot.collectLatest { snap ->
                if (!snap.isRunning && !app.proxyServer.isRunning) return@collectLatest
                val host = if (snap.lanEnabled) "LAN :${snap.port}" else "Local :${snap.port}"
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(
                    NOTIFICATION_ID,
                    buildNotification(
                        status = "$host • ${snap.activeProviderName}",
                        served = snap.totalRequestsServed
                    )
                )
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        (application as ZenRouteApp).proxyServer.stop()
        requestTileRefresh()
        super.onDestroy()
    }

    private fun requestTileRefresh() {
        runCatching {
            TileService.requestListeningState(
                applicationContext,
                ComponentName(applicationContext, RouterTileService::class.java)
            )
        }
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "ZenRoute Local Router",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows live status and quick stop control while ZenRoute proxy runs"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(status: String, served: Int): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ProxyForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_zenroute)
            .setContentTitle("ZenRoute Active")
            .setContentText("$status • $served reqs")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "zenroute_router_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.zenroute.router.START"
        const val ACTION_STOP = "com.zenroute.router.STOP"

        fun start(context: Context) {
            val intent = Intent(context, ProxyForegroundService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            // Safe from any app/background state on API 26+ (avoids BackgroundServiceStartNotAllowedException)
            context.stopService(Intent(context, ProxyForegroundService::class.java))
        }
    }
}
