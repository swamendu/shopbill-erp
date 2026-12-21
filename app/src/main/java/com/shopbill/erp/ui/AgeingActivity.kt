package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.util.Money

/**
 * P2S5: how long the money has been sitting.
 *
 * A single "outstanding" figure hides the thing that matters: a ₹10,000 balance from last
 * week is business, the same balance from four months ago is a decision that has not been
 * made. Money received is applied to the oldest bill first, so a fresh bill cannot make an
 * old one look current. The same table is drawn for customers and for distributors.
 */
class AgeingActivity : BaseActivity() {

    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Ageing", back = true) { root ->
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()
        box.addView(Ui.tv(this, "Payments are set against the oldest bill first, so what is left over here is what is genuinely old.", 11f, Ui.MUTED))
        box.addView(Ui.gap(this, 12f))

        val customers = try { db.customerAgeing() } catch (e: Exception) { emptyList<Array<String>>() }
        section("Customers owe you", customers)
        box.addView(Ui.gap(this, 16f))
        val suppliers = try { db.supplierAgeing() } catch (e: Exception) { emptyList<Array<String>>() }
        section("You owe distributors", suppliers)

        box.addView(Ui.gap(this, 12f))
        val note = Ui.card(this)
        note.addView(Ui.tv(this, "A bill over 90 days old is the one to act on. If a balance here does not match what the party says, open the statement on the Reconcile screen and check the payments recorded.", 11f, Ui.MUTED))
        box.addView(note)
    }

    private fun section(title: String, rows: List<Array<String>>) {
        box.addView(Ui.tv(this, title, 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        val card = Ui.card(this)
        if (rows.isEmpty()) {
            card.addView(Ui.tv(this, "Nothing outstanding.", 12f, Ui.MUTED))
            box.addView(card)
            return
        }
        // a header row, so the four columns are readable without guessing
        val head = Ui.row(this)
        for ((i, h) in listOf("", "0-30", "31-60", "61-90", "90+", "Total").withIndex()) {
            val w = if (i == 0) 1.6f else 0.9f
            head.addView(Ui.tv(this, h, 10f, Ui.MUTED, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w))
        }
        card.addView(head)

        val totals = LongArray(5)
        for (r in rows) {
            val line = Ui.row(this)
            line.addView(Ui.tv(this, r[1], 11f, Ui.INK), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.6f))
            for (i in 2..6) {
                val v = Money.p(r[i])
                totals[i - 2] += v
                line.addView(Ui.tv(this, if (v > 0L) r[i] else "\u2013", 11f,
                    if (i == 6) Ui.INK else Ui.MUTED, i == 6),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f))
            }
            card.addView(line)
        }
        card.addView(Ui.rule(this))
        val totalRow = Ui.row(this)
        totalRow.addView(Ui.tv(this, "Total", 11f, Ui.INK, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.6f))
        for (i in 0..4) {
            totalRow.addView(Ui.tv(this, Money.fmt(totals[i]), 11f, if (i == 4) Ui.INK else Ui.MUTED, i == 4),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f))
        }
        card.addView(totalRow)
        box.addView(card)
    }
}
