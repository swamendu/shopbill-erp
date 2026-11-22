package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.data.Supplier

class SuppliersActivity : BaseActivity() {

    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Suppliers", back = true) { root ->
            val add = Ui.btn(this, "Add a supplier", true)
            add.setOnClickListener { editDialog(null) }
            root.addView(add, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.tv(this, "Save a supplier once and the GSTIN fills itself in the next time you record a purchase from them.", 11f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() {
        super.onResume()
        if (this::box.isInitialized) render()
    }

    private fun render() {
        box.removeAllViews()
        val list = db.suppliers()
        if (list.isEmpty()) {
            box.addView(Ui.tv(this, "No suppliers saved yet.", 12f, Ui.MUTED))
            return
        }
        for (s in list) {
            val card = Ui.card(this)
            card.addView(Ui.tv(this, s.name, 14f, Ui.INK, true))
            if (s.brand.isNotBlank()) card.addView(Ui.tv(this, "Distributes " + s.brand, 12f, Ui.BRAND, true))
            if (s.gstin.isNotBlank()) card.addView(Ui.tv(this, "GSTIN " + s.gstin, 12f, Ui.MUTED))
            if (s.phone.isNotBlank()) card.addView(Ui.tv(this, s.phone, 12f, Ui.MUTED))
            card.setOnClickListener { editDialog(s) }
            card.setOnLongClickListener {
                if (!Session.isOwner()) Ui.toast(this, "Only the owner can delete a supplier")
                else confirm("Delete supplier", "Remove " + s.name + " from the list? Past purchases stay as they are.") {
                    db.deleteSupplier(s.id); render()
                }
                true
            }
            box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 8f))
        }
    }

    private fun editDialog(existing: Supplier?) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val name = Ui.field(this, v, "Supplier name", existing?.name ?: "")
        val brand = Ui.field(this, v, "Brand they distribute (e.g. SAMSUNG)", existing?.brand ?: "")
        val gstin = Ui.field(this, v, "GSTIN", existing?.gstin ?: "")
        val phone = Ui.field(this, v, "Phone", existing?.phone ?: "", numeric = true)
        val address = Ui.field(this, v, "Address", existing?.address ?: "", multiline = true)
        v.addView(Ui.tv(this, "Saving the brand means this distributor is picked automatically when a " +
            "purchase of that brand is entered.", 11f, Ui.MUTED))
        AlertDialog.Builder(this).setTitle(if (existing == null) "New supplier" else "Edit supplier").setView(v)
            .setPositiveButton("Save") { _, _ ->
                val n = name.text.toString().trim()
                if (n.isEmpty()) { Ui.toast(this, "Give the supplier a name"); return@setPositiveButton }
                db.saveSupplier(Supplier(
                    name = n,
                    gstin = gstin.text.toString().trim().uppercase(),
                    phone = phone.text.toString().trim(),
                    address = address.text.toString().trim(),
                    brand = brand.text.toString().trim().uppercase()
                ))
                render()
            }.setNegativeButton("Cancel", null).show()
    }
}
