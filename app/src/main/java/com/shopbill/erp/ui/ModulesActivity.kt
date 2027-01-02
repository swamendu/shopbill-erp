package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout

/**
 * P7S20: which modules this shop actually uses.
 *
 * The Home screen carries 37 tiles; most shops use six. A switch here hides a tile. It
 * hides a screen and nothing else: no data is deleted, no calculation changes, and the
 * tile is back the moment the switch goes on again. The core - the counter, the items,
 * the invoices, settings, the printer and backup - has no switch at all, so a shop can
 * never switch off the thing that takes money or the thing that gets its data back.
 */
object Modules {
    /** No switch: the counter, the catalogue, the bills, settings, the printer, backup. */
    val always = setOf(
        "New bill", "Express bill", "Items", "Invoices", "Settings", "Printer", "Thermal layout",
        "Self check", "Books setup", "How to use", "What it does not do",
        "Connect phones", "Modules", "Change demo"
    )

    /** Everything else, in the order Home shows it. */
    val optional = listOf(
        "Stock", "Repack",
        "Reports", "Day close", "Ledger", "Day book", "Reconcile", "Ageing", "Expiry",
        "Labels", "Wastage", "Recipes", "Party slabs", "Routes", "Dashboard", "Cash book",
        "Margin", "Khata",
        "Company", "Transfers", "Stock pool", "Challans",
        "Needs attention", "Stock audit", "Unfinished bills", "Returns"
    )

    /** A counter that only bills: every optional module off. */
    val expressCounter: Set<String> = optional.toSet()

    /** A kirana shop that keeps stock and closes the day, without the books machinery. */
    val kirana: Set<String> = optional.toSet() - setOf("Stock", "Repack", "Reports", "Day close", "Khata", "Expiry")
}

class ModulesActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Modules", back = true) { root ->
            if (!Session.isOwner()) {
                root.addView(Ui.tv(this, "Only the owner can change which modules this shop shows.", 13f, Ui.DANGER))
                return@screen
            }
            root.addView(Ui.tv(this, "A switch hides the tile on Home. Nothing is deleted and no bill is calculated differently \u2014 switch it back on and everything is where it was.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))

            val hidden = db.hiddenModules()

            val presets = Ui.row(this)
            val pExpress = Ui.btn(this, "Express counter", false)
            pExpress.setOnClickListener { db.setHiddenModules(Modules.expressCounter); recreate() }
            val pKirana = Ui.btn(this, "Kirana", false)
            pKirana.setOnClickListener { db.setHiddenModules(Modules.kirana); recreate() }
            val pFull = Ui.btn(this, "Show all", false)
            pFull.setOnClickListener { db.setHiddenModules(emptySet()); recreate() }
            presets.addView(pExpress, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            presets.addView(pKirana, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            presets.addView(pFull, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(presets)
            root.addView(Ui.gap(this, 12f))

            root.addView(Ui.tv(this, "Always on", 13f, Ui.INK, true))
            val core = Ui.card(this)
            core.addView(Ui.tv(this, Modules.always.sorted().joinToString("  \u00b7  "), 11f, Ui.MUTED))
            root.addView(core)
            root.addView(Ui.gap(this, 12f))

            root.addView(Ui.tv(this, "Your modules", 13f, Ui.INK, true))
            root.addView(Ui.gap(this, 6f))
            val card = Ui.card(this)
            for (m in Modules.optional) {
                val cb = Ui.check(this, m, m !in hidden) { on ->
                    val now = db.hiddenModules().toMutableSet()
                    if (on) now.remove(m) else now.add(m)
                    db.setHiddenModules(now)
                }
                card.addView(cb)
            }
            root.addView(card)
            root.addView(Ui.gap(this, 12f))

            val note = Ui.card(this)
            note.addView(Ui.tv(this, "Hiding is not security: a hidden module's data still exists. To keep something from a cashier, change the person's role, not this switch.", 11f, Ui.MUTED))
            root.addView(note)
        }
    }
}
