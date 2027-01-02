package com.shopbill.erp.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import com.shopbill.erp.print.ThermalLogo
import java.io.File
import java.io.FileOutputStream

/**
 * P7S16: the photo to logo converter.
 *
 * The preview is the printer's own output, not an approximation of it: the picture is
 * converted to dots by the same ThermalLogo code the receipt uses, and the dots are turned
 * back into a picture for the screen. What you see is what comes off the paper.
 */
class ThermalLogoActivity : BaseActivity() {

    private lateinit var box: LinearLayout

    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            if (bmp != null) {
                val side = minOf(bmp.width, bmp.height)
                val sq = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
                val f = File(filesDir, "thermal-logo.png")
                FileOutputStream(f).use {
                    Bitmap.createScaledBitmap(sq, 384, 384, true).compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                db.metaSet("rcpt.logoPath", f.absolutePath)
                if (db.metaGet("rcpt.logoPlace", "Above") == "Off") db.metaSet("rcpt.logoPlace", "Above")
                render()
            }
        } catch (e: Exception) { Ui.toast(this, "Could not read that picture") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Thermal logo", back = true) { root ->
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()
        val path = db.metaGet("rcpt.logoPath", "")
        val widthChars = db.metaGet("rcpt.width", "32").toIntOrNull() ?: 32
        val dots = ThermalLogo.dotsFor(widthChars)
        val style = db.metaGet("rcpt.logoStyle", "Threshold")
        val size = db.metaGet("rcpt.logoSize", "Medium")
        val place = db.metaGet("rcpt.logoPlace", "Above")
        val circle = db.metaBool("rcpt.logoCircle", false)

        val card = Ui.card(this)
        if (path.isBlank()) {
            card.addView(Ui.tv(this, "No logo yet. Choose a picture — a shop sign, initials, a mark — and it becomes black-and-white dots here, exactly as the printer will print it.", 12f, Ui.MUTED))
        } else {
            val r = ThermalLogo.load(path, dots, ThermalLogo.heightFor(size), style, circle)
            if (r == null) {
                card.addView(Ui.tv(this, "That picture could not be read. Choose it again.", 12f, Ui.DANGER))
            } else {
                val iv = ImageView(this)
                iv.setImageBitmap(ThermalLogo.bitmap(r))
                iv.setBackgroundColor(android.graphics.Color.WHITE)
                iv.adjustViewBounds = true
                iv.scaleType = ImageView.ScaleType.FIT_CENTER
                card.addView(iv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(r.heightDots.toFloat() * 1.4f).coerceAtLeast(80)))
                card.addView(Ui.tv(this, r.widthDots.toString() + " x " + r.heightDots + " dots on " + (if (widthChars >= 40) "80 mm" else "58 mm") + " paper \u00b7 " + style + " \u00b7 " + size, 11f, Ui.MUTED))
            }
        }
        box.addView(card)
        box.addView(Ui.gap(this, 10f))

