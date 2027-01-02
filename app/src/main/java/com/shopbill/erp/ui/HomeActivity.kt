package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import com.shopbill.erp.util.Money
import java.util.Calendar

class HomeActivity : BaseActivity() {

    /** P7S26: the hidden-module list the screen was built with, to notice a change on return. */
    private var hiddenWhenBuilt: Set<String>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen(profile.name.ifBlank { "ShopBill ERP" }, back = false, showLock = true) { root ->
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            val from = cal.timeInMillis
            val to = System.currentTimeMillis()
            val sales = db.salesBetween(from, to)
            val bills = db.billCountBetween(from, to)

            val card = Ui.card(this)
            card.addView(Ui.tv(this, "Today's sales", 12f, Ui.MUTED))
            card.addView(Ui.gap(this, 4f))
            card.addView(Ui.tv(this, "\u20B9" + Money.fmt(sales), 26f, Ui.INK, true))
            card.addView(Ui.gap(this, 6f))
            val r = Ui.row(this)
            r.addView(Ui.pill(this, "$bills bills"))
            r.addView(Ui.gap(this, 6f).also { it.layoutParams = LinearLayout.LayoutParams(dp(8f), 1) })
            r.addView(Ui.pill(this, "Stock value \u20B9" + Money.fmt(db.stockValue()), Ui.WHITE, Ui.MUTED))
            card.addView(r)
            root.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 16f))

            // one primary action, full width: the fastest path to a bill
            // P7S23: in an express shop the New bill button goes back to the express counter,
            // not to the full billing form - that was a one-way trip out of express billing
            val expressShop = db.metaGet("mode", "") == "express"
            // P7S28: the big button says what it does - EXPRESS BILL in an express shop
            val newBill = com.shopbill.erp.ui.design.Components.primaryButton(this,
                if (db.metaGet("mode", "") == "express") "EXPRESS BILL" else "NEW BILL") {
                startActivity(Intent(this, if (expressShop) ExpressBillingActivity::class.java
                    else BillingActivity::class.java))
            }
            root.addView(newBill, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 16f))

            root.addView(Ui.tv(this, "Quick actions", 14f, Ui.INK, true))
            root.addView(Ui.gap(this, 8f))

            db.seedCompanyStructure()

            val cur = db.currentOutlet()

            if (cur != null && Session.outletId == 0L) db.loadOutlet(cur.id)

            if (cur != null) {

                val bar = Ui.card(this)

                bar.addView(Ui.tv(this, cur.name + (if (cur.code.isNotBlank()) "  \u00B7  " + cur.code else ""), 13f, Ui.INK, true))

                bar.addView(Ui.tv(this, "Tap to switch outlet", 11f, Ui.MUTED))

                bar.setOnClickListener { switchOutlet() }

                root.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

                root.addView(Ui.gap(this, 10f))

            }


            val prof = db.profile()


            if (prof.syncUrl.isNotBlank()) {


                val pending = db.pendingChanges()


                val ageHrs = if (prof.lastSyncAt > 0) (System.currentTimeMillis() - prof.lastSyncAt) / 3600000 else 999


                if (ageHrs >= 1 || pending > 0) {


                    val warn = Ui.card(this)


                    warn.setBackgroundColor(if (ageHrs >= 24) 0xFFFFE9E6.toInt() else 0xFFFFF4E0.toInt())


                    val title = if (prof.lastSyncAt == 0L) "Not synced yet" else "Offline since "


                    val when_ = if (prof.lastSyncAt == 0L) "" else java.text.SimpleDateFormat("dd-MMM HH:mm", java.util.Locale.US).format(java.util.Date(prof.lastSyncAt))


                    warn.addView(Ui.tv(this, title + when_, 13f, Ui.INK, true))


                    warn.addView(Ui.tv(this, pending.toString() + " change(s) waiting to reach the server. Billing is not affected.", 11f, Ui.MUTED))


                    warn.setOnClickListener {


                        Ui.toast(this, "Syncing...")


                        com.shopbill.erp.util.Sync.run(this, db) { msg -> Ui.toast(this, msg); recreate() }


                    }


                    root.addView(warn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))


                    root.addView(Ui.gap(this, 10f))


                }


            }





            val groups: List<Pair<String, List<Triple<String, String, () -> java.lang.Class<*>>>>> = listOf(
                "Every day" to listOf(
                    Triple("Change demo", "Trade or role") { DemoActivity::class.java },
                    Triple("Express bill", "Fast counter bill") { ExpressBillingActivity::class.java },
                    Triple("New bill", "Billing & invoice") {
                        if (expressShop) ExpressBillingActivity::class.java else BillingActivity::class.java
                    },
                    Triple("Items", "Products & rates") { ItemsActivity::class.java },
                    Triple("Stock", "Purchases & levels") { StockActivity::class.java },
                    Triple("Invoices", "Reprint & share") { InvoicesActivity::class.java },
                    Triple("Repack", "Bag into packets") { RepackActivity::class.java }
                ),
                "Money" to listOf(
                    Triple("Reports", "GST, profit, day book") { ReportsActivity::class.java },
                    Triple("Day close", "Galla milao") { DayCloseActivity::class.java },
                    Triple("Ledger", "Books that balance") { LedgerActivity::class.java },
                    Triple("Day book", "Every entry, by day") { DayBookActivity::class.java },
                    Triple("Reconcile", "Books vs bills") { ReconcileActivity::class.java },
                    Triple("Ageing", "How old the dues are") { AgeingActivity::class.java },
                    Triple("Expiry", "What goes off first") { ExpiryActivity::class.java },
                    Triple("Labels", "Shelf stickers") { LabelActivity::class.java },
                    Triple("Wastage", "Write-off & batches") { WastageActivity::class.java },
                    Triple("Recipes", "Made in-house") { RecipeActivity::class.java },
                    Triple("Party slabs", "Rates by buyer") { PartySlabsActivity::class.java },
                    Triple("Routes", "The day's beat") { RouteActivity::class.java },
                    Triple("Dashboard", "The whole shop") { DashboardActivity::class.java },
                    Triple("Cash book", "The drawer, line by line") { CashBookActivity::class.java },
                    Triple("Margin", "Discount & profit") { MarginActivity::class.java },
                    Triple("Khata", "Customer credit") { KhataActivity::class.java },
                ),
                "Outlets" to listOf(
                    Triple("Company", "Outlets & GSTINs") { CompanyActivity::class.java },
                    Triple("Transfers", "Stock between outlets") { TransfersActivity::class.java },
                    Triple("Stock pool", "Every outlet") { PoolActivity::class.java },
                    Triple("Challans", "Goods out, no sale") { ChallansActivity::class.java }
                ),
                "Checks" to listOf(
                    Triple("Needs attention", "What is wrong today") { ExceptionsActivity::class.java },
                    Triple("Stock audit", "Count before billing") { StockCountActivity::class.java },
                    Triple("Unfinished bills", "Express to complete") { IncompleteActivity::class.java },
                    Triple("Returns", "DOA & brand claims") { ReturnsActivity::class.java }
                ),
                "Setup" to listOf(
                    Triple("Settings", "Shop, users, backup") { SettingsActivity::class.java },
                    Triple("Books setup", "Opening & locks") { BooksSetupActivity::class.java },
                    Triple("Connect phones", "Owner & staff sync") { SyncActivity::class.java },
                    Triple("How to use", "Simple guide") { HelpActivity::class.java },
                    Triple("What it does not do", "Real gaps") { LimitsActivity::class.java },
                    Triple("Self check", "Do the books add up") { SelfCheckActivity::class.java },
                    Triple("Printer", "58 mm thermal") { PrinterActivity::class.java },
                    Triple("Thermal layout", "Logo, style, paper") { ThermalLogoActivity::class.java },
                    Triple("Modules", "Switch tiles on or off") { ModulesActivity::class.java }
                )
            )
            val cashierGroups = listOf("Every day", "Checks")
            val managerGroups = listOf("Every day", "Money", "Outlets", "Checks", "Setup")
            val visible = when {
                Session.isOwner() -> groups
                Session.isManager() -> groups.filter { managerGroups.contains(it.first) }
                else -> groups.filter { cashierGroups.contains(it.first) }
                    .map { g -> g.first to g.second.filter { it.first in listOf("New bill", "Items", "Stock", "Invoices", "Stock audit", "Unfinished bills") } }
            }
            // P7S20: a module switched off in Modules simply is not drawn. The core - the
            // counter, items, invoices, settings, printer - has no switch and never hides.
            val hidden = db.hiddenModules()
            hiddenWhenBuilt = hidden
            val shown = (if (com.shopbill.erp.BuildConfig.DEMO_APP) visible
                else visible.map { g -> g.first to g.second.filter { it.first != "Change demo" } })
                .map { g -> g.first to g.second.filter { it.first in Modules.always || it.first !in hidden } }
                .filter { it.second.isNotEmpty() }
            for ((title, tiles) in shown) {
                if (tiles.isEmpty()) continue
                root.addView(Ui.tv(this, title, 13f, Ui.MUTED, true))
                root.addView(Ui.gap(this, 6f))
                var i = 0
                while (i < tiles.size) {
                    val row = Ui.row(this)
                    for (k in 0..1) {
                        val idx = i + k
                        if (idx >= tiles.size) {
                            row.addView(android.view.View(this), LinearLayout.LayoutParams(0, 1, 1f))
                            continue
                        }
                        val (t, sub, cls) = tiles[idx]
                        val tile = Ui.card(this)
                        tile.addView(Ui.tv(this, t, 15f, Ui.INK, true))
                        tile.addView(Ui.tv(this, sub, 11f, Ui.MUTED))
                        tile.setOnClickListener { startActivity(android.content.Intent(this, cls())) }
                        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        lp.setMargins(dp(4f), 0, dp(4f), 0)
                        row.addView(tile, lp)
                    }
                    root.addView(row)
                    root.addView(Ui.gap(this, 8f))
                    i += 2
                }
                root.addView(Ui.gap(this, 10f))
            }

            if (com.shopbill.erp.BuildConfig.DEMO_APP) {
                val h = Ui.card(this)
                h.addView(Ui.tv(this, "Demo data", 13f, Ui.INK, true))
                for ((k, v) in db.demoHealth()) h.addView(Ui.kv(this, k, v))
                h.setOnClickListener {
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Rebuild this demo")
                        .setMessage("This clears the sample shop and builds it again from scratch.")
                        .setPositiveButton("Rebuild") { _, _ -> db.repairDemo(); recreate() }
                        .setNegativeButton("Cancel", null).show()
                }
                h.addView(Ui.tv(this, "Tap to rebuild the demo data.", 11f, Ui.MUTED))
                root.addView(h)
                root.addView(Ui.gap(this, 10f))
            }
            val low = db.items(lowOnly = true, limit = 5)
            if (low.isNotEmpty()) {
                val c2 = Ui.card(this)
                c2.addView(Ui.tv(this, "Low stock", 13f, Ui.DANGER, true))
                for (it2 in low) c2.addView(Ui.kv(this, it2.fullName(), Money.qty(it2.stock) + " " + it2.unit))
                root.addView(c2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        }
    }

    override fun topBarAction(): Pair<String, () -> Unit>? =
        if (com.shopbill.erp.BuildConfig.DEMO_APP)
            "EXIT" to {
                android.app.AlertDialog.Builder(this)
                    .setTitle("Exit demo mode?")
                    .setMessage("You can pick another trade, or see the app as a different person \u2014 owner, area manager, outlet manager, sales user, duty manager or stock manager.")
                    .setPositiveButton("Yes, exit demo") { _, _ ->
                        startActivity(android.content.Intent(this, DemoActivity::class.java))
                        finish()
                    }
                    .setNegativeButton("Stay", null)
                    .show()
            }
        else null

    /** P7S26: a module switched off in Modules must go from Home at once, not after a restart. */
    override fun onResume() {
        super.onResume()
        val now = db.hiddenModules()
        if (hiddenWhenBuilt != null && now != hiddenWhenBuilt) recreate()
    }

    override fun onBackPressed() {
        val isDemo = com.shopbill.erp.BuildConfig.DEMO_APP || db.profile().demoMode
        android.app.AlertDialog.Builder(this)
            .setTitle(if (isDemo) "Exit ShopBill Demo?" else "Close ShopBill?")
            .setMessage(if (isDemo)
                "Your demo data is saved on this phone, so you can come back to it. Nothing is sent anywhere."
            else
                "Your data stays on this phone. Closing the app does not delete anything.")
            .setPositiveButton("Yes, exit") { _, _ -> backupThenExit() }
            .setNegativeButton("No", null)
            .show()
    }

    private fun backupThenExit() {
        Ui.toast(this, "Backing up before exiting \u2026")
        try {
            val f = java.io.File(filesDir, "exit-backup.json")
            f.writeText(db.exportJson())
        } catch (e: Exception) { }
        android.os.Handler(mainLooper).postDelayed({ finishAffinity() }, 700)
    }

    private fun switchOutlet() {
        val list = db.outlets()
        if (list.size < 2) { startActivity(Intent(this, CompanyActivity::class.java)); return }
        val names = list.map { it.name + (if (it.code.isNotBlank()) "  (" + it.code + ")" else "") }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Which outlet?").setItems(names) { _, which ->
            val target = list[which]
            db.stashOutlet()
            db.loadOutlet(target.id)
            Session.outletName = target.name
            recreate()
        }.setNegativeButton("Cancel", null).show()
    }
}
