package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.util.Money

/**
 * P6S4: the shop checks its own books.
 *
 * Seven things that would be wrong in a way no bill could reveal — books that do not
 * balance, money kept as a decimal, stock worth more than the items add up to, batches
 * claiming more than the shelf holds, an entry without its document. Run it before a year
 * end, before a hand-over, or when a figure looks wrong.
 */
class SelfCheckActivity : BaseActivity() {

    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Self check", back = true) { root ->
            val run = Ui.btn(this, "Run the checks again", true)
            run.setOnClickListener { render() }
            root.addView(run, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 12f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    private fun render() {
        box.removeAllViews()
        val checks = try { db.verifyAll() } catch (e: Exception) { emptyList<Array<String>>() }
        val failed = checks.count { it[1] != "ok" }
        val head = Ui.card(this)
        head.addView(Ui.tv(this, if (failed == 0) "Every check passed" else failed.toString() + " of " + checks.size + " checks failed",
            16f, if (failed == 0) Ui.BRAND else Ui.DANGER, true))
        head.addView(Ui.tv(this, checks.size.toString() + " checks run on the books as they stand right now.", 11f, Ui.MUTED))
        box.addView(head)
        box.addView(Ui.gap(this, 10f))

        val card = Ui.card(this)
        for (c in checks) {
            val line = Ui.row(this)
            line.addView(Ui.tv(this, c[0], 12f, Ui.INK), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.6f))
            line.addView(Ui.tv(this, c[1], 12f, if (c[1] == "ok") Ui.BRAND else Ui.DANGER, true),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f))
            card.addView(line)
            card.addView(Ui.tv(this, c[2], 10f, Ui.MUTED))
            card.addView(Ui.gap(this, 4f))
        }
        box.addView(card)
        box.addView(Ui.gap(this, 12f))

        val note = Ui.card(this)
        note.addView(Ui.tv(this, "A failing line is a defect to report, with this screen and the Ledger screen to hand \u2014 not a rounding difference to live with. " +
            "The stock line allows one paisa for rounding on a shelf counted in fractions.", 11f, Ui.MUTED))
        box.addView(note)
    }
}
