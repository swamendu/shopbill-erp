package com.shopbill.erp.ui

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.data.Item
import com.shopbill.erp.data.Transfer
import com.shopbill.erp.util.Money
import com.shopbill.erp.util.TransferCode
import com.shopbill.erp.util.TransferKeys
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Moving stock between outlets of the same registration, with or without internet. */
class TransfersActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private val df = SimpleDateFormat("dd-MMM-yy HH:mm", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Stock transfers", back = true) { root ->
            root.addView(Ui.tv(this, "Move stock between outlets of the same GST registration. The sending outlet gets a code; the receiving outlet enters it and the stock lands there \u2014 no internet needed on either phone.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 8f))
            val send = Ui.btn(this, "Send stock to another outlet", true)
            send.setOnClickListener { sendFlow() }
            root.addView(send, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            val recv = Ui.btn(this, "Receive stock from another outlet", false)
            recv.setOnClickListener { receiveFlow() }
            root.addView(recv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            val share = Ui.btn(this, "Share my transfer list", false)
            share.setOnClickListener {
                val pack = db.transferPack()
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(Intent.EXTRA_TEXT, pack)
                }, "Send the transfer list"))
            }
            root.addView(share, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            val rec = Ui.btn(this, "Reconcile with another outlet", false)
            rec.setOnClickListener { reconcileFlow() }
            root.addView(rec, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun myGstinId(): Long {
        val cur = db.currentOutlet() ?: return 0
        return cur.gstinId
    }

    private fun secret(): ByteArray? {
        val blob = db.groupKeyBlob(myGstinId()) ?: return null
        return TransferKeys.open(blob)
    }

    private fun render() {
        box.removeAllViews()
        val list = db.transfers()
        if (list.isEmpty()) { box.addView(Ui.tv(this, "No transfers yet.", 12f, Ui.MUTED)); return }
        for (t in list) {
            val c = Ui.card(this)
            c.addView(Ui.tv(this, "T-" + t.seq + "  " + t.itemName + "  \u00D7 " + Money.qty(t.qty), 13f, Ui.INK, true))
            val dir = when (t.status) {
                "OUT" -> "sent to outlet " + t.toOutletId + "  \u00B7  waiting to be received"
                "IN" -> "received from outlet " + t.fromOutletId
                "MATCHED" -> "matched \u00B7 outlet " + t.fromOutletId + " \u2192 " + t.toOutletId
                "ORPHAN-OUT" -> "other outlet sent this \u2014 check it arrived"
                else -> "came in from outlet " + t.fromOutletId + " \u2014 no matching send"
            }
            c.addView(Ui.tv(this, dir + "  \u00B7  " + df.format(Date(t.ts)) +
                (if (t.carriedBy.isNotBlank()) "  \u00B7  via " + t.carriedBy else ""), 11f, Ui.MUTED))
            box.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 6f))
        }
    }

    private fun sendFlow() {
        val key = secret()
        if (key == null) { Ui.toast(this, "Set up the transfer key in Company first"); return }
        val cur = db.currentOutlet() ?: return
        val others = db.outlets(cur.gstinId).filter { it.id != cur.id }
        if (others.isEmpty()) { Ui.toast(this, "This registration has only one outlet"); return }
        val names = others.map { it.name + (if (it.code.isNotBlank()) " (" + it.code + ")" else "") }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Send to which outlet?").setItems(names) { _, which ->
            val target = others[which]
            pickItem("Which item is going?") { item -> askQty(item, target) }
        }.setNegativeButton("Cancel", null).show()
    }

    private fun askQty(item: Item, target: com.shopbill.erp.data.Outlet) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        v.addView(Ui.tv(this, "In stock here: " + Money.qty(item.stock) + " " + item.unit, 11f, Ui.MUTED))
        val qty = Ui.field(this, v, "How many?", "1", decimal = true)
        val serial = Ui.field(this, v, "Serial / IMEI (optional)", "")
        val carrier = Ui.field(this, v, "Carried by (optional \\u2014 who is taking it)", "")
        AlertDialog.Builder(this).setTitle(item.fullName()).setView(v)
            .setPositiveButton("Create transfer") { _, _ ->
                val q = Ui.num(qty.text.toString())
                if (q <= 0) { Ui.toast(this, "Quantity must be more than zero"); return@setPositiveButton }
                val key = secret() ?: return@setPositiveButton
                val cur = db.currentOutlet() ?: return@setPositiveButton
                val seq = db.nextTransferSeq()
                val bucket = TransferCode.dayBucket()
                val qs = Money.qty(q)
                val code = TransferCode.code(key, cur.id, target.id, item.id, qs, seq, bucket)
                db.saveTransfer(Transfer(
                    seq = seq, fromOutletId = cur.id, toOutletId = target.id, itemId = item.id,
                    itemName = item.fullName(), qty = q, serial = serial.text.toString().trim(),
                    carriedBy = carrier.text.toString().trim(), code = code, bucket = bucket
                ))
                showCode(seq, code, item.fullName(), qs, target.name, cur.id, target.id, item.id, bucket)
                render()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showCode(seq: Int, code: String, itemName: String, qty: String, toName: String,
                         from: Long, to: Long, itemId: Long, bucket: Long) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        v.addView(Ui.tv(this, "Transfer T-" + seq + "  \u00B7  " + itemName + " \u00D7 " + qty, 13f, Ui.INK, true))
        v.addView(Ui.tv(this, "To " + toName, 12f, Ui.MUTED))
        val codeView = Ui.tv(this, "T-" + seq + "  " + code, 22f, Ui.BRAND, true)
        codeView.setTextIsSelectable(true)
        v.addView(codeView)
        v.addView(Ui.tv(this, "Read this out, or send the QR. Whoever is at the other outlet enters it \u2014 it does not matter who carries it.", 11f, Ui.MUTED))

        val payload = TransferCode.payload(from, to, itemId, qty, seq, bucket, code)
        val bmp = qr(payload)
        if (bmp != null) {
            val iv = ImageView(this)
            iv.setImageBitmap(bmp)
            v.addView(iv, LinearLayout.LayoutParams(dp(200f), dp(200f)))
        }
        AlertDialog.Builder(this).setTitle("Transfer created").setView(v)
            .setPositiveButton("Share") { _, _ ->
                val txt = "ShopBill stock transfer T-$seq\n$itemName x$qty\nto $toName\nCode: $code"
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(Intent.EXTRA_TEXT, txt)
                }, "Send the code"))
            }.setNegativeButton("Close", null).show()
    }

    private fun qr(text: String): Bitmap? = try {
        val size = 512
        val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.RGB_565)
        for (x in 0 until matrix.width) for (y in 0 until matrix.height)
            bmp.setPixel(x, y, if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        bmp
    } catch (e: Exception) {
        null
    }

    private fun receiveFlow() {
        val key = secret()
        if (key == null) { Ui.toast(this, "Set up the transfer key in Company first"); return }
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val item = arrayOfNulls<Item>(1)
        val pickBtn = Ui.btn(this, "Choose the item", false)
        pickBtn.setOnClickListener {
            pickItem("Which item arrived?") { it -> item[0] = it; pickBtn.text = it.fullName() }
        }
        v.addView(pickBtn)
        val qty = Ui.field(this, v, "How many arrived?", "1", decimal = true)
        val codeField = Ui.field(this, v, "Code from the sending outlet (T-104 482177)", "")
        val carrier = Ui.field(this, v, "Received by / carried by", Session.user)
        val scan = Ui.btn(this, "Scan the QR instead", false)
        scan.setOnClickListener { startScan() }
        v.addView(scan)
        AlertDialog.Builder(this).setTitle("Receive a transfer").setView(v)
            .setPositiveButton("Accept") { _, _ ->
                val it = item[0]
                if (it == null) { Ui.toast(this, "Choose the item first"); return@setPositiveButton }
                val parts = codeField.text.toString().trim().replace("T-", "").replace("-", " ")
                    .split(" ").filter { s -> s.isNotBlank() }
                if (parts.size < 2) { Ui.toast(this, "Enter the transfer number and the code"); return@setPositiveButton }
                val seq = parts[0].toIntOrNull() ?: 0
                val code = parts[1]
                val qs = Money.qty(Ui.num(qty.text.toString()))
                val cur = db.currentOutlet() ?: return@setPositiveButton
                var ok = false
                for (b in listOf(TransferCode.dayBucket(), TransferCode.dayBucket() - 1)) {
                    for (src in db.outlets(myGstinId()).filter { o -> o.id != cur.id }) {
                        if (TransferCode.code(key, src.id, cur.id, it.id, qs, seq, b) == code) {
                            db.receiveTransfer(Transfer(seq = seq, fromOutletId = src.id, toOutletId = cur.id,
                                itemId = it.id, itemName = it.fullName(), qty = Ui.num(qty.text.toString()),
                                carriedBy = carrier.text.toString().trim(), code = code, bucket = b),
                                carrier.text.toString().trim())
                            ok = true
                            break
                        }
                    }
                    if (ok) break
                }
                if (ok) { Ui.toast(this, "Stock received"); render() }
                else Ui.toast(this, "That code does not match this item and quantity")
            }.setNegativeButton("Cancel", null).show()
    }

    private fun reconcileFlow() {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        v.addView(Ui.tv(this, "Paste the transfer list the other outlet sent you. Matching sends and receives become one movement; anything that does not match is flagged.", 11f, Ui.MUTED))
        val field = Ui.field(this, v, "Transfer list", "", multiline = true)
        AlertDialog.Builder(this).setTitle("Reconcile").setView(v)
            .setPositiveButton("Reconcile") { _, _ ->
                val result = db.mergeTransferPack(field.text.toString().trim())
                Ui.toast(this, result)
                render()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun startScan() {
        val integrator = com.google.zxing.integration.android.IntentIntegrator(this)
        integrator.setDesiredBarcodeFormats(com.google.zxing.integration.android.IntentIntegrator.QR_CODE)
        integrator.setPrompt("Scan the transfer QR")
        integrator.initiateScan()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val res = com.google.zxing.integration.android.IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (res != null) {
            val payload = res.contents
            if (payload != null) applyPayload(payload)
            return
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    private fun applyPayload(payload: String) {
        val p = TransferCode.parse(payload) ?: run { Ui.toast(this, "That is not a transfer code"); return }
        val key = secret() ?: return
        val cur = db.currentOutlet() ?: return
        if (p.to != cur.id) { Ui.toast(this, "That transfer is for another outlet"); return }
        val expect = TransferCode.code(key, p.from, p.to, p.itemId, p.qty, p.seq, p.bucket)
        if (expect != p.code) { Ui.toast(this, "That code does not verify"); return }
        val item = db.item(p.itemId)
        db.receiveTransfer(Transfer(seq = p.seq, fromOutletId = p.from, toOutletId = p.to,
            itemId = p.itemId, itemName = item?.fullName() ?: "Item", qty = p.qty.toDoubleOrNull() ?: 0.0,
            code = p.code, bucket = p.bucket), Session.user)
        Ui.toast(this, "Stock received")
        render()
    }
}
