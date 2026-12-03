package com.shopbill.erp.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import com.google.zxing.integration.android.IntentIntegrator
import com.shopbill.erp.data.CartLine
import com.shopbill.erp.data.Invoice
import com.shopbill.erp.data.InvoiceLine
import com.shopbill.erp.data.Customer
import com.shopbill.erp.data.Item
import com.shopbill.erp.pdf.InvoicePdf
import com.shopbill.erp.pdf.PdfUtil
import com.shopbill.erp.pdf.ThermalPdf
import com.shopbill.erp.util.Catalog
import com.shopbill.erp.util.Money
import com.shopbill.erp.util.Sec
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class BillingActivity : BaseActivity() {

    private val cart = ArrayList<CartLine>()
    private lateinit var search: EditText
    private lateinit var suggestions: LinearLayout
    private lateinit var cartBox: LinearLayout
    private lateinit var totalsBox: LinearLayout
    private lateinit var custName: EditText
    private lateinit var custPhone: EditText
    private lateinit var custGstin: EditText
    private lateinit var custAddress: EditText
    private var custPhotoPath = ""
    private var custId = 0L
    private var pendingPhotoUri: Uri? = null
    private var photoView: android.widget.ImageView? = null
    private var custHint: TextView? = null
    private var finCompany = ""
    private var finRef = ""
    private var finDown = 0.0
    private var finDownMode = "Cash"
    private var finEmi = 0.0
    private var finMonths = 0
    private var finStart = 0L
    private var splitCash = 0.0
    private var splitUpi = 0.0
    private var splitUpiRef = ""
    private var splitCard = 0.0
    private var splitCredit = 0.0
    private var splitFinance = 0.0
    private var paymentMode = "Cash"
    private var upiRef = ""
    private var upiRefField: EditText? = null
    private lateinit var custBox: LinearLayout
    private lateinit var remainView: TextView
    private lateinit var footerTotal: TextView
    private lateinit var fCash: EditText
    private lateinit var fUpi: EditText
    private lateinit var fCard: EditText
    private lateinit var fCredit: EditText
    private lateinit var fFinance: EditText
    private lateinit var upgradeCodeField: EditText
    private var express = false
    private lateinit var expressBox: android.widget.CheckBox
    private lateinit var cashBoxChoice: android.widget.Spinner
    private var customerOpen = false
    private var saleHead = "GOODS"
    private var headRow: LinearLayout? = null
    private lateinit var custGstWarn: TextView
    private var p: com.shopbill.erp.data.ShopProfile? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        p = db.profile()
        // a granted loan moves this person to the host outlet for the day
        val loan = db.activeLoan(Session.user)
        if (loan != null && loan[3].toLongOrNull()?.let { it > 0 } == true) {
            Session.loanOutletId = loan[3].toLong()
            Session.loanOutletName = loan[4]
            Session.loanHomeName = loan[2]
            if (Session.outletId != Session.loanOutletId) db.loadOutlet(Session.loanOutletId)
        } else {
            Session.loanOutletId = 0; Session.loanOutletName = ""; Session.loanHomeName = ""
        }
        val outlet = db.currentOutlet()
        val lastCheck = if (outlet != null) db.lastStockCheck(outlet.id) else 0L
        val overdue = lastCheck == 0L || (System.currentTimeMillis() - lastCheck) > 7L * 24 * 3600 * 1000
        val auditOk = outlet == null || db.brandAuditOk(outlet.id, Session.brand)
        // a demo must never be blocked by paperwork \u2014 the point is to try billing
        if (!auditOk && !Session.isOwner() && !Session.isManager() && !p?.demoMode!!) {
            screen("Opening stock audit needed", back = true) { root ->
                val c = Ui.card(this)
                c.addView(Ui.tv(this, "Billing " + (if (Session.brand.isNotBlank()) Session.brand else "this outlet") + " is paused until the stock audit is done", 14f, Ui.INK, true))
                c.addView(Ui.tv(this, "Scan every IMEI on the shelf. If anything is missing, a manager countersigns and it is recorded against the outlet, not against you.", 12f, Ui.MUTED))
                root.addView(c)
                root.addView(Ui.gap(this, 10f))
                val go = Ui.btn(this, "Start the stock audit", true)
                go.setOnClickListener { startActivity(android.content.Intent(this, StockCheckActivity::class.java)) }
                root.addView(go, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            return
        }
        if (overdue && !Session.isOwner() && p?.demoMode != true) {
            screen("Opening stock check needed", back = true) { root ->
                val c = Ui.card(this)
                c.addView(Ui.tv(this, "Billing is paused until the opening stock is counted", 14f, Ui.INK, true))
                c.addView(Ui.tv(this, if (lastCheck == 0L)
                    "This outlet has never been counted."
                else "The last count was more than 7 days ago.", 12f, Ui.MUTED))
                c.addView(Ui.tv(this, "Counting first is what lets the owner see exactly which day something went missing, instead of discovering it at month end.", 11f, Ui.MUTED))
                root.addView(c)
                root.addView(Ui.gap(this, 10f))
                val go = Ui.btn(this, "Start the opening stock check", true)
                go.setOnClickListener {
                    startActivity(android.content.Intent(this, StockCheckActivity::class.java))
                }
                root.addView(go, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            return
        }
        screen("New bill", back = true, footer = { bar ->
            footerTotal = Ui.tv(this, "\u20B9" + Money.fmt(0.0), 18f, Ui.INK, true)
            val r = Ui.row(this)
            r.addView(footerTotal, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            bar.addView(r)
            bar.addView(Ui.gap(this, 6f))
            val save = Ui.btn(this, "Save & print invoice", true)
            save.setOnClickListener { saveInvoice() }
            bar.addView(save, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }) { root ->

            // ---------------- 1. customer ----------------
            val custHead = Ui.btn(this, "Customer details (optional)", false)
            custHead.setOnClickListener { customerOpen = !customerOpen; renderCustomer() }
            root.addView(custHead)
            custBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            custPhone = Ui.field(this, custBox, "Mobile number", "", numeric = true)
            custPhone.addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(e: Editable?) { lookupCustomer(e?.toString() ?: "") }
                override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}
                override fun onTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}
            })
            custHint = Ui.tv(this, "", 11f, Ui.BRAND)
            custBox.addView(custHint)
            custName = Ui.field(this, custBox, "Customer name", "")
            custAddress = Ui.field(this, custBox, "Address", "", multiline = true)
            custGstin = Ui.field(this, custBox, "Customer GSTIN", "")
            custGstWarn = Ui.tv(this, "", 11f, Ui.DANGER)
            custGstWarn.visibility = android.view.View.GONE
            custBox.addView(custGstWarn)
            custGstin.addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(e: Editable?) { updateGstWarn() }
                override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}
                override fun onTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}
            })
            val photoRow = Ui.row(this)
            photoView = android.widget.ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(64f), dp(64f))
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            }
            photoRow.addView(photoView)
            val capBtn = Ui.btn(this, "Take photo", false)
            capBtn.setOnClickListener { capturePhoto() }
            photoRow.addView(capBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (p?.useKycPhoto == true) custBox.addView(photoRow)
            custBox.visibility = android.view.View.GONE
            root.addView(custBox)
            root.addView(Ui.gap(this, 14f))

            if (isFoodShop()) {
                root.addView(Ui.tv(this, "This sale is", 13f, Ui.INK, true))
                root.addView(Ui.gap(this, 4f))
                headRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                root.addView(headRow)
                root.addView(Ui.gap(this, 12f))
                renderHead()
            }

            // ---------------- 2. items ----------------
            root.addView(Ui.tv(this, "Items", 14f, Ui.INK, true))
            root.addView(Ui.gap(this, 6f))
            val sr = Ui.row(this)
            search = Ui.et(this, "Search item or scan barcode")
            search.addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { renderSuggestions() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            sr.addView(search, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val scan = Ui.btn(this, "Scan", false)
            scan.setOnClickListener { startScan() }
            sr.addView(scan, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(sr)
            val manual = Ui.btn(this, "Type an item (manual entry)", false)
            manual.setOnClickListener { manualItemDialog() }
            root.addView(manual, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 8f))

            suggestions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(suggestions)

            val favs = db.favourites(6)
            val recents = db.recentItems(8).filter { r -> favs.none { it.id == r.id } }
            if (favs.isNotEmpty() || recents.isNotEmpty()) {
                root.addView(Ui.tv(this, "Quick pick", 12f, Ui.MUTED, true))
                root.addView(Ui.gap(this, 4f))
                fun quickRow(entry: Item) {
                    val qc = Ui.card(this)
                    val qr = Ui.row(this)
                    qr.addView(Ui.tv(this, (if (entry.favourite) "\u2605 " else "") + entry.fullName(), 13f, Ui.INK, true),
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    qr.addView(Ui.tv(this, "\u20B9" + Money.fmt(entry.rate), 12f, Ui.MUTED))
                    qc.addView(qr)
                    qc.setOnClickListener { addToCart(entry) }
                    root.addView(qc, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    root.addView(Ui.gap(this, 6f))
                }
                favs.forEach { quickRow(it) }
                recents.forEach { quickRow(it) }
            }

            cartBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(cartBox)
            root.addView(Ui.gap(this, 10f))

            // ---------------- 3. totals ----------------
            totalsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(totalsBox)
            root.addView(Ui.gap(this, 14f))

            cashBoxChoice = Ui.spinner(this, listOf(
                "Cash kept in the shop cash box",
                "Cash withheld by me (with me)",
                "Cash handed to the manager"), "Cash kept in the shop cash box")
            root.addView(Ui.tv(this, "Where is the cash going?", 12f, Ui.MUTED))
            root.addView(cashBoxChoice)
            root.addView(Ui.gap(this, 10f))
            expressBox = Ui.check(this, "Express bill \u2014 details to be completed later", false) { v -> express = v }
            root.addView(expressBox)
            root.addView(Ui.tv(this, "For a packed counter: bill now with just the name and phone, finish the address, GSTIN and finance details later. The invoice is complete and valid either way.", 11f, Ui.MUTED))
            root.addView(Ui.gap(this, 12f))

            // ---------------- 4. payment ----------------
            root.addView(Ui.tv(this, "Payment", 14f, Ui.INK, true))
            root.addView(Ui.gap(this, 6f))
            val payCard = Ui.card(this)
            payCard.addView(Ui.tv(this, "Type what the customer actually paid. The parts must add up to the bill total.", 11f, Ui.MUTED))
            fCash = tenderField(payCard, "Cash")
            fUpi = tenderField(payCard, "UPI")
            upiRefField = Ui.field(this, payCard, "UPI reference (optional)", "")
            fCard = tenderField(payCard, "Card")
            upgradeCodeField = Ui.field(this, payCard, "Upgrade code from the company rep (if the scheme needs one)", "")
            fCredit = tenderField(payCard, "Credit (customer pays later)")
            fFinance = tenderField(payCard, "Finance (company pays later)")
            if (p?.useFinance != true) {
                val fi = payCard.indexOfChild(fFinance)
                if (fi > 0) payCard.getChildAt(fi - 1).visibility = android.view.View.GONE
                fFinance.visibility = android.view.View.GONE
            }
            remainView = Ui.tv(this, "", 13f, Ui.INK, true)
            remainView.setPadding(0, dp(10f), 0, dp(4f))
            payCard.addView(remainView)
            val finBtn = Ui.btn(this, "Finance details (company, EMI)", false)
            finBtn.setOnClickListener {
                if (Ui.num(fFinance.text.toString()) <= 0.0) {
                    Ui.toast(this, "Enter the amount the finance company will pay first"); return@setOnClickListener
                }
                financeDialog()
            }
            if (p?.useFinance == true) payCard.addView(finBtn)
            if (p?.taxMode == "GST") {
                payCard.addView(Ui.tv(this, if (p?.rateIncludesTax == true)
                    "Prices include GST \u2014 the tax is inside the rate." else "GST is added on top of the rate.", 11f, Ui.MUTED))
            }
            root.addView(payCard)
            root.addView(Ui.gap(this, 20f))

            renderCart()
            restoreDraft()
            renderCart()
        }
    }

    private fun stateName(code: String): String = when (code) {
        "01" -> "Jammu & Kashmir"; "02" -> "Himachal Pradesh"; "03" -> "Punjab"; "04" -> "Chandigarh"
        "05" -> "Uttarakhand"; "06" -> "Haryana"; "07" -> "Delhi"; "08" -> "Rajasthan"
        "09" -> "Uttar Pradesh"; "10" -> "Bihar"; "11" -> "Sikkim"; "12" -> "Arunachal Pradesh"
        "13" -> "Nagaland"; "14" -> "Manipur"; "15" -> "Mizoram"; "16" -> "Tripura"
        "17" -> "Meghalaya"; "18" -> "Assam"; "19" -> "West Bengal"; "20" -> "Jharkhand"
        "21" -> "Odisha"; "22" -> "Chhattisgarh"; "23" -> "Madhya Pradesh"; "24" -> "Gujarat"
        "26" -> "Dadra & Nagar Haveli and Daman & Diu"; "27" -> "Maharashtra"; "29" -> "Karnataka"
        "30" -> "Goa"; "31" -> "Lakshadweep"; "32" -> "Kerala"; "33" -> "Tamil Nadu"
        "34" -> "Puducherry"; "35" -> "Andaman & Nicobar"; "36" -> "Telangana"; "37" -> "Andhra Pradesh"
        "38" -> "Ladakh"; "97" -> "Other Territory"
        else -> "state " + code
    }

    private fun interStateGstin(): String {
        val pr = p ?: return ""
        if (pr.gstRegime != "COMPOSITION") return ""
        val shop = pr.gstin.trim().take(2)
        val cust = custGstin.text.toString().trim().take(2)
        if (shop.length < 2 || cust.length < 2) return ""
        return if (shop != cust) cust else ""
    }

    private fun updateGstWarn() {
        if (!this::custGstWarn.isInitialized) return
        val other = interStateGstin()
        if (other.isBlank()) {
            custGstWarn.visibility = android.view.View.GONE
        } else {
            custGstWarn.visibility = android.view.View.VISIBLE
            custGstWarn.text = "This GSTIN is from " + stateName(other) +
                ". A composition dealer cannot make inter-state supplies \u2014 check with your CA before billing."
        }
    }

    private fun isFoodShop(): Boolean {
        val t = (p?.businessType ?: "").lowercase()
        return t.contains("chaat") || t.contains("sweet") || t.contains("bakery") ||
            t.contains("restaurant") || t.contains("cafe") || t.contains("tea") || t.contains("food")
    }

    private fun renderHead() {
        val row = headRow ?: return
        row.removeAllViews()
        fun b(label: String, value: String) {
            val btn = Ui.btn(this, label, saleHead == value)
            btn.setOnClickListener { saleHead = value; renderHead() }
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(0, 0, dp(8f), 0)
            row.addView(btn, lp)
        }
        b("Dine-in / takeaway", "SERVICE")
        b("Packed goods", "GOODS")
    }

    private fun tenderField(parent: LinearLayout, label: String): EditText {
        val e = Ui.field(this, parent, label, "", decimal = true)
        e.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { updateRemaining() }
            override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}
            override fun onTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}
        })
        return e
    }

    private fun tendered(): Double =
        Ui.num(fCash.text.toString()) + Ui.num(fUpi.text.toString()) +
            Ui.num(fCard.text.toString()) + Ui.num(fCredit.text.toString()) +
            Ui.num(fFinance.text.toString())

    private fun updateRemaining() {
        if (!this::remainView.isInitialized) return
        val (t, tx, _) = totals()
        val total = Money.roundRupee(t + tx)
        val paid = Money.r2(tendered())
        val diff = Money.r2(total - paid)
        remainView.text = when {
            total <= 0.0 -> "Add items to see the balance"
            diff > 0.5 -> "\u20B9" + Money.fmt(diff) + " still unpaid"
            diff < -0.5 -> "\u20B9" + Money.fmt(-diff) + " more than the bill"
            else -> "Paid in full"
        }
        remainView.setTextColor(when {
            total <= 0.0 -> Ui.MUTED
            Math.abs(diff) <= 0.5 -> Ui.BRAND
            else -> Ui.DANGER
        })
    }

    private fun startScan() {
        try { IntentIntegrator(this).setDesiredBarcodeFormats(IntentIntegrator.ALL_CODE_TYPES).setPrompt("Scan product barcode").setBeepEnabled(false).setOrientationLocked(false).initiateScan() }
        catch (e: Exception) { Ui.toast(this, "Camera not available") }
    }

    private var imeiTarget: EditText? = null

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val res = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (res != null) {
            val code = res.contents
            val target = imeiTarget
            if (target != null) {
                imeiTarget = null
                if (!code.isNullOrBlank()) target.setText(code)
                return
            }
            if (!code.isNullOrBlank()) {
                val it = db.itemByBarcode(code)
                if (it != null) addToCart(it) else {
                    search.setText(code)
                    Ui.toast(this, "No item with barcode $code")
                }
            }
            return
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    private fun renderSuggestions() {
        suggestions.removeAllViews()
        val q = search.text.toString().trim()
        if (q.isEmpty()) return
        val list = db.items(q, limit = 8).filter { allowed(it) }
        if (list.isEmpty()) {
            suggestions.addView(Ui.tv(this, "No match. Add the item from Items.", 12f, Ui.MUTED))
            return
        }
        for (itm in list) {
            val r = Ui.card(this)
            val top = Ui.row(this)
            top.addView(Ui.tv(this, itm.fullName(), 14f, Ui.INK, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(Ui.tv(this, "\u20B9" + Money.fmt(itm.rate) + " / " + itm.unit, 13f, Ui.INK))
            r.addView(top)
            r.addView(Ui.tv(this, "Stock " + Money.qty(itm.stock) + " " + itm.unit + (if (itm.hsn.isNotBlank()) "  ·  HSN " + itm.hsn else ""), 11f, Ui.MUTED))
            r.setOnClickListener {
                addToCart(itm)
                search.setText("")
                suggestions.removeAllViews()
            }
            suggestions.addView(r, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            suggestions.addView(Ui.gap(this, 6f))
        }
    }

    /** May this person bill this item? Brand first, then unbranded items. */
    private fun allowed(item: Item): Boolean {
        if (Session.can("anyBrand")) return true
        val b = item.brand.trim()
        if (b.isBlank()) return Session.can("unbranded")
        return Session.brand.isNotBlank() && Session.brand.equals(b, true)
    }

    private fun refuse(item: Item) {
        val msg = if (item.brand.isBlank())
            "You cannot bill items with no brand. Ask the manager, or the person who handles them."
        else
            "You can only bill " + Session.brand + " items. " + item.brand + " needs the manager."
        Ui.toast(this, msg)
    }

    private fun addToCart(item: Item) {
        if (!allowed(item)) { refuse(item); return }
        val existing = cart.firstOrNull { it.item.id == item.id && !item.trackSerial }
        if (existing != null) existing.qty += 1.0
        else cart.add(CartLine(item = item, qty = 1.0, rate = item.rate))
        if (item.trackSerial) askSerial(cart.last())
        renderCart()
    }

    private fun askSerial(line: CartLine) {
        val e = EditText(this).apply { hint = "IMEI / serial number"; setText(line.serial) }
        val d = AlertDialog.Builder(this).setTitle(line.item.fullName())
            .setMessage("This item is serial tracked. Scan or type the IMEI / serial of the unit being sold.")
            .setView(e)
            .setPositiveButton("Save", null)
            .setNegativeButton("Remove item") { _, _ -> cart.remove(line); renderCart() }
            .create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val v = e.text.toString().trim()
                if (v.isEmpty()) { e.error = "IMEI / serial is required" } else { line.serial = v; d.dismiss(); renderCart() }
            }
        }
        d.show()
    }

    private fun renderCustomer() {
        if (this::custBox.isInitialized) {
            custBox.visibility = if (customerOpen) android.view.View.VISIBLE else android.view.View.GONE
        }
    }

    private fun saveDraft() {
        try {
            val arr = org.json.JSONArray()
            for (l in cart) {
                arr.put(org.json.JSONObject()
                    .put("itemId", l.item.id).put("name", l.item.name).put("brand", l.item.brand)
                    .put("variant", l.item.variant).put("hsn", l.item.hsn).put("unit", l.item.unit)
                    .put("taxRate", l.item.taxRate).put("mrp", l.item.mrp).put("mop", l.item.mop)
                    .put("landing", l.item.landing).put("listRate", l.item.rate)
                    .put("qty", l.qty).put("rate", l.rate).put("discount", l.discount)
                    .put("serial", l.serial).put("overriddenBy", l.overriddenBy))
            }
            val o = org.json.JSONObject()
            o.put("lines", arr)
            o.put("head", saleHead)
            o.put("phone", if (this::custPhone.isInitialized) custPhone.text.toString() else "")
            o.put("cname", if (this::custName.isInitialized) custName.text.toString() else "")
            o.put("caddr", if (this::custAddress.isInitialized) custAddress.text.toString() else "")
            o.put("cgst", if (this::custGstin.isInitialized) custGstin.text.toString() else "")
            o.put("cash", if (this::fCash.isInitialized) fCash.text.toString() else "")
            o.put("upi", if (this::fUpi.isInitialized) fUpi.text.toString() else "")
            o.put("card", if (this::fCard.isInitialized) fCard.text.toString() else "")
            o.put("credit", if (this::fCredit.isInitialized) fCredit.text.toString() else "")
            o.put("fin", if (this::fFinance.isInitialized) fFinance.text.toString() else "")
            db.saveDraft(o.toString())
        } catch (e: Exception) { }
    }

    private fun restoreDraft() {
        val json = db.loadDraft() ?: return
        try {
            val o = org.json.JSONObject(json)
            val arr = o.optJSONArray("lines") ?: return
            if (arr.length() == 0) return
            for (i in 0 until arr.length()) {
                val l = arr.getJSONObject(i)
                val item = Item(
                    id = l.optLong("itemId"), name = l.optString("name"), brand = l.optString("brand"),
                    variant = l.optString("variant"), hsn = l.optString("hsn"), unit = l.optString("unit"),
                    taxRate = l.optDouble("taxRate", 18.0), mrp = l.optDouble("mrp", 0.0),
                    mop = l.optDouble("mop", 0.0), landing = l.optDouble("landing", 0.0),
                    rate = l.optDouble("listRate", 0.0), active = true
                )
                cart.add(CartLine(item = item, qty = l.optDouble("qty", 1.0),
                    rate = l.optDouble("rate", 0.0), discount = l.optDouble("discount", 0.0),
                    serial = l.optString("serial"), overriddenBy = l.optString("overriddenBy")))
            }
            saleHead = o.optString("head", "GOODS")
            custPhone.setText(o.optString("phone"))
            custName.setText(o.optString("cname"))
            custAddress.setText(o.optString("caddr"))
            custGstin.setText(o.optString("cgst"))
            fCash.setText(o.optString("cash"))
            fUpi.setText(o.optString("upi"))
            fCard.setText(o.optString("card"))
            fCredit.setText(o.optString("credit"))
            fFinance.setText(o.optString("fin"))
            if (custName.text.toString().isNotBlank() || custPhone.text.toString().isNotBlank()) {
                customerOpen = true
                renderCustomer()
            }
            Ui.toast(this, "Your unfinished bill was restored")
        } catch (e: Exception) { }
    }

    private fun renderCart() {
        saveDraft()
        cartBox.removeAllViews()
        if (cart.isEmpty()) {
            cartBox.addView(Ui.tv(this, "Cart is empty. Search or scan an item.", 13f, Ui.MUTED))
        }
        for (line in cart.toList()) {
            val c = Ui.card(this)
            val top = Ui.row(this)
            top.addView(Ui.tv(this, line.item.fullName(), 14f, Ui.INK, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(Ui.tv(this, "\u20B9" + Money.fmt(line.amount()), 14f, Ui.INK, true))
            c.addView(top)
            if (line.item.id == 0L) c.addView(Ui.tv(this, "Manual entry \u2014 not from the item list, stock not changed", 11f, Ui.MUTED))
            if (line.serial.isNotBlank()) c.addView(Ui.tv(this, "IMEI " + line.serial, 11f, Ui.MUTED))
            if (line.overriddenBy.isNotBlank()) c.addView(Ui.tv(this, "Rate changed — authorised by " + line.overriddenBy, 11f, Ui.DANGER))

            val mid = Ui.row(this)
            val minus = Ui.btn(this, "-", false)
            minus.setOnClickListener { if (line.qty > 1) line.qty -= 1 else cart.remove(line); renderCart() }
            val qtyT = Ui.tv(this, Money.qty(line.qty) + " " + line.item.unit + "  ×  ₹" + Money.fmt(line.rate), 13f, Ui.INK)
            qtyT.setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
            qtyT.setOnClickListener { editLine(line) }
            val plus = Ui.btn(this, "+", false)
            plus.setOnClickListener { line.qty += 1; renderCart() }
            val rm = Ui.btn(this, "Remove", false)
            rm.setOnClickListener { cart.remove(line); renderCart() }
            mid.addView(minus, LinearLayout.LayoutParams(dp(56f), LinearLayout.LayoutParams.WRAP_CONTENT))
            mid.addView(qtyT, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            mid.addView(plus, LinearLayout.LayoutParams(dp(56f), LinearLayout.LayoutParams.WRAP_CONTENT))
            c.addView(mid)
            val rmRow = Ui.row(this)
            rmRow.addView(rm, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            c.addView(rmRow)
            cartBox.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            cartBox.addView(Ui.gap(this, 8f))
        }
        renderTotals()
    }

    private fun editLine(line: CartLine) {
        val isManual = line.item.id == 0L
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val desc = if (isManual) Ui.field(this, box, "Description", line.item.name) else null
        val hsn = if (isManual) Ui.field(this, box, "HSN / SAC (optional)", line.item.hsn) else null
        val qty = Ui.field(this, box, "Quantity (" + line.item.unit + ")", Money.qty(line.qty), decimal = true)
        val rate = Ui.field(this, box, "Selling rate", line.rate.toString(), decimal = true)
        val disc = Ui.field(this, box, "Discount (₹)", line.discount.toString(), decimal = true)
        if (isManual) box.addView(Ui.tv(this, "Manual entry: change anything you like, no PIN needed.", 11f, Ui.MUTED))
        else box.addView(Ui.tv(this, "Changing the selling rate needs a PIN and records who authorised it.", 11f, Ui.MUTED))
        AlertDialog.Builder(this).setTitle(line.item.fullName()).setView(box)
            .setPositiveButton("Save") { _, _ ->
                val newQty = Ui.num(qty.text.toString()).let { if (it <= 0) 1.0 else it }
                val newRate = Ui.num(rate.text.toString())
                val newDisc = Ui.num(disc.text.toString())
                val apply = {
                    line.qty = newQty; line.rate = newRate; line.discount = newDisc; renderCart()
                }
                if (!isManual && line.item.mrp > 0 && newRate > line.item.mrp + 0.005) {
                    Ui.toast(this, "Cannot sell above MRP \u20B9" + Money.fmt(line.item.mrp) +
                        " \u2014 that is an offence under the Legal Metrology Rules")
                    return@setPositiveButton
                }
                if (isManual) {
                    desc?.let { line.item.name = it.text.toString().trim().ifBlank { line.item.name } }
                    hsn?.let { line.item.hsn = it.text.toString().trim() }
                    line.overriddenBy = ""
                    apply()
                } else if (Math.abs(newRate - line.item.rate) > 0.005) {
                    authorizeOverride(line.item, newRate) { who ->
                        line.overriddenBy = who
                        apply()
                        Ui.toast(this, "Rate change authorised by " + who)
                    }
                } else {
                    line.overriddenBy = ""
                    apply()
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) finishPhoto()
    }

    private fun lookupCustomer(phone: String) {
        val clean = phone.trim()
        if (clean.length < 4) { custHint?.text = ""; return }
        val c = db.customerByPhone(clean)
        if (c == null) {
            custId = 0L
            custHint?.text = "New customer"
            return
        }
        custId = c.id
        custName.setText(c.name)
        custAddress.setText(c.address)
        custGstin.setText(c.gstin)
        custPhotoPath = c.photoPath
        showPhoto()
        custHint?.text = "Existing customer \u2014 details filled in"
    }

    private fun showPhoto() {
        val v = photoView ?: return
        if (custPhotoPath.isBlank() || !File(custPhotoPath).exists()) { v.setImageDrawable(null); return }
        try { v.setImageBitmap(BitmapFactory.decodeFile(custPhotoPath)) } catch (e: Exception) { }
    }

    private fun capturePhoto() {
        try {
            val dir = File(filesDir, "customers").apply { mkdirs() }
            val f = File(dir, "cap_" + System.currentTimeMillis() + ".jpg")
            val uri = androidx.core.content.FileProvider.getUriForFile(this, packageName + ".files", f)
            pendingPhotoUri = uri
            takePicture.launch(uri)
        } catch (e: Exception) {
            Ui.toast(this, "Camera not available: " + (e.message ?: ""))
        }
    }

    private fun finishPhoto() {
        try {
            val uri = pendingPhotoUri ?: return
            var bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return
            try {
                val o = contentResolver.openInputStream(uri)?.use {
                    android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL)
                } ?: android.media.ExifInterface.ORIENTATION_NORMAL
                val m = android.graphics.Matrix()
                when (o) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
                }
                if (!m.isIdentity) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            } catch (e: Exception) { }
            val side = minOf(bmp.width, bmp.height)
            val sq = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
            val scaled = Bitmap.createScaledBitmap(sq, 480, 480, true)
            val dir = File(filesDir, "customers").apply { mkdirs() }
            val f = File(dir, "cust_" + System.currentTimeMillis() + ".jpg")
            FileOutputStream(f).use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            custPhotoPath = f.absolutePath
            showPhoto()
            Ui.toast(this, "Photo saved")
        } catch (e: Exception) {
            Ui.toast(this, "Could not save the photo")
        }
    }

    private fun splitDialog() {
        val t = totals()
        val rounded = Money.roundRupee(t.first + t.second)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        box.addView(Ui.tv(this, "Bill total \u20B9" + Money.fmt(rounded) + ". The parts must add up to this.", 12f, Ui.MUTED))
        val cash = Ui.field(this, box, "Cash", if (splitCash > 0) Money.qty(splitCash) else "0", decimal = true)
        val upi = Ui.field(this, box, "UPI", if (splitUpi > 0) Money.qty(splitUpi) else "0", decimal = true)
        val upiRef = Ui.field(this, box, "UPI reference (optional)", splitUpiRef)
        val card = Ui.field(this, box, "Card", if (splitCard > 0) Money.qty(splitCard) else "0", decimal = true)
        val credit = Ui.field(this, box, "Credit (pay later)", if (splitCredit > 0) Money.qty(splitCredit) else "0", decimal = true)
        val finance = Ui.field(this, box, "Finance (company pays later)", if (splitFinance > 0) Money.qty(splitFinance) else "0", decimal = true)
        val d = AlertDialog.Builder(this).setTitle("Split payment").setView(box)
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val c = Ui.num(cash.text.toString())
                val u = Ui.num(upi.text.toString())
                val cd = Ui.num(card.text.toString())
                val cr = Ui.num(credit.text.toString())
                val fi = Ui.num(finance.text.toString())
                val sum = Money.r2(c + u + cd + cr + fi)
                if (sum <= 0.0) { Ui.toast(this, "Enter at least one amount"); return@setOnClickListener }
                if (Math.abs(sum - rounded) > 0.5) {
                    Ui.toast(this, "Adds up to \u20B9" + Money.fmt(sum) + " \u2014 bill is \u20B9" + Money.fmt(rounded))
                    return@setOnClickListener
                }
                splitCash = c; splitUpi = u; splitCard = cd; splitCredit = cr; splitFinance = fi
                splitUpiRef = upiRef.text.toString().trim()
                d.dismiss()
                if (fi > 0) financeDialog()
                Ui.toast(this, "Split saved")
            }
        }
        d.show()
    }

    private fun financeDialog() {
        val companies = listOf("Bajaj Finserv", "HDB Financial", "IDFC First", "TVS Credit", "Home Credit", "Other")
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        box.addView(Ui.label(this, "Finance company"))
        val compSp = Ui.spinner(this, companies, companies.firstOrNull { it == finCompany } ?: companies[0])
        box.addView(compSp)
        val compOther = Ui.field(this, box, "Company name (only if Other)", if (companies.contains(finCompany)) "" else finCompany)
        val ref = Ui.field(this, box, "Loan / reference number", finRef)
        box.addView(Ui.tv(this, "The cash, UPI and card amounts above are what the customer paid now. This is the part the finance company pays later.", 11f, Ui.MUTED))
        val months = Ui.field(this, box, "EMI months (e.g. 10)", if (finMonths > 0) finMonths.toString() else "", numeric = true)
        val emi = Ui.field(this, box, "EMI per month", if (finEmi > 0) Money.qty(finEmi) else "", decimal = true)
        var startTs = if (finStart > 0) finStart else System.currentTimeMillis() + 30L * 86400000L
        val startTv = Ui.tv(this, "First EMI: " + db.tsDate(startTs), 13f, Ui.INK)
        startTv.setPadding(0, dp(8f), 0, dp(4f))
        box.addView(startTv)
        val pickBtn = Ui.btn(this, "Pick first EMI date", false)
        box.addView(pickBtn)
        val d = AlertDialog.Builder(this).setTitle("Finance details").setView(box)
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create()
        pickBtn.setOnClickListener {
            val cal = Calendar.getInstance()
            cal.timeInMillis = startTs
            android.app.DatePickerDialog(this, { _, y, m, day ->
                val c2 = Calendar.getInstance()
                c2.set(y, m, day, 0, 0, 0); c2.set(Calendar.MILLISECOND, 0)
                startTs = c2.timeInMillis
                startTv.text = "First EMI: " + db.tsDate(startTs)
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
        }
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                var company = companies[compSp.selectedItemPosition]
                if (company == "Other") company = compOther.text.toString().trim()
                if (company.isBlank()) { compOther.error = "Company is required"; return@setOnClickListener }
                finCompany = company
                finRef = ref.text.toString().trim()
                finMonths = Ui.num(months.text.toString()).toInt()
                finEmi = Ui.num(emi.text.toString())
                finStart = startTs
                d.dismiss()
                Ui.toast(this, "Finance saved: " + company)
            }
        }
        d.show()
    }

    private fun manualItemDialog() {
        val shop = p ?: return
        val units = shop.enabledUnits.split(",").filter { it.isNotBlank() }.map { Catalog.label(it) }
            .ifEmpty { listOf("pcs") }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        box.addView(Ui.tv(this, "For anything not in the item list \u2014 a one-off sale, a service, an odd item. Stock is not changed.", 11f, Ui.MUTED))
        val desc = Ui.field(this, box, "Item description *", "")
        val hsn = Ui.field(this, box, "HSN / SAC (optional)", "")
        val qty = Ui.field(this, box, "Quantity", "1", decimal = true)
        box.addView(Ui.label(this, "Unit"))
        val unitSp = Ui.spinner(this, units)
        box.addView(unitSp)
        val rate = Ui.field(this, box, "Rate per unit \u2014 the price the customer pays", "0", decimal = true)
        box.addView(Ui.label(this, "GST rate"))
        val taxes = Catalog.TAX_RATES.map { if (it == 0.0) "0% (exempt)" else it.toInt().toString() + "%" }
        val taxSp = Ui.spinner(this, taxes, "18%")
        box.addView(taxSp)
        val split = Ui.tv(this, "", 11f, Ui.MUTED)
        box.addView(split)
        val recompute = {
            val r = Ui.num(rate.text.toString())
            val t = Catalog.TAX_RATES[taxSp.selectedItemPosition]
            if (r <= 0) split.text = "GST is inside this price, not added on top."
            else {
                val base = r / (1 + t / 100.0)
                split.text = "Customer pays \u20B9" + Money.fmt(r) + " \u00B7 taxable \u20B9" + Money.fmt(base) +
                    " \u00B7 GST \u20B9" + Money.fmt(r - base)
            }
        }
        rate.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) = recompute()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        taxSp.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) = recompute()
            override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
        }
        recompute()

        val needsImei = db.items("", 0, false, 500).any { it.trackSerial }
        val imei = Ui.field(this, box, if (needsImei) "IMEI / serial of the unit *" else "IMEI / serial (if any)", "")
        if (needsImei) box.addView(Ui.tv(this, "This shop tracks handsets, so the IMEI is required \u2014 it is what a warranty or DOA claim turns on.", 11f, Ui.MUTED))
        val scanImei = Ui.btn(this, "Scan the IMEI", false)
        scanImei.setOnClickListener {
            imeiTarget = imei
            com.google.zxing.integration.android.IntentIntegrator(this).setPrompt("Scan the IMEI").initiateScan()
        }
        box.addView(scanImei)
        val d = AlertDialog.Builder(this).setTitle("Manual entry").setView(box)
            .setPositiveButton("Add to bill", null)
            .setNegativeButton("Cancel", null).create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = desc.text.toString().trim()
                if (name.isEmpty()) { desc.error = "Description is required"; return@setOnClickListener }
                val q = Ui.num(qty.text.toString()).let { if (it <= 0) 1.0 else it }
                val r = Ui.num(rate.text.toString())
                val item = Item(
                    id = 0L,
                    name = name,
                    hsn = hsn.text.toString().trim(),
                    unit = units[unitSp.selectedItemPosition],
                    rate = r,
                    taxRate = Catalog.TAX_RATES[taxSp.selectedItemPosition],
                    stock = 0.0, cost = 0.0, lowStock = 0.0, trackSerial = false, active = true
                )
                val imeiText = imei.text.toString().trim()
                if (needsImei && imeiText.isEmpty()) {
                    imei.error = "Scan or type the IMEI \u2014 a handset cannot be billed without it"
                    return@setOnClickListener
                }
                cart.add(CartLine(item = item, qty = q, rate = r, serial = imeiText))
                d.dismiss()
                renderCart()
            }
        }
        d.show()
    }

    private fun authorizeOverride(item: Item, newRate: Double, onOk: (String) -> Unit) {
        val users = db.users()
        if (users.isEmpty()) { Ui.toast(this, "No users set up"); return }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        box.addView(Ui.tv(this, "Rate ₹" + Money.fmt(item.rate) + "  →  ₹" + Money.fmt(newRate), 14f, Ui.INK, true))
        val sc = db.activeScheme(item.id)
        if (item.mop > 0) {
            val offMop = item.mop - newRate
            val brand = sc?.cashBrand ?: 0.0
            box.addView(Ui.tv(this, "MOP \u20B9" + Money.fmt(item.mop) +
                (if (sc != null) "  \u00B7  " + sc.name + ": company \u20B9" + Money.fmt(brand) else "  \u00B7  no scheme running"),
                11f, Ui.MUTED))
            if (offMop > 0) {
                val dealerShare = (offMop - brand).coerceAtLeast(0.0)
                box.addView(Ui.tv(this, "Discount \u20B9" + Money.fmt(offMop) + " \u2014 company pays \u20B9" +
                    Money.fmt(minOf(brand, offMop)) + ", your money \u20B9" + Money.fmt(dealerShare), 12f,
                    if (dealerShare > 0) Ui.DANGER else Ui.BRAND))
            }
        }
        if (item.landing > 0 && newRate < item.landing) {
            box.addView(Ui.tv(this, "Below the landing price of \u20B9" + Money.fmt(item.landing) +
                " \u2014 this sale loses \u20B9" + Money.fmt(item.landing - newRate), 12f, Ui.DANGER))
        } else if (item.cost > 0 && newRate < item.cost) {
            box.addView(Ui.tv(this, "Warning: this is below the purchase cost of \u20B9" + Money.fmt(item.cost), 12f, Ui.DANGER))
        }
        box.addView(Ui.label(this, "Who is authorising this?"))
        val sp = Ui.spinner(this, users.map { it.name })
        box.addView(sp)
        val pin = Ui.field(this, box, "PIN", numeric = true)
        val d = AlertDialog.Builder(this).setTitle("Authorise rate change").setView(box)
            .setPositiveButton("Authorise", null).setNegativeButton("Cancel", null).create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val u = users[sp.selectedItemPosition]
                if (Sec.verify(pin.text.toString(), u.salt, u.pinHash)) { d.dismiss(); onOk(u.name) }
                else pin.error = "Wrong PIN"
            }
        }
        d.show()
    }

    private fun totals(): Triple<Double, Double, Double> {
        val incl = p?.rateIncludesTax == true && p?.taxMode == "GST"
        var taxable = 0.0; var tax = 0.0; var gross = 0.0
        for (l in cart) {
            val amt = l.amount()
            gross += amt
            if (p?.taxMode != "GST") { taxable += amt; continue }
            // a manual line is always what the customer pays: the tax sits inside the typed price
            val inclusive = incl || l.item.id == 0L
            if (inclusive) { val base = amt / (1 + l.item.taxRate / 100.0); taxable += base; tax += amt - base }
            else { taxable += amt; tax += amt * l.item.taxRate / 100.0 }
        }
        return Triple(taxable, tax, gross)
    }

    private fun renderTotals() {
        totalsBox.removeAllViews()
        val (taxable, tax, gross) = totals()
        val exact = taxable + tax
        val rounded = Money.roundRupee(exact)
        val card = Ui.card(this)
        card.addView(Ui.kv(this, "Total value", "\u20B9" + Money.fmt(taxable)))
        if (p?.taxMode == "GST") {
            val intra = true
            if (intra) {
                card.addView(Ui.kv(this, "SGST", "\u20B9" + Money.fmt(tax / 2)))
                card.addView(Ui.kv(this, "CGST", "\u20B9" + Money.fmt(tax / 2)))
            }
        }
        card.addView(Ui.rule(this))
        card.addView(Ui.kv(this, "Grand total", "\u20B9" + Money.fmt(rounded), true))
        totalsBox.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        if (this::footerTotal.isInitialized) footerTotal.text = "\u20B9" + Money.fmt(rounded)
        updateRemaining()
    }

    private fun saveInvoice() {
        if (cart.isEmpty()) { Ui.toast(this, "Cart is empty"); return }
        val pr = p ?: return
        val (taxable, tax, gross) = totals()
        val exact = taxable + tax
        val rounded = Money.roundRupee(exact)

        val cash = Ui.num(fCash.text.toString())
        val upi = Ui.num(fUpi.text.toString())
        val card = Ui.num(fCard.text.toString())
        val credit = Ui.num(fCredit.text.toString())
        val fin = Ui.num(fFinance.text.toString())
        val paid = Money.r2(cash + upi + card + credit + fin)
        if (paid <= 0.0) { Ui.toast(this, "Enter what the customer paid"); return }
        if (Math.abs(paid - rounded) > 0.5) {
            Ui.toast(this, if (paid < rounded)
                "\u20B9" + Money.fmt(rounded - paid) + " still unpaid"
            else "\u20B9" + Money.fmt(paid - rounded) + " more than the bill total")
            return
        }
        val otherState = interStateGstin()
        if (otherState.isNotBlank()) {
            Ui.toast(this, "Composition dealers cannot make inter-state supplies. This GSTIN is from " + stateName(otherState) + ".")
            return
        }
        if (express && fin > 0) {
            Ui.toast(this, "A finance sale cannot be an express bill \u2014 finance needs the full details")
            return
        }
        if (express && !Session.isManager() && rounded > 25000.0) {
            Ui.toast(this, "Express bills over \u20B925,000 need a manager PIN")
            return
        }
        if (express && !Session.isManager() && rounded > 25000.0) return
        if (fin > 0 && finCompany.isBlank()) {
            Ui.toast(this, "Tap Finance details and add the company and EMI"); return
        }
        val used = listOf("Cash" to cash, "UPI" to upi, "Card" to card, "Credit" to credit, "Finance" to fin)
            .filter { it.second > 0.0 }
        val mode = if (used.size == 1) used[0].first else "Split"
        val pays = used.map {
            com.shopbill.erp.data.Payment(
                it.first, it.second,
                when (it.first) {
                    "UPI" -> upiRefField?.text?.toString()?.trim() ?: ""
                    "Finance" -> finRef
                    else -> ""
                })
        }
        var schemeName = ""
        var schemeCompany = ""
        var needsCode = false
        var brandDisc = 0.0
        var dealerDisc = 0.0
        for (l in cart) {
            if (l.item.id == 0L) continue
            val sc = db.activeScheme(l.item.id) ?: continue
            if (schemeName.isBlank()) { schemeName = sc.name; schemeCompany = sc.company }
            if (sc.needsCode) needsCode = true
            val brand = if (mode == "Finance") sc.finBrand else sc.cashBrand
            val off = (l.item.mop - l.rate) * l.qty
            if (off > 0) {
                val b = minOf(brand * l.qty, off)
                brandDisc += b
                dealerDisc += (off - b)
            }
        }

        if (express) {
            val missing = cart.firstOrNull { it.item.trackSerial && it.serial.isBlank() }
            if (missing != null) {
                Ui.toast(this, "Scan the IMEI for " + missing.item.fullName() + " before an express bill")
                return
            }
            if (custName.text.toString().trim().isEmpty() || custPhone.text.toString().trim().isEmpty()) {
                Ui.toast(this, "An express bill needs the customer's name and phone")
                return
            }
        }
        val cName = custName.text.toString().trim()
        val cPhone = custPhone.text.toString().trim()
        val cAddr = custAddress.text.toString().trim()
        val cGst = custGstin.text.toString().trim().uppercase()
        if (cName.isNotBlank() || cPhone.isNotBlank()) {
            custId = db.saveCustomer(Customer(id = custId, name = cName, phone = cPhone,
                address = cAddr, gstin = cGst, photoPath = custPhotoPath))
        }
        val inv = Invoice(
            number = db.nextOutletInvoiceNumber(),
            ts = System.currentTimeMillis(),
            customerName = cName,
            customerPhone = cPhone,
            customerGstin = cGst,
            customerId = custId,
            customerAddress = cAddr,
            customerPhoto = custPhotoPath,
            upiRef = upiRefField?.text?.toString()?.trim() ?: "",
            financeCompany = if (fin > 0) finCompany else "",
            financeRef = if (fin > 0) finRef else "",
            downPayment = Money.r2(cash + upi + card),
            downPaymentMode = if (used.size > 1) "Split" else if (used.isNotEmpty()) used[0].first else "",
            financeAmount = fin,
            emiAmount = if (fin > 0) finEmi else 0.0,
            emiMonths = if (fin > 0) finMonths else 0,
            emiStart = if (fin > 0) finStart else 0L,
            paymentMode = mode,
            saleHead = saleHead,
            gstRegime = pr.gstRegime,
            incomplete = express,
            dutyFrom = if (Session.loanOutletId > 0) Session.loanHomeName else "",
            cashDeposit = if (this::cashBoxChoice.isInitialized)
                listOf("Cash box", "Withheld by rep", "With manager")[cashBoxChoice.selectedItemPosition] else "Cash box",
            schemeName = schemeName,
            schemeCompany = schemeCompany,
            upgradeCode = if (this::upgradeCodeField.isInitialized) upgradeCodeField.text.toString().trim() else "",
            brandDiscount = Money.r2(brandDisc),
            dealerDiscount = Money.r2(dealerDisc),
            subtotal = gross,
            discount = cart.sumOf { it.discount },
            taxable = Money.r2(taxable),
            cgst = if (pr.taxMode == "GST") Money.r2(tax / 2) else 0.0,
            sgst = if (pr.taxMode == "GST") Money.r2(tax / 2) else 0.0,
            igst = 0.0,
            roundOff = Money.r2(rounded - exact),
            grandTotal = rounded,
            payments = pays,
            status = if (credit > 0) "CREDIT" else "PAID",
            createdBy = Session.user,
            uuid = java.util.UUID.randomUUID().toString(),
            deviceId = pr.deviceId
        )
        val blocked = cart.firstOrNull { !allowed(it.item) }
        if (blocked != null) { refuse(blocked.item); return }
        val lines = cart.map { l ->
            InvoiceLine(
                descr = l.item.fullName(), hsn = l.item.hsn, qty = l.qty, unit = l.item.unit,
                rate = l.rate, amount = Money.r2(l.amount()),
                taxRate = if (pr.taxMode == "GST") l.item.taxRate else 0.0,
                taxAmount = if (pr.taxMode == "GST") Money.r2(l.amount() * l.item.taxRate / 100.0) else 0.0,
                serial = l.serial, itemId = l.item.id, overriddenBy = l.overriddenBy
            )
        }
        val id = db.saveInvoice(inv, lines)
        db.clearDraft()
        val saved = db.invoice(id) ?: inv
        cart.clear()
        renderCart()
        search.setText("")
        showPrintDialog(saved, pr)
    }

    private fun buildPayments(): List<com.shopbill.erp.data.Payment> {
        if (paymentMode != "Split") return emptyList()
        val out = ArrayList<com.shopbill.erp.data.Payment>()
        if (splitCash > 0) out.add(com.shopbill.erp.data.Payment("Cash", splitCash, ""))
        if (splitUpi > 0) out.add(com.shopbill.erp.data.Payment("UPI", splitUpi, splitUpiRef))
        if (splitCard > 0) out.add(com.shopbill.erp.data.Payment("Card", splitCard, ""))
        if (splitCredit > 0) out.add(com.shopbill.erp.data.Payment("Credit", splitCredit, ""))
        if (splitFinance > 0) out.add(com.shopbill.erp.data.Payment("Finance", splitFinance, finRef))
        return out
    }

    private fun showPrintDialog(inv: Invoice, pr: com.shopbill.erp.data.ShopProfile) {
        if (pr.demoMode) {
            AlertDialog.Builder(this)
                .setTitle("Demo bill " + inv.number + " saved")
                .setMessage("This is sample data. A demo bill cannot be printed, downloaded or shared \u2014 you can only look at it inside the app. That stops anyone passing a practice bill off as a real one.")
                .setPositiveButton("View it") { _, _ ->
                    try {
                        val f = InvoicePdf.render(this, pr, inv)
                        startActivity(android.content.Intent(this, PdfViewerActivity::class.java)
                            .putExtra("path", f.absolutePath).putExtra("title", "Demo bill " + inv.number))
                    } catch (e: Exception) { Ui.toast(this, "Could not create preview") }
                }
                .setNegativeButton("Close", null)
                .show()
            return
        }
        val opts = arrayOf("Print / share A4 tax invoice", "Print 58mm receipt", "Print 80mm receipt", "Done")
        val overrides = inv.lines.count { it.overriddenBy.isNotBlank() }
        val extra = "Billed by " + (inv.createdBy.ifBlank { Session.user }) +
            (if (overrides > 0) "  ·  " + overrides + " rate change(s)" else "")
        AlertDialog.Builder(this)
            .setTitle("Invoice " + inv.number + " saved")
            .setMessage(extra)
            .setItems(opts) { _, which ->
                try {
                    when (which) {
                        0 -> {
                            val f: File = InvoicePdf.render(this, pr, inv)
                            PdfUtil.print(this, f, "Invoice " + inv.number)
                        }
                        1 -> {
                            val f = ThermalPdf.render(this, pr, inv, 58)
                            PdfUtil.print(this, f, "Receipt " + inv.number)
                        }
                        2 -> {
                            val f = ThermalPdf.render(this, pr, inv, 80)
                            PdfUtil.print(this, f, "Receipt " + inv.number)
                        }
                    }
                } catch (e: Exception) { Ui.toast(this, "Could not create PDF: " + e.message) }
            }
            .setNegativeButton("Close", null)
            .show()
    }
}
