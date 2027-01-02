package com.shopbill.erp.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.shopbill.erp.data.Invoice
import com.shopbill.erp.data.InvoiceLine
import com.shopbill.erp.data.ShopProfile
import com.shopbill.erp.util.Money
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Renders the A4 tax invoice. Geometry is copied from the reference layout:
 * page 595x842 pt, border 20/20/575/820, header band to y=40, identity block to y=240,
 * table header 240-260, columns at 50/250/300/360/430/480, totals block 20pt rows.
 */
object InvoicePdf {

    const val PW = 595f
    const val PH = 842f
    const val X0 = 20f
    const val X1 = 575f
    const val TOP = 20f
    const val BOT = 820f
    const val HEADER_BOT = 40f
    const val MID = 297.5f
    const val VALX = 436.2f
    const val BLOCK_BOT = 240f
    const val TH_BOT = 260f
    const val TABLE_BOT = 620f
    val COL = floatArrayOf(X0, 50f, 250f, 300f, 360f, 430f, 480f, X1)
    const val AMT_RIGHT = 569.6f

    private fun paint(size: Float, bold: Boolean = false): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = size
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        style = Paint.Style.FILL
    }

    private fun line(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float) {
        val p = Paint().apply { color = Color.BLACK; strokeWidth = 1f; style = Paint.Style.STROKE }
        c.drawLine(x0, y0, x1, y1, p)
    }

    private fun text(c: Canvas, s: String, x: Float, baseline: Float, size: Float, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) {
        if (s.isEmpty()) return
        val up = s.uppercase(java.util.Locale.ROOT)   // P7S33: the printed invoice is in capitals
        val p = paint(size, bold)
        p.textAlign = align
        c.drawText(up, x, baseline, p)
    }

    private fun wrap(s: String, size: Float, bold: Boolean, maxW: Float): List<String> {
        if (s.isBlank()) return emptyList()
        // measured in capitals too, so a line is wrapped the way it will be printed
        val sUp = s.uppercase(java.util.Locale.ROOT)
        return wrapRaw(sUp, size, bold, maxW)
    }

    private fun wrapRaw(s: String, size: Float, bold: Boolean, maxW: Float): List<String> {
        if (s.isBlank()) return emptyList()
        val p = paint(size, bold)
        val out = ArrayList<String>()
        for (para in s.split("\n")) {
            var cur = ""
            for (w in para.trim().split(" ")) {
                val t = if (cur.isEmpty()) w else "$cur $w"
                if (p.measureText(t) <= maxW) cur = t
                else { if (cur.isNotEmpty()) out.add(cur); cur = w }
            }
            if (cur.isNotEmpty()) out.add(cur)
        }
        return out
    }

    private fun logo(ctx: Context, p: ShopProfile): Bitmap? {
        if (!p.showLogo || p.logoPath.isBlank()) return null
        return try {
            val f = File(p.logoPath)
            if (!f.exists()) null else BitmapFactory.decodeFile(f.absolutePath)
        } catch (e: Exception) { null }
    }

    private fun rowHeight(l: InvoiceLine, descLines: Int): Float =
        26f + (descLines - 1).coerceAtLeast(0) * 11f

    fun render(ctx: Context, p: ShopProfile, inv: Invoice): File {
        val doc = PdfDocument()
        val dateStr = SimpleDateFormat("d-MMM-yyyy", Locale.US).format(Date(inv.ts))
        val bmp = logo(ctx, p)

        // pre-compute wrapped descriptions and heights
        val wrapped = inv.lines.map { wrap(it.descr, 10f, false, COL[2] - COL[1] - 10f) }
        val heights = inv.lines.mapIndexed { i, l -> rowHeight(l, wrapped[i].size.coerceAtLeast(1)) }

        // split lines across pages
        val pageLimit = TABLE_BOT - TH_BOT
        val pages = ArrayList<MutableList<Int>>()
        var cur = ArrayList<Int>()
        var used = 0f
        for (i in inv.lines.indices) {
            if (used + heights[i] > pageLimit && cur.isNotEmpty()) { pages.add(cur); cur = ArrayList(); used = 0f }
            cur.add(i); used += heights[i]
        }
        pages.add(cur)
        if (pages.size > 1 && pages.last().isEmpty()) pages.removeAt(pages.size - 1)

        var pageNo = 0
        for (pl in pages) {
            pageNo++
            val page = doc.startPage(PdfDocument.PageInfo.Builder(PW.toInt(), PH.toInt(), pageNo).create())
            val c = page.canvas
            val isLast = pageNo == pages.size
            val tb = if (isLast) maxOf(TABLE_BOT, TH_BOT + pl.sumOf { heights[it].toDouble() }.toFloat() + 10f) else 0f
            drawFrame(c, p, inv, dateStr, bmp, pageNo)
            drawTableHeader(c)
            var y = TH_BOT
            for (idx in pl) {
                val l = inv.lines[idx]
                drawRow(c, l, wrapped[idx], y, heights[idx])
                y += heights[idx]
            }
            if (isLast) {
                val start = maxOf(TABLE_BOT, y + 10f)
                line(c, X0, start, X1, start)
                drawTotals(c, p, inv, start)
                drawFooterBlock(c, p, inv, start)
            } else {
                line(c, X0, y, X1, y)
                text(c, "Continued on next page", MID, y + 14f, 8f, false, Paint.Align.CENTER)
            }
            doc.finishPage(page)
        }
        val dir = File(ctx.filesDir, "invoices").apply { mkdirs() }
        val safe = inv.number.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val out = File(dir, "Invoice_$safe.pdf")
        FileOutputStream(out).use { doc.writeTo(it) }
        doc.close()
        return out
    }

    private fun drawFrame(c: Canvas, p: ShopProfile, inv: Invoice, dateStr: String, bmp: Bitmap?, pageNo: Int) {
        line(c, X0, TOP, X1, TOP); line(c, X0, BOT, X1, BOT)
        line(c, X0, TOP, X0, BOT); line(c, X1, TOP, X1, BOT)
        line(c, X0, HEADER_BOT, X1, HEADER_BOT)
        if (p.demoMode) {
            // diagonal watermark + a hard header note: a demo sheet can never pass as a real invoice
            val wm = Paint(Paint.ANTI_ALIAS_FLAG)
            wm.color = Color.argb(46, 200, 0, 0)
            wm.textSize = 96f
            wm.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            c.save()
            c.rotate(-32f, 297f, 420f)
            c.drawText("DEMO \u2014 NOT A TAX INVOICE", 10f, 440f, wm)
            c.restore()
            val note = Paint(Paint.ANTI_ALIAS_FLAG)
            note.color = Color.rgb(180, 0, 0)
            note.textSize = 9f
            note.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            c.drawText("SAMPLE DATA \u2014 NOT A VALID TAX INVOICE \u2014 NOT FOR CLAIM, SALE OR FILING", 20f, 834f, note)
        }
        val regime = regimeOf(p, inv)
        val title = when {
            p.invoiceCumChallan && regime == "REGULAR" -> "TAX INVOICE CUM DELIVERY CHALLAN"
            regime == "REGULAR" -> "TAX INVOICE"
            else -> "BILL OF SUPPLY"
        }
        text(c, title, MID, 35.4f, if (title.length > 18) 11.5f else 14f, true, Paint.Align.CENTER)

        line(c, MID, HEADER_BOT, MID, BLOCK_BOT)
        line(c, VALX, HEADER_BOT, VALX, BLOCK_BOT)
        for (yy in floatArrayOf(90f, 140f, 190f, BLOCK_BOT)) line(c, MID, yy, X1, yy)
        line(c, X0, BLOCK_BOT, X1, BLOCK_BOT)

        // identity block
        var tx = 25f
        if (bmp != null) {
            val s = 26f
            c.drawBitmap(bmp, null, RectF(25f, 44f, 25f + s, 44f + s), Paint(Paint.FILTER_BITMAP_FLAG))
            tx = 25f + s + 8f
        }
        var y0 = 45.6f
        text(c, p.name.ifBlank { " " }, tx, y0 + 8.6f, 12f, true)
        y0 += 16.7f
        val maxW = MID - tx - 6f
        val addr = p.addressLines()
        for (al in addr.take(4)) {
            for (w in wrap(al, 10f, false, maxW)) {
                text(c, w, tx, y0 + 7.2f, 10f)
                y0 += 12f
            }
        }
        if (p.email.isNotBlank()) { text(c, "E-Mail: ${p.email}", tx, y0 + 7.2f, 10f); y0 += 12f }
        if (p.phone.isNotBlank()) { text(c, "PH : ${p.phone}", tx, y0 + 7.2f, 10f); y0 += 12f }
        if (p.gstin.isNotBlank()) { y0 += 12f; text(c, "GSTIN: ${p.gstin}", tx, y0 + 7.2f, 10f); y0 += 12f }

        val buyerY = 154.5f
        text(c, "Buyer:", 25f, buyerY, 10f)
        var by = buyerY + 12f
        if (inv.customerName.isNotBlank()) { text(c, inv.customerName, 55f, by, 10f); by += 11f }
        if (inv.customerPhone.isNotBlank()) { text(c, inv.customerPhone, 55f, by, 10f); by += 11f }
        if (inv.customerAddress.isNotBlank()) {
            for (l in wrap(inv.customerAddress, 8f, false, MID - 60f).take(2)) { text(c, l, 55f, by, 8f); by += 9f }
        }
        if (inv.customerGstin.isNotBlank()) { text(c, "GSTIN: " + inv.customerGstin, 55f, by, 10f); by += 11f }

        text(c, "No", 299.5f, 51.5f, 10f)
        text(c, inv.number, VALX + 2f, 51.3f, 10f)
        text(c, "Date", 299.5f, 101.5f, 10f)
        text(c, dateStr, VALX + 2f, 101.3f, 10f)
        text(c, "Note", 299.5f, 151.5f, 10f)
        text(c, inv.paymentMode.ifBlank { p.noteDefault }, VALX + 2f, 151.3f, 10f)
        text(c, "Terms", 299.5f, 201.5f, 10f)
        text(c, p.termsDefault.ifBlank { "Cash" }, VALX + 2f, 201.3f, 10f)
    }

    private fun drawTableHeader(c: Canvas) {
        line(c, X0, TH_BOT, X1, TH_BOT)
        for (i in 1 until COL.size - 1) line(c, COL[i], BLOCK_BOT, COL[i], TABLE_BOT)
        val labels = arrayOf("SI", "Desc", "HSN", "Qty", "Rate", "Per", "Amt")
        for (i in labels.indices) {
            val cx = (COL[i] + COL[i + 1]) / 2f
            text(c, labels[i], cx, 253.1f, 10f, false, Paint.Align.CENTER)
        }
    }

    private fun drawRow(c: Canvas, l: InvoiceLine, desc: List<String>, top: Float, h: Float) {
        val lines = if (desc.isEmpty()) listOf("") else desc
        for ((i, d) in lines.withIndex()) {
            text(c, d, COL[1] + 5f, top + 13.5f + i * 11f, 10f)
        }
        val base = top + 13.5f
        text(c, Money.qty(l.qty), (COL[3] + COL[4]) / 2f, base, 10f, false, Paint.Align.CENTER)
        text(c, Money.fmt(l.rate), (COL[4] + COL[5]) / 2f, base, 10f, false, Paint.Align.CENTER)
        text(c, l.unit, (COL[5] + COL[6]) / 2f, base, 10f, false, Paint.Align.CENTER)
        text(c, Money.fmt(l.amount), AMT_RIGHT, base, 10f, false, Paint.Align.RIGHT)
    }

    private fun drawTotals(c: Canvas, p: ShopProfile, inv: Invoice, tb: Float) {
        val rows = ArrayList<Pair<String, String>>()
        rows.add("Total Value" to Money.fmt(inv.taxable))
        if (regimeOf(p, inv) == "REGULAR") {
            if (inv.igst > 0L) rows.add("IGST" to Money.fmt(inv.igst))
            else {
                rows.add("SGST" to Money.fmt(inv.sgst))
                rows.add("CGST" to Money.fmt(inv.cgst))
            }
        }
        while (rows.size < 3) rows.add("" to "")

        line(c, COL[6], tb, COL[6], tb + 80f)
        for (i in 1..3) line(c, COL[6], tb + i * 20f, X1, tb + i * 20f)
        for (i in 0..2) {
            if (rows[i].first.isEmpty()) continue
            text(c, rows[i].first, COL[6] - 10f, tb + i * 20f + 13.5f, 10f, false, Paint.Align.RIGHT)
            text(c, rows[i].second, AMT_RIGHT, tb + i * 20f + 13.5f, 10f, false, Paint.Align.RIGHT)
        }
        line(c, COL[5], tb + 60f, X1, tb + 60f)
        line(c, COL[5], tb + 80f, X1, tb + 80f)
        text(c, "Grand Total", COL[6] - 10f, tb + 73.3f, 10f, true, Paint.Align.RIGHT)
        val gt = Money.fmt(inv.grandTotal).let { if (it.endsWith(".00")) it.dropLast(3) else it }
        text(c, "\u20B9" + gt, AMT_RIGHT, tb + 73.3f, 10f, true, Paint.Align.RIGHT)
    }



    /** The payment and finance facts as a small aligned table, so a shopkeeper can read it at a glance. */
    private fun drawPaymentTable(c: Canvas, inv: Invoice, startY: Float) {
        val paidParts = inv.payments.filter { it.mode == "Cash" || it.mode == "UPI" || it.mode == "Card" }
            .joinToString(" \u00B7 ") { it.mode + " \u20B9" + Money.fmt(it.amount) }
        val creditPart = inv.payments.filter { it.mode == "Credit" }
            .joinToString(" \u00B7 ") { "Credit \u20B9" + Money.fmt(it.amount) }
        val upiRef = if (inv.upiRef.isNotBlank()) inv.upiRef
        else inv.payments.firstOrNull { it.mode == "UPI" && it.ref.isNotBlank() }?.ref ?: ""

        val rows = ArrayList<Pair<String, String>>()
        if (paidParts.isNotBlank()) rows.add("Paid now" to paidParts)
        else if (inv.payments.isEmpty() && inv.paymentMode != "Finance" && inv.paymentMode != "Split")
            rows.add("Paid by" to inv.paymentMode + " \u20B9" + Money.fmt(inv.grandTotal))
        if (creditPart.isNotBlank()) rows.add("On credit" to creditPart)
        if (upiRef.isNotBlank()) rows.add("UPI reference" to upiRef)
        if (inv.financeCompany.isNotBlank()) {
            rows.add("Financed by" to inv.financeCompany +
                (if (inv.financeRef.isNotBlank()) " \u00B7 Loan " + inv.financeRef else ""))
            rows.add("Amount financed" to "\u20B9" + Money.fmt(inv.financeAmount))
            if (inv.emiMonths > 0) rows.add("EMI" to "\u20B9" + Money.fmt(inv.emiAmount) + " \u00D7 " + inv.emiMonths + " months")
            if (inv.emiStart > 0) rows.add("First EMI" to
                SimpleDateFormat("dd-MMM-yyyy", Locale.US).format(Date(inv.emiStart)))
        }
        if (rows.isEmpty()) return

        var y = startY + 4f
        line(c, 25f, y, 355f, y)
        y += 9f
        text(c, "PAYMENT & FINANCE", 25f, y, 7.5f, true)
        y += 8.5f
        for (r in rows) {
            if (y > 812f) break
            text(c, r.first, 25f, y, 7f)
            text(c, r.second, 92f, y, 7f)
            y += 8f
        }
    }

    /** Customer photo, upright and portrait, inside the signature box. */
    private fun drawCustomerPhoto(c: Canvas, inv: Invoice, tb: Float) {
        if (inv.customerPhoto.isBlank()) return
        val bmp = upright(inv.customerPhoto) ?: return
        val dst = RectF(370f, tb + 115f, 410f, tb + 169f)
        val targetAspect = dst.width() / dst.height()
        var sw = bmp.width.toFloat()
        var sh = bmp.height.toFloat()
        if (sw / sh > targetAspect) sw = sh * targetAspect else sh = sw / targetAspect
        val sx = (bmp.width - sw) / 2f
        val sy = (bmp.height - sh) / 2f
        val src = Rect(sx.toInt(), sy.toInt(), (sx + sw).toInt(), (sy + sh).toInt())
        c.drawBitmap(bmp, src, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        val frame = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 0.6f; color = Color.BLACK }
        c.drawRect(dst, frame)
        val cx = (dst.left + dst.right) / 2f
        if (inv.financeCompany.isNotBlank()) {
            text(c, "FINANCED", cx, tb + 178f, 6f, false, Paint.Align.CENTER)
            text(c, "CUSTOMER PHOTO", cx, tb + 187f, 6f, false, Paint.Align.CENTER)
        } else {
            text(c, "CUSTOMER PHOTO", cx, tb + 178f, 6f, false, Paint.Align.CENTER)
        }
    }

    /** Decodes the photo and applies the camera's EXIF rotation, so faces are not sideways. */
    private fun upright(path: String): Bitmap? {
        return try {
            val f = java.io.File(path)
            if (!f.exists()) return null
            var bmp = BitmapFactory.decodeFile(f.absolutePath) ?: return null
            try {
                val exif = android.media.ExifInterface(f.absolutePath)
                val o = exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL)
                val m = Matrix()
                when (o) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
                    android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
                    android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
                }
                if (!m.isIdentity) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            } catch (e: Exception) { }
            bmp
        } catch (e: Exception) {
            null
        }
    }

    private fun regimeOf(p: ShopProfile, inv: Invoice): String =
        if (inv.gstRegime.isNotBlank()) inv.gstRegime else p.gstRegime

    private fun drawFooterBlock(c: Canvas, p: ShopProfile, inv: Invoice, tb: Float) {
        val gTop = tb + 60f
        line(c, X0, gTop, COL[6], gTop)
        val words = wrap("Amount: " + Money.words(inv.grandTotal), 10f, false, COL[6] - X0 - 10f)
        var wy = tb + 12.3f
        for (w in words.take(3)) { text(c, w, 25f, wy + 7.2f, 10f); wy += 12f }

        val declTop = gTop
        line(c, COL[5], declTop + 20f, X1, declTop + 20f)
        line(c, COL[5], declTop + 20f, COL[5], BOT)

        var dy = declTop + 13.8f
        for (d in wrap(p.declaration, 8f, false, COL[5] - X0 - 10f).take(2)) {
            text(c, d, 25f, dy, 8f); dy += 10f
        }
        if (p.jurisdiction.isNotBlank()) { dy += 2.9f; text(c, "Subject to ${p.jurisdiction} Jurisdiction", 25f, dy, 8f); dy += 12.9f }
        else dy += 2.9f
        if (p.taxMode == "GST") { text(c, "GOODS ONCE SOLD CANNOT BE RETURNED", 25f, dy, 8f); dy += 10f }
        if (regimeOf(p, inv) == "COMPOSITION") {
            text(c, "Composition taxable person, not eligible to collect tax on supplies", 25f, dy, 7.5f)
            dy += 9f
        }
        drawPaymentTable(c, inv, dy)

        drawCustomerPhoto(c, inv, tb)
        text(c, "For, " + p.name, (COL[5] + X1) / 2f, declTop + 32.1f, 10f, true, Paint.Align.CENTER)
        text(c, "Authorised Signatory", (COL[5] + X1) / 2f, 809.3f, 10f, false, Paint.Align.CENTER)

        if (p.footerNote.isNotBlank()) text(c, p.footerNote, MID, 836.8f, 8f, false, Paint.Align.CENTER)
    }
}
