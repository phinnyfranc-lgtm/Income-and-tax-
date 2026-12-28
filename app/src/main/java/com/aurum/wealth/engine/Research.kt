package com.aurum.wealth.engine

/** A pooled product: money-market fund, fixed income fund or SACCO. Yields are before tax. */
data class Fund(val name: String, val gross: Double, val minimumKes: Long?, val detail: String = "") {
    val net: Double get() = gross * 0.85 // 15% withholding tax on interest
}

data class Share(
    val code: String, val name: String, val sector: String,
    val price: Double, val eps: Double, val dps: Double,
    val capBillion: Double, val dailyValueMillion: Double
) {
    val pe: Double? get() = if (eps > 0) price / eps else null
    val dividendYield: Double get() = if (price > 0) dps / price else 0.0
}

data class Screened(val share: Share, val fails: List<String>, val score: Double) {
    val passes: Boolean get() = fails.isEmpty()
}

/** Reads tables and company pages by their headings. Anything unreadable is left out, never guessed. */
object Research {
    private val tableRe = Regex("(?is)<table.*?</table>")
    private val rowRe = Regex("(?is)<tr.*?</tr>")
    private val cellRe = Regex("(?is)<t[hd][^>]*>(.*?)</t[hd]>")
    private val scriptRe = Regex("(?is)<(script|style).*?</\\1>")
    private val tagRe = Regex("<[^>]+>")
    private val spaceRe = Regex("[\\s\\u00a0]+")

    fun text(html: String): String = html.replace(scriptRe, " ").replace(tagRe, " ")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&#039;", "'").replace("&#8211;", "-")
        .replace(spaceRe, " ").trim()

    fun tables(html: String): List<List<List<String>>> = tableRe.findAll(html.replace(scriptRe, " ")).map { t ->
        rowRe.findAll(t.value).map { r -> cellRe.findAll(r.value).map { text(it.groupValues[1]) }.toList() }
            .filter { it.isNotEmpty() }.toList()
    }.filter { it.size > 1 }.toList()

    private fun percent(s: String): Double? =
        Regex("([0-9]+(?:\\.[0-9]+)?)\\s*%").find(s)?.groupValues?.get(1)?.toDouble()?.div(100)?.takeIf { it in 0.005..0.3 }

    private fun minimum(s: String): Long? = when {
        s.contains("none", true) -> 0L
        else -> Regex("KES\\s*([0-9,]+)").find(s)?.groupValues?.get(1)?.replace(",", "")?.toLongOrNull()
    }

    private fun column(header: List<String>, vararg words: String): Int =
        header.indexOfFirst { h -> words.any { h.contains(it, ignoreCase = true) } }

    private fun read(rows: List<List<String>>, name: Int, rate: Int, min: Int, details: List<Int>): List<Fund> =
        rows.drop(1).mapNotNull { row ->
            val gross = percent(row.getOrNull(rate) ?: return@mapNotNull null) ?: return@mapNotNull null
            var label = row.getOrNull(name)?.trim().orEmpty()
            val end = label.indexOf("Fund ")
            if (end > 0) label = label.substring(0, end + 4)
            if (label.isBlank()) return@mapNotNull null
            Fund(label, gross, row.getOrNull(min)?.let { minimum(it) },
                details.mapNotNull { row.getOrNull(it)?.takeIf { v -> v.length > 1 } }.joinToString("  ·  "))
        }

    /** Returns shilling money-market funds and dollar money-market funds. */
    fun moneyMarket(html: String): Pair<List<Fund>, List<Fund>> {
        var kes = emptyList<Fund>()
        var usd = emptyList<Fund>()
        for (rows in tables(html)) {
            val h = rows.first()
            val name = column(h, "fund"); val rate = column(h, "gross"); val min = column(h, "minimum")
            if (name < 0 || rate < 0) continue
            val fee = column(h, "fee"); val out = column(h, "withdraw")
            val funds = read(rows, name, rate, min, listOf(fee, out))
            if (column(h, "USD") >= 0) usd = funds else if (kes.isEmpty()) kes = funds
        }
        if (usd.isEmpty()) usd = dollarRows(html).ifEmpty { dollarText(html) }
        return kes.filterNot { isDollar(it.name) } to usd
    }

    private fun isDollar(name: String) = name.contains("USD", true) || name.contains("Dollar", true)

    /** Any table row naming a dollar fund, whatever the headings say. */
    private fun dollarRows(html: String): List<Fund> = tables(html).flatten().mapNotNull { row ->
        val name = row.firstOrNull { isDollar(it) && (it.contains("MMF", true) || it.contains("Fund", true)) && it.length < 60 }
            ?: return@mapNotNull null
        val gross = row.firstNotNullOfOrNull { percent(it) } ?: return@mapNotNull null
        Fund(name, gross, null)
    }.distinctBy { it.name }

