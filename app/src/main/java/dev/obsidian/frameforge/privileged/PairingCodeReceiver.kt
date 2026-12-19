package dev.obsidian.frameforge.privileged

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.obsidian.frameforge.FrameForgeApp

class PairingCodeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_PAIRING_CODE) {
            return
        }
        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val raw = results.getCharSequence(KEY_PAIRING_CODE)?.toString() ?: return
        val application = context.applicationContext as? FrameForgeApp ?: return
        Log.i("ForgePair", "remote pairing reply received chars=${raw.length}")
        application.container.privilegedBridge.submitNotificationReply(raw)
    }

    companion object {
        const val ACTION_PAIRING_CODE = "dev.obsidian.frameforge.action.PAIRING_CODE"
        const val KEY_PAIRING_CODE = "pairing_code"
    }
}
