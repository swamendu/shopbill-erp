package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import com.google.zxing.integration.android.IntentIntegrator
import com.shopbill.erp.data.Item
import com.shopbill.erp.data.Pack
import com.shopbill.erp.data.Variant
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
            // a retired slab on an existing item stays selectable, so opening the item
            // and pressing Save cannot quietly move it to zero
            val rates = (Catalog.TAX_RATES + listOf(taxRate)).distinct().sorted()
            val taxes = rates.map { if (it == 0.0) "0% (exempt)" else "${it.toInt()}%" }
            val spTax = Ui.spinner(this, taxes, "${taxRate.toInt()}%")

            // P1S17: the dated rate table is consulted and the answer is shown. It does
            // not overwrite the stored rate: a shop's past bills were made at the rate
            // they were made at, and changing a price is a decision, not a refresh.
            // Declared before the spinner listener, because the listener calls it.
            val rateHint = Ui.tv(this, "", 11f, Ui.MUTED)
            val refreshRateHint = {
                val hsn = fHsn.text.toString().trim()
                val stored = taxRate.toInt()
                val table = try { db.rateFor(hsn, (item.rate * 100).toLong()) / 100 } catch (e: Exception) { -1 }
                rateHint.text = when {
                    hsn.isBlank() -> "No HSN on this item, so the rate table cannot pick a rate for it."
                    table < 0 -> ""
                    table == stored -> "The rate table agrees: " + stored + "% for this HSN."
                    else -> "The rate table says " + table + "% for this HSN; this item is set to " + stored + "%."
                }
                rateHint.setTextColor(if (table >= 0 && table != stored && hsn.isNotBlank()) Ui.DANGER else Ui.MUTED)
            }
            spTax.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id2: Long) { taxRate = rates[pos]; refreshRateHint() }
                override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
            }
            root.addView(spTax)
            root.addView(rateHint)
            refreshRateHint()
            fHsn.addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) { refreshRateHint() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })

            fRate = Ui.field(this, root, "Selling rate (per unit)", Money.rupees(item.rate).toString(), decimal = true)
            fMrp = Ui.field(this, root, "MRP", Money.rupees(item.mrp).toString(), decimal = true)
            fCost = Ui.field(this, root, "Approximate cost (optional \u2014 the distributor's invoice sets the real cost)",
                if (item.cost > 0L) Money.rupees(item.cost).toString() else "", decimal = true)
            fMop = Ui.field(this, root, "MOP \u2014 the price the company wants you to sell at", if (item.mop > 0L) Money.fmt(item.mop) else "", decimal = true)
            fLanding = Ui.field(this, root, "Landing price \u2014 what the stock actually cost you", if (item.landing > 0L) Money.fmt(item.landing) else "", decimal = true)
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
            root.addView(Ui.tv(this, "Stock is not set here. It comes in when you record the distributor's invoice in Stock \u2192 Purchase entry, so the goods are always tied to who supplied them.", 11f, Ui.MUTED))
            fLow = Ui.field(this, root, "Low stock alert at", item.lowStock.toString(), decimal = true)

            val cbFav = CheckBox(this).apply {
                text = "Mark as favourite (shown first while billing)"
                isChecked = favourite
                setOnCheckedChangeListener { _, v -> favourite = v }
            }
            root.addView(cbFav)
            root.addView(Ui.gap(this, 14f))

            // P1S11: packs live in their own table, so an item can be bought in bags and
            // sold in kilos without pretending the two are the same row
            if (item.id > 0) {
                root.addView(Ui.label(this, "Packs \u2014 buy or sell in bigger units"))
                val packsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                root.addView(packsBox)
                fun renderPacks() {
                    packsBox.removeAllViews()
                    val list = db.packs(item.id)
                    if (list.isEmpty()) {
                        packsBox.addView(Ui.tv(this, "No packs yet. For example: 1 bag = 50 kg, 1 dozen = 12 pcs.", 11f, Ui.MUTED))
                    }
                    for (pk in list) {
                        packsBox.addView(Ui.tv(this,
                            pk.name + "  =  " + Money.qty(pk.factor) + " " + pk.unit +
                                (if (pk.rate > 0) "  \u00b7  \u20B9" + Money.fmt(pk.rate) else ""),
                            12f, Ui.INK))
                    }
                }
                val addPackBtn = Ui.btn(this, "Add a pack", false)
                addPackBtn.setOnClickListener {
                    val box = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(18f), dp(6f), dp(18f), 0)
                    }
                    val pName = Ui.field(this, box, "Pack name (Bag 50 kg, Dozen)", "")
                    val pFactor = Ui.field(this, box, "How many " + item.unit + " in one pack", "1", decimal = true)
                    val pRate = Ui.field(this, box, "Rate for the whole pack (optional)", "", decimal = true)
                    androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Add a pack").setView(box)
                        .setPositiveButton("Add") { _, _ ->
                            val n = pName.text.toString().trim()
                            val f = Ui.num(pFactor.text.toString())
                            if (n.isEmpty() || f <= 0.0) {
                                Ui.toast(this, "A pack needs a name and a size")
                                return@setPositiveButton
                            }
                            db.addPack(Pack(itemId = item.id, name = n, unit = item.unit,
                                factor = f, rate = Money.p(pRate.text.toString())))
                            renderPacks()
                        }.setNegativeButton("Cancel", null).show()
                }
                root.addView(addPackBtn)
                root.addView(Ui.gap(this, 10f))
                renderPacks()
            }

            // P1S12: one size and colour per row, so a shirt is five sizes by four
            // colours without becoming twenty items in the list
            if (item.id > 0) {
                root.addView(Ui.label(this, "Sizes and colours"))
                val varBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                root.addView(varBox)
                fun renderVariants() {
                    varBox.removeAllViews()
                    val list = db.variants(item.id)
                    if (list.isEmpty()) {
                        varBox.addView(Ui.tv(this, "No sizes yet. Add S, M, L in Navy, White.", 11f, Ui.MUTED))
                    }
                    for (v in list) {
                        varBox.addView(Ui.tv(this,
                            (if (v.size.isBlank()) "-" else v.size) + " / " +
                                (if (v.colour.isBlank()) "-" else v.colour) +
                                (if (v.rate > 0) "  \u00b7  \u20B9" + Money.fmt(v.rate) else "") +
                                (if (v.stock != 0.0) "  \u00b7  " + Money.qty(v.stock) + " in stock" else ""),
                            12f, Ui.INK))
                    }
                }
                val addVarBtn = Ui.btn(this, "Add a size / colour", false)
                addVarBtn.setOnClickListener {
                    val box = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(18f), dp(6f), dp(18f), 0)
                    }
                    val vSize = Ui.field(this, box, "Size (S, M, L, XL, UK-8)", "")
                    val vColour = Ui.field(this, box, "Colour (Navy, White)", "")
                    val vBarcode = Ui.field(this, box, "Barcode for this piece (optional)", "")
                    val vRate = Ui.field(this, box, "Rate for this size (optional)", "", decimal = true)
                    androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Add a size / colour").setView(box)
                        .setPositiveButton("Add") { _, _ ->
                            val sz = vSize.text.toString().trim()
                            val co = vColour.text.toString().trim()
                            if (sz.isEmpty() && co.isEmpty()) {
                                Ui.toast(this, "A size or a colour is needed")
                                return@setPositiveButton
                            }
                            db.addVariant(Variant(itemId = item.id, size = sz, colour = co,
                                barcode = vBarcode.text.toString().trim(),
                                rate = Money.p(vRate.text.toString())))
                            renderVariants()
                        }.setNegativeButton("Cancel", null).show()
                }
                root.addView(addVarBtn)
                root.addView(Ui.gap(this, 10f))
                renderVariants()
            }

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
                item.rate = Money.p(fRate.text.toString())
                item.mrp = Money.p(fMrp.text.toString())
                item.cost = Money.p(fCost.text.toString())
                item.mop = Money.p(fMop.text.toString())
                item.landing = Money.p(fLanding.text.toString())
                // stock is never edited here; it arrives through a purchase
                item.lowStock = Ui.num(fLow.text.toString())
                item.trackSerial = trackSerial
                item.favourite = favourite
                item.itemType = itemType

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
