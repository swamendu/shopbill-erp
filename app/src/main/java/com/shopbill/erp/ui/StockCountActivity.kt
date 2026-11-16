package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import com.shopbill.erp.data.Item
import com.shopbill.erp.util.Money

/** Periodic consumption: type what is physically left, the app works out what the kitchen used. */
class StockCountActivity : BaseActivity() {

    private val fields = LinkedHashMap<Item, EditText>()
    private lateinit var summary: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Stock count", back = true) { root ->
            root.addView(Ui.tv(this, "Count what is physically left in the store. The app compares it with the book and treats the difference as used in the kitchen.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))

            val raw = db.itemsOfType("RAW")
            if (raw.isEmpty()) {
                val card = Ui.card(this)
                card.addView(Ui.tv(this, "No raw materials yet", 14f, Ui.INK, true))
                card.addView(Ui.tv(this, "Add maida, sugar, oil, besan and the rest as items, and choose \u2018Raw material\u2019 as the type. Then this screen will count them down as you use them.", 12f, Ui.MUTED))
                root.addView(card)
                return@screen
            }

            for (it in raw) {
                val card = Ui.card(this)
                card.addView(Ui.tv(this, it.name, 14f, Ui.INK, true))
                card.addView(Ui.tv(this, "Book stock: " + Money.qty(it.stock) + " " + it.unit +
                    "  \u00B7  cost \u20B9" + Money.fmt(it.cost) + " per " + it.unit, 11f, Ui.MUTED))
                val f = Ui.et(this, "What is left? (" + it.unit + ")", "", decimal = true)
                card.addView(f)
                fields[it] = f
                root.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 8f))
            }

            summary = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(summary)
            root.addView(Ui.gap(this, 10f))

            val save = Ui.btn(this, "Save the count", true)
            save.setOnClickListener { saveCount() }
            root.addView(save, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 12f))

            val card = Ui.card(this)
            card.addView(Ui.tv(this, "Used this month", 13f, Ui.INK, true))
            val from = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
            val used = db.consumptionBetween(from, System.currentTimeMillis())
            if (used.isEmpty()) card.addView(Ui.tv(this, "Nothing recorded in the last 30 days.", 11f, Ui.MUTED))
            else {
                var total = 0.0
                for (r in used) {
                    card.addView(Ui.kv(this, r[0] + " (" + r[2] + " " + r[1] + ")", "\u20B9" + r[3]))
                    total += r[3].replace(",", "").toDoubleOrNull() ?: 0.0
                }
                card.addView(Ui.rule(this))
                card.addView(Ui.kv(this, "Material cost", "\u20B9" + Money.fmt(total), true))
            }
            root.addView(card)
        }
    }

    private fun saveCount() {
        var posted = 0
        for ((it, f) in fields) {
            val text = f.text.toString().trim()
            if (text.isEmpty()) continue
            val left = Ui.num(text)
            val used = it.stock - left
            if (used <= 0.0) continue
            db.postConsumption(it, used, "stock count")
            posted++
        }
        if (posted == 0) Ui.toast(this, "Nothing to post \u2014 enter what is left for at least one item")
        else Ui.toast(this, posted.toString() + " item(s) counted down")
        recreate()
    }
}
