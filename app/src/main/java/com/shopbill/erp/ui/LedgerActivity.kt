package com.shopbill.erp.ui

import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import com.shopbill.erp.util.Xlsx
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * P1S21: the ledger, in plain words.
 *
 * Two things a shopkeeper needs from a ledger and nothing else: does it balance, and
 * what did today post. The trial balance says the first in one line — total debits
 * against total credits — and the day's postings say the second, entry by entry, with
 * the bill or purchase each one came from.
 */
class LedgerActivity : BaseActivity() {

    private var day: Calendar = Calendar.getInstance()
    private lateinit var box: LinearLayout

    /** The file an accountant asks for: trial balance, day book and cash book in one workbook. */
    private val exportSheet = registerForActivityResult(ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri)?.use { out ->
                Xlsx.write(out, db.ledgerWorkbook(monthStart(), monthEnd(), monthLabel()))
            }
            Ui.toast(this, "Workbook saved \u2014 send it to your CA")
        } catch (e: Exception) {
            Ui.toast(this, "Could not write the file: " + (e.message ?: ""))
        }
    }

    private fun monthStart(): Long = (day.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun monthEnd(): Long = (day.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis - 1

    private fun monthLabel(): String = SimpleDateFormat("MMMM yyyy", Locale.US).format(day.time)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Ledger", back = true) { root ->
            val row = Ui.row(this)
            val prev = Ui.btn(this, "\u25C0", false)
            prev.setOnClickListener { day.add(Calendar.DAY_OF_YEAR, -1); render() }
            val label = Ui.tv(this, "", 14f, Ui.INK, true)
            label.gravity = android.view.Gravity.CENTER
            val next = Ui.btn(this, "\u25B6", false)
            next.setOnClickListener { day.add(Calendar.DAY_OF_YEAR, 1); render() }
            row.addView(prev, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            row.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(next, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(row)
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            root.addView(Ui.gap(this, 12f))
            val export = Ui.btn(this, "Export for your CA \u2014 " + monthLabel(), true)
            export.setOnClickListener {
                try {
                    exportSheet.launch("ShopBill-ledger-" +
                        SimpleDateFormat("yyyy-MM", Locale.US).format(day.time) + ".xlsx")
                } catch (e: Exception) { Ui.toast(this, "Could not open the file picker") }
            }
            root.addView(export, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun dayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(day.time)
    private fun dayLabel(): String = SimpleDateFormat("EEE, dd MMM yyyy", Locale.US).format(day.time)

    private fun render() {
        box.removeAllViews()
        box.addView(Ui.tv(this, dayLabel(), 13f, Ui.MUTED))
        box.addView(Ui.gap(this, 8f))

        // does it balance?
        val totals = try { db.ledgerTotals() } catch (e: Exception) { arrayOf(0L, 0L) }
        val debit = totals[0]; val credit = totals[1]
        val head = Ui.card(this)
        head.addView(Ui.tv(this, "Trial balance", 13f, Ui.INK, true))
        head.addView(Ui.kv(this, "Total debits", "\u20B9" + Money.fmt(debit)))
        head.addView(Ui.kv(this, "Total credits", "\u20B9" + Money.fmt(credit)))
        if (debit == credit) {
            head.addView(Ui.tv(this, "The books balance to the paisa.", 12f, Ui.BRAND, true))
        } else {
            head.addView(Ui.tv(this, "Out by \u20B9" + Money.fmt(Math.abs(debit - credit)) +
                ". Nothing posts until this is understood \u2014 send this screen to your accountant.", 12f, Ui.DANGER, true))
        }
        box.addView(head)
        box.addView(Ui.gap(this, 12f))

        // the accounts
        box.addView(Ui.tv(this, "Accounts", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        val accounts = try { db.ledgerTrial() } catch (e: Exception) { emptyList<Array<String>>() }
        val card = Ui.card(this)
        if (accounts.isEmpty()) {
            card.addView(Ui.tv(this, "No postings yet. A bill, a purchase or a khata payment posts here.", 12f, Ui.MUTED))
        } else {
            for (a in accounts) {
                val bal = Money.p(a[5])
                // a balance of zero is a quiet row: it only clutters the screen
                if (bal == 0L && Money.p(a[3]) == 0L && Money.p(a[4]) == 0L) continue
                val r = Ui.row(this)
                r.addView(Ui.tv(this, a[1], 12f, Ui.INK), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                r.addView(Ui.tv(this, "\u20B9" + a[5], 12f, if (bal < 0L) Ui.DANGER else Ui.INK, true))
                card.addView(r)
            }
        }
        box.addView(card)
        box.addView(Ui.gap(this, 12f))

        // what today posted
        box.addView(Ui.tv(this, "Postings", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        val rows = try { db.ledgerDay(dayKey()) } catch (e: Exception) { emptyList<Array<String>>() }
        val pc = Ui.card(this)
        if (rows.isEmpty()) {
            pc.addView(Ui.tv(this, "Nothing posted on this day.", 12f, Ui.MUTED))
        } else {
            for (r in rows) {
                val line = Ui.row(this)
                line.addView(Ui.tv(this, r[0] + "  " + r[1], 11f, Ui.MUTED),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f))
                val amount = if (r[2].isNotBlank()) "Dr " + r[2] else "Cr " + r[3]
                line.addView(Ui.tv(this, amount, 11f, if (r[2].isNotBlank()) Ui.INK else Ui.MUTED),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                pc.addView(line)
                if (r[4].isNotBlank()) pc.addView(Ui.tv(this, r[4], 10f, Ui.MUTED))
            }
        }
        box.addView(pc)
        box.addView(Ui.gap(this, 12f))

        val note = Ui.card(this)
        note.addView(Ui.tv(this, "Every entry is written with its debits equal to its credits, so the trial balance is the check: if the two totals here ever differ, something posted badly and it will show up as a difference, not as a wrong total on a bill.", 11f, Ui.MUTED))
        box.addView(note)
    }
}
