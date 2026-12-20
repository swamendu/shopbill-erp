package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.data.Item
import com.shopbill.erp.util.Money

/**
 * P2S1: repack — a bag of 50 kg becomes fifty packets of 1 kg.
 *
 * The point of the screen is the number in the middle: the shop's stock value must not
 * change when the shape of the stock changes. It shows the value being carried across
 * and what one unit of the target will then be worth, before anything is written, and it
 * refuses the repack outright when the shelf does not hold enough.
 */
class RepackActivity : BaseActivity() {

    private var fromItem: Item? = null
    private var toItem: Item? = null
    private lateinit var fromBox: LinearLayout
    private lateinit var toBox: LinearLayout
    private lateinit var preview: LinearLayout
    private lateinit var fromQtyField: android.widget.EditText
    private lateinit var toQtyField: android.widget.EditText
    private lateinit var noteField: android.widget.EditText
    private lateinit var historyBox: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Repack", back = true) { root ->
            root.addView(Ui.tv(this, "Take stock out of one item and put it into another \u2014 a bag into packets, a box into pieces. The cost comes across with it, so the value of your stock does not change.", 11f, Ui.MUTED))
            root.addView(Ui.gap(this, 12f))

            root.addView(Ui.tv(this, "Step 1 \u2014 what is being opened", 14f, Ui.INK, true))
            fromBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(fromBox)
            val pickFrom = Ui.btn(this, "Choose the item you are taking from", false)
            pickFrom.setOnClickListener { pick { fromItem = it; render() } }
            root.addView(pickFrom, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 10f))

            root.addView(Ui.tv(this, "Step 2 \u2014 what it becomes", 14f, Ui.INK, true))
            toBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(toBox)
            val pickTo = Ui.btn(this, "Choose the item it becomes", false)
            pickTo.setOnClickListener { pick { toItem = it; render() } }
            root.addView(pickTo, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 10f))

            root.addView(Ui.tv(this, "Step 3 \u2014 how much", 14f, Ui.INK, true))
            val qtyCard = Ui.card(this)
            fromQtyField = Ui.field(this, qtyCard, "How much is coming out", "", decimal = true)
            toQtyField = Ui.field(this, qtyCard, "How much that makes", "", decimal = true)
            noteField = Ui.field(this, qtyCard, "Note (optional)", "")
            for (f in listOf(fromQtyField, toQtyField)) {
                f.addTextChangedListener(object : android.text.TextWatcher {
                    override fun afterTextChanged(s: android.text.Editable?) { renderPreview() }
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                })
            }
            root.addView(qtyCard)
            root.addView(Ui.gap(this, 10f))

            preview = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(preview)

            val save = Ui.btn(this, "Repack", true)
            save.setOnClickListener { doRepack() }
            root.addView(save, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 14f))

            root.addView(Ui.tv(this, "Recent repacks", 14f, Ui.INK, true))
            historyBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(historyBox)
            render()
        }
    }

    private fun pick(onPick: (Item) -> Unit) {
        val items = db.items("", 0, false, 400)
        if (items.isEmpty()) { Ui.toast(this, "Add an item first, in Items"); return }
        val names = items.map { it.fullName() + "  \u00b7  " + Money.qty(it.stock) + " " + it.unit }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Which item?")
            .setItems(names) { _, i -> onPick(items[i]) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun render() {
        fromBox.removeAllViews()
        val f = fromItem
        if (f != null) {
            fromBox.addView(Ui.kv(this, f.fullName(), Money.qty(f.stock) + " " + f.unit + " in stock"))
            fromBox.addView(Ui.kv(this, "Cost per " + f.unit, "\u20B9" + Money.fmt(f.cost)))
        }
        toBox.removeAllViews()
        val t = toItem
        if (t != null) {
            toBox.addView(Ui.kv(this, t.fullName(), Money.qty(t.stock) + " " + t.unit + " in stock"))
            toBox.addView(Ui.kv(this, "Cost per " + t.unit, "\u20B9" + Money.fmt(t.cost)))
        }
        renderPreview()
        renderHistory()
    }

    private fun renderPreview() {
        if (!this::preview.isInitialized) return
        preview.removeAllViews()
        val f = fromItem ?: return
        val t = toItem ?: return
        val out = Ui.num(fromQtyField.text.toString())
        val inn = Ui.num(toQtyField.text.toString())
        if (out <= 0.0 || inn <= 0.0) {
            val hint = Ui.card(this)
            hint.addView(Ui.tv(this, "Type both quantities to see the cost that will be carried across.", 11f, Ui.MUTED))
            preview.addView(hint)
            return
        }
        val p = db.repackPreview(f.id, out, t.id, inn)
        val card = Ui.card(this)
        card.addView(Ui.kv(this, "Value moved across", "\u20B9" + Money.fmt(p[0]), true))
        card.addView(Ui.kv(this, "Each " + t.unit + " of " + t.name + " will be worth", "\u20B9" + Money.fmt(p[1]), true))
        if (t.stock > 0.0) {
            card.addView(Ui.tv(this, "That is a weighted average: the " + Money.qty(t.stock) + " " + t.unit + " already on the shelf keep their own cost.", 11f, Ui.MUTED))
        }
        if (out > f.stock + 0.0001) {
            card.addView(Ui.tv(this, "Only " + Money.qty(f.stock) + " " + f.unit + " in stock \u2014 this will be refused.", 11f, Ui.DANGER))
        }
        preview.addView(card)
    }

    private fun renderHistory() {
        if (!this::historyBox.isInitialized) return
        historyBox.removeAllViews()
        val rows = try { db.repacks(10) } catch (e: Exception) { emptyList<Array<String>>() }
        val card = Ui.card(this)
        if (rows.isEmpty()) {
            card.addView(Ui.tv(this, "No repacks yet.", 11f, Ui.MUTED))
        } else {
            for (r in rows) {
                card.addView(Ui.tv(this, r[1] + "  " + r[2] + "  \u2192  " + r[3] + "  " + r[4], 12f, Ui.INK))
                card.addView(Ui.tv(this, r[0] + "  \u00b7  \u20B9" + r[5] + " each  \u00b7  " + r[6], 10f, Ui.MUTED))
            }
        }
        historyBox.addView(card)
    }

    private fun doRepack() {
        val f = fromItem ?: run { Ui.toast(this, "Choose what is being opened"); return }
        val t = toItem ?: run { Ui.toast(this, "Choose what it becomes"); return }
        val out = Ui.num(fromQtyField.text.toString())
        val inn = Ui.num(toQtyField.text.toString())
        val err = db.repack(f.id, out, t.id, inn, noteField.text.toString().trim(), Session.user)
        if (err != null) { Ui.toast(this, err); return }
        Ui.toast(this, "Repacked \u2014 stock updated on both items")
        fromItem = db.item(f.id)
        toItem = db.item(t.id)
        fromQtyField.setText("")
        toQtyField.setText("")
        noteField.setText("")
        render()
    }
}
