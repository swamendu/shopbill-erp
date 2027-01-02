package com.shopbill.erp.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.shopbill.erp.data.Db
import com.shopbill.erp.data.Invoice
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * P7S30: the receipt as a picture - what the thermal printer will print.
 *
 * Drawn on a 384-dot-wide canvas (58 mm paper) with the same template, the same lines and
 * the same phone rule as the printed receipt, so a shopkeeper can see the paper before the
 * printer does. PdfRenderer was tried first and refused the page on the test machine.
 */
object ReceiptImage {

    private const val W = 384

    fun render(db: Db, inv: Invoice, widthDots: Int = W, linesOverride: List<com.shopbill.erp.data.InvoiceLine>? = null): Bitmap {
        val p = db.profile()
        val style = (db.metaGet("rcpt.style", "0").toIntOrNull() ?: 0).coerceIn(0, 14)
        val rows = ArrayList<Triple<String, Float, Int>>()   // text, size, align (0 L, 1 C, 2 R)
        fun add(t: String, s: Float = 13f, a: Int = 0) { rows.add(Triple(t.uppercase(java.util.Locale.ROOT), s, a)) }
        fun pair(l: String, r: String, s: Float = 13f) {
            rows.add(Triple(l.uppercase(java.util.Locale.ROOT) + "\u0000" + r.uppercase(java.util.Locale.ROOT), s, 0))
        }

        val nm = p.name.ifBlank { "TAX INVOICE" }.uppercase()
        val initials = nm.split(" ").filter { it.isNotBlank() }.joinToString("") { it.take(1) }.take(2)
        for (a in p.addressLines()) add(a, 12f, 1)
        if (p.phone.isNotBlank()) add("Ph: " + p.phone, 12f, 1)
        if (p.email.isNotBlank()) add("Email: " + p.email, 12f, 1)
        if (p.gstin.isNotBlank()) add("GSTIN: " + p.gstin, 12f, 1)
        add("--------------------", 13f, 1)
        add("Bill No: " + inv.number, 13f, 0)
        add("Created On: " + SimpleDateFormat("dd/MM/yy HH:mm", Locale.US).format(Date(inv.ts)), 12f, 0)
        add("Bill To: " + inv.customerName.ifBlank { "Cash Sale" }, 13f, 0)
        if (inv.customerPhone.isNotBlank()) add("Phone: " + inv.customerPhone, 13f, 0)
        add("--------------------", 13f, 1)

        // P7S32: a bill from the list carries no lines - read them from the database
        val lines = linesOverride ?: (if (inv.lines.isNotEmpty()) inv.lines else db.invoiceLines(inv.id))
        for (l in lines) {
            add(l.descr, 13f, 0)
            pair("  " + Money.qty(l.qty) + " " + l.unit + " x " + Money.fmt(l.rate), Money.fmt(l.amount), 12f)
        }
        add("--------------------", 13f, 1)
        pair("Total Items: " + lines.size, "Qty: " + Money.qty(lines.sumOf { (it.qty * 100).toLong() } / 100.0), 12f)
        pair("Sub Total", Money.fmt(inv.taxable), 13f)
        pair("TOTAL", Money.fmt(inv.grandTotal), 20f)
        if (inv.payments.isNotEmpty()) {
            add("Mode of Payment: " + inv.payments.joinToString(", ") { it.mode }, 12f, 0)
            pair("Received", Money.fmt(inv.payments.sumOf { it.amount }), 13f)
        }
        add("Thank You! Visit Again!", 13f, 1)

        // P7S37: the header is the SAME picture the template thumbnails show - black bar,
        // box, underline - drawn by StylePreview, not an ASCII stand-in
        val head = StylePreview.bitmap(style, p.name.ifBlank { "SHOP" },
            db.metaGet("rcpt.tagline", ""),
            listOf(p.city, p.state, p.pincode).filter { it.isNotBlank() }.joinToString(" "))
        val headH = head.height * widthDots / head.width
        var h = 24 + headH
        for (r in rows) h += (r.second * 1.45f).toInt() + 6
        val bmp = Bitmap.createBitmap(widthDots, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        c.drawBitmap(head, null, android.graphics.Rect(0, 0, widthDots, headH),
            Paint(Paint.FILTER_BITMAP_FLAG))
        val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        var y = headH + 18f
        for (r in rows) {
            pt.textSize = r.second
            y += r.second
            val t = r.first
            if (t.contains('\u0000')) {
                val parts = t.split('\u0000')
                pt.textAlign = Paint.Align.LEFT
                c.drawText(parts[0], 8f, y, pt)
                pt.textAlign = Paint.Align.RIGHT
                c.drawText(parts[1], widthDots - 8f, y, pt)
            } else {
                pt.textAlign = when (r.third) { 1 -> Paint.Align.CENTER; 2 -> Paint.Align.RIGHT; else -> Paint.Align.LEFT }
                val x = when (r.third) { 1 -> widthDots / 2f; 2 -> widthDots - 8f; else -> 8f }
                c.drawText(t, x, y, pt)
            }
            y += 6f
        }
        return bmp
    }
}
