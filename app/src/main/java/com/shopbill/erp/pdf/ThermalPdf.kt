package com.shopbill.erp.pdf

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.shopbill.erp.data.Invoice
import com.shopbill.erp.data.ShopProfile
import com.shopbill.erp.util.Money
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 58mm / 80mm receipt sized PDF for thermal printers. */
object ThermalPdf {

    private class L(
        val text: String = "",
        val right: String = "",
        val size: Float = 7f,
        val bold: Boolean = false,
        val align: Paint.Align = Paint.Align.LEFT,
        val gap: Float = 1.5f
    )

    fun render(ctx: Context, p: ShopProfile, inv: Invoice, widthMm: Int, style: Int = 0): File {
        val wPt = widthMm * 72f / 25.4f
        val margin = 4f
        val inner = wPt - margin * 2
        val rows = ArrayList<L>()
        val base = if (widthMm >= 80) 1f else 0.85f

        fun add(t: String, size: Float = 7f, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT, gap: Float = 1.5f) =
            rows.add(L(text = t.uppercase(Locale.ROOT), size = size * base, bold = bold, align = align, gap = gap))

        fun pair(l: String, r: String, size: Float = 6.5f, bold: Boolean = false, gap: Float = 1f) =
            rows.add(L(text = l.uppercase(Locale.ROOT), right = r.uppercase(Locale.ROOT), size = size * base, bold = bold, gap = gap))

        // P7S29: the same fifteen templates as the Bluetooth receipt - the PDF is the same paper
        val nm = p.name.ifBlank { "TAX INVOICE" }.uppercase()
        val st = style.coerceIn(0, 14)
        val initials = nm.split(" ").filter { it.isNotBlank() }.joinToString("") { it.take(1) }.take(2)
        when (st) {
            1 -> add("[ $nm ]", 9f, true, Paint.Align.CENTER, 2f)
            2 -> { add("=".repeat(20), 8f, true, Paint.Align.CENTER, 0f); add(nm, 10f, true, Paint.Align.CENTER, 0f); add("=".repeat(20), 8f, true, Paint.Align.CENTER, 2f) }
            3 -> { add(nm, 10f, true, Paint.Align.CENTER, 0f); add("====".repeat(5), 7f, false, Paint.Align.CENTER, 2f) }
            4 -> { add(nm, 10f, true, Paint.Align.CENTER, 1f); add(dash(inner), 6f, false, Paint.Align.CENTER, 1f) }
            5 -> add("*** $nm ***", 9f, true, Paint.Align.CENTER, 2f)
            6 -> { add(nm, 10f, true, Paint.Align.CENTER, 0f); add("____".repeat(5), 7f, false, Paint.Align.CENTER, 2f) }
            7 -> { add("+" + "-".repeat(18) + "+", 7f, false, Paint.Align.CENTER, 0f); add(nm, 9f, true, Paint.Align.CENTER, 0f); add("+" + "-".repeat(18) + "+", 7f, false, Paint.Align.CENTER, 2f) }
            8 -> { val cut = nm.indexOf(' '); val a1 = if (cut > 0) nm.substring(0, cut) else nm.take(7); val b1 = if (cut > 0) nm.substring(cut + 1) else nm.drop(7)
                   add(a1, 10f, true, Paint.Align.CENTER, 0f); add(b1, 10f, true, Paint.Align.CENTER, 1f); add(dash(inner), 6f, false, Paint.Align.CENTER, 1f) }
            9 -> add(">>> $nm <<<", 9f, true, Paint.Align.CENTER, 2f)
            10 -> { add(nm, 9f, true, Paint.Align.CENTER, 1f); add(". . . . . . . . . . . .", 7f, false, Paint.Align.CENTER, 1f) }
            11 -> { add("= ".repeat(10), 8f, true, Paint.Align.CENTER, 0f); add(initials, 12f, true, Paint.Align.CENTER, 0f); add(nm, 8f, true, Paint.Align.CENTER, 2f) }
            12 -> { add(nm, 10f, true, Paint.Align.CENTER, 1f); add("Est. 2026" + (if (p.city.isNotBlank()) " . " + p.city else ""), 6f, false, Paint.Align.CENTER, 2f) }
            13 -> add("|  $nm  |", 9f, true, Paint.Align.CENTER, 2f)
            14 -> { add("[ LOGO ]", 7f, false, Paint.Align.CENTER, 0f); add(nm, 9f, true, Paint.Align.CENTER, 2f) }
            else -> add(nm, 11f, true, Paint.Align.CENTER, 2f)
        }
        for (a in p.addressLines()) add(a, 6f, false, Paint.Align.CENTER, 1f)
        if (p.phone.isNotBlank()) add("Ph: ${p.phone}", 6f, false, Paint.Align.CENTER, 1f)
        if (p.email.isNotBlank()) add("Email: ${p.email}", 6f, false, Paint.Align.CENTER, 1f)
        if (p.gstin.isNotBlank()) add("GSTIN: ${p.gstin}", 6f, false, Paint.Align.CENTER, 2f)
        add(dash(inner), 6f, false, Paint.Align.CENTER, 2f)
        add((if (p.taxMode == "GST") "TAX INVOICE" else "BILL") + "  " + inv.number, 6.5f, true, Paint.Align.LEFT, 1f)
        add(SimpleDateFormat("dd-MMM-yyyy HH:mm", Locale.US).format(Date(inv.ts)), 6f, false, Paint.Align.LEFT, 1f)
        add("Bill To: " + inv.customerName.ifBlank { "Cash Sale" }, 6f, false, Paint.Align.LEFT, 1f)
        // P7S29: the phone, when it was typed - it was missing from the 58 mm PDF
        if (inv.customerPhone.isNotBlank()) add("Ph: ${inv.customerPhone}", 6f, false, Paint.Align.LEFT, 1f)
        add(dash(inner), 6f, false, Paint.Align.CENTER, 2f)

        for (l in inv.lines) {
            add(l.descr, 6.5f, true, Paint.Align.LEFT, 1f)
            pair("  ${Money.qty(l.qty)} ${l.unit} x ${Money.fmt(l.rate)}", Money.fmt(l.amount), 6f, false, 1f)
        }
        add(dash(inner), 6f, false, Paint.Align.CENTER, 2f)
        pair("Total Value", Money.fmt(inv.taxable), 6.5f, false, 1f)
        if (p.taxMode == "GST") {
            if (inv.igst > 0L) pair("IGST", Money.fmt(inv.igst), 6.5f, false, 1f)
            else {
                pair("SGST", Money.fmt(inv.sgst), 6.5f, false, 1f)
                pair("CGST", Money.fmt(inv.cgst), 6.5f, false, 1f)
            }
        }
        add(dash(inner), 6f, false, Paint.Align.CENTER, 1f)
        pair("GRAND TOTAL", "Rs." + Money.fmt(inv.grandTotal), 8.5f, true, 2f)
        for (w in wrapWords(Money.words(inv.grandTotal), 34)) add(w, 5.5f, false, Paint.Align.LEFT, 0.5f)
        if (inv.payments.isNotEmpty()) {
            for (pm in inv.payments) pair(pm.mode, "Rs." + Money.fmt(pm.amount), 6f, false, 0.5f)
            val ref = if (inv.upiRef.isNotBlank()) inv.upiRef
            else inv.payments.firstOrNull { it.mode == "UPI" && it.ref.isNotBlank() }?.ref ?: ""
            if (ref.isNotBlank()) add("UPI ref: " + ref, 5.5f, false, Paint.Align.LEFT, 0.5f)
        } else if (inv.paymentMode.isNotBlank() && inv.paymentMode != "Split") {
            pair("Paid by", inv.paymentMode, 6f, false, 0.5f)
        }
        if (inv.financeCompany.isNotBlank()) {
            add("Finance: " + inv.financeCompany + (if (inv.financeRef.isNotBlank()) " (" + inv.financeRef + ")" else ""), 5.5f, false, Paint.Align.LEFT, 0.5f)
            add("Financed Rs." + Money.fmt(inv.financeAmount), 5.5f, false, Paint.Align.LEFT, 0.5f)
            if (inv.emiMonths > 0) add("EMI Rs." + Money.fmt(inv.emiAmount) + " x " + inv.emiMonths +
                " from " + SimpleDateFormat("dd-MMM-yyyy", Locale.US).format(Date(inv.emiStart)), 5.5f, false, Paint.Align.LEFT, 0.5f)
        }
        add(dash(inner), 6f, false, Paint.Align.CENTER, 2f)
        if (p.jurisdiction.isNotBlank()) add("Subject to ${p.jurisdiction} Jurisdiction", 5.5f, false, Paint.Align.CENTER, 1f)
        add("Thank you, visit again", 6f, false, Paint.Align.CENTER, 1f)
        if (p.footerNote.isNotBlank()) add(p.footerNote, 5f, false, Paint.Align.CENTER, 1f)

        val measurer = Paint(Paint.ANTI_ALIAS_FLAG)
        var height = 10f
        val out = ArrayList<L>()
        for (r in rows) {
            measurer.textSize = r.size
            measurer.typeface = Typeface.create("sans-serif", if (r.bold) Typeface.BOLD else Typeface.NORMAL)
            val full = if (r.right.isEmpty()) r.text else r.text + "  " + r.right
            if (measurer.measureText(full) <= inner || r.text.isEmpty()) {
                out.add(r); height += r.size + 1.4f + r.gap
            } else {
                var cur = ""
                for (word in r.text.split(" ")) {
                    val t = if (cur.isEmpty()) word else "$cur $word"
                    if (measurer.measureText(t) <= inner) cur = t
                    else { if (cur.isNotEmpty()) { out.add(L(text = cur, size = r.size, bold = r.bold, gap = r.gap)); height += r.size + 1.4f + r.gap }; cur = word }
                }
                if (cur.isNotEmpty()) { out.add(L(text = cur, size = r.size, bold = r.bold, gap = r.gap)); height += r.size + 1.4f + r.gap }
            }
        }
        height += 12f

        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(wPt.toInt().coerceAtLeast(120), height.toInt().coerceAtLeast(120), 1).create())
        val c = page.canvas
        var y = 10f
        for (r in out) {
            val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = r.size
                typeface = Typeface.create("sans-serif", if (r.bold) Typeface.BOLD else Typeface.NORMAL)
            }
            y += r.size
            if (r.right.isNotEmpty()) {
                pt.textAlign = Paint.Align.LEFT
                c.drawText(r.text, margin, y, pt)
                pt.textAlign = Paint.Align.RIGHT
                c.drawText(r.right, wPt - margin, y, pt)
            } else if (r.text.isNotEmpty()) {
                pt.textAlign = r.align
                val x = when (r.align) {
                    Paint.Align.CENTER -> wPt / 2f
                    Paint.Align.RIGHT -> wPt - margin
                    else -> margin
                }
                c.drawText(r.text, x, y, pt)
            }
            y += 1.4f + r.gap
        }
        doc.finishPage(page)
        val dir = File(ctx.filesDir, "invoices").apply { mkdirs() }
        val safe = inv.number.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val file = File(dir, "Receipt_${widthMm}mm_$safe.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private fun wrapWords(s: String, chunk: Int): List<String> {
        val out = ArrayList<String>()
        var cur = ""
        for (w in s.split(" ")) {
            val t = if (cur.isEmpty()) w else "$cur $w"
            if (t.length <= chunk) cur = t else { if (cur.isNotEmpty()) out.add(cur); cur = w }
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out
    }

    private fun dash(inner: Float): String {
        val n = (inner / 2.2f).toInt().coerceIn(10, 60)
        return "-".repeat(n)
    }
}
