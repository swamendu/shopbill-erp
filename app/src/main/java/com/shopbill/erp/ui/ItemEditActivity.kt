package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import com.google.zxing.integration.android.IntentIntegrator
import com.shopbill.erp.data.Item
import com.shopbill.erp.util.Catalog
import com.shopbill.erp.util.Money

class ItemEditActivity : BaseActivity() {

    private var item = Item()
    private lateinit var fName: EditText
    private lateinit var fBrand: EditText
    private lateinit var fVariant: EditText
    private lateinit var fHsn: EditText
    private lateinit var fBarcode: EditText
    private lateinit var fRate: EditText
    private lateinit var fMrp: EditText
    private lateinit var fCost: EditText
    private lateinit var fMop: EditText
    private lateinit var fLanding: EditText
    private lateinit var fStock: EditText
    private lateinit var fLow: EditText
    private var unit = "pcs"
    private var taxRate = 18.0
    private var catId = 0L
    private var trackSerial = false
    private var favourite = false
    private var itemType = "RESALE"
    private lateinit var fSerials: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra("id", 0)
        if (id > 0) db.item(id)?.let { item = it }
        unit = item.unit; taxRate = item.taxRate; catId = item.categoryId; trackSerial = item.trackSerial
        if (id == 0L && profile.businessType.contains("Mobile", true)) trackSerial = true
        favourite = item.favourite
        itemType = item.itemType

