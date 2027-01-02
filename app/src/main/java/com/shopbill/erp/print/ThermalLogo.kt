package com.shopbill.erp.print

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.min

/**
 * P7S15: a photo becomes dots.
 *
 * A thermal printer has no grey - a dot is either burnt or it is not. So a picture is
 * converted here, at the paper's own resolution: 384 dots across for 58 mm, 576 for 80 mm
 * (both at 203 dpi). Threshold suits a logo or a mark; Floyd-Steinberg dithering suits a
 * photograph and fakes the shades with a dot pattern. Reverse flips it to white-on-black,
 * which reads like a stamp, and a circle crop cuts the corners off the way a shop badge
 * usually sits.
 */
object ThermalLogo {

    data class Raster(val bits: ByteArray, val widthDots: Int, val heightDots: Int)

    /** Dots across the paper: 58 mm is 384, 80 mm is 576, at the usual 203 dpi. */
    fun dotsFor(widthChars: Int): Int = if (widthChars >= 40) 576 else 384

    /** Height of a size preset, in dots. */
    fun heightFor(size: String): Int = when (size) {
        "Small" -> 64
        "Large" -> 144
        else -> 96
    }

    fun load(path: String, maxWidth: Int, maxHeight: Int, style: String, circle: Boolean): Raster? {
        val src = try { BitmapFactory.decodeFile(path) } catch (e: Exception) { null } ?: return null
        return convert(src, maxWidth, maxHeight, style, circle)
    }

    /**
     * P7S27: any picture - the chosen one, or the sample drawn from the shop's initials -
     * through the same conversion, so the thumbnails on the screen are the printer's own
     * output.
     */
    fun convert(src: Bitmap, maxWidth: Int, maxHeight: Int, style: String, circle: Boolean): Raster {
        val scale = min(maxWidth.toFloat() / src.width, maxHeight.toFloat() / src.height)
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        var bmp = Bitmap.createScaledBitmap(src, w, h, true)
        if (circle) {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.drawColor(Color.WHITE)
            val clip = Path().apply { addCircle(w / 2f, h / 2f, min(w, h) / 2f, Path.Direction.CW) }
            c.clipPath(clip)
            c.drawBitmap(bmp, 0f, 0f, Paint())
            bmp = out
        }

        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val grey = DoubleArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            grey[i] = 0.299 * r + 0.587 * g + 0.114 * b
        }

        val black = BooleanArray(w * h)
        if (style == "Dither") {
            // Floyd-Steinberg: carry the error to the neighbours so shades become dots
            for (y in 0 until h) for (x in 0 until w) {
                val i = y * w + x
                val old = grey[i]
                val nw = if (old < 128) 0.0 else 255.0
                black[i] = nw == 0.0
                val err = old - nw
                if (x + 1 < w) grey[i + 1] += err * 7 / 16
                if (y + 1 < h) {
                    if (x > 0) grey[i + w - 1] += err * 3 / 16
                    grey[i + w] += err * 5 / 16
                    if (x + 1 < w) grey[i + w + 1] += err * 1 / 16
                }
            }
        } else {
            for (i in grey.indices) black[i] = grey[i] < 128
        }
        if (style == "Reverse") for (i in black.indices) black[i] = !black[i]

        val bytesPerRow = (w + 7) / 8
        val bits = ByteArray(bytesPerRow * h)
        for (y in 0 until h) for (x in 0 until w) {
            if (black[y * w + x]) {
                val idx = y * bytesPerRow + x / 8
                bits[idx] = (bits[idx].toInt() or (0x80 shr (x % 8))).toByte()
            }
        }
        return Raster(bits, w, h)
    }

    /**
     * P7S18: the logo and the shop name on one line.
     *
     * A thermal printer cannot put a bitmap and text side by side - the raster command
     * prints whole rows and the text would come out underneath. So the two are drawn into
     * one picture: the logo on the left, the name wrapped beside it, then the whole thing is
     * thresholded to dots and sent as a single raster.
     */
    fun beside(logo: Raster, name: String, widthDots: Int): Raster {
        val h = logo.heightDots
        val bmp = Bitmap.createBitmap(widthDots, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val lw = (logo.widthDots * h / logo.heightDots).coerceAtMost(widthDots / 3)
        val logoBmp = bitmap(logo)
        c.drawBitmap(logoBmp, null, android.graphics.Rect(0, 0, lw, h), Paint())

        val textW = widthDots - lw - 10
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE,
                android.graphics.Typeface.BOLD)
        }
        // pick the largest text size whose lines still fit the height
        var size = h * 0.62f
        var lines: List<String> = emptyList()
        while (size >= 8f) {
            paint.textSize = size
            val perLine = maxOf(1, (textW / paint.measureText("M")).toInt())
            lines = wrapWords(name, perLine)
            if (lines.size * (size + 2) <= h) break
            size -= 1f
        }
        val lineH = size + 2f
        var y = (h - lines.size * lineH) / 2f + size
        for (l in lines) {
            c.drawText(l, lw + 6f, y, paint)
            y += lineH
        }
        return fromBitmap(bmp)
    }

    private fun wrapWords(s: String, width: Int): List<String> {
        val out = ArrayList<String>()
        var line = StringBuilder()
        for (w in s.split(" ")) {
            if (line.isEmpty()) { line.append(w); continue }
            if (line.length + 1 + w.length <= width) line.append(' ').append(w)
            else { out.add(line.toString()); line = StringBuilder(w) }
        }
        if (line.isNotEmpty()) out.add(line.toString())
        return out.ifEmpty { listOf(s.take(width)) }
    }

    /** Any bitmap to dots at a threshold of 128 - the composed logo-plus-name goes this way. */
    fun fromBitmap(bmp: Bitmap): Raster {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val bytesPerRow = (w + 7) / 8
        val bits = ByteArray(bytesPerRow * h)
        for (y in 0 until h) for (x in 0 until w) {
            val p = px[y * w + x]
            val lum = 0.299 * ((p shr 16) and 0xFF) + 0.587 * ((p shr 8) and 0xFF) + 0.114 * (p and 0xFF)
            if (lum < 128) {
                val idx = y * bytesPerRow + x / 8
                bits[idx] = (bits[idx].toInt() or (0x80 shr (x % 8))).toByte()
            }
        }
        return Raster(bits, w, h)
    }

    /** The raster back as a picture, for the live preview on the logo screen. */
    fun bitmap(r: Raster): Bitmap {
        val bmp = Bitmap.createBitmap(r.widthDots, r.heightDots, Bitmap.Config.ARGB_8888)
        val bpr = (r.widthDots + 7) / 8
        val px = IntArray(r.widthDots * r.heightDots)
        for (y in 0 until r.heightDots) for (x in 0 until r.widthDots) {
            val b = r.bits[y * bpr + x / 8].toInt()
            val black = (b and (0x80 ushr (x % 8))) != 0
            px[y * r.widthDots + x] = if (black) Color.BLACK else Color.WHITE
        }
        bmp.setPixels(px, 0, r.widthDots, 0, 0, r.widthDots, r.heightDots)
        return bmp
    }
}
