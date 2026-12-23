package com.aurum.wealth.capture

import android.content.Context
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SmsImporter {
    /** Returns how many messages were read into the ledger. Unreadable ones wait in the unread list. */
    suspend fun importHistory(context: Context): Int = withContext(Dispatchers.IO) {
        var saved = 0
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.BODY),
            "${Telephony.Sms.ADDRESS} = ?",
            arrayOf("MPESA"),
            "${Telephony.Sms.DATE} ASC"
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                if (MpesaIngest.ingest(context, cursor.getString(0).orEmpty()) == Outcome.Saved) saved++
            }
        }
        saved
    }
}