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
