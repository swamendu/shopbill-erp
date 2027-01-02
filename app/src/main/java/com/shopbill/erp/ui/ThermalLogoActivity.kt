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


    /** P7S27: a sample mark drawn from the shop's initials, so the thumbnails show before a picture exists. */
    private fun sampleLogo(): android.graphics.Bitmap {
        val bmp = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        c.drawColor(android.graphics.Color.WHITE)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            textSize = 96f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            textAlign = android.graphics.Paint.Align.CENTER
        }
        val nm = db.profile().name.ifBlank { "SHOP" }.trim().uppercase()
        val initials = nm.split(" ").filter { it.isNotBlank() }.joinToString("") { it.take(1) }.take(2)
        c.drawText(initials.ifBlank { "S" }, 96f, 132f, p)
        return bmp
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Thermal layout", back = true) { root ->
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

        // P7S27: the three styles AND the three sizes are always shown as pictures - from the
        // shop's own picture if one is chosen, else from a sample drawn with its initials.
        // Names alone meant nothing: you could not tell Threshold from Dither or Small from Large.
        val base = if (path.isNotBlank()) {
            try { android.graphics.BitmapFactory.decodeFile(path) } catch (e: Exception) { null }
        } else null
        val sample = base ?: sampleLogo()
        if (path.isBlank()) box.addView(Ui.tv(this, "Sample below \u2014 the real one replaces it the moment you choose a picture.", 11f, Ui.MUTED))

        box.addView(Ui.tv(this, "Style \u2014 tap the one you like", 12f, Ui.MUTED))
        val row = Ui.row(this)
        for (st in listOf("Threshold", "Dither", "Reverse")) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
            }
            val pr = ThermalLogo.convert(sample, dots, ThermalLogo.heightFor(size), st, circle)
            val iv = ImageView(this)
            iv.setImageBitmap(ThermalLogo.bitmap(pr))
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            iv.setPadding(10, 10, 10, 10)
            iv.setBackgroundColor(if (st == style) 0xFFCFE3D6.toInt() else android.graphics.Color.WHITE)
            cell.addView(iv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(88f)))
            cell.addView(Ui.tv(this, st + (if (st == style) "  \u2713" else ""), 11f,
                if (st == style) Ui.BRAND else Ui.MUTED, st == style))
            cell.setOnClickListener { db.metaSet("rcpt.logoStyle", st); render() }
            row.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        box.addView(row)
        box.addView(Ui.gap(this, 10f))

        box.addView(Ui.tv(this, "Size \u2014 tap the one you like", 12f, Ui.MUTED))
        val sizeRow = Ui.row(this)
        for (sz in listOf("Small", "Medium", "Large")) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
            }
            val pr = ThermalLogo.convert(sample, dots, ThermalLogo.heightFor(sz), style, circle)
            val iv = ImageView(this)
            iv.setImageBitmap(ThermalLogo.bitmap(pr))
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            iv.setPadding(10, 10, 10, 10)
            iv.setBackgroundColor(if (sz == size) 0xFFCFE3D6.toInt() else android.graphics.Color.WHITE)
            cell.addView(iv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(72f)))
            cell.addView(Ui.tv(this, sz + "  " + ThermalLogo.heightFor(sz) + " dots" + (if (sz == size) "  \u2713" else ""),
                10f, if (sz == size) Ui.BRAND else Ui.MUTED, sz == size))
            cell.setOnClickListener { db.metaSet("rcpt.logoSize", sz); render() }
            sizeRow.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        box.addView(sizeRow)
        box.addView(Ui.gap(this, 10f))

        // P7S28: the fifteen receipt templates as pictures, right here - a shop should not
        // have to leave the screen to see what a header style looks like
        val styleIdx = (db.metaGet("rcpt.style", "0").toIntOrNull() ?: 0)
            .coerceIn(0, com.shopbill.erp.print.EscPos.STYLES.size - 1)
        box.addView(Ui.tv(this, "Receipt template \u2014 tap one of the 15", 12f, Ui.MUTED))
        // P7S28: the template pictures carry DEMO details only - never the shop's real name,
        // phone, address or email. The templates are examples, not the shop's own letterhead.
        val prof = db.profile()
        val demoName = "SAMPLE STORE"
        val demoCity = "Your city 000000"
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var i = 0
        while (i < com.shopbill.erp.print.EscPos.STYLES.size) {
            val row = Ui.row(this)
            for (k in 0..2) {
                val idx = i + k
                if (idx >= com.shopbill.erp.print.EscPos.STYLES.size) {
                    row.addView(android.view.View(this), LinearLayout.LayoutParams(0, 1, 1f))
                    continue
                }
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = android.view.Gravity.CENTER_HORIZONTAL
                    setPadding(dp(3f), dp(4f), dp(3f), dp(4f))
                    setBackgroundColor(if (idx == styleIdx) 0xFFCFE3D6.toInt() else android.graphics.Color.WHITE)
                }
                val bmp = com.shopbill.erp.print.StylePreview.bitmap(idx,
                    demoName, "Your tagline here", demoCity)
                val iv = ImageView(this)
                iv.setImageBitmap(bmp)
                iv.scaleType = ImageView.ScaleType.FIT_CENTER
                iv.adjustViewBounds = true
                cell.addView(iv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(58f)))
                cell.addView(Ui.tv(this, (idx + 1).toString() + ". " + com.shopbill.erp.print.EscPos.STYLES[idx].take(18),
                    9f, if (idx == styleIdx) Ui.BRAND else Ui.MUTED, idx == styleIdx))
                cell.setOnClickListener { db.metaSet("rcpt.style", idx.toString()); render() }
                row.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            grid.addView(row)
            i += 3
        }
        box.addView(grid)
        box.addView(Ui.gap(this, 6f))
        box.addView(Ui.tv(this, "In use: " + com.shopbill.erp.print.EscPos.STYLES[styleIdx] +
            ". Tap another picture to change it.", 11f, Ui.MUTED))
        box.addView(Ui.gap(this, 10f))

        val bPick = Ui.btn(this, if (path.isBlank()) "Choose a picture" else "Change the picture", true)
        bPick.setOnClickListener { pick.launch("image/*") }
        box.addView(bPick, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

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
