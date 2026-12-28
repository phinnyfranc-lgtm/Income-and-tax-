package com.aurum.wealth.data

import android.content.Context
import com.aurum.wealth.engine.Fund
import com.aurum.wealth.engine.Market
import com.aurum.wealth.engine.Research
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class Snapshot(val market: Market, val status: String)

/** Weekly research: reads public comparison and company pages. Sends nothing about you. */
object ResearchFeed {
    private val shareCodes = listOf(
        "SCOM", "EQTY", "KCB", "COOP", "ABSA", "NCBA", "IMH", "DTK", "SCBK", "SBIC",
        "EABL", "BAT", "KEGN", "KPLC", "JUB", "NSE", "TOTL", "BKG", "CIC", "BRIT"
    )
    private const val MMF = "https://pesacalc.co.ke/best-money-market-funds-kenya"
    private const val FIXED = "https://pesacalc.co.ke/best-fixed-income-funds-kenya"
    private const val SACCO = "https://pesacalc.co.ke/sacco-dividends-kenya"
    private fun company(code: String) = "https://afx.kwayisi.org/nse/${code.lowercase()}.html"
    private const val WEEK = 7L * 24 * 60 * 60 * 1000

    // A dated starting point, used until the first successful refresh. No shares: prices go stale fast.
    private val seed = Market(
        mmf = listOf(
            Fund("Cytonn MMF", 0.111, 1000), Fund("Lofty-Corban MMF", 0.108, 1000), Fund("Faulu MMF", 0.108, 1000),
            Fund("Etica MMF", 0.103, 100), Fund("Old Mutual MMF", 0.102, 1000), Fund("Jubilee MMF", 0.101, 100),
            Fund("SanlamAllianz MMF", 0.097, 2500), Fund("KCB MMF", 0.095, 5000), Fund("CIC MMF", 0.084, 5000)
        ),
        usd = listOf(
            Fund("Etica USD MMF", 0.0645, null, "Published 1 November 2026"),
            Fund("Cytonn USD MMF", 0.063, null, "Published 1 November 2026"),
            Fund("Lofty-Corban USD MMF", 0.0619, null, "Published 1 November 2026"),
            Fund("Nabo USD MMF", 0.0604, null, "Published 1 November 2026"),
            Fund("Dry Associates USD MMF", 0.0543, null, "Published 1 November 2026"),
            Fund("Old Mutual Dollar MMF", 0.051, null, "Published 1 November 2026"),
            Fund("Kuza USD MMF", 0.0505, null, "Published 1 November 2026"),
            Fund("Jubilee USD MMF", 0.049, null, "Published 1 November 2026"),
            Fund("Sanlam USD MMF", 0.048, null, "Published 1 November 2026"),
            Fund("KCB USD MMF", 0.0471, null, "Published 1 November 2026"),
            Fund("CPF USD MMF", 0.045, null, "Published 1 November 2026"),
            Fund("Britam USD MMF", 0.0425, null, "Published 1 November 2026"),
            Fund("CIC Dollar MMF", 0.0421, null, "Published 1 November 2026"),
            Fund("Orient Dollar MMF", 0.0335, null, "Published 1 November 2026"),
            Fund("Absa Dollar MMF", 0.0335, null, "Published 1 November 2026")
        ),
        fixed = listOf(
            Fund("Etica Fixed Income Fund", 0.1227, 100, "No lock-in"), Fund("Kuza Fixed Income Fund", 0.1126, 1000, "3-month lock-in"),
            Fund("Madison Fixed Income Fund", 0.1117, 5000, "3-month lock-in"), Fund("Jubilee Fixed Income Fund", 0.111, 100, "No lock-in")
        ),
        saccos = listOf(Fund("Tower", 0.13, null), Fund("Yetu DT", 0.13, null), Fund("Stima DT", 0.11, null))
    )
    val starting = Snapshot(seed, "Starting figures from 18 to 21 December 2026")

    private fun folder(context: Context) = File(context.filesDir, "research").apply { mkdirs() }
    private fun prefs(context: Context) = context.getSharedPreferences("aurum_research", Context.MODE_PRIVATE)

    suspend fun load(context: Context): Snapshot = withContext(Dispatchers.IO) {
        val dir = folder(context)
        fun page(name: String) = File(dir, name).takeIf { it.exists() }?.readText()
        val money = page("mmf")?.let { Research.moneyMarket(it) }
        val market = Market(
            mmf = money?.first?.ifEmpty { null } ?: seed.mmf,
            usd = money?.second?.ifEmpty { null } ?: seed.usd,
            fixed = page("fixed")?.let { Research.fixedIncome(it) }?.ifEmpty { null } ?: seed.fixed,
            saccos = page("sacco")?.let { Research.saccos(it) }?.ifEmpty { null } ?: seed.saccos,
            shares = shareCodes.mapNotNull { code -> page(code)?.let { Research.share(code, it) } }
        )
        Snapshot(market, prefs(context).getString("status", null) ?: starting.status)
    }

    /** Refreshes when a week old, or when forced. A page is saved only if it can be read. */
    suspend fun refresh(context: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val p = prefs(context)
        if (!force && System.currentTimeMillis() - p.getLong("fetchedAt", 0) < WEEK) return@withContext false
        val dir = folder(context)
        var good = 0
        fun save(name: String, url: String, readable: (String) -> Boolean) {
            runCatching {
                val html = RatesFeed.download(url)
                if (readable(html)) {
                    File(dir, name).writeText(html)
                    good++
                }
            }
        }
        save("mmf", MMF) { Research.moneyMarket(it).first.isNotEmpty() }
        save("fixed", FIXED) { Research.fixedIncome(it).isNotEmpty() }
        save("sacco", SACCO) { Research.saccos(it).isNotEmpty() }
        for (code in shareCodes) {
            save(code, company(code)) { Research.share(code, it) != null }
            delay(400) // be gentle with a free site
        }
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM HH:mm"))
        val total = shareCodes.size + 3
        val edit = p.edit().putString("status", "Researched $stamp, $good of $total sources read")
        if (good > 0) edit.putLong("fetchedAt", System.currentTimeMillis())
        edit.apply()
        good > 0
    }
}
