package com.aurum.wealth.data

import android.content.Context
import com.aurum.wealth.engine.CbkPage
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Rates(
    val inflation: Double,
    val inflationAsOf: String,
    val tbill91: Double,
    val tbillAsOf: String,
    val categoryHeadline: Double,
    val categories: Map<String, Double>
)

/** The phone reads the Central Bank page itself. This is the app's only network use. */
object RatesFeed {
    private val pages = listOf(
        "https://centralbank.go.ke/statistics/inflation-rates/",
        "https://www.centralbank.go.ke/inflation-rates/",
        "https://centralbank.go.ke/"
    )
    private const val MAX_AGE = 12 * 60 * 60 * 1000L

    val bundled = Rates(
        0.076, "Nov 2026", 0.087493, "17 Dec 2026", 0.076,
        mapOf(
            "Food" to 0.108, "Transport" to 0.169, "Housing" to 0.040, "Utilities" to 0.040,
            "Education" to 0.031, "Dining" to 0.030, "Health" to 0.028, "Insurance" to 0.011
        )
    )

    private fun prefs(context: Context) = context.getSharedPreferences("aurum_rates", Context.MODE_PRIVATE)

    fun cached(context: Context): Rates? {
        val p = prefs(context)
        val inflation = p.getString("cbk_inflation", null)?.toDoubleOrNull() ?: return null
        val bill = p.getString("cbk_bill", null)?.toDoubleOrNull() ?: return null
        return bundled.copy(
            inflation = inflation, inflationAsOf = p.getString("cbk_inflation_asof", "") ?: "",
            tbill91 = bill, tbillAsOf = p.getString("cbk_bill_asof", "") ?: ""
        )
    }

    fun status(context: Context): String = prefs(context).getString("status", "Not checked yet") ?: ""

    /** Follows redirects by hand and keeps cookies, which some bot filters require. */
    internal fun download(start: String): String {
        var url = start
        val cookies = linkedMapOf<String, String>()
        repeat(5) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 15_000
                c.readTimeout = 20_000
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                c.setRequestProperty("Accept", "text/html")
                if (cookies.isNotEmpty()) c.setRequestProperty("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
                val code = c.responseCode
                c.headerFields.filterKeys { it.equals("Set-Cookie", ignoreCase = true) }.values.flatten().forEach {
                    val pair = it.substringBefore(';')
                    if ('=' in pair) cookies[pair.substringBefore('=')] = pair.substringAfter('=')
                }
                if (code == 200) return c.inputStream.bufferedReader().use { it.readText() }
                check(code in 300..399) { "HTTP $code" }
                c.getHeaderField("Location")?.let { url = URL(URL(url), it).toString() }
            } finally {
                c.disconnect()
            }
        }
        error("Too many redirects")
    }

    /** Checks when the saved copy is over 12 hours old, or when forced. True if rates were read. */
    suspend fun refresh(context: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val p = prefs(context)
        if (!force && System.currentTimeMillis() - p.getLong("fetchedAt", 0) < MAX_AGE) return@withContext false
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM HH:mm"))
        var problem = "page format not recognised"
        for (page in pages) {
            val rates = try {
                CbkPage.parse(download(page))
            } catch (e: Exception) {
                problem = e.message ?: e.javaClass.simpleName
                null
            } ?: continue
            p.edit()
                .putString("cbk_inflation", rates.inflation.toString()).putString("cbk_inflation_asof", rates.inflationAsOf)
                .putString("cbk_bill", rates.tbill91.toString()).putString("cbk_bill_asof", rates.tbillAsOf)
                .putLong("fetchedAt", System.currentTimeMillis())
                .putString("status", "Updated $stamp from the Central Bank")
                .apply()
            return@withContext true
        }
        p.edit().putString("status", "Check failed $stamp: $problem").apply()
        false
    }
}
