package com.shopbill.erp.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.LinearLayout
import com.shopbill.erp.data.Item
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Where every outlet's stock of an item stands, and how fresh the number is. */
class PoolActivity : BaseActivity() {

    private lateinit var results: LinearLayout
    private lateinit var search: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Stock pool", back = true) { root ->
            root.addView(Ui.tv(this, "What every outlet in your registration holds. Numbers arrive when an outlet syncs, so each one carries the time it was last reported.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 8f))
            search = Ui.et(this, "Search an item")
            search.addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { render() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            root.addView(search)
            root.addView(Ui.gap(this, 10f))
            results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(results)
            render()
        }
    }

    private fun ago(ts: Long): String {
        if (ts <= 0) return "never reported"
        val mins = (System.currentTimeMillis() - ts) / 60000
        return when {
            mins < 1 -> "just now"
            mins < 60 -> mins.toString() + " min ago"
            mins < 1440 -> (mins / 60).toString() + " hr ago"
            else -> (mins / 1440).toString() + " day(s) ago"
        }
    }

    private fun render() {
        if (!this::results.isInitialized) return
        results.removeAllViews()
        val q = search.text.toString().trim()
        val items: List<Item> = db.items(q, 0, false, 60)
        if (items.isEmpty()) {
            results.addView(Ui.tv(this, "No item matches.", 12f, Ui.MUTED))
            return
        }
        for (it in items) {
            val rows = db.poolFor(it.id)
            val card = Ui.card(this)
            card.addView(Ui.tv(this, it.fullName(), 13f, Ui.INK, true))
            if (rows.isEmpty()) {
                card.addView(Ui.tv(this, "No outlet has reported this item yet. Sync the outlets to fill the pool.", 11f, Ui.MUTED))
            } else {
                for (r in rows) {
                    val line = Ui.row(this)
                    line.addView(Ui.tv(this, r[0], 12f, Ui.INK), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    line.addView(Ui.tv(this, r[1] + " " + it.unit, 12f, Ui.BRAND, true))
                    card.addView(line)
                    card.addView(Ui.tv(this, "   " + ago(r[2].toLongOrNull() ?: 0L), 10f, Ui.MUTED))
                }
            }
            results.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            results.addView(Ui.gap(this, 6f))
        }
    }
}
