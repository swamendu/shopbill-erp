package com.shopbill.erp.util

object Money {

    fun r2(v: Double): Double = Math.round(v * 100.0) / 100.0

    /**
     * P1S19: the shop decided the bill is EXACT — no rounding up, no rounding down.
     * The customer pays what the items and the tax come to, to the paise.
     *
     * The function keeps its name so every existing call site keeps working, and the
     * round-off line on a bill now prints zero instead of moving money either way.
     */
    fun roundRupee(v: Double): Double = r2(v)

    /** 1234567.5 -> "12,34,567.50" (Indian grouping) */
    fun fmt(v: Double): String {
        val neg = v < 0
        val a = Math.abs(r2(v))
        val whole = Math.floor(a).toLong()
        val paise = Math.round((a - whole) * 100).toInt()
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

    fun words(amount: Double): String {
        val a = r2(Math.abs(amount))
        var whole = Math.floor(a).toLong()
        val paise = Math.round((a - whole) * 100).toInt()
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
