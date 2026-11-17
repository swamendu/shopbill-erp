package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout

/** What needs a decision today, instead of sixty rows of numbers. */
class ExceptionsActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Needs attention", back = true) { root ->
            val list = db.exceptions()
            if (list.isEmpty()) {
                val c = Ui.card(this)
                c.addView(Ui.tv(this, "Nothing needs you today", 15f, Ui.BRAND, true))
                c.addView(Ui.tv(this, "Audits are done, no bills are pending, nothing is short and no schemes are expiring.", 12f, Ui.MUTED))
                root.addView(c)
                return@screen
            }
            root.addView(Ui.tv(this, list.size.toString() + " thing(s) need a look", 13f, Ui.MUTED))
            root.addView(Ui.gap(this, 8f))
            for (e in list) {
                val c = Ui.card(this)
                c.addView(Ui.tv(this, e[0], 14f, if (e[3] == "1") Ui.DANGER else Ui.INK, true))
                c.addView(Ui.tv(this, e[1], 12f, Ui.MUTED))
                c.setOnClickListener {
                    val target = when (e[2]) {
                        "audit" -> StockCheckActivity::class.java
                        "unfinished" -> IncompleteActivity::class.java
                        "margin" -> MarginActivity::class.java
                        "schemes" -> SchemesActivity::class.java
                        "sync" -> SettingsActivity::class.java
                        else -> null
                    }
                    if (target != null) startActivity(Intent(this, target))
                }
                root.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 8f))
            }
        }
    }
}
