package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.LinearLayout
import com.shopbill.erp.util.Money

class ItemsActivity : BaseActivity() {

    private lateinit var listBox: LinearLayout
    private lateinit var search: EditText
    private var catId = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Items", back = true) { root ->
            val add = Ui.btn(this, "+ Add item", true)
            add.setOnClickListener { startActivity(Intent(this, ItemEditActivity::class.java)) }
            root.addView(add, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 10f))

            search = Ui.et(this, "Search name or barcode")
            search.addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { render() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            root.addView(search)
            root.addView(Ui.gap(this, 8f))

            val cats = db.categories()
            if (cats.isNotEmpty()) {
                val names = ArrayList<String>()
                names.add("All categories")
                cats.forEach { names.add(it.name) }
                val sp = Ui.spinner(this, names)
                sp.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                        catId = if (pos == 0) 0L else cats[pos - 1].id
                        render()
                    }
                    override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
                }
                root.addView(sp)
                root.addView(Ui.gap(this, 8f))
            }

            listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(listBox)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::listBox.isInitialized) render() }

    private fun render() {
        val brand = Session.brand
        listBox.removeAllViews()
        val items = db.items(search.text.toString(), catId).filter { item ->
            Session.can("anyBrand") || item.brand.isBlank() && Session.can("unbranded") ||
                (Session.brand.isNotBlank() && Session.brand.equals(item.brand, true))
        }
        if (items.isEmpty()) {
            listBox.addView(Ui.tv(this, "No items yet. Tap '+ Add item'.", 13f, Ui.MUTED))
            return
        }
        for (item in items) {
            val c = Ui.card(this)
            c.addView(Ui.tv(this, item.fullName(), 15f, Ui.INK, true))
            c.addView(Ui.tv(this, "\u20B9" + Money.fmt(item.rate) + " / " + item.unit + "   ·   Stock " + Money.qty(item.stock) + " " + item.unit, 12f, Ui.MUTED))
            if (item.barcode.isNotBlank()) c.addView(Ui.tv(this, "Barcode " + item.barcode, 11f, Ui.MUTED))
            c.setOnClickListener {
                startActivity(Intent(this, ItemEditActivity::class.java).putExtra("id", item.id))
            }
            c.setOnLongClickListener {
                if (!Session.isOwner()) {
                    Ui.toast(this, "Only the owner can delete items")
                } else {
                    confirm("Delete item", "Remove ${item.fullName()} from the catalogue?") { db.deleteItem(item.id); render() }
                }
                true
            }
            listBox.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            listBox.addView(Ui.gap(this, 8f))
        }
    }
}