    /** Last resort for layouts built without tables. */
    private fun dollarText(html: String): List<Fund> =
        Regex("([A-Z][A-Za-z&' -]{1,40}?(?:USD MMF|Dollar MMF|Dollar Fund))[^%]{0,90}?([0-9]{1,2}\\.[0-9]{1,2})\\s*%")
            .findAll(text(html)).mapNotNull { m ->
                val gross = m.groupValues[2].toDouble() / 100
                if (gross in 0.005..0.15) Fund(m.groupValues[1].trim(), gross, null) else null
            }.distinctBy { it.name }.toList()

    fun fixedIncome(html: String): List<Fund> {
        for (rows in tables(html)) {
            val h = rows.first()
            val name = column(h, "fund"); val rate = column(h, "yield"); val min = column(h, "minimum")
            val lock = column(h, "lock")
            if (name < 0 || rate < 0 || lock < 0) continue
            val funds = read(rows, name, rate, min, listOf(lock, column(h, "as of")))
            if (funds.isNotEmpty()) return funds
        }
        return emptyList()
    }

    fun saccos(html: String): List<Fund> {
        for (rows in tables(html)) {
            val h = rows.first()
            val name = column(h, "sacco"); val rate = column(h, "on deposits")
            if (name < 0 || rate < 0) continue
            return read(rows, name, rate, -1, listOf()).sortedByDescending { it.gross }
        }
        return emptyList()
    }

    private fun number(t: String, pattern: String): Double? =
        Regex(pattern).find(t)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()

    fun share(code: String, html: String): Share? {
        val t = text(html)
        val price = number(t, "current share price of .{0,120}? is KES ([0-9,]+(?:\\.[0-9]+)?)") ?: return null
        val eps = number(t, "Earnings Per Share (-?[0-9,]+(?:\\.[0-9]+)?)") ?: return null
        val dps = number(t, "Dividend Per Share ([0-9,]+(?:\\.[0-9]+)?)") ?: 0.0
        val cap = Regex("Market Capitalization ([0-9,.]+)\\s*([MBT])").find(t)?.let {
            val v = it.groupValues[1].replace(",", "").toDoubleOrNull() ?: 0.0
            when (it.groupValues[2]) { "M" -> v / 1000; "T" -> v * 1000; else -> v }
        } ?: 0.0
        val traded = Regex("averaging a volume of [^()]*\\(valued at KES ([0-9,.]+) (thousand|million|billion)\\)").find(t)?.let {
            val v = it.groupValues[1].replace(",", "").toDoubleOrNull() ?: 0.0
            when (it.groupValues[2]) { "thousand" -> v / 1000; "billion" -> v * 1000; else -> v }
        } ?: 0.0
        val name = Regex("([A-Z][A-Za-z0-9&'. -]+?) \\(NSE:$code\\)", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)?.trim() ?: code
        val sector = Regex("Sector ([A-Za-z][A-Za-z ]{2,30}?) Industry").find(t)?.groupValues?.get(1)?.trim() ?: "Other"
        return Share(code, name, sector, price, eps, dps, cap, traded)
    }

    /** The rules a cautious analyst applies first. Every failure is shown to you by name. */
    fun screen(s: Share): Screened {
        val fails = mutableListOf<String>()
        val pe = s.pe
        if (pe == null) fails += "no profit" else {
            if (pe > 15) fails += "expensive, P/E above 15"
            if (pe < 2) fails += "P/E below 2 is unusual, check why"
        }
        if (s.dividendYield < 0.04) fails += "dividend yield under 4%"
        if (s.eps > 0 && s.dps / s.eps > 0.8) fails += "pays out over 80% of profit"
        if (s.capBillion < 10) fails += "small company, under KES 10bn"
        if (s.dailyValueMillion < 5) fails += "thinly traded, under KES 5m a day"
        val score = (if (s.price > 0) s.eps / s.price else 0.0) + 0.95 * s.dividendYield
        return Screened(s, fails, score)
    }

    /** Best scoring companies that pass, at most two from one sector. */
    fun shortlist(shares: List<Share>, size: Int = 4): List<Screened> {
        val bySector = mutableMapOf<String, Int>()
        return shares.map { screen(it) }.filter { it.passes }.sortedByDescending { it.score }.filter {
            val n = bySector.getOrDefault(it.share.sector, 0)
            bySector[it.share.sector] = n + 1
            n < 2
        }.take(size)
    }
}
