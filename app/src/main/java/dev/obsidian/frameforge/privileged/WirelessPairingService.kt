package dev.obsidian.frameforge.privileged

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import dev.obsidian.frameforge.FrameForgeApp

class WirelessPairingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val helper = (application as FrameForgeApp).container.pairingNotificationHelper
        when (intent?.action) {
            ACTION_START -> runCatching {
                val notification = helper.buildNotification()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(
                        PairingNotificationHelper.NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(PairingNotificationHelper.NOTIFICATION_ID, notification)
                }
            }
            ACTION_DETACH -> {
                runCatching { stopForeground(STOP_FOREGROUND_DETACH) }
                stopSelf()
            }
            ACTION_STOP -> {
                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val ACTION_START = "dev.obsidian.frameforge.action.WIRELESS_PAIRING_START"
        private const val ACTION_DETACH = "dev.obsidian.frameforge.action.WIRELESS_PAIRING_DETACH"
        private const val ACTION_STOP = "dev.obsidian.frameforge.action.WIRELESS_PAIRING_STOP"

        fun start(context: Context): Boolean = runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, WirelessPairingService::class.java).setAction(ACTION_START)
            )
        }.isSuccess

        fun detach(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, WirelessPairingService::class.java).setAction(ACTION_DETACH)
                )
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, WirelessPairingService::class.java)) }
        }
    }
}
