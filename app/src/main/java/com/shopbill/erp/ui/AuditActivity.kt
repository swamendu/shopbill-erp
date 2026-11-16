package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Who did what: cancellations, deletions, khata payments and other changes. */
class AuditActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Activity log", back = true) { root ->
            root.addView(Ui.tv(this, "Every change that affects money or data, newest first, with the name of the person who made it.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))
            val log = db.auditLog()
            if (log.isEmpty()) {
                val card = Ui.card(this)
                card.addView(Ui.tv(this, "Nothing recorded yet", 14f, Ui.INK, true))
                card.addView(Ui.tv(this, "Cancelling a bill, deleting an item or taking a khata payment will appear here.", 12f, Ui.MUTED))
                root.addView(card)
                return@screen
            }
            val df = SimpleDateFormat("dd-MMM-yy HH:mm", Locale.US)
            for (r in log) {
                val card = Ui.card(this)
                card.addView(Ui.tv(this, r[2], 13f, Ui.INK, true))
                if (r[3].isNotBlank()) card.addView(Ui.tv(this, r[3], 12f, Ui.MUTED))
                card.addView(Ui.tv(this, r[1] + "  \u00B7  " + df.format(Date(r[0].toLong())), 11f, Ui.MUTED))
                root.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 6f))
            }
        }
    }
}
