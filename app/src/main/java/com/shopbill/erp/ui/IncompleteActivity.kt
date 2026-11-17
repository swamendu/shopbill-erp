package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Bills that were rung up in a hurry and still owe their details. */
class IncompleteActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private val df = SimpleDateFormat("dd-MMM HH:mm", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Unfinished bills", back = true) { root ->
            root.addView(Ui.tv(this, "Every express bill still waiting for its details. They belong to the outlet, not to the person who billed \\u2014 anyone with authority can finish them.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()
        val byStaff = db.incompleteByStaff()
        if (byStaff.isEmpty()) {
            val c = Ui.card(this)
            c.addView(Ui.tv(this, "Nothing pending", 14f, Ui.INK, true))
            c.addView(Ui.tv(this, "Express bills appear here until their details are filled in.", 12f, Ui.MUTED))
            box.addView(c)
            return
        }
        for (r in byStaff) {
            val c = Ui.card(this)
            c.addView(Ui.tv(this, r[0] + "  \\u00B7  " + r[1] + " bill(s)", 13f, Ui.INK, true))
            c.addView(Ui.kv(this, "Money already taken", "\\u20B9" + r[2], true))
            c.addView(Ui.tv(this, "oldest " + df.format(Date(r[3].toLongOrNull() ?: 0L)), 11f, Ui.MUTED))
            box.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 6f))
        }
        box.addView(Ui.gap(this, 8f))
        for (inv in db.incompleteBills()) {
            val c = Ui.card(this)
            c.addView(Ui.tv(this, inv.number + "  " + (inv.customerName.ifBlank { "Walk-in" }), 13f, Ui.INK, true))
            c.addView(Ui.tv(this, "\\u20B9" + Money.fmt(inv.grandTotal) + "  \\u00B7  " + inv.paymentMode +
                "  \\u00B7  billed by " + inv.createdBy.ifBlank { "Owner" }, 11f, Ui.MUTED))
            c.addView(Ui.tv(this, df.format(Date(inv.ts)), 11f, Ui.MUTED))
            c.setOnClickListener { complete(inv) }
            box.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 6f))
        }
    }

    private fun complete(inv: com.shopbill.erp.data.Invoice) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        v.addView(Ui.tv(this, "Customer " + inv.customerName + "  \\u00B7  " + inv.customerPhone, 12f, Ui.MUTED))
        val addr = Ui.field(this, v, "Address", inv.customerAddress, multiline = true)
        val gstin = Ui.field(this, v, "Customer GSTIN", inv.customerGstin)
        val note = Ui.field(this, v, "Note (optional)", inv.notes)
        AlertDialog.Builder(this).setTitle("Complete " + inv.number).setView(v)
            .setPositiveButton("Save details") { _, _ ->
                db.completeInvoice(inv.id, addr.text.toString().trim(), gstin.text.toString().trim(),
                    note.text.toString().trim(), Session.user)
                Ui.toast(this, "Completed by " + Session.user)
                render()
            }
            .setNeutralButton("Close as-is") { _, _ ->
                db.completeInvoice(inv.id, "", "", "", Session.user, closeAsIs = true)
                render()
            }
            .setNegativeButton("Cancel", null).show()
    }
}
