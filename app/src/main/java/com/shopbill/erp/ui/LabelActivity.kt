package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.data.Item
import com.shopbill.erp.pdf.LabelPdf
import com.shopbill.erp.pdf.PdfUtil
import com.shopbill.erp.util.Money

/**
 * P3S2: shelf labels, printed from the same batches the till sells from.
 *
 * A label is only worth sticking on a shelf if it says what the thing costs, what it may
 * not exceed, which batch it came from and when it goes off — and if the barcode on it
 * actually scans. All four come from the item and its batches, so the shelf and the till
 * cannot disagree.
 */
class LabelActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private var picked: Item? = null
    private var copies = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Labels", back = true) { root ->
            val pick = Ui.btn(this, "Choose an item", false)
            pick.setOnClickListener {
                val items = db.items("", 0, false, 400)
                if (items.isEmpty()) { Ui.toast(this, "Add an item first, in Items"); return@setOnClickListener }
                val names = items.map { it.fullName() }.toTypedArray()
                android.app.AlertDialog.Builder(this).setTitle("Which item?")
                    .setItems(names) { _, i -> picked = items[i]; render() }
                    .setNegativeButton("Cancel", null).show()
            }
            root.addView(pick, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    private fun render() {
        box.removeAllViews()
        val it = picked
        if (it == null) {
            val card = Ui.card(this)
            card.addView(Ui.tv(this, "Pick an item to see the labels it would print: one per batch, or one for the item if it has no batches.", 12f, Ui.MUTED))
            box.addView(card)
            return
        }
        val specs = try { db.labelSpecs(it.id) } catch (e: Exception) { emptyList<Array<String>>() }
        box.addView(Ui.tv(this, it.fullName(), 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        val card = Ui.card(this)
        for (s in specs) {
            card.addView(Ui.kv(this, s[0] + (if (s[1].isNotBlank()) "  \u00b7  batch " + s[1] else ""),
                "\u20B9" + s[3] + (if (s[2].isNotBlank()) "  \u00b7  exp " + s[2] else "")))
        }
        card.addView(Ui.rule(this))
        card.addView(Ui.kv(this, "Labels on the sheet", (specs.size * copies).toString(), true))
        box.addView(card)
        box.addView(Ui.gap(this, 10f))

        val row = Ui.row(this)
        for (n in listOf(1, 2, 5, 10)) {
            val b = Ui.btn(this, "x$n", n == copies)
            b.setOnClickListener { copies = n; render() }
            row.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Ui.gap(this, 0f).also { it.layoutParams = LinearLayout.LayoutParams(dp(6f), 1) })
        }
        box.addView(row)
        box.addView(Ui.gap(this, 10f))

        val print = Ui.btn(this, "Print the labels", true)
        print.setOnClickListener {
            try {
                val f = LabelPdf.render(this, db.profile(), specs, copies)
                PdfUtil.print(this, f, "Labels")
            } catch (e: Exception) { Ui.toast(this, "Could not make the sheet: " + (e.message ?: "")) }
        }
        box.addView(print, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 12f))

        val note = Ui.card(this)
        note.addView(Ui.tv(this, "Three labels across, eight down on A4. Each carries the shop, the item, the rate, the MRP, the batch and expiry, and a Code 128 of the item's barcode so the till can scan it.", 11f, Ui.MUTED))
        box.addView(note)
    }
}
