package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Money the companies still owe you for schemes and upgrade offers. */
class ClaimsActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private val df = SimpleDateFormat("dd-MMM-yy", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Claims", back = true) { root ->
            root.addView(Ui.tv(this, "Every bill where the company funded part of the discount creates a claim. Record the credit note when it arrives and the claim closes.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()
        val open = db.outstandingClaims()
        if (open.isEmpty()) {
            val c = Ui.card(this)
            c.addView(Ui.tv(this, "Nothing outstanding", 14f, Ui.INK, true))
            c.addView(Ui.tv(this, "When a bill uses company money and you have not recorded the credit note yet, it shows here.", 12f, Ui.MUTED))
            box.addView(c)
        } else {
            var total = 0.0
            for (r in open) {
                val card = Ui.card(this)
                card.addView(Ui.tv(this, r[0], 14f, Ui.INK, true))
                card.addView(Ui.kv(this, "Owed to you", "\u20B9" + r[1], true))
                card.addView(Ui.tv(this, r[2] + " bill(s)", 11f, Ui.MUTED))
                card.setOnClickListener { openCompany(r[0]) }
                box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                box.addView(Ui.gap(this, 8f))
                total += r[1].replace(",", "").toDoubleOrNull() ?: 0.0
            }
            val sum = Ui.card(this)
            sum.addView(Ui.kv(this, "Total outstanding", "\u20B9" + Money.fmt(total), true))
            box.addView(sum)
        }
        box.addView(Ui.gap(this, 12f))
        val note = Ui.btn(this, "Record a credit note received", true)
        note.setOnClickListener { creditNoteDialog() }
        box.addView(note, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 14f))

        val notes = db.creditNotes()
        if (notes.isNotEmpty()) {
            box.addView(Ui.tv(this, "Credit notes received", 13f, Ui.INK, true))
            box.addView(Ui.gap(this, 6f))
            for (n in notes) {
                val c = Ui.card(this)
                c.addView(Ui.tv(this, n[1] + (if (n[2].isNotBlank()) "  \u00B7  " + n[2] else ""), 13f, Ui.INK, true))
                c.addView(Ui.tv(this, "\u20B9" + n[3] + "  \u00B7  " + df.format(Date(n[0].toLong())), 11f, Ui.MUTED))
                box.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                box.addView(Ui.gap(this, 6f))
            }
        }
    }

    private fun openCompany(company: String) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        for (c in db.claimsFor(company)) {
            val row = Ui.row(this)
            row.addView(Ui.tv(this, df.format(Date(c[0].toLong())) + "  " + c[1], 12f, Ui.INK), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Ui.tv(this, "\u20B9" + c[2], 12f, Ui.INK))
            v.addView(row)
            val sub = "Claim " + c[4].lowercase()
            v.addView(Ui.tv(this, (if (c[3].isNotBlank()) "Code " + c[3] + "  \u00B7  " else "") + sub, 10f, Ui.MUTED))
        }
        AlertDialog.Builder(this).setTitle(company).setView(v).setPositiveButton("Close", null).show()
    }

    private fun creditNoteDialog() {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val company = Ui.field(this, v, "Company", "")
        val noteNo = Ui.field(this, v, "Credit note number", "")
        val amount = Ui.field(this, v, "Amount (\u20B9)", "", decimal = true)
        val note = Ui.field(this, v, "Note (optional)", "")
        AlertDialog.Builder(this).setTitle("Credit note received").setView(v)
            .setPositiveButton("Record") { _, _ ->
                val c = company.text.toString().trim()
                val a = Ui.num(amount.text.toString())
                if (c.isEmpty() || a <= 0) { Ui.toast(this, "Company and amount are required"); return@setPositiveButton }
                db.recordCreditNote(c, noteNo.text.toString().trim(), a, note.text.toString().trim())
                db.audit("Credit note", c + " \u2014 \u20B9" + Money.fmt(a))
                Ui.toast(this, "Credit note recorded and claims settled")
                render()
            }.setNegativeButton("Cancel", null).show()
    }
}
