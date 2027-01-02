package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.shopbill.erp.data.ExpressBill
import com.shopbill.erp.data.Invoice
import com.shopbill.erp.data.InvoiceLine
import com.shopbill.erp.data.Item
import com.shopbill.erp.data.Payment
import com.shopbill.erp.print.BluetoothPrint
import com.shopbill.erp.print.Receipts
import com.shopbill.erp.util.Money

/**
 * P7S12: the express bill - the whole counter in one screen.
 *
 * The point is speed: add an item by tapping it, or type a Quick item that is not in any
 * catalogue, pick the payment with one tap and press Save & Print. The printer is already
 * remembered, so the paper starts without a dialog. Nothing on this screen asks for
 * anything the shopkeeper does not need for the bill in front of him.
 */
class ExpressBillingActivity : BaseActivity() {

    private val cart = ArrayList<ExpressBill.Line>()
    private var payMode = "Cash"
    private var pr: com.shopbill.erp.data.ShopProfile? = null

    private lateinit var cartBox: LinearLayout
    private lateinit var suggestBox: LinearLayout
    private lateinit var totalText: TextView
    private lateinit var payButtons: List<Button>
    private var fName: EditText? = null
    private var fPhone: EditText? = null
    private var fSearch: EditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pr = db.profile()
        screen("Express bill", back = false, footer = { bar -> buildFooter(bar) }) { root ->
            root.addView(Ui.tv(this, (pr?.name ?: "Shop").ifBlank { "Shop" }, 13f, Ui.MUTED))
            root.addView(Ui.gap(this, 8f))

            val cust = Ui.row(this)
            fName = EditText(this).apply { hint = "Name (optional)"; textSize = 13f }
            fPhone = EditText(this).apply { hint = "Phone (optional)"; textSize = 13f; inputType = android.text.InputType.TYPE_CLASS_PHONE }
            cust.addView(fName, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            cust.addView(fPhone, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(cust)
            root.addView(Ui.gap(this, 8f))

            fSearch = EditText(this).apply { hint = "Search an item, or use Quick item"; textSize = 14f }
            fSearch?.addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { showSuggestions(s?.toString() ?: "") }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            root.addView(fSearch)
            suggestBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(suggestBox)

            val quick = Ui.btn(this, "+ Quick item (name, price, qty)", false)
            quick.setOnClickListener { quickItemDialog() }
            root.addView(quick, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 10f))

            cartBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(cartBox)
            renderCart()
        }
    }

    private fun buildFooter(bar: LinearLayout) {
        totalText = Ui.tv(this, "\u20B9" + Money.fmt(0L), 24f, Ui.INK, true)
        bar.addView(totalText)
        val pay = Ui.row(this)
        payButtons = listOf("Cash", "UPI", "Card", "Credit").map { m ->
            val b = Button(this).apply {
                text = m
                textSize = 13f
                setOnClickListener { payMode = m; renderPay() }
            }
            pay.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            b
        }
        bar.addView(pay)
        // P7S34: PREVIEW beside Save & Print - see the paper before the bill is saved
        val saveRow = Ui.row(this)
        val preview = Ui.btn(this, "PREVIEW", false)
        preview.setOnClickListener { previewDraft() }
        val save = Ui.btn(this, "Save & Print", true)
        save.setOnClickListener { saveBill() }
        saveRow.addView(preview, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        saveRow.addView(save, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f))
        bar.addView(saveRow)
        renderPay()
    }

    private fun renderPay() {
        if (!this::payButtons.isInitialized) return
        payButtons.forEachIndexed { i, b ->
            val on = listOf("Cash", "UPI", "Card", "Credit")[i] == payMode
            b.alpha = if (on) 1f else 0.45f
            b.isSelected = on
        }
    }

    private fun showSuggestions(q: String) {
        suggestBox.removeAllViews()
        if (q.length < 2) return
        val hits = try { db.items(q, 0, false, 6) } catch (e: Exception) { emptyList<Item>() }
        for (item in hits) {
            val row = Ui.tv(this, item.name + "  \u00B7  \u20B9" + Money.fmt(item.rate), 13f, Ui.BRAND)
            row.setOnClickListener {
                addItem(item)
                fSearch?.setText("")
            }
            suggestBox.addView(row)
        }
    }

    private fun addItem(item: Item) {
        val i = cart.indexOfFirst { l -> item.id > 0L && l.itemId == item.id }
        if (i >= 0) cart[i] = cart[i].copy(qty = cart[i].qty + 1.0)
        else cart.add(ExpressBill.Line(name = item.name, rate = item.rate, qty = 1.0, unit = item.unit,
            itemId = item.id, taxRate = item.taxRate, hsn = item.hsn))
        renderCart()
    }

