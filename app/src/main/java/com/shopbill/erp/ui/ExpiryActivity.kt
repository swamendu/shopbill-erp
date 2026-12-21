package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.util.Money

/**
 * P3S1: what is about to go out of date.
 *
 * A batch is only worth recording if something acts on it. This screen is that something:
 * everything with a date inside the window, soonest first, with what it is worth, and an
 * EXPIRED flag on anything already past. Sales leave the earliest expiry first, so the
 * shelf drains in the order that wastes least.
 */
class ExpiryActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private var days = 30

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Expiry", back = true) { root ->
            val row = Ui.row(this)
            for (d in listOf(7, 30, 60, 90)) {
                val b = Ui.btn(this, "$d days", false)
                b.setOnClickListener { days = d; render() }
                row.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(Ui.gap(this, 0f).also { it.layoutParams = LinearLayout.LayoutParams(dp(6f), 1) })
            }
            root.addView(row)
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    /** The list is a to-do, not a report: a tap writes the whole batch off, with a reason. */
    private fun writeOffRow(r: Array<String>) {
        val itemId = r[7].toLongOrNull() ?: 0L
        val batchId = r[8].toLongOrNull() ?: 0L
        val qty = r[4].replace(",", "").toDoubleOrNull() ?: 0.0
        if (itemId <= 0L || batchId <= 0L || qty <= 0.0) return
        android.app.AlertDialog.Builder(this)
            .setTitle(r[1] + (if (r[0].isNotBlank()) "  \u00b7  " + r[0] else ""))
            .setMessage("Write off " + r[4] + " " + r[2] + " worth \u20B9" + r[5] +
                ", expiring " + r[3] + "? The value comes out of stock and into wastage.")
            .setPositiveButton("Write off") { _, _ ->
                val err = db.writeOffWastage(itemId, batchId, qty, "Expired", "from the expiry list", Session.user)
                if (err != null) { Ui.toast(this, err); return@setPositiveButton }
                Ui.toast(this, "Written off")
                render()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun render() {
        box.removeAllViews()
        box.addView(Ui.tv(this, "Expiring within $days days", 13f, Ui.MUTED))
        box.addView(Ui.gap(this, 8f))

        val rows = try { db.expiringSoon(days) } catch (e: Exception) { emptyList<Array<String>>() }
        if (rows.isEmpty()) {
            val empty = Ui.card(this)
            empty.addView(Ui.tv(this, "Nothing expiring in this window. Batches appear here once a purchase carries an expiry date.", 12f, Ui.MUTED))
            box.addView(empty)
        } else {
            var value = 0L
            val card = Ui.card(this)
            for (r in rows) {
                value += Money.p(r[5])
                val line = Ui.row(this)
                line.addView(Ui.tv(this, r[1] + (if (r[0].isNotBlank()) "  \u00b7  " + r[0] else ""), 12f, Ui.INK),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f))
                line.addView(Ui.tv(this, r[4] + " " + r[2], 11f, Ui.MUTED),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f))
                line.addView(Ui.tv(this, r[5], 11f, Ui.INK, true),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f))
                card.addView(line)
                card.addView(Ui.tv(this, r[3] + (if (r[6] == "EXPIRED") "  \u00b7  already past" else "") +
                    "  \u00b7  tap to write off", 10f, if (r[6] == "EXPIRED") Ui.DANGER else Ui.MUTED))
                line.setOnClickListener { writeOffRow(r) }
            }
            card.addView(Ui.rule(this))
            card.addView(Ui.kv(this, "Value at cost", "\u20B9" + Money.fmt(value), true))
            box.addView(card)
        }
        box.addView(Ui.gap(this, 12f))
        val note = Ui.card(this)
        note.addView(Ui.tv(this, "Sales take from the earliest expiry first, so this list is what the shelf will try to move next. A batch only exists if the purchase line carried a date.", 11f, Ui.MUTED))
        box.addView(note)
    }
}
