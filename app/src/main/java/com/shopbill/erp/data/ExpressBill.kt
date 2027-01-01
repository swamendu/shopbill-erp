package com.shopbill.erp.data

import com.shopbill.erp.util.Money

/**
 * P7S12: the arithmetic of a quick counter bill, kept out of the screen so it can be tested.
 *
 * A manual line - the Quick item a fancy shop types at the counter - is always what the
 * customer pays: the tax sits inside the typed price and is split out once, to the paisa.
 * A non-GST shop has no tax at all. Everything else is the same rule the full billing
 * screen uses, so an express bill and a full bill of the same goods come to the same paise.
 */
object ExpressBill {

    data class Line(
        val name: String,
        val rate: Long,
        val qty: Double,
        val unit: String = "pcs",
        val itemId: Long = 0L,
        val taxRate: Double = 0.0,
        val hsn: String = ""
    ) {
        fun amount(): Long = Money.mul(rate, qty)
    }

    /** Returns taxable, tax and gross, all in paise. */
    fun totals(p: ShopProfile, lines: List<Line>): Triple<Long, Long, Long> {
        val gst = p.taxMode == "GST"
        val incl = p.rateIncludesTax
        var taxable = 0L
        var tax = 0L
        var gross = 0L
        for (l in lines) {
            val amt = l.amount()
            gross += amt
            if (!gst) { taxable += amt; continue }
            // a manual line is always what the customer pays: the tax sits inside the price
            val inclusive = incl || l.itemId == 0L
            if (inclusive) {
                val t = Money.pct(amt, l.taxRate * 100.0 / (100.0 + l.taxRate))
                taxable += amt - t
                tax += t
            } else {
                taxable += amt
                tax += Money.pct(amt, l.taxRate)
            }
        }
        return Triple(taxable, tax, gross)
    }
}
