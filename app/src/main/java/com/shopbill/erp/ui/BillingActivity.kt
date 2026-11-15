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
    private var customerOpen = false
    private var p: com.shopbill.erp.data.ShopProfile? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        p = db.profile()
        screen("New bill", back = true) { root ->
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
            root.addView(Ui.gap(this, 8f))

            val favs = db.favourites(6)
            val recents = db.recentItems(8).filter { r -> favs.none { it.id == r.id } }
            if (favs.isNotEmpty() || recents.isNotEmpty()) {
                root.addView(Ui.tv(this, "Quick pick", 14f, Ui.INK, true))
                root.addView(Ui.tv(this, "Favourites first, then what sold most recently.", 11f, Ui.MUTED))
                root.addView(Ui.gap(this, 6f))
                fun quickRow(entry: Item) {
                    val qc = Ui.card(this)
                    val qr = Ui.row(this)
                    qr.addView(Ui.tv(this, (if (entry.favourite) "\u2605 " else "") + entry.fullName(), 13f, Ui.INK, true),
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    qr.addView(Ui.tv(this, "\u20B9" + Money.fmt(entry.rate) + " / " + entry.unit, 12f, Ui.MUTED))
                    qc.addView(qr)
                    qc.setOnClickListener { addToCart(entry) }
                    root.addView(qc, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    root.addView(Ui.gap(this, 6f))
                }
                favs.forEach { quickRow(it) }
                recents.forEach { quickRow(it) }
                root.addView(Ui.gap(this, 6f))
            }

            root.addView(Ui.tv(this, "Cart", 14f, Ui.INK, true))
            root.addView(Ui.gap(this, 6f))
            cartBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(cartBox)
            root.addView(Ui.gap(this, 10f))

            totalsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(totalsBox)
            root.addView(Ui.gap(this, 10f))

            val custBtn = Ui.btn(this, "Add customer details (optional)", false)
            custBtn.setOnClickListener { customerOpen = !customerOpen; renderCustomer(); renderCart() }
            root.addView(custBtn)
            root.addView(Ui.gap(this, 8f))
            val custBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; tag = "custbox" }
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
            custBox.addView(Ui.label(this, "Customer photo (for finance)"))
            val photoRow = Ui.row(this)
            photoView = android.widget.ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(64f), dp(64f))
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            }
            photoRow.addView(photoView)
            val capBtn = Ui.btn(this, "Take photo", false)
            capBtn.setOnClickListener { capturePhoto() }
            photoRow.addView(capBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            custBox.addView(photoRow)
            custBox.visibility = android.view.View.GONE
            root.addView(custBox)

            root.addView(Ui.label(this, "Payment mode"))
            val sp = Ui.spinner(this, listOf("Cash", "UPI", "Card", "Credit", "Finance", "Split"), "Cash")
            sp.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                    paymentMode = listOf("Cash", "UPI", "Card", "Credit", "Finance", "Split")[pos]
                }
                override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
            }
            root.addView(sp)
            if (p?.taxMode == "GST") {
                root.addView(Ui.tv(this, if (p?.rateIncludesTax == true) "Prices include GST \u2014 the tax is inside the rate."
                    else "GST is added on top of the rate.", 11f, Ui.MUTED))
            }
            upiRefField = Ui.field(this, root, "UPI reference (optional, if paid by UPI)", "")
            val finBtn = Ui.btn(this, "Finance details (company, EMI, down payment)", false)
            finBtn.setOnClickListener {
                if (paymentMode != "Finance" && paymentMode != "Split") {
                    Ui.toast(this, "Choose Finance or Split as the payment mode first"); return@setOnClickListener
                }
                financeDialog()
            }
            root.addView(finBtn)
            val splitBtn = Ui.btn(this, "Enter split payment (cash + UPI + card)", false)
            splitBtn.setOnClickListener {
                if (paymentMode != "Split") { Ui.toast(this, "Choose Split as the payment mode first"); return@setOnClickListener }
                splitDialog()
            }
            root.addView(splitBtn)
            root.addView(Ui.gap(this, 14f))

            val save = Ui.btn(this, "Save & print invoice", true)
            save.setOnClickListener { saveInvoice() }
            root.addView(save, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            renderCart()
        }
    }

    private fun renderCustomer() {
        val box = body.findViewWithTag<LinearLayout>("custbox")
        box?.visibility = if (customerOpen) android.view.View.VISIBLE else android.view.View.GONE
    }

    private fun startScan() {
        try { IntentIntegrator(this).setDesiredBarcodeFormats(IntentIntegrator.ALL_CODE_TYPES).setPrompt("Scan product barcode").setBeepEnabled(false).setOrientationLocked(false).initiateScan() }
        catch (e: Exception) { Ui.toast(this, "Camera not available") }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val res = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (res != null) {
            val code = res.contents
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
        val list = db.items(q, limit = 8)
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

    private fun addToCart(item: Item) {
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

    private fun renderCart() {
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
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return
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
        val total = totals().let { it.first + it.second }
        val rounded = Money.roundRupee(total)
        box.addView(Ui.tv(this, "Bill total ₹" + Money.fmt(rounded) + ". The finance company pays the rest.", 11f, Ui.MUTED))
        val down = Ui.field(this, box, "Down payment received now", if (finDown > 0) Money.qty(finDown) else "0", decimal = true)
        box.addView(Ui.label(this, "Down payment mode"))
        val dmSp = Ui.spinner(this, listOf("Cash", "UPI", "Card"), finDownMode)
        box.addView(dmSp)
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
                val dp = Ui.num(down.text.toString())
                if (dp > rounded) { down.error = "Down payment cannot exceed the bill total"; return@setOnClickListener }
                finCompany = company
                finRef = ref.text.toString().trim()
                finDown = dp
                finDownMode = listOf("Cash", "UPI", "Card")[dmSp.selectedItemPosition]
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
        val rate = Ui.field(this, box, "Rate per unit", "0", decimal = true)
        box.addView(Ui.label(this, "GST rate"))
        val taxes = Catalog.TAX_RATES.map { if (it == 0.0) "0% (exempt)" else it.toInt().toString() + "%" }
        val taxSp = Ui.spinner(this, taxes, "18%")
        box.addView(taxSp)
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
                cart.add(CartLine(item = item, qty = q, rate = r))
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
        if (item.cost > 0 && newRate < item.cost)
            box.addView(Ui.tv(this, "Warning: this is below the purchase cost of ₹" + Money.fmt(item.cost), 12f, Ui.DANGER))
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
            if (incl) { val base = amt / (1 + l.item.taxRate / 100.0); taxable += base; tax += amt - base }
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
    }

    private fun saveInvoice() {
        if (cart.isEmpty()) { Ui.toast(this, "Cart is empty"); return }
        val pr = p ?: return
        val (taxable, tax, gross) = totals()
        val exact = taxable + tax
        val rounded = Money.roundRupee(exact)
        val cName = custName.text.toString().trim()
        val cPhone = custPhone.text.toString().trim()
        val cAddr = custAddress.text.toString().trim()
        val cGst = custGstin.text.toString().trim().uppercase()
        if (cName.isNotBlank() || cPhone.isNotBlank()) {
            custId = db.saveCustomer(Customer(id = custId, name = cName, phone = cPhone,
                address = cAddr, gstin = cGst, photoPath = custPhotoPath))
        }
        val inv = Invoice(
            number = db.nextInvoiceNumber(),
            ts = System.currentTimeMillis(),
            customerName = cName,
            customerPhone = cPhone,
            customerGstin = cGst,
            customerId = custId,
            customerAddress = cAddr,
            customerPhoto = custPhotoPath,
            upiRef = upiRefField?.text?.toString()?.trim() ?: "",
            financeCompany = if (paymentMode == "Finance" || splitFinance > 0) finCompany else "",
            financeRef = if (paymentMode == "Finance" || splitFinance > 0) finRef else "",
            downPayment = if (paymentMode == "Finance") finDown
                else if (splitFinance > 0) Money.r2(splitCash + splitUpi + splitCard) else 0.0,
            downPaymentMode = if (paymentMode == "Finance") finDownMode else if (splitFinance > 0) "Split" else "",
            financeAmount = if (paymentMode == "Finance") Money.r2(rounded - finDown) else splitFinance,
            emiAmount = if (paymentMode == "Finance" || splitFinance > 0) finEmi else 0.0,
            emiMonths = if (paymentMode == "Finance" || splitFinance > 0) finMonths else 0,
            emiStart = if (paymentMode == "Finance" || splitFinance > 0) finStart else 0L,
            paymentMode = paymentMode,
            subtotal = gross,
            discount = cart.sumOf { it.discount },
            taxable = Money.r2(taxable),
            cgst = if (pr.taxMode == "GST") Money.r2(tax / 2) else 0.0,
            sgst = if (pr.taxMode == "GST") Money.r2(tax / 2) else 0.0,
            igst = 0.0,
            roundOff = Money.r2(rounded - exact),
            grandTotal = rounded,
            payments = buildPayments(),
            status = if (paymentMode == "Credit" || (paymentMode == "Split" && splitCredit > 0)) "CREDIT" else "PAID",
            createdBy = Session.user,
            uuid = java.util.UUID.randomUUID().toString(),
            deviceId = pr.deviceId
        )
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
