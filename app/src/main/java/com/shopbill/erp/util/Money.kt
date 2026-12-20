package com.shopbill.erp.util

/**
 * P1S20 — money is whole paise everywhere.
 *
 * Every stored money amount, every calculation and every printed amount is a Long
 * count of paise: 12.34 rupees is 1234L. Doubles are left for quantities and tax
 * percentages only, and the two places where those meet money (rate x quantity, and
 * amount x rate/100) round exactly once, to the nearest paisa, here.
 *
 * Rupees exist at exactly two edges: an amount a shopkeeper types, and an amount
 * already written down in rupees by an older build (a backup, an export, a draft
 * bill, a peer device). Both cross into paise through [p].
 */
object Money {

    /** Rupees to paise. The one place a decimal rupee amount becomes money. */
    fun p(rupees: Double): Long = Math.round(rupees * 100.0)

    /** Text typed by a shopkeeper ("1,234.50") to paise; unreadable text is zero. */
    fun p(text: String?): Long {
        val t = (text ?: "").replace(",", "").replace("\u20B9", "").replace(" ", "").trim()
        if (t.isEmpty() || t == "-" || t == ".") return 0L
        return p(t.toDoubleOrNull() ?: return 0L)
    }

    /** A rate times a quantity, rounded once to the nearest paisa. */
    fun mul(rate: Long, qty: Double): Long = Math.round(rate * qty)

    /** A percentage of an amount (GST, a discount, a margin), rounded once. */
    fun pct(amount: Long, rate: Double): Long = Math.round(amount * rate / 100.0)

    /** Paise as a decimal rupee number, for a report that genuinely needs a Double. */
    fun rupees(p: Long): Double = p / 100.0

    /**
     * P1S19, unchanged by the move to paise: the bill is EXACT — no rounding up,
     * no rounding down. The function keeps its name so the call sites still read
     * the same, and the round-off line on a bill prints zero.
     */
    fun roundRupee(v: Long): Long = v

    /** The paise half of an amount, for a CGST/SGST split; the other half is the remainder. */
    fun half(v: Long): Long = v / 2

    /** 123456750 -> "12,34,567.50" (Indian grouping) */
    fun fmt(p: Long): String {
        val neg = p < 0
        val a = if (p < 0) -p else p
        val whole = a / 100L
        val paise = (a % 100L).toInt()
        val s = group(whole.toString()) + "." + (if (paise < 10) "0$paise" else paise.toString())
        return if (neg) "-$s" else s
    }

    /** Qty display: 1.0 -> "1", 0.75 -> "0.75" */
    fun qty(v: Double): String {
        if (Math.abs(v - Math.round(v)) < 0.0001) return Math.round(v).toString()
        var s = String.format(java.util.Locale.US, "%.3f", v)
        while (s.endsWith("0")) s = s.substring(0, s.length - 1)
        if (s.endsWith(".")) s = s.substring(0, s.length - 1)
        return s
    }

    fun group(digits: String): String {
        if (digits.length <= 3) return digits
        val last3 = digits.substring(digits.length - 3)
        var rest = digits.substring(0, digits.length - 3)
        val parts = ArrayList<String>()
        while (rest.length > 2) {
            parts.add(0, rest.substring(rest.length - 2))
            rest = rest.substring(0, rest.length - 2)
        }
        if (rest.isNotEmpty()) parts.add(0, rest)
        return parts.joinToString(",") + "," + last3
    }

    private val ONES = arrayOf("", "One", "Two", "Three", "Four", "Five", "Six", "Seven",
        "Eight", "Nine", "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen",
        "Sixteen", "Seventeen", "Eighteen", "Nineteen")
    private val TENS = arrayOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty",
        "Seventy", "Eighty", "Ninety")

    private fun below100(n: Int): String = when {
        n < 20 -> ONES[n]
        n % 10 == 0 -> TENS[n / 10]
        else -> TENS[n / 10] + " " + ONES[n % 10]
    }

    private fun below1000(n: Int): String {
        val h = n / 100
        val r = n % 100
        var s = ""
        if (h > 0) s += ONES[h] + " Hundred"
        if (r > 0) s += (if (s.isEmpty()) "" else " ") + below100(r)
        return s
    }

    /** 123456750 -> "Rupees Twelve Lakh Thirty Four Thousand Five Hundred Sixty Seven and Fifty Paise Only" */
    fun words(p: Long): String {
        val a = if (p < 0) -p else p
        var whole = a / 100L
        val paise = (a % 100L).toInt()
        val sb = StringBuilder()
        val crore = whole / 10000000L; whole %= 10000000L
        val lakh = whole / 100000L; whole %= 100000L
        val thousand = whole / 1000L; whole %= 1000L
        if (crore > 0) sb.append(wordsInt(crore.toInt())).append(" Crore ")
        if (lakh > 0) sb.append(wordsInt(lakh.toInt())).append(" Lakh ")
        if (thousand > 0) sb.append(wordsInt(thousand.toInt())).append(" Thousand ")
        if (whole > 0) sb.append(wordsInt(whole.toInt()))
        var s = sb.toString().trim().replace(Regex("\\s+"), " ")
        if (s.isEmpty()) s = "Zero"
        s = "Rupees " + s
        if (paise > 0) s += " and " + below100(paise) + " Paise"
        return s + " Only"
    }

    private fun wordsInt(n: Int): String {
        if (n == 0) return ""
        var v = n
        val sb = StringBuilder()
        val cr = v / 10000000; v %= 10000000
        if (cr > 0) sb.append(below1000(cr)).append(" Crore ")
        val lk = v / 100000; v %= 100000
        if (lk > 0) sb.append(below1000(lk)).append(" Lakh ")
        val th = v / 1000; v %= 1000
        if (th > 0) sb.append(below1000(th)).append(" Thousand ")
        if (v > 0) sb.append(below1000(v))
        return sb.toString().trim()
    }
}
