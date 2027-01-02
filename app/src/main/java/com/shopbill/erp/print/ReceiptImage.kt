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
        when (style) {
            1 -> add("[ $nm ]", 22f, 1)
            2 -> { add("====================", 15f, 1); add(nm, 22f, 1); add("====================", 15f, 1) }
            3 -> { add(nm, 22f, 1); add("====================", 14f, 1) }
            4 -> { add(nm, 22f, 1); add("--------------------", 13f, 1) }
            5 -> add("*** $nm ***", 18f, 1)
            6 -> { add(nm, 22f, 1); add("____________________", 14f, 1) }
            7 -> { add("+------------------+", 13f, 1); add(nm, 18f, 1); add("+------------------+", 13f, 1) }
            8 -> { val c = nm.indexOf(' '); add(if (c > 0) nm.substring(0, c) else nm.take(8), 22f, 1)
                   add(if (c > 0) nm.substring(c + 1) else nm.drop(8), 22f, 1); add("--------------------", 13f, 1) }
            9 -> add(">>> $nm <<<", 18f, 1)
            10 -> { add(nm, 18f, 1); add(". . . . . . . . . .", 14f, 1) }
            11 -> { add("= = = = = = = = = =", 15f, 1); add(initials, 24f, 1); add(nm, 16f, 1) }
            12 -> { add(nm, 22f, 1); add("Est. 2026" + (if (p.city.isNotBlank()) " \u00b7 " + p.city else ""), 12f, 1) }
            13 -> add("|  $nm  |", 20f, 1)
            14 -> { add("[ LOGO ]", 13f, 1); add(nm, 18f, 1) }
            else -> add(nm, 24f, 1)
        }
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

        var h = 24
        for (r in rows) h += (r.second * 1.45f).toInt() + 6
        val bmp = Bitmap.createBitmap(widthDots, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        var y = 18f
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
