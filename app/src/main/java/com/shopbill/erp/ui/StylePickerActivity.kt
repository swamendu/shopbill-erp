package com.shopbill.erp.ui

import android.os.Bundle
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import com.shopbill.erp.print.EscPos
import com.shopbill.erp.print.StylePreview

/**
 * P7S25: pick the receipt header by looking at it.
 *
 * Fifteen rows, each a picture of the style as it prints on 58 mm paper, the name under it.
 * Tap one and the receipt uses it. The words were not enough - this shows the paper.
 */
class StylePickerActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Header style", back = true) { root ->
            val p = db.profile()
            val cur = (db.metaGet("rcpt.style", "0").toIntOrNull() ?: 0)
                .coerceIn(0, EscPos.STYLES.size - 1)

            root.addView(Ui.tv(this, "Tap the one you want. Each picture is how the top of the receipt prints on 58 mm paper.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))

            for (i in EscPos.STYLES.indices) {
                val card = Ui.card(this)
                val bmp = StylePreview.bitmap(i, p.name.ifBlank { "FANCY PARK" },
                    db.metaGet("rcpt.tagline", "").ifBlank { "Save more, Smile more." },
                    listOf(p.city, p.state, p.pincode).filter { it.isNotBlank() }.joinToString(" "))
                val iv = ImageView(this)
                iv.setImageBitmap(bmp)
                iv.setBackgroundColor(android.graphics.Color.WHITE)
                iv.adjustViewBounds = true
                iv.scaleType = ImageView.ScaleType.FIT_CENTER
                card.addView(iv, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(120f)))
                card.addView(Ui.tv(this, (i + 1).toString() + ".  " + EscPos.STYLES[i] +
                    (if (i == cur) "   ✓ in use" else ""), 13f,
                    if (i == cur) Ui.BRAND else Ui.INK, i == cur))
                card.setOnClickListener {
                    db.metaSet("rcpt.style", i.toString())
                    Ui.toast(this, "Header style: " + EscPos.STYLES[i])
                    finish()
                }
                root.addView(card, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 10f))
            }
        }
    }
}
