package com.shopbill.erp.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface

/**
 * P7S25: a picture of each receipt header style.
 *
 * Fifteen names in a list mean nothing to a shopkeeper - "Chevron" and "Est. block" say
 * nothing until you see them. Each style is drawn here the way it prints on 58 mm paper
 * (384 dots wide), so the picker shows the paper, not the words.
 */
object StylePreview {

    private const val W = 384
    private const val H = 132

    fun bitmap(style: Int, name: String, tagline: String, city: String): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val n = name.uppercase()

        fun text(s: String, y: Float, size: Float, white: Boolean = false) {
            p.textSize = size
            // P7S40: a long shop name is shrunk to fit the 384-dot paper instead of being cut
            val w = p.measureText(s)
            if (w > W - 16) p.textSize = size * (W - 16) / w
            p.color = if (white) Color.WHITE else Color.BLACK
            c.drawText(s, W / 2f, y, p)
        }
        fun rule(y: Float, ch: String = "-") {
            p.textSize = 13f; p.color = Color.BLACK
            c.drawText(ch.repeat(32), W / 2f, y, p)
        }
        fun bar(top: Float, bottom: Float) {
            p.color = Color.BLACK
            c.drawRect(0f, top, W.toFloat(), bottom, p)
        }
        fun box(left: Float, top: Float, right: Float, bottom: Float) {
            p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.BLACK
            c.drawRect(left, top, right, bottom, p)
            p.style = Paint.Style.FILL
        }

        when (style) {
            1 -> {   // big initials box
                box(70f, 26f, W - 70f, 96f)
                text(n, 74f, 26f)
                text(tagline, 118f, 13f)
            }
            2 -> {   // reverse banner
                bar(20f, 86f)
                text(n, 68f, 30f, white = true)
                text(tagline, 116f, 13f)
            }
            3 -> {   // double rule
                text(n, 62f, 32f)
                rule(88f, "=")
            }
            4 -> {   // rule + tagline
                text(n, 58f, 32f)
                rule(82f)
                text(tagline, 114f, 13f)
            }
            5 -> {   // star frame
                text("*** " + n + " ***", 66f, 22f)
                text(tagline, 110f, 13f)
            }
            6 -> {   // underlined name
                text(n, 62f, 32f)
                p.color = Color.BLACK
                c.drawRect(60f, 72f, W - 60f, 76f, p)
                text(tagline, 112f, 13f)
            }
            7 -> {   // framed header
                box(24f, 18f, W - 24f, 112f)
                text(n, 54f, 20f)
                text(city.take(26), 92f, 14f)
            }
            8 -> {   // two-line name
                val cut = n.indexOf(' ')
                val a = if (cut > 0) n.substring(0, cut) else n
                val b = if (cut > 0) n.substring(cut + 1) else n.drop(7)
                text(a.take(8), 54f, 30f)
                text(b.take(8), 92f, 30f)
                rule(112f)
            }
            9 -> {   // chevron
                text(">>> " + n + " <<<", 66f, 22f)
                text(tagline, 110f, 13f)
            }
            10 -> {  // dotted divider
                text(n, 46f, 20f)
                text("·  ·  ·  ·  ·  ·  ·", 78f, 16f)
                text(tagline, 114f, 13f)
            }
            11 -> {  // monogram bar
                bar(18f, 70f)
                text(" " + n.split(" ").filter { it.isNotBlank() }.joinToString("") { it.take(1) } + " ", 58f, 30f, white = true)
                text(n, 104f, 18f)
            }
            12 -> {  // Est. block
                text(n, 58f, 30f)
                text("Est. 2026  ·  " + city.take(12), 98f, 14f)
            }
            13 -> {  // side bar
                text("|  " + n + "  |", 62f, 22f)
                text(tagline, 108f, 13f)
            }
            14 -> {  // picture logo
                p.color = Color.BLACK
                c.drawRect(W / 2f - 22f, 14f, W / 2f + 22f, 58f, p)
                text("LOGO", 44f, 14f, white = true)
                text(n, 92f, 20f)
            }
            else -> { // big name (default)
                text(n, 62f, 32f)
                text(tagline, 106f, 13f)
            }
        }
        return bmp
    }
}
