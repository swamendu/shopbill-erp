package com.shopbill.erp.ui

import android.app.DatePickerDialog
import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ReportsActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private var from = 0L
    private var to = 0L
    private var rangeLabel = "Today"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setToday()
        screen("Reports", back = true) { root ->
            val r1 = Ui.row(this)
            for ((label, action) in listOf<Pair<String, () -> Unit>>(
                "Today" to { setToday() },
                "7 days" to { setDays(7) },
                "30 days" to { setDays(30) },
                "Custom" to { pickCustom() }
            )) {
                val b = Ui.btn(this, label, false)
                b.setOnClickListener { action(); render() }
                r1.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                r1.addView(Ui.gap(this, 0f).also { it.layoutParams = LinearLayout.LayoutParams(dp(6f), 1) })
            }
            root.addView(r1)
            val gstBtn = Ui.btn(this, "GST filing \u2014 GSTR-1 and 3B exports", true)
            gstBtn.setOnClickListener { startActivity(android.content.Intent(this, GstActivity::class.java)) }
            root.addView(gstBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 12f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    private fun setToday() {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        from = c.timeInMillis; to = System.currentTimeMillis(); rangeLabel = "Today"
    }

    private fun setDays(d: Int) {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, -(d - 1))
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        from = c.timeInMillis; to = System.currentTimeMillis(); rangeLabel = "Last $d days"
    }

    private fun pickCustom() {
        val c = Calendar.getInstance()
        DatePickerDialog(this, { _, y, m, d ->
            val s = Calendar.getInstance()
            s.set(y, m, d, 0, 0, 0); s.set(Calendar.MILLISECOND, 0)
            val e = Calendar.getInstance()
            e.set(y, m, d, 23, 59, 59); e.set(Calendar.MILLISECOND, 999)
            from = s.timeInMillis; to = e.timeInMillis
            rangeLabel = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(from))
            render()
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun table(headers: List<String>, rows: List<Array<String>>, weights: List<Float>) {
        val card = Ui.card(this)
        val head = Ui.row(this)
        for (i in headers.indices) {
            val t = Ui.tv(this, headers[i], 11f, Ui.MUTED, true)
            head.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weights[i]))
        }
        card.addView(head)
        card.addView(Ui.rule(this))
        for (r in rows) {
            val row = Ui.row(this)
            for (i in r.indices) {
                val t = Ui.tv(this, r[i], 12f, Ui.INK, i == 0)
                t.setPadding(0, dp(5f), 0, dp(5f))
                row.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weights[i]))
            }
            card.addView(row)
        }
        if (rows.isEmpty()) card.addView(Ui.tv(this, "No data for this period.", 12f, Ui.MUTED))
        box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 10f))
    }

    private fun render() {
        box.removeAllViews()
        box.addView(Ui.tv(this, rangeLabel, 13f, Ui.MUTED))
        box.addView(Ui.gap(this, 8f))

        val sales = db.salesBetween(from, to)
        val bills = db.billCountBetween(from, to)
        val profit = db.profitBetween(from, to)
        val card = Ui.card(this)
        card.addView(Ui.tv(this, "Sales summary", 13f, Ui.MUTED, true))
        card.addView(Ui.gap(this, 6f))
        card.addView(Ui.kv(this, "Total sales", "\u20B9" + Money.fmt(sales), true))
        card.addView(Ui.kv(this, "Bills", bills.toString()))
        card.addView(Ui.kv(this, "Average bill", "\u20B9" + Money.fmt(if (bills > 0) sales / bills else 0.0)))
        card.addView(Ui.kv(this, "Estimated gross profit", "\u20B9" + Money.fmt(profit)))
        box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 10f))

        box.addView(Ui.tv(this, "Money collected by tender", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        table(listOf("Mode", "Bills", "Amount"), db.tenderSplit(from, to), listOf(1.4f, 0.6f, 1f))

        box.addView(Ui.tv(this, "GST summary", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        val gstRows = db.gstSummary(from, to).map { arrayOf(it[0] + "%", it[1], it[2], it[3], it[4]) }.toTypedArray()
        table(listOf("Rate", "Taxable", "CGST", "SGST", "Total tax"), gstRows.toList(), listOf(0.6f, 1.2f, 0.9f, 0.9f, 1f))

        box.addView(Ui.tv(this, "Top items", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        table(listOf("Item", "Qty", "Amount"), db.itemWiseSales(from, to, 15), listOf(2.2f, 1f, 1f))

        if (Session.isOwner()) {
            box.addView(Ui.tv(this, "Sales by staff", 14f, Ui.INK, true))
            box.addView(Ui.gap(this, 6f))
            table(listOf("Who billed", "Bills", "Amount"), db.salesByUser(from, to), listOf(2f, 0.7f, 1f))

            box.addView(Ui.tv(this, "Price changes made at the counter", 14f, Ui.INK, true))
            box.addView(Ui.gap(this, 6f))
            val ov = db.priceOverrides(from, to, 25).map { arrayOf(it[0], it[1], it[2], it[3]) }
            table(listOf("Item", "Rate", "Authorised by", "Bill"), ov, listOf(2f, 1f, 1.2f, 1.2f))

            box.addView(Ui.tv(this, "Credit outstanding", 14f, Ui.INK, true))
            box.addView(Ui.gap(this, 6f))
            table(listOf("Customer", "Bills", "Due"), db.creditOutstanding(), listOf(2f, 0.7f, 1f))
        }
    }
}
