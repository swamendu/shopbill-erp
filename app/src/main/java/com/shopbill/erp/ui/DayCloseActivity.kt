package com.shopbill.erp.ui

import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import android.widget.LinearLayout
import com.shopbill.erp.ui.design.Components
import com.shopbill.erp.ui.design.Tokens
import com.shopbill.erp.util.Money
import java.util.Calendar

/**
 * Day close (Galla milao).
 *
 * It shows what the day took, split by how it was paid, and lets the shopkeeper count
 * the drawer against it. P1S21: the expected figure comes from the ledger, and saving
 * the close writes it — the drawer is trued up and the difference becomes cash over or
 * short. A close that posts wrongly is worse than a close that only counts, so the
 * posting touches two accounts and nothing else: cash, and cash over or short.
 */
class DayCloseActivity : BaseActivity() {

    private var counted = 0L
    private lateinit var countedView: android.widget.TextView
    private lateinit var varianceView: android.widget.TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = System.currentTimeMillis()
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(dayStart))

        screen("Day close", back = true) { root ->
            val bills = try { db.invoices(dayStart, now) } catch (e: Exception) { emptyList() }

            var cash = 0L; var upi = 0L; var card = 0L; var credit = 0L; var total = 0L
            for (b in bills) {
                total += b.grandTotal
                when (b.paymentMode) {
                    "Cash" -> cash += b.grandTotal
                    "UPI" -> upi += b.grandTotal
                    "Card" -> card += b.grandTotal
                    "Credit" -> credit += b.grandTotal
                    "Split" -> {
                        for (p in b.payments) when (p.mode) {
                            "Cash" -> cash += p.amount
                            "UPI" -> upi += p.amount
                            "Card" -> card += p.amount
                            "Credit" -> credit += p.amount
                        }
                    }
                    else -> cash += b.grandTotal
                }
            }

            val head = Ui.card(this)
            head.addView(Ui.tv(this, "Today", 12f, Ui.MUTED))
            head.addView(Ui.tv(this, "\u20B9" + Money.fmt(total), 26f, Ui.INK, true))
            head.addView(Ui.tv(this, bills.size.toString() + " bills", 12f, Ui.MUTED))
            root.addView(head)
            root.addView(Ui.gap(this, 12f))

            root.addView(Components.sectionLabel(this, "How it was paid"))
            val pay = Ui.card(this)
            pay.addView(line("Cash", cash))
            pay.addView(line("UPI", upi))
            pay.addView(line("Card", card))
            pay.addView(line("Credit (khata)", credit))
            root.addView(pay)
            root.addView(Ui.gap(this, 12f))

            root.addView(Components.sectionLabel(this, "Count the drawer"))
            val denom = Ui.card(this)
            val keys = listOf(2000 to "2000", 500 to "500", 200 to "200", 100 to "100",
                50 to "50", 20 to "20", 10 to "10")
            for ((value, label) in keys) {
                val row = Ui.row(this)
                row.addView(Ui.tv(this, "\u20B9" + label, 13f, Ui.INK, true),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val f = Ui.field(this, holder, "", "", numeric = true)
                f.hint = "0"
                f.addTextChangedListener(object : android.text.TextWatcher {
                    override fun afterTextChanged(s: android.text.Editable?) { recount() }
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                })
                row.addView(holder, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                denom.addView(row)
                counts[value] = f
            }
            denom.addView(Ui.gap(this, 6f))
            countedView = Ui.tv(this, "Counted  \u20B90.00", 15f, Ui.INK, true)
            denom.addView(countedView)
            varianceView = Ui.tv(this, "", 13f, Ui.MUTED)
            denom.addView(varianceView)
            root.addView(denom)
            root.addView(Ui.gap(this, 12f))

            // the drawer's expected cash comes from the ledger: the same postings that
            // the day close saves against, not a second calculation that could drift
            expectedCash = try { db.cashForDay(day) } catch (e: Exception) { cash }
            if (expectedCash != cash) {
                val note2 = Ui.tv(this, "Ledger cash \u20B9" + Money.fmt(expectedCash) +
                    " \u00B7 bills show \u20B9" + Money.fmt(cash) + " \u2014 the ledger is what the close saves",
                    11f, Tokens.DANGER)
                denom.addView(note2)
            }
            recount()

            val saved = try { db.dayClose(day) } catch (e: Exception) { null }
            val closeCard = Ui.card(this)
            if (saved != null) {
                closeCard.addView(Ui.tv(this, "Closed for the day", 13f, Ui.INK, true))
                closeCard.addView(Ui.kv(this, "Closed by", saved[6] + "  \u00B7  " + saved[7]))
                closeCard.addView(Ui.kv(this, "Expected in the drawer", "\u20B9" + saved[1]))
                closeCard.addView(Ui.kv(this, "Counted", "\u20B9" + saved[2]))
                val v = Money.p(saved[3])
                closeCard.addView(Ui.kv(this, if (v < 0) "Short by" else if (v > 0) "Over by" else "Difference",
                    "\u20B9" + Money.fmt(if (v < 0) -v else v), true))
                closeCard.addView(Ui.tv(this, saved[4] + " bill(s), \u20B9" + saved[5] + " of sales, saved in the ledger.",
                    11f, Ui.MUTED))
            } else {
                closeCard.addView(Ui.tv(this, "Not closed yet", 13f, Ui.INK, true))
                closeCard.addView(Ui.tv(this, "Saving the close writes it into the ledger: the drawer is trued up and the difference becomes cash over or short. Nothing else in the books moves.", 11f, Ui.MUTED))
            }
            root.addView(closeCard)
            root.addView(Ui.gap(this, 10f))

            val saveBtn = Ui.btn(this, if (saved == null) "Save the close" else "Close the day again", true)
            saveBtn.setOnClickListener { askClose(day) }
            root.addView(saveBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 10f))

            val note = Ui.card(this)
            note.addView(Ui.tv(this, "The close posts to the ledger only: cash in the drawer and cash over or short. It does not move sales, tax or stock.", 11f, Ui.MUTED))
            root.addView(note)
        }
    }

    /** Confirms the counted figure before it is written into the books. */
    private fun askClose(day: String) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        box.addView(Ui.tv(this, "The drawer holds \u20B9" + Money.fmt(counted) + ". Saving writes this into the ledger and trues the cash account up to it.", 12f, Ui.MUTED))
        val note = Ui.field(this, box, "Anything to add? (optional)", "")
        AlertDialog.Builder(this)
            .setTitle("Save the close")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                try {
                    val v = db.saveDayClose(day, counted, Session.user, note.text.toString().trim())
                    db.audit("Day close", day + " counted \u20B9" + Money.fmt(counted) +
                        (if (v < 0) ", short \u20B9" + Money.fmt(-v) else if (v > 0) ", over \u20B9" + Money.fmt(v) else ", matched"))
                    Ui.toast(this, if (v < 0) "Saved \u2014 short by \u20B9" + Money.fmt(-v)
                                 else if (v > 0) "Saved \u2014 over by \u20B9" + Money.fmt(v)
                                 else "Saved \u2014 the drawer matches")
                    recreate()
                } catch (e: Exception) { Ui.toast(this, "Could not save the close: " + (e.message ?: "")) }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private val counts = LinkedHashMap<Int, android.widget.EditText>()
    private var expectedCash = 0L

    private fun line(label: String, value: Long): LinearLayout {
        val row = Ui.row(this)
        row.addView(Ui.tv(this, label, 13f, Ui.INK),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.tv(this, "\u20B9" + Money.fmt(value), 13f, Ui.INK, true))
        return row
    }

    private fun recount() {
        // a note count is a quantity; the denomination is money, so the product is money
        var sum = 0L
        for ((value, field) in counts) {
            val n = Ui.num(field.text.toString())
            if (n > 0) sum += Money.p(n * value)
        }
        counted = sum
        if (this::countedView.isInitialized) countedView.text = "Counted  \u20B9" + Money.fmt(counted)
        if (this::varianceView.isInitialized) {
            val diff = counted - expectedCash
            varianceView.text = when {
                expectedCash <= 0L -> "No cash sales today"
                Math.abs(diff) <= 50L -> "Matches the day's cash"
                diff < 0 -> "Short by \u20B9" + Money.fmt(-diff)
                else -> "Over by \u20B9" + Money.fmt(diff)
            }
            varianceView.setTextColor(if (Math.abs(diff) <= 50L) Tokens.brand() else Tokens.DANGER)
        }
    }
}