        screen(if (id > 0) "Edit item" else "New item", back = true) { root ->
            fName = Ui.field(this, root, "Item name *", item.name)
            fBrand = Ui.field(this, root, "Brand", item.brand)
            fVariant = Ui.field(this, root, "Variant / size / pack", item.variant)

            root.addView(Ui.label(this, "Category"))
            val cats = db.categories()
            val names = ArrayList<String>()
            names.add("Uncategorised")
            cats.forEach { names.add(it.name) }
            val spCat = Ui.spinner(this, names, cats.firstOrNull { it.id == catId }?.name ?: "Uncategorised")
            spCat.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id2: Long) { catId = if (pos == 0) 0L else cats[pos - 1].id }
                override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
            }
            root.addView(spCat)

            fHsn = Ui.field(this, root, "HSN / SAC code", item.hsn)

            root.addView(Ui.label(this, "Barcode"))
            val br = Ui.row(this)
            fBarcode = Ui.et(this, "Barcode", item.barcode)
            br.addView(fBarcode, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val sc = Ui.btn(this, "Scan", false)
            sc.setOnClickListener {
                try { IntentIntegrator(this).setPrompt("Scan barcode").setBeepEnabled(false).initiateScan() } catch (e: Exception) { Ui.toast(this, "Camera unavailable") }
            }
            br.addView(sc, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(br)

            root.addView(Ui.label(this, "Unit of measure"))
            val units = profile.enabledUnits.split(",").filter { it.isNotBlank() }.map { Catalog.label(it) }
                .ifEmpty { Catalog.UNITS.map { it.label } }
            val spUnit = Ui.spinner(this, units, Catalog.label(unit))
            spUnit.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id2: Long) { unit = units[pos] }
                override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
            }
            root.addView(spUnit)

            root.addView(Ui.label(this, "GST rate"))
            val taxes = Catalog.TAX_RATES.map { if (it == 0.0) "0% (exempt)" else "${it.toInt()}%" }
            val spTax = Ui.spinner(this, taxes, "${taxRate.toInt()}%")
            spTax.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id2: Long) { taxRate = Catalog.TAX_RATES[pos] }
                override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
            }
            root.addView(spTax)

            fRate = Ui.field(this, root, "Selling rate (per unit)", item.rate.toString(), decimal = true)
            fMrp = Ui.field(this, root, "MRP", item.mrp.toString(), decimal = true)
            fCost = Ui.field(this, root, "Purchase cost (per unit)", item.cost.toString(), decimal = true)
            fMop = Ui.field(this, root, "MOP \u2014 the price the company wants you to sell at", if (item.mop > 0) Money.qty(item.mop) else "", decimal = true)
            fLanding = Ui.field(this, root, "Landing price \u2014 what the stock actually cost you", if (item.landing > 0) Money.qty(item.landing) else "", decimal = true)
            root.addView(Ui.tv(this, "Landing price is your floor: a salesperson may discount down to it. Below it, the bill needs the owner\u2019s PIN. Selling above MRP is refused, because that is an offence under the Legal Metrology Rules.", 11f, Ui.MUTED))
            val foodShop = listOf("chaat", "sweet", "bakery", "grocery", "kirana", "variety", "restaurant", "tea", "food")
                .any { (profile.businessType ?: "").lowercase().contains(it) }
            if (foodShop) {
            root.addView(Ui.label(this, "What kind of item is this"))
            val typeSp = Ui.spinner(this, listOf("Bought and sold as it is", "Raw material (maida, sugar, oil)", "Made in-house (samosa, mithai)"),
                when (item.itemType) { "RAW" -> "Raw material (maida, sugar, oil)"; "MADE" -> "Made in-house (samosa, mithai)"; else -> "Bought and sold as it is" })
            root.addView(typeSp)
            typeSp.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                    itemType = listOf("RESALE", "RAW", "MADE")[pos]
                }
                override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
            }
            root.addView(Ui.tv(this, "Raw material is used up through a stock count, not by selling. Made in-house items have no stock \u2014 you count the ingredients instead.", 11f, Ui.MUTED))
            }
            fStock = Ui.field(this, root, "Opening / current stock", item.stock.toString(), decimal = true)
            fLow = Ui.field(this, root, "Low stock alert at", item.lowStock.toString(), decimal = true)

            val cb = CheckBox(this).apply {
                text = "Track serial / IMEI for every unit (one unique number per piece)"
                isChecked = trackSerial
                setOnCheckedChangeListener { _, v -> trackSerial = v }
            }
            root.addView(cb)
            fSerials = Ui.field(this, root, "IMEIs / serials \u2014 one per line (10 units = 10 lines)",
                item.serials.joinToString("\n"), multiline = true)
            root.addView(Ui.tv(this, "Paste or scan every IMEI you hold of this model and colour. The number of lines sets the opening stock, and the audit checks the shelf against this list.", 11f, Ui.MUTED))
            val cbFav = CheckBox(this).apply {
                text = "Mark as favourite (shown first while billing)"
                isChecked = favourite
                setOnCheckedChangeListener { _, v -> favourite = v }
            }
            root.addView(cbFav)
            root.addView(Ui.gap(this, 14f))

            val save = Ui.btn(this, "Save item", true)
            save.setOnClickListener {
                val name = fName.text.toString().trim()
                if (name.isEmpty()) { Ui.toast(this, "Item name is required"); return@setOnClickListener }
                item.name = name
                item.brand = fBrand.text.toString().trim()
                item.variant = fVariant.text.toString().trim()
                item.categoryId = catId
                item.hsn = fHsn.text.toString().trim()
                item.barcode = fBarcode.text.toString().trim()
                item.unit = unit
                item.taxRate = taxRate
                item.rate = Ui.num(fRate.text.toString())
                item.mrp = Ui.num(fMrp.text.toString())
                item.cost = Ui.num(fCost.text.toString())
                item.mop = Ui.num(fMop.text.toString())
                item.landing = Ui.num(fLanding.text.toString())
                item.stock = Ui.num(fStock.text.toString())
                item.lowStock = Ui.num(fLow.text.toString())
                item.trackSerial = trackSerial
                item.favourite = favourite
                item.itemType = itemType
                val lines = fSerials.text.toString().split("\n").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                item.serials = lines
                val newId = db.saveItem(item)
                db.audit(if (id > 0) "Item changed" else "Item added",
                    item.fullName() + " at \u20B9" + com.shopbill.erp.util.Money.fmt(item.rate))
                Ui.toast(this, "Saved")
                finish()
            }
            root.addView(save, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val res = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (res?.contents != null) { fBarcode.setText(res.contents); return }
        super.onActivityResult(requestCode, resultCode, data)
    }
}
