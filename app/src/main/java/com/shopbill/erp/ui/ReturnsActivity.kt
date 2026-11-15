package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.util.Money

class ReturnsActivity : BaseActivity() {

    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Returns & DOA", back = true) { root ->
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()
        val help = Ui.card(this)
        help.addView(Ui.tv(this, "Returned units", 14f, Ui.INK, true))
        help.addView(Ui.gap(this, 4f))
        help.addView(Ui.tv(this, "A returned or dead-on-arrival unit is kept here, not put back into sellable stock \u2014 otherwise a dead phone could be sold twice. Track its claim from the brand or distributor here.\n\nTo record one: open the bill, tap a line, choose \u2018Return a unit (DOA)\u2019.", 12f, Ui.MUTED))
        box.addView(help, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 12f))

        val list = db.returns()
        if (list.isEmpty()) {
            box.addView(Ui.tv(this, "Nothing has been returned yet.", 12f, Ui.MUTED))
            return
        }
        val pending = list.count { it.claimStatus == "PENDING" }
        val summary = Ui.card(this)
        summary.addView(Ui.tv(this, "With the brand / distributor", 12f, Ui.MUTED))
        summary.addView(Ui.tv(this, pending.toString() + " pending claim(s) of " + list.size, 18f, Ui.INK, true))
        box.addView(summary, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 10f))

        for (r in list) {
            val c = Ui.card(this)
            val top = Ui.row(this)
            top.addView(Ui.tv(this, r.descr, 13f, Ui.INK, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(Ui.tv(this, r.claimStatus, 11f,
                if (r.claimStatus == "PENDING") Ui.DANGER else Ui.BRAND, true))
            c.addView(top)
            if (r.serial.isNotBlank()) c.addView(Ui.tv(this, "IMEI " + r.serial, 11f, Ui.MUTED))
            c.addView(Ui.tv(this, "Bill " + r.invoiceNumber + " \u00B7 " + Money.qty(r.qty) + " unit(s)", 11f, Ui.MUTED))
            c.addView(Ui.tv(this, r.reason + (if (r.brand.isNotBlank()) "  \u00B7  brand: " + r.brand else ""), 12f, Ui.INK))
            c.addView(Ui.tv(this, db.tsDateTime(r.ts) + (if (r.note.isNotBlank()) "  \u00B7  " + r.note else ""), 11f, Ui.MUTED))
            c.setOnClickListener { statusDialog(r.id, r.claimStatus) }
            box.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 8f))
        }
    }

    private fun statusDialog(id: Long, current: String) {
        val states = arrayOf("PENDING", "CLAIMED", "REPLACED", "WRITTEN OFF")
        AlertDialog.Builder(this).setTitle("Claim status")
            .setItems(states) { _, which ->
                db.setReturnStatus(id, states[which])
                render()
                Ui.toast(this, "Marked " + states[which])
            }
            .setNegativeButton("Cancel", null).show()
    }
}
