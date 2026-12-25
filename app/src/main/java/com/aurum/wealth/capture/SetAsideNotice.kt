package com.aurum.wealth.capture

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import com.aurum.wealth.MainActivity
import com.aurum.wealth.Money
import com.aurum.wealth.data.AurumDatabase
import kotlin.math.roundToLong

/** When money arrives, says how much of it to set aside. */
object SetAsideNotice {
    suspend fun income(context: Context, body: String) {
        val parsed = MpesaParser.parse(body) ?: return
        if (parsed.amountMinor <= 0) return
        val fraction = context.getSharedPreferences("aurum_setaside", Context.MODE_PRIVATE)
            .getString("fraction", null)?.toDoubleOrNull() ?: return
        val rule = AurumDatabase.get(context).rules().find(matchKey(parsed.counterparty, parsed.amountMinor))
        if (rule == "Transfer") return
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("setaside", "Set aside", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val amount = Money((parsed.amountMinor * fraction).roundToLong()).format()
        val notice = NotificationCompat.Builder(context, "setaside")
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle("Set aside $amount")
            .setContentText("From ${Money(parsed.amountMinor).format()} just received")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(parsed.reference.hashCode(), notice)
    }
}
