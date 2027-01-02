package com.shopbill.erp.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * P7S30: the paper before it prints.
 *
 * A shopkeeper cannot judge a template, a tagline or a logo from a list of settings. This
 * screen renders the bill exactly as the 58 mm receipt is built - same template, same
 * fields, same phone line - and shows it as a picture. What is here is what comes out.
 */
class ReceiptPreviewActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Receipt preview", back = true) { root ->
            val draft = intent.getBooleanExtra("draft", false)
            val id = intent.getLongExtra("id", 0L)
            val inv = if (draft) DraftBill.inv else
                (if (id > 0L) db.invoice(id) else null)
                    ?: db.invoices(0L, System.currentTimeMillis() + 86_400_000L, 1).firstOrNull()
            if (inv == null) {
                root.addView(Ui.tv(this, "No bill yet. Save a bill and come back to see its receipt.", 13f, Ui.MUTED))
                return@screen
            }
            val style = db.metaGet("rcpt.style", "0").toIntOrNull() ?: 0
            val styleName = com.shopbill.erp.print.EscPos.STYLES.getOrElse(style) { "Big name" }
            val lead = if (draft) "This is what the thermal printer will print (the bill is NOT saved yet)"
                else "This is what the thermal printer prints for " + inv.number
            root.addView(Ui.tv(this, lead +
                " \u2014 58 mm paper, template " + (style + 1) + " (" + styleName + ").", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))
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
                root.addView(iv, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

                root.addView(Ui.gap(this, 10f))
                root.addView(Ui.tv(this, "Change the template, the tagline or the logo in Thermal layout and come back \u2014 this picture follows them.",
                    11f, Ui.MUTED))
            } catch (e: Exception) {
                root.addView(Ui.tv(this, "Could not draw the preview: " + e.message, 12f, Ui.DANGER))
            }
        }
    }
}
