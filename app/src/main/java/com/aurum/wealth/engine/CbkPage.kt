package com.aurum.wealth.engine

data class CbkRates(val inflation: Double, val inflationAsOf: String, val tbill91: Double, val tbillAsOf: String)

/** Reads the Key Rates box on a Central Bank of Kenya page. Returns null rather than guess. */
object CbkPage {
    private val scripts = Regex("(?is)<(script|style).*?</\\1>")
    private val tags = Regex("<[^>]+>")
    private val spaces = Regex("[\\s\\u00a0]+")
    private val inflation = Regex("""Inflation Rate\s*([0-9]+(?:\.[0-9]+)?)\s*%\s*([A-Za-z]{3} \d{4})""")
    private val bill = Regex("""91-Day T-Bill\s*([0-9]+(?:\.[0-9]+)?)\s*%\s*(\d{1,2} [A-Za-z]{3} \d{4})""")

    fun parse(html: String): CbkRates? {
        val text = html.replace(scripts, " ").replace(tags, " ")
            .replace("&nbsp;", " ").replace("&#8209;", "-").replace('\u2011', '-')
            .replace(spaces, " ")
        val i = inflation.find(text) ?: return null
        val b = bill.find(text) ?: return null
        val iv = i.groupValues[1].toDouble() / 100
        val bv = b.groupValues[1].toDouble() / 100
        if (iv !in 0.0..0.4 || bv !in 0.01..0.3) return null
        return CbkRates(iv, i.groupValues[2], bv, b.groupValues[2])
    }
}
