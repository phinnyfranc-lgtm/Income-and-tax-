package com.aurum.wealth.data

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class Rates(
    val inflation: Double,
    val inflationAsOf: String,
    val tbill91: Double,
    val tbillAsOf: String,
    val categoryHeadline: Double,
    val categories: Map<String, Double>
)

/** The only thing the app downloads: a small public file of official rates kept up to date in the repo. */
object RatesFeed {
    private const val FEED = "https://raw.githubusercontent.com/phinnyfranc-lgtm/Income-and-tax-/main/data/rates.json"
    private const val MAX_AGE = 12 * 60 * 60 * 1000L

    val bundled = Rates(
        0.076, "Nov 2026", 0.087493, "17 Dec 2026", 0.076,
        mapOf(
            "Food" to 0.108, "Transport" to 0.169, "Housing" to 0.040, "Utilities" to 0.040,
            "Education" to 0.031, "Dining" to 0.030, "Health" to 0.028, "Insurance" to 0.011
        )
    )

    private fun prefs(context: Context) = context.getSharedPreferences("aurum_rates", Context.MODE_PRIVATE)

    fun cached(context: Context): Rates? = prefs(context).getString("json", null)?.let { parse(it) }

    fun parse(text: String): Rates? = runCatching {
        val root = JSONObject(text)
        val inflation = root.getJSONObject("inflation")
        val bill = root.getJSONObject("tbill91")
        val cats = root.getJSONObject("categories")
        val table = cats.getJSONObject("rates")
        val rates = Rates(
            inflation.getDouble("value"), inflation.getString("asOf"),
            bill.getDouble("value"), bill.getString("asOf"),
            cats.getDouble("headline"),
            table.keys().asSequence().associateWith { table.getDouble(it) }
        )
        require(rates.inflation in 0.0..0.4 && rates.tbill91 in 0.01..0.3)
        rates
    }.getOrNull()

    /** Downloads when the saved copy is over 12 hours old, or when forced. True if new data arrived. */
    suspend fun refresh(context: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val p = prefs(context)
        if (!force && System.currentTimeMillis() - p.getLong("fetchedAt", 0) < MAX_AGE) return@withContext false
        runCatching {
            val connection = URL(FEED).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            try {
                check(connection.responseCode == 200)
                val text = connection.inputStream.bufferedReader().use { it.readText() }
                checkNotNull(parse(text))
                p.edit().putString("json", text).putLong("fetchedAt", System.currentTimeMillis()).apply()
            } finally {
                connection.disconnect()
            }
        }.isSuccess
    }
}
