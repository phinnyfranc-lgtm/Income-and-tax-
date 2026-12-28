package com.aurum.wealth.engine

/** The providers you actually use. An empty list means no restriction for that kind. */
data class Choices(
    val mmf: Set<String> = emptySet(),
    val fixed: Set<String> = emptySet(),
    val saccos: Set<String> = emptySet(),
    val shares: Set<String> = emptySet(),
    val noSacco: Boolean = false,
    val broker: String = "",
    val brokerFee: Double = 0.02
) {
    fun apply(m: Market): Market = m.copy(
        mmf = only(m.mmf, mmf),
        fixed = only(m.fixed, fixed),
        saccos = if (noSacco) emptyList() else only(m.saccos, saccos),
        shares = if (shares.isEmpty()) m.shares else m.shares.filter { it.code in shares }
    )

    /** What you asked for that today's research cannot act on, said plainly. */
    fun warnings(m: Market): List<String> {
        val out = mutableListOf<String>()
        val allowed = apply(m)
        if (mmf.isNotEmpty() && allowed.mmf.isEmpty()) out += "None of your money-market funds is in today's research, so nothing can be suggested until you change the list."
        if (fixed.isNotEmpty() && allowed.fixed.isEmpty()) out += "None of your fixed income funds is in today's research."
        if (!noSacco && saccos.isNotEmpty() && allowed.saccos.isEmpty()) out += "None of your SACCOs is in today's research."
        if (shares.isNotEmpty() && Research.shortlist(allowed.shares).isEmpty()) out += "None of your companies passes the share rules today, so no shares are suggested."
        return out
    }

    private fun only(funds: List<Fund>, chosen: Set<String>): List<Fund> {
        if (chosen.isEmpty()) return funds
        val keys = chosen.map { key(it) }.toSet()
        return funds.filter { key(it.name) in keys }
    }

    companion object {
        /** Names differ slightly between sources, so compare without case, spacing or "SACCO". */
        fun key(name: String): String = name.lowercase().replace("sacco", "").filter { it.isLetterOrDigit() }
    }
}
