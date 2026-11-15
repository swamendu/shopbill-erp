package com.shopbill.erp.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.widget.ImageView
import android.widget.LinearLayout
import java.io.File

/** Renders the invoice PDF inside the app, page by page, with no external viewer. */
class PdfViewerActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("path") ?: ""
        val title = intent.getStringExtra("title") ?: "Bill preview"
        val f = File(path)
        screen(title, back = true) { body ->
            if (!f.exists()) {
                body.addView(Ui.tv(this, "This PDF is not on the phone any more.", 13f, Ui.MUTED))
                return@screen
            }
            try {
                val pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                val targetW = resources.displayMetrics.widthPixels - dp(24f)
                for (i in 0 until renderer.pageCount) {
                    val page = renderer.openPage(i)
                    val h = (page.height.toFloat() * targetW / page.width).toInt()
                    val bmp = Bitmap.createBitmap(targetW, maxOf(1, h), Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    val iv = ImageView(this)
                    iv.setImageBitmap(bmp)
                    iv.adjustViewBounds = true
                    iv.setBackgroundColor(Color.WHITE)
                    body.addView(iv, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    body.addView(Ui.gap(this, 12f))
                }
                renderer.close()
                pfd.close()
            } catch (e: Exception) {
                body.addView(Ui.tv(this, "Could not open the preview: " + (e.message ?: "unknown"), 12f, Ui.DANGER))
            }
        }
    }
}
