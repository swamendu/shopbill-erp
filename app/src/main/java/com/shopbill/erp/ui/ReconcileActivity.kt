package com.shopbill.erp.ui

import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import com.shopbill.erp.util.Money
import com.shopbill.erp.util.Xlsx
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * P2S3: does the shop's book agree with its bills?
 *
 * The tax figures are worked out twice — once from the documents (invoices issued,
 * purchase bills recorded) and once from the ledger postings those documents made. They
 * come from different rows through different code, so when they agree the month is
 * ready to file, and when they do not the difference is a real problem worth finding
 * before a return goes in. The same screen carries who still owes the shop, and one
 * workbook with both.
 */
class ReconcileActivity : BaseActivity() {

    private var cal: Calendar = Calendar.getInstance()
    private lateinit var box: LinearLayout

    private val exportSheet = registerForActivityResult(ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri)?.use { out -> Xlsx.write(out, db.reconcileWorkbook(month())) }
            Ui.toast(this, "Reconciliation saved")
        } catch (e: Exception) {
            Ui.toast(this, "Could not write the file: " + (e.message ?: ""))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Reconcile", back = true) { root ->
            val row = Ui.row(this)
            val prev = Ui.btn(this, "\u25C0", false)
            prev.setOnClickListener { cal.add(Calendar.MONTH, -1); render() }
            val label = Ui.tv(this, "", 15f, Ui.INK, true)
            label.gravity = android.view.Gravity.CENTER
            label.tag = "lbl"
            val next = Ui.btn(this, "\u25B6", false)
            next.setOnClickListener { cal.add(Calendar.MONTH, 1); render() }
            row.addView(prev, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            row.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(next, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(row)
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun month(): String = SimpleDateFormat("yyyy-MM", Locale.US).format(cal.time)

    private fun render() {
        box.removeAllViews()
        box.addView(Ui.tv(this, SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time), 13f, Ui.MUTED))
        box.addView(Ui.gap(this, 8f))

        val r = try { db.taxReconciliation(month()) } catch (e: Exception) { arrayOf(0L, 0L, 0L, 0L) }
        val outOk = r[0] == r[1]
        val inOk = r[2] == r[3]

        val tax = Ui.card(this)
        tax.addView(Ui.tv(this, "GST for the month", 13f, Ui.INK, true))
        tax.addView(line("Output tax on the bills issued", r[0]))
        tax.addView(line("Output tax in the ledger", r[1]))
        tax.addView(verdict(outOk, r[0] - r[1]))
        tax.addView(Ui.rule(this))
        tax.addView(line("Input tax on purchase bills", r[2]))
        tax.addView(line("Input tax in the ledger", r[3]))
        tax.addView(verdict(inOk, r[2] - r[3]))
        tax.addView(Ui.rule(this))
        val net = r[0] - r[2]
        tax.addView(Ui.kv(this, if (net < 0) "Credit carried to next month" else "Net payable this month",
            "\u20B9" + Money.fmt(if (net < 0) -net else net), true))
        box.addView(tax)
        box.addView(Ui.gap(this, 12f))

        box.addView(Ui.tv(this, "Who still owes you", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        val parties = try { db.customerBalances() } catch (e: Exception) { emptyList<Array<String>>() }
        val card = Ui.card(this)
        if (parties.isEmpty()) {
            card.addView(Ui.tv(this, "Nobody owes you anything this month.", 12f, Ui.MUTED))
        } else {
            var total = 0L
            for (p in parties) {
                total += Money.p(p[4])
                val line = Ui.row(this)
                line.addView(Ui.tv(this, p[1], 12f, Ui.INK), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                line.addView(Ui.tv(this, "\u20B9" + p[4], 12f, Ui.INK, true))
                line.setOnClickListener { statement(p[0], p[1]) }
                card.addView(line)
            }
            card.addView(Ui.rule(this))
            card.addView(Ui.kv(this, "Total outstanding", "\u20B9" + Money.fmt(total), true))
            card.addView(Ui.tv(this, "Tap a name for the statement.", 11f, Ui.MUTED))
        }
        box.addView(card)
        box.addView(Ui.gap(this, 12f))

        val export = Ui.btn(this, "Export reconciliation for your CA", true)
        export.setOnClickListener {
            try { exportSheet.launch("ShopBill-reconcile-" + month() + ".xlsx") }
            catch (e: Exception) { Ui.toast(this, "Could not open the file picker") }
        }
        box.addView(export, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 12f))

        box.addView(Ui.tv(this, "Who you owe", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        val owed = try { db.supplierBalances() } catch (e: Exception) { emptyList<Array<String>>() }
        val owedCard = Ui.card(this)
        if (owed.isEmpty()) {
            owedCard.addView(Ui.tv(this, "No purchase bills recorded yet.", 12f, Ui.MUTED))
        } else {
            var totalOwed = 0L
            for (s in owed) {
                totalOwed += Money.p(s[3])
                val line = Ui.row(this)
                line.addView(Ui.tv(this, s[0], 12f, Ui.INK), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                line.addView(Ui.tv(this, "\u20B9" + s[3], 12f, Ui.INK, true))
                line.setOnClickListener { supplierSheet(s[0]) }
                owedCard.addView(line)
            }
            owedCard.addView(Ui.rule(this))
            owedCard.addView(Ui.kv(this, "Total you owe", "\u20B9" + Money.fmt(totalOwed), true))
            owedCard.addView(Ui.tv(this, "Tap a distributor for the statement, or to record a payment.", 11f, Ui.MUTED))
        }
        box.addView(owedCard)
    }

    private fun line(label: String, amount: Long): LinearLayout = Ui.kv(this, label, "\u20B9" + Money.fmt(amount))

    private fun verdict(ok: Boolean, diff: Long): LinearLayout {
        val t = Ui.tv(this, if (ok) "Agrees \u2014 the books match the bills"
                            else "Difference of \u20B9" + Money.fmt(Math.abs(diff)) + " \u2014 find this before filing",
            12f, if (ok) Ui.BRAND else Ui.DANGER, true)
        t.setPadding(0, 0, 0, 8)
        val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        holder.addView(t)
        return holder
    }

    /** A distributor's statement, with the one action that changes it: record a payment. */
    private fun supplierSheet(name: String) {
        val rows = try { db.supplierStatement(name) } catch (e: Exception) { emptyList<Array<String>>() }
        val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        if (rows.isEmpty()) holder.addView(Ui.tv(this, "Nothing recorded for this distributor.", 12f, Ui.MUTED))
        for (r in rows) {
            val line = Ui.row(this)
            line.addView(Ui.tv(this, r[0] + "  " + r[1], 11f, Ui.INK),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f))
            line.addView(Ui.tv(this, if (r[2].isNotBlank()) r[2] else "\u2212" + r[3], 11f, Ui.MUTED),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f))
            line.addView(Ui.tv(this, r[4], 11f, Ui.INK, true),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f))
            holder.addView(line)
        }
        val amount = Ui.field(this, holder, "Amount paid now", "", decimal = true)
        val modes = listOf("Cash", "UPI", "Card")
        holder.addView(Ui.label(this, "How it was paid"))
        val sp = Ui.spinner(this, modes)
        holder.addView(sp)
        val note = Ui.field(this, holder, "Note (optional)", "")
        android.app.AlertDialog.Builder(this).setTitle(name).setView(holder)
            .setPositiveButton("Record payment") { _, _ ->
                val amt = Money.p(amount.text.toString())
                if (amt <= 0L) { Ui.toast(this, "Enter how much was paid"); return@setPositiveButton }
                val err = db.paySupplier(name, amt, modes[sp.selectedItemPosition], note.text.toString().trim(), Session.user)
                if (err != null) { Ui.toast(this, err); return@setPositiveButton }
                Ui.toast(this, "Payment recorded")
                render()
            }.setNegativeButton("Close", null).show()
    }

    private fun statement(key: String, name: String) {
        val rows = try { db.customerStatement(key) } catch (e: Exception) { emptyList<Array<String>>() }
        val box2 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        if (rows.isEmpty()) box2.addView(Ui.tv(this, "No bills on credit for this party.", 12f, Ui.MUTED))
        for (r in rows) {
            val line = Ui.row(this)
            line.addView(Ui.tv(this, r[0] + "  " + r[1], 11f, Ui.INK),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f))
            line.addView(Ui.tv(this, if (r[2].isNotBlank()) r[2] else "\u2212" + r[3], 11f, Ui.MUTED),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f))
            line.addView(Ui.tv(this, r[4], 11f, Ui.INK, true),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f))
            box2.addView(line)
        }
        android.app.AlertDialog.Builder(this).setTitle(name).setView(box2)
            .setPositiveButton("Close", null).show()
    }
}
