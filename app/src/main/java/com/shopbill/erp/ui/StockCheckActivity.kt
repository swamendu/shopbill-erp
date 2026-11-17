package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import com.shopbill.erp.data.Item
import com.shopbill.erp.util.Money

/** Count what is on the shelf before the day starts. Differences are recorded, not hidden. */
class StockCheckActivity : BaseActivity() {

    private val fields = LinkedHashMap<Item, EditText>()
    private var counted = 0
    private var shorts = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val outlet = db.currentOutlet()
        val last = if (outlet != null) db.lastStockCheck(outlet.id) else 0L
        val days = if (last > 0) ((System.currentTimeMillis() - last) / (24 * 3600 * 1000)).toInt() else -1
        screen("Opening stock check", back = true) { root ->
            val card = Ui.card(this)
            card.addView(Ui.tv(this, "Count the shelf before billing", 14f, Ui.INK, true))
            card.addView(Ui.tv(this,
                if (days < 0) "This outlet has never been checked."
                else "Last checked " + (if (days == 0) "today" else days.toString() + " day(s) ago") +
                    ". A check is needed every 7 days.", 12f, Ui.MUTED))
            card.addView(Ui.tv(this, "Type what you actually counted. Anything missing is recorded against today, so a theft or a mistake shows up on the day it happened rather than at month end.", 11f, Ui.MUTED))
            root.addView(card)
            root.addView(Ui.gap(this, 10f))

            val brand = Session.brand
            val items = db.items("", 0, false, 400).filter { brand.isBlank() || it.brand.equals(brand, true) }
            if (items.isEmpty()) {
                root.addView(Ui.tv(this, "No items for this brand at this outlet.", 12f, Ui.MUTED))
                return@screen
            }
            for (it in items) {
                val c = Ui.card(this)
                c.addView(Ui.tv(this, it.fullName(), 13f, Ui.INK, true))
                c.addView(Ui.tv(this, "Book: " + Money.qty(it.stock) + " " + it.unit, 11f, Ui.MUTED))
                val f = Ui.et(this, "Counted", Money.qty(it.stock), decimal = true)
                c.addView(f)
                fields[it] = f
                root.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 6f))
            }
            val save = Ui.btn(this, "Save the count", true)
            save.setOnClickListener { saveCheck() }
            root.addView(save, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun saveCheck() {
        counted = 0; shorts = 0
        for ((it, f) in fields) {
            val text = f.text.toString().trim()
            if (text.isEmpty()) continue
            val seen = Ui.num(text)
            counted++
            val diff = it.stock - seen
            if (Math.abs(diff) > 0.0001) {
                if (diff > 0) shorts++
                db.adjustStock(it.id, seen - it.stock, "ADJUST", "", "opening check")
            }
        }
        val o = db.currentOutlet()
        db.recordStockCheck(o?.id ?: 0L, counted.toString() + " items counted, " + shorts + " short")
        Ui.toast(this, if (shorts > 0) shorts.toString() + " item(s) short \\u2014 recorded" else "All counted items match")
        finish()
    }
}
