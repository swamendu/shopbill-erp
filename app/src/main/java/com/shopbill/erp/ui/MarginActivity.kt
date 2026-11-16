package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** What the shop actually kept, and how much of its own money it gave away. */
class MarginActivity : BaseActivity() {

    private var cal: Calendar = Calendar.getInstance()
    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Margin & discount", back = true) { root ->
            val row = Ui.row(this)
            val prev = Ui.btn(this, "\u25C0", false)
            prev.setOnClickListener { cal.add(Calendar.MONTH, -1); render() }
            val label = Ui.tv(this, SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time), 14f, Ui.INK, true)
            label.gravity = android.view.Gravity.CENTER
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

    private fun from(): Long = (cal.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun to(): Long = (cal.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis - 1

    private fun render() {
        box.removeAllViews()
        val t = db.marginTotals(from(), to())
        val sales = t[0].replace(",", "").toDoubleOrNull() ?: 0.0
        val brand = t[1].replace(",", "").toDoubleOrNull() ?: 0.0
        val dealer = t[2].replace(",", "").toDoubleOrNull() ?: 0.0
        val margin = t[3].replace(",", "").toDoubleOrNull() ?: 0.0

        val head = Ui.card(this)
        head.addView(Ui.tv(this, "This month", 13f, Ui.INK, true))
        head.addView(Ui.kv(this, "Sales", "\u20B9" + t[0]))
        head.addView(Ui.kv(this, "Discount paid by companies", "\u20B9" + t[1]))
        head.addView(Ui.kv(this, "Discount paid by you", "\u20B9" + t[2], dealer > 0))
        head.addView(Ui.rule(this))
        head.addView(Ui.kv(this, "Margin over landing price", "\u20B9" + t[3], true))
        if (sales > 0) {
            head.addView(Ui.tv(this, String.format(Locale.US, "%.1f", margin * 100.0 / sales) + "% of sales", 11f, Ui.MUTED))
        }
        if (margin <= 0 && sales > 0) {
            head.addView(Ui.tv(this, "You are selling at or below your landing price this month.", 12f, Ui.DANGER))
        }
        box.addView(head, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 12f))

        val rows = db.marginByStaff(from(), to())
        if (rows.isEmpty()) {
            box.addView(Ui.tv(this, "No bills this month.", 12f, Ui.MUTED))
            return
        }
        box.addView(Ui.tv(this, "By salesperson", 13f, Ui.INK, true))
        box.addView(Ui.tv(this, "Your money is the column that matters \u2014 company discount costs you nothing.", 11f, Ui.MUTED))
        box.addView(Ui.gap(this, 6f))
        for (r in rows) {
            val c = Ui.card(this)
            c.addView(Ui.tv(this, r[0] + "  \u00B7  " + r[1] + " bill(s)", 13f, Ui.INK, true))
            c.addView(Ui.kv(this, "Sales", "\u20B9" + r[2]))
            c.addView(Ui.kv(this, "Company discount", "\u20B9" + r[3]))
            val d = r[4].replace(",", "").toDoubleOrNull() ?: 0.0
            c.addView(Ui.kv(this, "Your money", "\u20B9" + r[4], d > 0))
            c.addView(Ui.kv(this, "Margin", "\u20B9" + r[5], true))
            box.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 8f))
        }
    }
}
