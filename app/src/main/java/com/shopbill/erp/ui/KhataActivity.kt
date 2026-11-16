package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Customer credit: who owes what, how old it is, and taking a payment against it. */
class KhataActivity : BaseActivity() {

    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Khata", back = true) { root ->
            root.addView(Ui.tv(this, "Money your customers still owe. Tap a name to see the bills and record a payment.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()
        val rows = db.khata()
        if (rows.isEmpty()) {
            val card = Ui.card(this)
            card.addView(Ui.tv(this, "Nobody owes you anything", 14f, Ui.INK, true))
            card.addView(Ui.tv(this, "When you bill someone and put part of the money in the Credit box, the balance appears here until it is paid.", 12f, Ui.MUTED))
            box.addView(card)
            return
        }
        var total = 0.0
        for (r in rows) {
            val card = Ui.card(this)
            card.addView(Ui.tv(this, r[1], 14f, Ui.INK, true))
            card.addView(Ui.kv(this, "Owed", "\u20B9" + r[4], true))
            card.addView(Ui.tv(this, r[6] + " bill(s)  \u00B7  since " +
                SimpleDateFormat("dd-MMM-yyyy", Locale.US).format(Date(r[5].toLong())), 11f, Ui.MUTED))
            card.setOnClickListener { openDetail(r[0], r[1]) }
            box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 8f))
            total += r[4].replace(",", "").toDoubleOrNull() ?: 0.0
        }
        val sum = Ui.card(this)
        sum.addView(Ui.kv(this, "Total outstanding", "\u20B9" + Money.fmt(total), true))
        box.addView(sum)
    }

    private fun openDetail(key: String, name: String) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val lines = db.khataDetail(key)
        val df = SimpleDateFormat("dd-MMM-yy", Locale.US)
        var bal = 0.0
        for (l in lines) {
            val amt = l[3].replace(",", "").toDoubleOrNull() ?: 0.0
            val label = if (l[0] == "BILL") "Bill " + l[1] + "  " + df.format(Date(l[2].toLong()))
            else "Paid  " + df.format(Date(l[2].toLong())) + (if (l[4].isNotBlank()) "  " + l[4] else "")
            val row = Ui.row(this)
            row.addView(Ui.tv(this, label, 12f, Ui.INK), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Ui.tv(this, (if (l[0] == "BILL") "" else "\u2212") + "\u20B9" + l[3], 12f, if (l[0] == "BILL") Ui.INK else Ui.BRAND))
            v.addView(row)
            bal += if (l[0] == "BILL") amt else -amt
        }
        v.addView(Ui.rule(this))
        v.addView(Ui.tv(this, "Balance  \u20B9" + Money.fmt(bal), 13f, Ui.INK, true))
        v.addView(Ui.gap(this, 8f))
        val amtField = Ui.field(this, v, "Amount received now", Money.qty(bal), decimal = true)
        val noteField = Ui.field(this, v, "Note (optional)", "")
        AlertDialog.Builder(this).setTitle(name).setView(v)
            .setPositiveButton("Record payment") { _, _ ->
                val a = Ui.num(amtField.text.toString())
                if (a <= 0) { Ui.toast(this, "Enter how much was received"); return@setPositiveButton }
                db.payKhata(key, name, a, "Cash", noteField.text.toString().trim())
                db.audit("Khata payment", name + " \u2014 \u20B9" + Money.fmt(a))
                Ui.toast(this, "Payment recorded")
                render()
            }.setNegativeButton("Close", null).show()
    }
}