        // P7S23: the three styles shown on the shop's own picture - tap one to pick it.
        // A list of names cannot be understood; three thumbnails can.
        if (path.isNotBlank()) {
            box.addView(Ui.tv(this, "Style \u2014 tap the one you like", 12f, Ui.MUTED))
            val row = Ui.row(this)
            for (st in listOf("Threshold", "Dither", "Reverse")) {
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = android.view.Gravity.CENTER_HORIZONTAL
                }
                val pr = ThermalLogo.load(path, dots, ThermalLogo.heightFor(size), st, circle)
                if (pr != null) {
                    val iv = ImageView(this)
                    iv.setImageBitmap(ThermalLogo.bitmap(pr))
                    iv.scaleType = ImageView.ScaleType.FIT_CENTER
                    iv.setPadding(10, 10, 10, 10)
                    iv.setBackgroundColor(if (st == style) 0xFFCFE3D6.toInt() else android.graphics.Color.WHITE)
                    cell.addView(iv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(88f)))
                }
                cell.addView(Ui.tv(this, st + (if (st == style) "  \u2713" else ""), 11f,
                    if (st == style) Ui.BRAND else Ui.MUTED, st == style))
                cell.setOnClickListener { db.metaSet("rcpt.logoStyle", st); render() }
                row.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            box.addView(row)
            box.addView(Ui.gap(this, 10f))
        }

        val styleIdx = (db.metaGet("rcpt.style", "0").toIntOrNull() ?: 0)
            .coerceIn(0, com.shopbill.erp.print.EscPos.STYLES.size - 1)
        val bHead = Ui.btn(this, "Header style: " + (styleIdx + 1) + " of " +
            com.shopbill.erp.print.EscPos.STYLES.size + " \u2014 " +
            com.shopbill.erp.print.EscPos.STYLES[styleIdx] + "  (tap to change)", false)
        bHead.setOnClickListener {
            val next = (styleIdx + 1) % com.shopbill.erp.print.EscPos.STYLES.size
            db.metaSet("rcpt.style", next.toString())
            render()
        }
        box.addView(bHead, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val bHelp = Ui.btn(this, "What does each header style look like?", false)
        bHelp.setOnClickListener {
            val desc = listOf(
                "Shop name in double-width type, tagline under it",
                "The name inside a drawn box",
                "White on black bar - like a stamp",
                "Double-width name over a rule of equals signs",
                "Name, a dashed rule, then the tagline",
                "*** FANCY PARK ***",
                "Double-height name with a rule under it",
                "A box around the name, city and phone",
                "The name split over two lines, rule under",
                ">>> FANCY PARK <<<",
                "Name, a dotted rule, tagline",
                "Initials in a reverse bar, name below",
                "Big name, then Est. 2026 . Cuttack",
                "| FANCY PARK |",
                "Your own picture as dots, above the name")
            val items = com.shopbill.erp.print.EscPos.STYLES.mapIndexed { i, n ->
                (i + 1).toString() + ".  " + n + " \u2014 " + desc.getOrElse(i) { "" }
            }.toTypedArray()
            android.app.AlertDialog.Builder(this).setTitle("The 15 header styles")
                .setItems(items) { _, which ->
                    db.metaSet("rcpt.style", which.toString()); render()
                }
                .setNegativeButton("Close", null).show()
        }
        box.addView(bHelp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val bPick = Ui.btn(this, if (path.isBlank()) "Choose a picture" else "Change the picture", true)
        bPick.setOnClickListener { pick.launch("image/*") }
        box.addView(bPick, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val bStyle = Ui.btn(this, "Style: " + style + "  (tap to change)", false)
        bStyle.setOnClickListener {
            db.metaSet("rcpt.logoStyle", when (style) { "Threshold" -> "Dither"; "Dither" -> "Reverse"; else -> "Threshold" })
            render()
        }
        box.addView(bStyle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val bSize = Ui.btn(this, "Size: " + size + "  (tap to change)", false)
        bSize.setOnClickListener {
            db.metaSet("rcpt.logoSize", when (size) { "Small" -> "Medium"; "Medium" -> "Large"; else -> "Small" })
            render()
        }
        box.addView(bSize, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // P7S23: where the logo sits, drawn as four tiny receipts so the choice is obvious
        box.addView(Ui.tv(this, "Where the logo sits \u2014 tap one", 12f, Ui.MUTED))
        val posRow = Ui.row(this)
        for ((key, sketch) in listOf(
            "Above" to "[LOGO]\nFANCY PARK",
            "Beside" to "[LOGO] FANCY PARK",
            "Below" to "FANCY PARK\n[LOGO]",
            "Off" to "FANCY PARK\n(no logo)")) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                setPadding(dp(4f), dp(6f), dp(4f), dp(6f))
                setBackgroundColor(if (key == place) 0xFFCFE3D6.toInt() else android.graphics.Color.WHITE)
            }
            cell.addView(Ui.tv(this, sketch, 9f, Ui.INK))
            cell.addView(Ui.tv(this, key, 10f, if (key == place) Ui.BRAND else Ui.MUTED, key == place))
            cell.setOnClickListener { db.metaSet("rcpt.logoPlace", key); render() }
            posRow.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        box.addView(posRow)
        box.addView(Ui.gap(this, 10f))

        val cbCircle = Ui.check(this, "Round logo (cut the corners into a circle)", circle) { v ->
            db.metaFlag("rcpt.logoCircle", v); render() }
        box.addView(cbCircle)
        box.addView(Ui.gap(this, 12f))

        val note = Ui.card(this)
        note.addView(Ui.tv(this, "A thermal printer has no grey: a dot is burnt or it is not. Threshold keeps the dark parts and drops the light ones \u2014 right for a logo. Dither makes a dot pattern that reads like a photo \u2014 right for a picture. Reverse prints white on black, like a stamp. A bold mark at high contrast always prints better than a pale photo.", 11f, Ui.MUTED))
        box.addView(note)
    }
}
