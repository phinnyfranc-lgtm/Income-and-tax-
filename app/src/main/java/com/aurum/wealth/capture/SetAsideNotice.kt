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
import com.aurum.wealth.R
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.PotSync
import com.aurum.wealth.data.taxReserveDue
import com.aurum.wealth.engine.Pot
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** After each message: what to keep, a warning if you dip below it, and when a batch is ready. */
object SetAsideNotice {
    suspend fun income(context: Context, body: String) {
        if (PotSync.rate(context) == null) return
        val closed = PotSync.sync(context)
        val parsed = MpesaParser.parse(body) ?: return
        val db = AurumDatabase.get(context)
        val reserves = db.reserves().observeAll().first()
        val entries = db.ledger().observeAll().first()
        val moves = db.moves().observeAll().first()
        val year = LocalDate.now().year
        val pay = context.getSharedPreferences("aurum_tax", Context.MODE_PRIVATE)
            .getString("pay_$year", null)?.replace(",", "")?.toBigDecimalOrNull()?.movePointRight(2)?.toLong() ?: 0L
        val tax = taxReserveDue(
            entries, db.tax().observeTags().first(), db.tax().observeRules().first(), moves,
            pay, PotSync.activeFrom(context), year
        )
        val parked = moves.filter { it.waitingFor == "pot" }.sumOf { it.amountMinor }.coerceAtLeast(0)
        val floor = Pot.floor(reserves.filter { !it.allocated }.sumOf { it.amountMinor }, parked, tax)

        val entry = entries.firstOrNull { it.reference == parsed.reference }
        val reserved = reserves.firstOrNull { it.entryId == entry?.id }
        if (reserved != null) {
            post(context, 1, "Keep at least ${Money(floor).format()}", "${Money(reserved.amountMinor).format()} added from this receipt")
        } else if (parsed.amountMinor < 0) {
            val short = Pot.shortfall(floor, parsed.balanceMinor)
            if (short > 0) post(context, 2, "Below your protected amount", "${Money(short).format()} under ${Money(floor).format()}")
        }
        if (closed) {
            val ready = db.reserves().observeAll().first().filter { !it.allocated && it.batch > 0 }.sumOf { it.amountMinor }
            post(context, 3, "${Money(ready).format()} is ready to invest", "Open Aurum to see where it should go")
        }
    }

    private fun post(context: Context, id: Int, title: String, text: String) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("setaside", "Set aside", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            id,
            NotificationCompat.Builder(context, "setaside")
                .setSmallIcon(R.drawable.ic_stat_aurum)
                .setContentTitle(title)
                .setContentText(text)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
    }
}