    private fun quickItemDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 0) }
        val fN = EditText(this).apply { hint = "Item name (optional)"; textSize = 14f }
        val fR = EditText(this).apply { hint = "Price"; textSize = 14f; inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL }
        val fQ = EditText(this).apply { hint = "Qty (1)"; textSize = 14f; inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL }
        box.addView(fN); box.addView(fR); box.addView(fQ)
        android.app.AlertDialog.Builder(this).setTitle("Quick item").setView(box)
            .setPositiveButton("Add") { _, _ ->
                val rate = Money.p((fR.text.toString().trim().ifBlank { "0" }).toDoubleOrNull() ?: 0.0)
                if (rate <= 0L) { Ui.toast(this, "Enter a price"); return@setPositiveButton }
                val qty = fQ.text.toString().trim().toDoubleOrNull() ?: 1.0
                cart.add(ExpressBill.Line(name = fN.text.toString().trim().ifBlank { "Item" },
                    rate = rate, qty = if (qty > 0) qty else 1.0, itemId = 0L))
                renderCart()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun renderCart() {
        cartBox.removeAllViews()
        if (cart.isEmpty()) {
            val card = Ui.card(this)
            card.addView(Ui.tv(this, "No items yet. Tap a product from the search, or Quick item to type one.", 12f, Ui.MUTED))
            cartBox.addView(card)
        }
        cart.forEachIndexed { idx, l ->
            val card = Ui.card(this)
            val row = Ui.row(this)
            row.addView(Ui.tv(this, l.name + "  \u00D7 " + Money.qty(l.qty), 13f, Ui.INK, true),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f))
            row.addView(Ui.tv(this, "\u20B9" + Money.fmt(l.amount()), 13f, Ui.INK),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f))
            val rm = Ui.tv(this, "remove", 11f, Ui.DANGER)
            rm.setOnClickListener { cart.removeAt(idx); renderCart() }
            row.addView(rm, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f))
            card.addView(row)
            card.addView(Ui.tv(this, "Rate \u20B9" + Money.fmt(l.rate) + " per " + l.unit, 11f, Ui.MUTED))
            card.setOnClickListener { editQty(idx) }
            cartBox.addView(card)
            cartBox.addView(Ui.gap(this, 6f))
        }
        renderTotal()
    }

    private fun editQty(idx: Int) {
        val f = EditText(this).apply { setText(Money.qty(cart[idx].qty)); textSize = 14f }
        android.app.AlertDialog.Builder(this).setTitle(cart[idx].name).setView(f)
            .setPositiveButton("Set qty") { _, _ ->
                val q = f.text.toString().trim().toDoubleOrNull() ?: 0.0
                if (q <= 0.0) cart.removeAt(idx) else cart[idx] = cart[idx].copy(qty = q)
                renderCart()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun renderTotal() {
        if (!this::totalText.isInitialized) return
        val p = pr ?: return
        val (taxable, tax, gross) = ExpressBill.totals(p, cart)
        val rounded = Money.roundRupee(taxable + tax)
        totalText.text = "\u20B9" + Money.fmt(rounded)
    }

    /** P7S34: the bill exactly as it would save - used by Save and Print and by Preview. */
    private fun buildDraft(): Pair<Invoice, List<InvoiceLine>>? {
        val p = pr ?: return null
        if (cart.isEmpty()) { Ui.toast(this, "Add an item first"); return null }
        val (taxable, tax, gross) = ExpressBill.totals(p, cart)
        val exact = taxable + tax
        val rounded = Money.roundRupee(exact)
        val gst = p.taxMode == "GST"
        val name = fName?.text?.toString()?.trim() ?: ""
        val phone = fPhone?.text?.toString()?.trim() ?: ""
        val inv = Invoice(
            number = db.nextInvoiceNumber(), ts = System.currentTimeMillis(),
            customerName = name, customerPhone = phone,
            paymentMode = payMode,
            subtotal = gross, discount = 0L,
            taxable = taxable,
            cgst = if (gst) Money.half(tax) else 0L,
            sgst = if (gst) tax - Money.half(tax) else 0L,
            igst = 0L,
            roundOff = rounded - exact,
            grandTotal = rounded,
            payments = if (payMode == "Credit") emptyList() else listOf(Payment(payMode, rounded, "")),
            status = if (payMode == "Credit") "CREDIT" else "PAID",
            createdBy = Session.user,
            uuid = java.util.UUID.randomUUID().toString(),
            deviceId = p.deviceId,
            gstRegime = p.gstRegime
        )
        val lines = cart.map { l ->
            InvoiceLine(descr = l.name, hsn = l.hsn, qty = l.qty, unit = l.unit, rate = l.rate,
                amount = l.amount(),
                taxRate = if (gst) l.taxRate else 0.0,
                taxAmount = if (gst) Money.pct(l.amount(), l.taxRate) else 0L,
                itemId = l.itemId)
        }
        return Pair(inv, lines)
    }

    private fun previewDraft() {
        val pair = buildDraft() ?: return
        DraftBill.inv = pair.first
        DraftBill.lines = pair.second
        startActivity(android.content.Intent(this, ReceiptPreviewActivity::class.java)
            .putExtra("draft", true))
    }

    private fun saveBill() {
        val pair = buildDraft() ?: return
        val inv = pair.first
        val lines = pair.second
        val id = db.saveInvoice(inv, lines)
        if (id <= 0L) { Ui.toast(this, "That month is locked \u2014 the bill was not saved"); return }
        val saved = db.invoice(id) ?: inv
        cart.clear()
        fName?.setText(""); fPhone?.setText(""); fSearch?.setText("")
        renderCart()
        print(saved)
    }

    private fun print(saved: Invoice) {
        val prn = db.defaultPrinter(Session.outletId)
        if (prn == null) {
            Ui.toast(this, "Bill " + saved.number + " saved \u2014 add a printer in Setup to print it")
            return
        }
        val payload = Receipts.forInvoice(db, saved)
        Thread {
            val err = BluetoothPrint.send(prn[2], payload)
            runOnUiThread { Ui.toast(this, err ?: ("Bill " + saved.number + " sent to " + prn[1])) }
        }.start()
    }

    override fun topBarAction(): Pair<String, () -> Unit>? =
        Pair("More") { startActivity(Intent(this, HomeActivity::class.java)) }
}
