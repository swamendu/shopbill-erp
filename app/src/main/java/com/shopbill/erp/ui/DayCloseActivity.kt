package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.ui.design.Components
import com.shopbill.erp.ui.design.Tokens
import com.shopbill.erp.util.Money
import java.util.Calendar

/**
 * Day close (Galla milao), read-only for now.
 *
 * It shows what the day took, split by how it was paid, and lets the shopkeeper
 * count the drawer against it. Nothing is posted anywhere and nothing is saved:
 * the ledger posting and the handover belong to the stage that brings the ledger,
 * because a close that posts wrongly is worse than a close that only counts.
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

            expectedCash = cash
            recount()

            val note = Ui.card(this)
            note.addView(Ui.tv(this, "This screen only counts. Nothing is posted to the books and nothing is saved yet.", 11f, Ui.MUTED))
            root.addView(note)
        }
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
