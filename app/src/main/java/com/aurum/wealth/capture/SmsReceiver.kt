package com.aurum.wealth.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val fromMpesa = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            .filter { it.originatingAddress.equals("MPESA", ignoreCase = true) }
        if (fromMpesa.isEmpty()) return
        val body = fromMpesa.joinToString("") { it.messageBody.orEmpty() }
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (MpesaIngest.ingest(app, body) == Outcome.Saved) SetAsideNotice.income(app, body)
            } finally {
                pending.finish()
            }
        }
    }
}