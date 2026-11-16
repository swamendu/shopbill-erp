package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.data.Item
import com.shopbill.erp.data.Supplier
import com.shopbill.erp.util.Money

class StockActivity : BaseActivity() {

    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Stock", back = true) { root ->
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()

        // plain-language explainer
        val help = Ui.card(this)
        help.addView(Ui.tv(this, "How stock works", 14f, Ui.INK, true))
        help.addView(Ui.gap(this, 4f))
        help.addView(Ui.tv(this, "Stock changes by itself when you bill an item (sale) or receive goods (purchase).\n\n" +
            "Use \u2018Adjust stock\u2019 only when the shelf does not match the app \u2014 broken, expired, lost, returned to the supplier, or a counting mistake. Every change is written in plain words below, so you can always see what happened and why.", 12f, Ui.MUTED))
        box.addView(help, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 10f))

        val row = Ui.row(this)
        val buy = Ui.btn(this, "Purchase entry", true)
        buy.setOnClickListener { pickItem("Purchase \u2014 which item arrived?") { it -> purchaseDialog(it) } }
        val countBtn = Ui.btn(this, "Stock count", false)
        countBtn.setOnClickListener { startActivity(android.content.Intent(this, StockCountActivity::class.java)) }
        row.addView(countBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val supBtn = Ui.btn(this, "Suppliers", false)
        supBtn.setOnClickListener { startActivity(android.content.Intent(this, SuppliersActivity::class.java)) }
        row.addView(supBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val adj = Ui.btn(this, "Adjust stock", false)
        adj.setOnClickListener { pickItem("Adjust \u2014 which item?") { it -> adjustDialog(it) } }
        row.addView(buy, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.gap(this, 0f).also { it.layoutParams = LinearLayout.LayoutParams(dp(8f), 1) })
        row.addView(adj, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(row)
        box.addView(Ui.gap(this, 12f))

        val card = Ui.card(this)
        card.addView(Ui.tv(this, "Stock value", 12f, Ui.MUTED))
        card.addView(Ui.tv(this, "\u20B9" + Money.fmt(db.stockValue()), 20f, Ui.INK, true))
        card.addView(Ui.tv(this, db.items(limit = 5000).size.toString() + " items in the catalogue", 11f, Ui.MUTED))
        box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 12f))

        box.addView(Ui.tv(this, "Running low", 14f, Ui.INK, true))
        box.addView(Ui.tv(this, "Items at or below their alert level.", 11f, Ui.MUTED))
        box.addView(Ui.gap(this, 6f))
        val low = db.items(lowOnly = true, limit = 20)
        if (low.isEmpty()) box.addView(Ui.tv(this, "Everything is above the alert level.", 12f, Ui.MUTED))
        for (itm in low) {
            val c = Ui.card(this)
            c.addView(Ui.tv(this, itm.fullName(), 14f, Ui.INK, true))
            c.addView(Ui.tv(this, "Only " + Money.qty(itm.stock) + " " + itm.unit + " left  ·  alert at " + Money.qty(itm.lowStock) + " " + itm.unit, 12f, Ui.DANGER))
            c.addView(Ui.tv(this, "Tap to record a purchase", 11f, Ui.MUTED))
            c.setOnClickListener { purchaseDialog(itm) }
            box.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 8f))
        }

        box.addView(Ui.gap(this, 8f))
        box.addView(Ui.tv(this, "What happened to the stock", 14f, Ui.INK, true))
        box.addView(Ui.tv(this, "Newest first. Every movement is listed with its reason.", 11f, Ui.MUTED))
        box.addView(Ui.gap(this, 6f))
        val moves = db.recentMoves(40)
        if (moves.isEmpty()) box.addView(Ui.tv(this, "Nothing has moved yet. Bill an item or record a purchase and it will appear here.", 12f, Ui.MUTED))
        for (m in moves) {
            val name = m[0]; val qty = m[1]; val unit = m[2]; val type = m[3]; val ref = m[4]; val whenText = m[5]; val note = if (m.size > 6) m[6] else ""
            val positive = !qty.startsWith("-")
            val c = Ui.card(this)
            val r = Ui.row(this)
            r.addView(Ui.tv(this, name, 13f, Ui.INK, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            r.addView(Ui.tv(this, (if (positive) "+" else "") + qty + " " + unit, 14f, if (positive) Ui.BRAND else Ui.DANGER, true))
            c.addView(r)
            c.addView(Ui.tv(this, sentence(type, ref, note), 12f, Ui.INK))
            c.addView(Ui.tv(this, whenText, 11f, Ui.MUTED))
            box.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 6f))
        }
    }

    private fun sentence(type: String, ref: String, note: String): String = when (type) {
        "SALE" -> "Sold on bill " + ref
        "SALE_SYNC" -> "Sold on bill " + ref + (if (note.isNotBlank()) " by " + note else "") + " \u2014 received from a staff phone"
        "PURCHASE" -> "Goods received" + (if (note.isNotBlank()) " from " + note else "") + (if (ref.isNotBlank()) " (supplier bill " + ref + ")" else "")
        "ADJUST" -> "Adjusted by hand \u2014 " + note.ifBlank { "no reason given" }
        "VOID" -> "Put back after bill " + ref + " was cancelled"
        else -> type.lowercase().replaceFirstChar { it.uppercase() } + (if (ref.isNotBlank()) " \u00B7 " + ref else "")
    }

    private fun pickItem(title: String, onPick: (Item) -> Unit) {
        val items = db.items(limit = 200)
        if (items.isEmpty()) { Ui.toast(this, "Add items first"); return }
        val labels = items.map { it.fullName() + "  (" + Money.qty(it.stock) + " " + it.unit + ")" }.toTypedArray()
        AlertDialog.Builder(this).setTitle(title).setItems(labels) { _, which -> onPick(items[which]) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun purchaseDialog(item: Item) {
        val boxv = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        boxv.addView(Ui.tv(this, "You have " + Money.qty(item.stock) + " " + item.unit + " now.", 12f, Ui.MUTED))
        val qty = Ui.field(this, boxv, "How many arrived? (" + item.unit + ")", "1", decimal = true)
        val cost = Ui.field(this, boxv, "Cost per " + item.unit + " (updates your profit)", item.cost.toString(), decimal = true)
        boxv.addView(Ui.label(this, "Supplier"))
        val supplier = android.widget.AutoCompleteTextView(this).apply {
            hint = "Type or pick a saved supplier"
            setTextColor(Ui.INK)
            textSize = 15f
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            background = Ui.rounded(Ui.WHITE, 8f, this@StockActivity, 1, Ui.LINE)
            setAdapter(android.widget.ArrayAdapter(this@StockActivity,
                android.R.layout.simple_dropdown_item_1line, db.suppliers().map { it.name }))
            threshold = 1
        }
        boxv.addView(supplier)
        val supplierGstin = Ui.field(this, boxv, "Supplier GSTIN (for input credit)", "")
        supplier.setOnItemClickListener { _, _, _, _ ->
            val s = db.supplierByName(supplier.text.toString())
            if (s != null) {
                supplierGstin.setText(s.gstin)
                if (s.name.isNotBlank()) supplier.setText(s.name)
            }
        }
        val billNo = Ui.field(this, boxv, "Supplier bill number", "")
        AlertDialog.Builder(this).setTitle(item.fullName()).setView(boxv)
            .setPositiveButton("Add to stock") { _, _ ->
                val q = Ui.num(qty.text.toString())
                val c = Ui.num(cost.text.toString())
                if (q <= 0) { Ui.toast(this, "Quantity must be more than zero"); return@setPositiveButton }
                val supName = supplier.text.toString().trim()
                val supGst = supplierGstin.text.toString().trim().uppercase()
                if (supName.isNotEmpty()) db.saveSupplier(Supplier(name = supName, gstin = supGst))
                db.savePurchase(supName, billNo.text.toString().trim(),
                    listOf(item to (q to c)), supGst)
                Ui.toast(this, "Stock updated")
                render()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun adjustDialog(item: Item) {
        val reasons = listOf("Broken / damaged", "Expired", "Lost or stolen", "Counting mistake", "Returned to supplier", "Sample / personal use", "Other")
        val boxv = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        boxv.addView(Ui.tv(this, "The app shows " + Money.qty(item.stock) + " " + item.unit + ". Use this only when the shelf is different.", 12f, Ui.MUTED))
        boxv.addView(Ui.label(this, "Why is the stock changing?"))
        val sp = Ui.spinner(this, reasons)
        boxv.addView(sp)
        val qty = Ui.field(this, boxv, "How much? (use \u2212 to reduce, e.g. -2)", "0", decimal = true)
        val note = Ui.field(this, boxv, "Anything to add? (optional)", "")
        AlertDialog.Builder(this).setTitle(item.fullName()).setView(boxv)
            .setPositiveButton("Apply") { _, _ ->
                val q = Ui.num(qty.text.toString())
                if (q == 0.0) { Ui.toast(this, "Enter a quantity"); return@setPositiveButton }
                val reason = reasons[sp.selectedItemPosition] + (if (note.text.toString().isNotBlank()) " \u2014 " + note.text.toString().trim() else "")
                db.adjustStock(item.id, q, "ADJUST", Session.user, reason)
                Ui.toast(this, "Stock adjusted")
                render()
            }.setNegativeButton("Cancel", null).show()
    }
}
