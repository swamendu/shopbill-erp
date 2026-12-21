package com.shopbill.erp.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.shopbill.erp.data.ShopProfile
import com.google.zxing.BarcodeFormat
import com.google.zxing.oned.Code128Writer
import java.io.File
import java.io.FileOutputStream

/**
 * P3S2: a sheet of shelf labels.
 *
 * Three across, eight down on A4 — 24 labels per page, each 60 x 30 mm so it fits the
 * common sticker sheet. A label carries what a customer and a cashier both need: what it
 * is, what it costs, what it must not exceed, which batch it came from and when it goes
 * off, and a real Code 128 barcode of the item's barcode so the till can scan it.
 *
 * A barcode that does not scan is worse than no barcode, so this draws a genuine Code 128
 * through the same zxing library the app already uses for QR codes. If the writer cannot
 * encode the text, the label falls back to the digits rather than to stripes that mean
 * nothing.
 */
object LabelPdf {

    private const val W = 595f
    private const val H = 842f
    private const val COLS = 3
    private const val ROWS = 8
    private const val MARGIN = 18f
    private const val GAP = 6f

    private const val LABEL_W = 60f * 72f / 25.4f      // 60 mm
    private const val LABEL_H = 30f * 72f / 25.4f      // 30 mm

    /**
     * One label: name, batch, expiry, rate, mrp, barcode, qty — the same order
     * Db.labelSpecs returns. Copies are laid out in order, filling the sheet.
     */
    fun render(ctx: Context, p: ShopProfile, labels: List<Array<String>>, copies: Int = 1): File {
        val doc = PdfDocument()
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#999999"); style = Paint.Style.STROKE; strokeWidth = 0.4f
        }

        val queue = ArrayList<Array<String>>()
        for (l in labels) repeat(copies.coerceIn(1, 60)) { queue.add(l) }
        // the caller checks for an empty sheet first: a PDF with no page is not a file
        require(queue.isNotEmpty()) { "no labels to print" }

        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), pageNo).create())
        var c = page.canvas
        var slot = 0
        for (l in queue) {
            if (slot >= COLS * ROWS) {
                doc.finishPage(page)
                pageNo++
                page = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), pageNo).create())
                c = page.canvas
                slot = 0
            }
            val col = slot % COLS
            val row = slot / COLS
            val x = MARGIN + col * (LABEL_W + GAP)
            val y = MARGIN + row * (LABEL_H + GAP)
            drawLabel(c, p, l, x, y, ink, bold, line)
            slot++
        }
        doc.finishPage(page)
        val dir = File(ctx.filesDir, "labels").apply { mkdirs() }
        val f = File(dir, "labels-" + System.currentTimeMillis() + ".pdf")
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        return f
    }

    private fun drawLabel(c: Canvas, p: ShopProfile, l: Array<String>, x: Float, y: Float,
                          ink: Paint, bold: Paint, line: Paint) {
        c.drawRect(x, y, x + LABEL_W, y + LABEL_H, line)

        // shop name, small, so a label found on a shelf can be traced back
        ink.textSize = 5.5f
        c.drawText(p.name.take(28), x + 3f, y + 8f, ink)

        // item name, wrapped to two lines
        bold.textSize = 7.5f
        val words = l[0].split(" ")
        val first = StringBuilder()
        val second = StringBuilder()
        for (w in words) {
            if (first.length + w.length < 26 && second.isEmpty()) first.append(w).append(' ')
            else second.append(w).append(' ')
        }
        c.drawText(first.toString().trim(), x + 3f, y + 17f, bold)
        if (second.isNotBlank()) c.drawText(second.toString().trim().take(30), x + 3f, y + 26f, bold)

        // money: the rate in the largest type on the label
        bold.textSize = 12f
        c.drawText("\u20B9" + l[3], x + 3f, y + 40f, bold)
        ink.textSize = 6.5f
        if (l[4].isNotBlank() && l[4] != "0.00") c.drawText("MRP \u20B9" + l[4], x + 3f, y + 49f, ink)

        // batch and expiry: what makes the label worth printing
        val bits = ArrayList<String>()
        if (l[1].isNotBlank()) bits.add("Batch " + l[1])
        if (l[2].isNotBlank()) bits.add("Exp " + l[2])
        if (bits.isNotEmpty()) {
            ink.textSize = 6f
            c.drawText(bits.joinToString("  \u00b7  "), x + 3f, y + 58f, ink)
        }

        // a real Code 128 of the barcode, or the digits if it cannot be encoded
        val code = l[5]
        val bw = LABEL_W - 6f
        if (code.isNotBlank()) {
            try {
                val matrix = Code128Writer().encode(code, BarcodeFormat.CODE_128,
                    (bw * 3).toInt().coerceAtLeast(60), 30)
                val top = y + LABEL_H - 20f
                val bmp = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
                for (mx in 0 until matrix.width) {
                    for (my in 0 until matrix.height) {
                        bmp.setPixel(mx, my, if (matrix.get(mx, my)) Color.BLACK else Color.WHITE)
                    }
                }
                c.drawBitmap(bmp, null, android.graphics.RectF(x + 3f, top, x + 3f + bw, top + 14f), null)
                bmp.recycle()
                ink.textSize = 5.5f
                c.drawText(code, x + 3f + (bw - ink.measureText(code)) / 2f, y + LABEL_H - 3f, ink)
            } catch (e: Exception) {
                ink.textSize = 7f
                c.drawText(code, x + 3f, y + LABEL_H - 8f, ink)
            }
        }
    }

}
