package dev.obsidian.frameforge.privileged

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import dev.obsidian.frameforge.MainActivity
import dev.obsidian.frameforge.R
import dev.obsidian.frameforge.privileged.adb.AdbEndpoint
import dev.obsidian.frameforge.privileged.adb.PairingErrors

class PairingNotificationHelper(context: Context) {

    private val appContext = context.applicationContext
    private val notificationManager = appContext.getSystemService(NotificationManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var title = "GameZ pairing"

    @Volatile
    private var text = "Searching for Wireless Debugging…"

    @Volatile
    private var withReply = false

    @Volatile
    private var shown = false

    @Volatile
    private var serviceActive = false

    @Volatile
    private var detachScheduled = false

    private val detachRunnable = Runnable {
        if (!serviceActive) {
            return@Runnable
        }
        detachScheduled = true
        runCatching { notificationManager?.notify(NOTIFICATION_ID, buildNotification()) }
        WirelessPairingService.detach(appContext)
        serviceActive = false
        detachScheduled = false
        shown = false
    }

    fun isShown(): Boolean = shown

    fun startPairingFlow() {
        createChannel()
        shown = true
        detachScheduled = false
        mainHandler.removeCallbacks(detachRunnable)
        serviceActive = WirelessPairingService.start(appContext)
        publish()
    }

    fun ensureForeground() {
        if (serviceActive) {
            return
        }
        createChannel()
        serviceActive = WirelessPairingService.start(appContext)
    }

    fun showPairingCodeNotification(endpoint: AdbEndpoint) {
        title = "GameZ pairing"
        text = "Pairing service found (port ${endpoint.port}) — enter 6-digit code"
        withReply = true
        publish()
    }

    fun showPairingClosedNotification() {
        title = "GameZ pairing"
        text = PairingErrors.CLOSED_DIALOG_GUIDANCE
        withReply = true
        publish()
    }

    fun showProgress(progress: String) {
        title = "GameZ pairing"
        text = progress
        withReply = false
        publish()
    }

    fun showPairedStartingEngine() {
        title = "GameZ pairing"
        text = "Paired! Starting UID 2000 engine..."
        withReply = false
        publish()
    }

    fun showEngineActive() {
        title = "GameZ Engine Active"
        text = "Wireless Debugging paired · UID 2000 engine is active"
        withReply = false
        publish()
        if (serviceActive) {
            detachScheduled = false
            mainHandler.removeCallbacks(detachRunnable)
            mainHandler.postDelayed(detachRunnable, DETACH_DELAY_MILLIS)
        }
    }

    fun showError(message: String) {
        title = "GameZ pairing failed"
        text = message
        withReply = true
        publish()
    }

    fun cancelPairingNotification() {
        shown = false
        serviceActive = false
        detachScheduled = false
        mainHandler.removeCallbacks(detachRunnable)
        runCatching { notificationManager?.cancel(NOTIFICATION_ID) }
        WirelessPairingService.stop(appContext)
    }

    fun buildNotification(): Notification {
        createChannel()
        val builder = Notification.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_gamez_logo)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(contentPendingIntent())
            .setCategory(Notification.CATEGORY_STATUS)
            .setPriority(Notification.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setOngoing(serviceActive && !detachScheduled)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        if (withReply) {
            builder.addAction(replyAction())
        }
        return builder.build()
    }

    private fun publish() {
        createChannel()
        shown = true
        if (!detachScheduled) {
            val notification = buildNotification()
            runCatching { notificationManager?.notify(NOTIFICATION_ID, notification) }
        }
    }

    private fun replyAction(): Notification.Action {
        val remoteInput = RemoteInput.Builder(KEY_PAIRING_CODE)
            .setLabel("6-digit code (or PORT CODE)")
            .setAllowFreeFormInput(true)
            .build()
        val replyIntent = Intent(appContext, PairingCodeReceiver::class.java).apply {
            action = PairingCodeReceiver.ACTION_PAIRING_CODE
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE,
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        return Notification.Action.Builder(
            R.drawable.ic_gamez_logo,
            "Enter pairing code",
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .build()
    }

    private fun contentPendingIntent(): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            appContext,
            REQUEST_CODE + 1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "GameZ pairing",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Pair GameZ with Android Wireless Debugging"
        }
        notificationManager?.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "frameforge_wireless_pairing"
        const val NOTIFICATION_ID = 4201
        const val KEY_PAIRING_CODE = "pairing_code"
        private const val REQUEST_CODE = 4202
        private const val DETACH_DELAY_MILLIS = 4000L
    }
}
