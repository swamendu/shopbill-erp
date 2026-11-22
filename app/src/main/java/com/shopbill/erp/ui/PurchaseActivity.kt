package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.data.Item
import com.shopbill.erp.util.Money

/**
 * Purchase entry the way a purchase bill is actually laid out: the distributor and the
 * invoice total first, then the models and units, and the two must agree before it saves.
 */
class PurchaseActivity : BaseActivity() {

    private data class Line(val item: Item, val qty: Double, val cost: Double, val serials: List<String> = emptyList()) {
        val amount: Double get() = Money.r2(qty * cost)
    }

    private val lines = ArrayList<Line>()
    private lateinit var supplierField: android.widget.AutoCompleteTextView
    private lateinit var gstinField: android.widget.EditText
    private lateinit var billNoField: android.widget.EditText
    private lateinit var totalField: android.widget.EditText
    private lateinit var linesBox: LinearLayout
    private lateinit var summaryBox: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Purchase entry", back = true, footer = { bar ->
            val save = Ui.btn(this, "Save this purchase", true)
            save.setOnClickListener { saveAll() }
            bar.addView(save)
        }) { root ->
            root.addView(Ui.tv(this, "Step 1 \u2014 the bill you are holding", 14f, Ui.INK, true))
            root.addView(Ui.gap(this, 6f))

            root.addView(Ui.label(this, "Distributor"))
            supplierField = android.widget.AutoCompleteTextView(this).apply {
                hint = "Type or pick a saved supplier"
                setTextColor(Ui.INK); textSize = 15f
                setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
                background = Ui.rounded(Ui.WHITE, 8f, this@PurchaseActivity, 1, Ui.LINE)
                setAdapter(android.widget.ArrayAdapter(this@PurchaseActivity,
                    android.R.layout.simple_dropdown_item_1line, db.suppliers().map { it.name }))
                threshold = 1
            }
            root.addView(supplierField)
            gstinField = Ui.field(this, root, "Distributor GSTIN (for input credit)", "")
            supplierField.setOnItemClickListener { _, _, _, _ ->
                val s = db.supplierByName(supplierField.text.toString())
                if (s != null) gstinField.setText(s.gstin)
            }
            billNoField = Ui.field(this, root, "Distributor's bill number", "")
            totalField = Ui.field(this, root, "Total amount on the bill", "", decimal = true)
            totalField.setOnFocusChangeListener { _, _ -> renderSummary() }
            totalField.addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) = renderSummary()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })

            root.addView(Ui.gap(this, 14f))
            root.addView(Ui.tv(this, "Step 2 \u2014 what is on it", 14f, Ui.INK, true))
            root.addView(Ui.tv(this, "Model, units, and what one unit cost. The amount works itself out.", 11f, Ui.MUTED))
            root.addView(Ui.gap(this, 6f))

            val add = Ui.btn(this, "+ Add a model", false)
            add.setOnClickListener { pickItem() }
            root.addView(add, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 8f))

            linesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(linesBox)

            root.addView(Ui.gap(this, 12f))
            root.addView(Ui.tv(this, "Step 3 \u2014 does it agree?", 14f, Ui.INK, true))
            summaryBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(summaryBox)
            renderLines()
        }
    }

    private fun pickItem() {
        val items = db.items("", 0, false, 400)
        if (items.isEmpty()) { Ui.toast(this, "Add an item first, in Items"); return }
        val names = items.map { it.fullName() }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Which model arrived?")
            .setItems(names) { _, i -> askLine(items[i]) }
            .setNegativeButton("Cancel", null).show()
    }

    private var scannedSerials = ArrayList<String>()

    private fun askSerials(item: Item, qty: Int) {
        scannedSerials = ArrayList()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        box.addView(Ui.tv(this, "Scan or type the " + qty + " IMEIs that came in this delivery.", 12f, Ui.MUTED))
        val counter = Ui.tv(this, "0 of " + qty + " scanned", 13f, Ui.BRAND, true)
        box.addView(counter)
        val scan = Ui.btn(this, "Scan an IMEI", true)
        box.addView(scan)
        val manual = Ui.field(this, box, "Or type one IMEI and press Add", "")
        val add = Ui.btn(this, "+ Add this IMEI", false)
        box.addView(add)
        val listView = Ui.tv(this, "", 11f, Ui.MUTED)
        box.addView(listView)
        val refresh = {
            counter.text = scannedSerials.size.toString() + " of " + qty + " scanned"
            listView.text = scannedSerials.joinToString("\n")
        }
        add.setOnClickListener {
            val v = manual.text.toString().trim()
            if (v.isNotBlank() && !scannedSerials.contains(v)) { scannedSerials.add(v); manual.setText(""); refresh() }
        }
        scan.setOnClickListener {
            val integ = com.google.zxing.integration.android.IntentIntegrator(this)
            integ.setPrompt("Scan the IMEI")
            integ.initiateScan()
        }
        scanLauncher = { code ->
            if (code.isNotBlank() && !scannedSerials.contains(code)) { scannedSerials.add(code); refresh() }
        }
        android.app.AlertDialog.Builder(this).setTitle(item.fullName()).setView(box)
            .setPositiveButton("Done") { _, _ -> }
            .setNegativeButton("Cancel", null).show()
    }

    private var scanLauncher: ((String) -> Unit)? = null

    /** A brand has one distributor; pick him without being asked. */
    private fun fillSupplierFor(item: Item) {
        if (supplierField.text.toString().isNotBlank()) return
        val sup = db.supplierForBrand(item.brand) ?: return
        supplierField.setText(sup.name)
        if (sup.gstin.isNotBlank()) gstinField.setText(sup.gstin)
        Ui.toast(this, sup.name + " fills in for " + item.brand)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val r = com.google.zxing.integration.android.IntentIntegrator.parseActivityResult(resultCode, data)
        val code = r?.contents?.trim()
        if (!code.isNullOrBlank()) scanLauncher?.invoke(code)
    }

    private fun askLine(item: Item) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        box.addView(Ui.tv(this, item.fullName(), 14f, Ui.INK, true))
        box.addView(Ui.tv(this, "Book stock now: " + Money.qty(item.stock) + " " + item.unit, 11f, Ui.MUTED))
        val qty = Ui.field(this, box, "Units on the bill (" + item.unit + ")", "1", decimal = true)
        val cost = Ui.field(this, box, "Cost per " + item.unit, if (item.cost > 0) item.cost.toString() else "", decimal = true)
        val amount = Ui.tv(this, "", 13f, Ui.BRAND, true)
        box.addView(amount)
        val recompute = {
            val q = Ui.num(qty.text.toString()); val c = Ui.num(cost.text.toString())
            amount.text = "Amount: \u20B9" + Money.fmt(Money.r2(q * c))
        }
        qty.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) = recompute()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        cost.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) = recompute()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        recompute()
        android.app.AlertDialog.Builder(this).setTitle("Add to the purchase").setView(box)
            .setPositiveButton("Add") { _, _ ->
                val q = Ui.num(qty.text.toString()); val c = Ui.num(cost.text.toString())
                if (q <= 0) { Ui.toast(this, "Units must be more than zero"); return@setPositiveButton }
                if (item.trackSerial && q == Math.floor(q)) {
                    askSerials(item, q.toInt())
                }
                lines.add(Line(item, q, c))
                fillSupplierFor(item)
                renderLines()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun renderLines() {
        linesBox.removeAllViews()
        if (lines.isEmpty()) {
            linesBox.addView(Ui.tv(this, "No models added yet.", 12f, Ui.MUTED))
        }
        for ((idx, l) in lines.withIndex()) {
            val c = Ui.card(this)
            c.addView(Ui.tv(this, l.item.fullName(), 13f, Ui.INK, true))
            c.addView(Ui.tv(this, Money.qty(l.qty) + " " + l.item.unit + " \u00D7 \u20B9" + Money.fmt(l.cost) +
                "  =  \u20B9" + Money.fmt(l.amount), 12f, Ui.MUTED))
            val del = Ui.btn(this, "Remove this line", false)
            del.setOnClickListener { lines.removeAt(idx); renderLines() }
            c.addView(del)
            linesBox.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            linesBox.addView(Ui.gap(this, 6f))
        }
        renderSummary()
    }

    private fun renderSummary() {
        if (!this::summaryBox.isInitialized) return
        summaryBox.removeAllViews()
        val linesTotal = Money.r2(lines.sumOf { it.amount })
        val billTotal = Ui.num(totalField.text.toString())
        val units = lines.sumOf { it.qty }
        val c = Ui.card(this)
        c.addView(Ui.kv(this, "Models", lines.size.toString()))
        c.addView(Ui.kv(this, "Total units", Money.qty(units)))
        c.addView(Ui.kv(this, "Your lines add up to", "\u20B9" + Money.fmt(linesTotal), true))
        c.addView(Ui.kv(this, "The bill says", "\u20B9" + Money.fmt(billTotal), true))
        val diff = Money.r2(linesTotal - billTotal)
        when {
            billTotal <= 0.0 -> c.addView(Ui.tv(this, "Enter the total printed on the bill to check it.", 12f, Ui.MUTED))
            Math.abs(diff) < 0.5 -> c.addView(Ui.tv(this, "They match. Ready to save.", 13f, Ui.BRAND, true))
            else -> c.addView(Ui.tv(this, "They do not match. Difference \u20B9" + Money.fmt(Math.abs(diff)) +
                (if (diff > 0) " more on your lines" else " less on your lines") +
                ". Check the units and the cost on each line.", 12f, Ui.DANGER, true))
        }
        summaryBox.addView(c)
    }

    private fun saveAll() {
        val supplier = supplierField.text.toString().trim()
        val billNo = billNoField.text.toString().trim()
        val gstin = gstinField.text.toString().trim().uppercase()
        val billTotal = Ui.num(totalField.text.toString())
        if (supplier.isBlank()) { Ui.toast(this, "Enter the distributor"); return }
        if (billNo.isBlank()) { Ui.toast(this, "Enter the bill number"); return }
        if (lines.isEmpty()) { Ui.toast(this, "Add at least one model"); return }
        if (billTotal <= 0.0) { Ui.toast(this, "Enter the total printed on the bill"); return }
        val linesTotal = Money.r2(lines.sumOf { it.amount })
        if (Math.abs(linesTotal - billTotal) >= 0.5) {
            Ui.toast(this, "The lines add up to \u20B9" + Money.fmt(linesTotal) + " but the bill says \u20B9" +
                Money.fmt(billTotal) + ". They must match before this can be saved.")
            return
        }
        db.saveSupplier(com.shopbill.erp.data.Supplier(name = supplier, gstin = gstin))
        db.savePurchase(supplier, billNo, lines.map { it.item to (it.qty to it.cost) }, gstin,
            System.currentTimeMillis(), billTotal)
        // IMEIs belong to the distributor's invoice, so they are stored against these units
        for (l in lines) for (sn in l.serials) db.addSerial(l.item.id, sn)
        Ui.toast(this, "Purchase saved \u2014 stock updated")
        finish()
    }
}
