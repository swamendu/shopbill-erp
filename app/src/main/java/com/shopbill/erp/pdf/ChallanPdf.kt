package com.shopbill.erp.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.shopbill.erp.data.Challan
import com.shopbill.erp.data.ShopProfile
import com.shopbill.erp.util.Money
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A4 delivery challan: goods move, no money changes hands. */
object ChallanPdf {

    private const val W = 595f
    private const val H = 842f
    private const val X0 = 20f
    private const val X1 = 575f

    private fun reasonText(r: String): String = when (r) {
        "BRANCH" -> "Branch transfer"
        "DOA" -> "Defective unit sent to the company"
        "APPROVAL" -> "Sale on approval"
        "REPAIR" -> "Sent for repair"
        "EXHIBITION" -> "Exhibition / demo"
        else -> "Other"
    }

    fun render(ctx: Context, p: ShopProfile, ch: Challan, widthMm: Int = 0): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), 1).create())
        val c = page.canvas
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        fun t(s: String, x: Float, y: Float, size: Float, b: Boolean = false, align: Paint.Align = Paint.Align.LEFT) {
            val pt = if (b) bold else ink
            pt.textSize = size
            pt.textAlign = align
            c.drawText(s, x, y, pt)
        }
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 0.7f) {
            val pt = Paint().apply { strokeWidth = w; color = Color.BLACK }
            c.drawLine(x1, y1, x2, y2, pt)
        }

        // border
        val frame = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 1.2f; color = Color.BLACK }
        c.drawRect(X0, 20f, X1, 820f, frame)

        t("DELIVERY CHALLAN", W / 2f, 48f, 14f, true, Paint.Align.CENTER)
        t("Goods sent on approval or transfer. This is not a tax invoice; no GST is charged.", W / 2f, 62f, 7.5f, false, Paint.Align.CENTER)
        line(X0, 70f, X1, 70f)

        // consignor / consignee
        t(p.name, X0 + 8f, 86f, 11f, true)
        var y = 99f
        for (ln in wrap((p.addr1 + " " + p.addr2 + " " + p.city).trim(), 8f, X1 / 2f - X0 - 20f)) { t(ln, X0 + 8f, y, 8f); y += 10f }
        if (p.gstin.isNotBlank()) { t("GSTIN: " + p.gstin, X0 + 8f, y, 8f); y += 10f }
        t("Consignor", X0 + 8f, y + 2f, 7f)

        line(W / 2f, 70f, W / 2f, 170f)
        t("To (consignee)", W / 2f + 8f, 86f, 8f, true)
        var y2 = 99f
        t(ch.consigneeName, W / 2f + 8f, y2, 10f, true); y2 += 12f
        for (ln in wrap(ch.consigneeAddress, 8f, X1 - W / 2f - 20f)) { t(ln, W / 2f + 8f, y2, 8f); y2 += 10f }
        if (ch.consigneeGstin.isNotBlank()) { t("GSTIN: " + ch.consigneeGstin, W / 2f + 8f, y2, 8f); y2 += 10f }

        line(X0, 170f, X1, 170f)
        val df = SimpleDateFormat("dd-MM-yyyy", Locale.US)
        t("Challan no: " + ch.number, X0 + 8f, 186f, 9f, true)
        t("Date: " + df.format(Date(ch.ts)), 300f, 186f, 9f)
        t("Reason: " + reasonText(ch.reason), X0 + 8f, 200f, 9f)
        if (ch.transporter.isNotBlank() || ch.vehicle.isNotBlank())
            t("Transport: " + ch.transporter + (if (ch.vehicle.isNotBlank()) "  \u00B7  " + ch.vehicle else ""), 300f, 200f, 9f)
        if (ch.ewayBill.isNotBlank()) t("E-way bill: " + ch.ewayBill, X0 + 8f, 214f, 9f)
        line(X0, 222f, X1, 222f)

        // items
        t("Sl", 26f, 236f, 8f, true)
        t("Description", 55f, 236f, 8f, true)
        t("HSN", 330f, 236f, 8f, true)
        t("Qty", 400f, 236f, 8f, true)
        t("Unit", 450f, 236f, 8f, true)
        t("Value", 510f, 236f, 8f, true)
        line(X0, 242f, X1, 242f)

        var ry = 258f
        var total = 0L
        ch.lines.forEachIndexed { i, l ->
            t((i + 1).toString(), 26f, ry, 8f)
            t(l.descr.take(48), 55f, ry, 8f)
            if (l.serial.isNotBlank()) t("Sr: " + l.serial, 55f, ry + 9f, 7f)
            t(l.hsn, 330f, ry, 8f)
            t(Money.qty(l.qty), 400f, ry, 8f)
            t(l.unit, 450f, ry, 8f)
            t(Money.fmt(l.value), 510f, ry, 8f)
            total += l.value
            ry += if (l.serial.isNotBlank()) 20f else 14f
            if (ry > 640f) return@forEachIndexed
        }
        line(X0, 660f, X1, 660f)
        t("Total declared value", 330f, 676f, 9f, true)
        t(Money.fmt(if (ch.declaredValue > 0L) ch.declaredValue else total), 510f, 676f, 9f, true)
        line(X0, 690f, X1, 690f)

        t("This challan covers goods sent for " + reasonText(ch.reason).lowercase() +
            ". Goods remain the property of the consignor until an invoice is raised.", X0 + 8f, 706f, 7.5f)
        if (ch.notes.isNotBlank()) t(ch.notes, X0 + 8f, 720f, 7.5f)

        t("For, " + p.name, W - 20f, 760f, 9f, true, Paint.Align.RIGHT)
        t("Authorised signatory", W - 20f, 790f, 8f, false, Paint.Align.RIGHT)
        t("Received by (name and signature)", X0 + 8f, 760f, 8f)
        line(X0 + 8f, 790f, 250f, 790f)

        doc.finishPage(page)
        val dir = File(ctx.filesDir, "bills")
        if (!dir.exists()) dir.mkdirs()
        val f = File(dir, "challan_${ch.number.replace("/", "_")}.pdf")
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        return f
    }

    private fun wrap(s: String, size: Float, maxW: Float): List<String> {
        if (s.isBlank()) return emptyList()
        val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size }
        val out = ArrayList<String>()
        var cur = ""
        for (w in s.split(" ")) {
            val t = if (cur.isEmpty()) w else "$cur $w"
            if (pt.measureText(t) <= maxW) cur = t else { if (cur.isNotEmpty()) out.add(cur); cur = w }
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out.take(4)
    }
}
