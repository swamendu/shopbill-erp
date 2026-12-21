package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout

/**
 * P6S2: what this app does not do.
 *
 * A shopkeeper should learn a gap from a list like this, on a quiet afternoon, and not
 * from a customer standing at the counter. Every line says what is missing and what to do
 * instead, and the list is data held by the app, not prose on a screen — so a limit that
 * gets built is taken off it, and the build fails if a resolved one is still advertised.
 */
class LimitsActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("What it does not do", back = true) { root ->
            root.addView(Ui.tv(this, "Everything below is a real gap, not a setting you have not found. Each line says what to do instead.", 11f, Ui.MUTED))
            root.addView(Ui.gap(this, 12f))

            val limits = try { db.knownLimits() } catch (e: Exception) { emptyList<Array<String>>() }
            var lastArea = ""
            var card = Ui.card(this)
            for (l in limits) {
                if (l[0] != lastArea) {
                    if (lastArea.isNotBlank()) {
                        root.addView(card)
                        root.addView(Ui.gap(this, 10f))
                        card = Ui.card(this)
                    }
                    lastArea = l[0]
                    card.addView(Ui.tv(this, l[0], 13f, Ui.INK, true))
                }
                card.addView(Ui.tv(this, l[1], 12f, Ui.INK))
                card.addView(Ui.tv(this, l[2], 11f, Ui.MUTED))
                card.addView(Ui.gap(this, 6f))
            }
            root.addView(card)
            root.addView(Ui.gap(this, 12f))

            val note = Ui.card(this)
            note.addView(Ui.tv(this, "If one of these costs you money in the way you actually trade, say so — a gap you hit every week is worth more than a feature nobody asked for.", 11f, Ui.MUTED))
            root.addView(note)
        }
    }
}
