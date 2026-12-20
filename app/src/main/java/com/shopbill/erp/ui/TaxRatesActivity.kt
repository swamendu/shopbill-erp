package com.shopbill.erp.ui

import android.os.Bundle
import com.shopbill.erp.ui.design.Components

/**
 * The rates the app holds, with the date each one took effect.
 *
 * Read-only on purpose: a rate is law, not a preference. When the law changes the
 * owner gets a new row, not an editable field, so a shop cannot quietly invent a
 * rate and a CA can see exactly which rates were in force.
 */
class TaxRatesActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("GST rates", back = true) { root ->
            val rows = try { db.taxRates() } catch (e: Exception) { emptyList<Array<String>>() }

            val head = Ui.card(this)
            head.addView(Ui.tv(this, "Rates held by this app", 13f, Ui.INK, true))
            head.addView(Ui.tv(this, "A rate is a row with a date on it, not a setting. The picker on an item offers these slabs.", 11f, Ui.MUTED))
            root.addView(head)
            root.addView(Ui.gap(this, 12f))

            if (rows.isEmpty()) {
                root.addView(Components.emptyState(this, "No rate rows. This should never happen; take a backup."))
                return@screen
            }

            root.addView(Components.sectionLabel(this, "In force"))
            for (r in rows) {
                val bps = r[1].toIntOrNull() ?: 0
                val threshold = r[2].toIntOrNull() ?: 0
                val above = r[3].toIntOrNull() ?: 0
                val rate = if (bps % 100 == 0) (bps / 100).toString() + "%" else (bps / 100.0).toString() + "%"
                val card = Ui.card(this)
                val top = Ui.row(this)
                top.addView(Ui.tv(this, r[5], 13f, Ui.INK, true),
                    android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                top.addView(Ui.tv(this, rate, 15f, Ui.INK, true))
                card.addView(top)
                if (r[0].isNotBlank()) card.addView(Ui.tv(this, "HSN " + r[0], 11f, Ui.MUTED))
                if (threshold > 0) {
                    card.addView(Ui.tv(this,
                        "Above \u20B9" + (threshold / 100) + " a piece the rate becomes " + (above / 100) + "%",
                        11f, com.shopbill.erp.ui.design.Tokens.WARN))
                }
                card.addView(Ui.tv(this, "From " + r[4], 11f, Ui.MUTED))
                root.addView(card)
                root.addView(Ui.gap(this, 8f))
            }

            root.addView(Ui.tv(this, "Bills already made keep the rate they were made at. Changing a rate here would rewrite history, so it is not offered.", 11f, Ui.MUTED))
        }
    }
}
