package com.shopbill.erp.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import com.shopbill.erp.pdf.ThermalPdf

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
            val id = intent.getLongExtra("id", 0L)
            val inv = (if (id > 0L) db.invoice(id) else null)
                ?: db.invoices(0L, System.currentTimeMillis() + 86_400_000L, 1).firstOrNull()
            if (inv == null) {
                root.addView(Ui.tv(this, "No bill yet. Save a bill and come back to see its receipt.", 13f, Ui.MUTED))
                return@screen
            }
            val style = db.metaGet("rcpt.style", "0").toIntOrNull() ?: 0
            val styleName = com.shopbill.erp.print.EscPos.STYLES.getOrElse(style) { "Big name" }
            root.addView(Ui.tv(this, "This is what the thermal printer prints for " + inv.number +
                " \\u2014 58 mm paper, template " + (style + 1) + " (" + styleName + ").", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))
            try {
                val f = ThermalPdf.render(this, db.profile(), inv, 58, style)
                val pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                val page = renderer.openPage(0)
                val scale = 2
                val bmp = Bitmap.createBitmap(page.width * scale, page.height * scale, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close(); renderer.close(); pfd.close()

                val iv = ImageView(this)
                iv.setImageBitmap(bmp)
                iv.setBackgroundColor(Color.WHITE)
                iv.adjustViewBounds = true
                iv.scaleType = ImageView.ScaleType.FIT_CENTER
                root.addView(iv, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

                root.addView(Ui.gap(this, 10f))
                root.addView(Ui.tv(this, "Change the template, the tagline or the logo in Thermal layout and come back \\u2014 this picture follows them.",
                    11f, Ui.MUTED))
            } catch (e: Exception) {
                root.addView(Ui.tv(this, "Could not draw the preview: " + e.message, 12f, Ui.DANGER))
            }
        }
    }
}
