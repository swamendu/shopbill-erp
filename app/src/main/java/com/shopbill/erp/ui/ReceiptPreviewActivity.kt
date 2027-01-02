package com.shopbill.erp.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * P7S30 / P7S36: the paper before it prints.
 *
 * A shopkeeper cannot judge a template, a tagline or a logo from a list of settings. This
 * screen renders the bill exactly as the 58 mm receipt is built - same template, same
 * fields, same phone line - and shows it as a picture. What is here is what comes out.
 *
 * P7S36: the screen is rebuilt every time it comes back to the front, so a template chosen
 * in Thermal layout shows here at once without closing the screen.
 */
class ReceiptPreviewActivity : BaseActivity() {

    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Receipt preview", back = true) { root ->
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() {
        super.onResume()
        if (this::box.isInitialized) render()
    }

    private fun render() {
        box.removeAllViews()
        val draft = intent.getBooleanExtra("draft", false)
        val id = intent.getLongExtra("id", 0L)
        val inv = if (draft) DraftBill.inv else
            (if (id > 0L) db.invoice(id) else null)
                ?: db.invoices(0L, System.currentTimeMillis() + 86_400_000L, 1).firstOrNull()
        if (inv == null) {
            box.addView(Ui.tv(this, "No bill yet. Save a bill and come back to see its receipt.", 13f, Ui.MUTED))
            return
        }
        val style = db.metaGet("rcpt.style", "0").toIntOrNull() ?: 0
        val styleName = com.shopbill.erp.print.EscPos.STYLES.getOrElse(style) { "Big name" }
        val lead = if (draft) "This is what the thermal printer will print (the bill is NOT saved yet)"
            else "This is what the thermal printer prints for " + inv.number
        box.addView(Ui.tv(this, lead +
            " \u2014 58 mm paper, template " + (style + 1) + " (" + styleName + ").", 12f, Ui.MUTED))
        box.addView(Ui.gap(this, 10f))
        try {
            // drawn straight onto a 384-dot canvas: no PDF round trip, and it shows the
            // same lines the printer gets
            val bmp = com.shopbill.erp.print.ReceiptImage.render(db, inv,
                linesOverride = if (draft) DraftBill.lines else null)
            val iv = ImageView(this)
            iv.setImageBitmap(bmp)
            iv.setBackgroundColor(Color.WHITE)
            iv.adjustViewBounds = true
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            box.addView(iv, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            box.addView(Ui.gap(this, 10f))
            // P7S36: straight to the template picker from here, and back shows the new one
            val bT = Ui.btn(this, "Change the template", false)
            bT.setOnClickListener { startActivity(Intent(this, ThermalLogoActivity::class.java)) }
            box.addView(bT, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 6f))
            box.addView(Ui.tv(this, "The template, the tagline, the logo, the phone and the email line all come from Thermal layout \u2014 this picture follows them.",
                11f, Ui.MUTED))
        } catch (e: Exception) {
            box.addView(Ui.tv(this, "Could not draw the preview: " + e.message, 12f, Ui.DANGER))
        }
    }
}
