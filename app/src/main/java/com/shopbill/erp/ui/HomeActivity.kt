package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import com.shopbill.erp.util.Money
import java.util.Calendar

class HomeActivity : BaseActivity() {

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



            val ending = db.schemesEndingSoon(7)

            if (ending.isNotEmpty()) {

                val warn = Ui.card(this)

                warn.addView(Ui.tv(this, "Schemes ending soon", 13f, Ui.DANGER, true))

                for (e in ending) {

                    val days = ((e[2].toLong() - System.currentTimeMillis()) / (24L * 3600 * 1000)).toInt()

                    warn.addView(Ui.tv(this, e[0] + (if (e[1].isNotBlank()) "  \u00B7  " + e[1] else "") +

                        "  \u2014  ends " + (if (days <= 0) "today" else "in " + days + " day(s)"), 12f, Ui.INK))

                }

                warn.setOnClickListener { startActivity(Intent(this, SchemesActivity::class.java)) }

                root.addView(warn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

                root.addView(Ui.gap(this, 10f))

            }


            val allTiles = listOf(
                Triple("New bill", "Billing & invoice") { BillingActivity::class.java },
                Triple("Items", "Products & rates") { ItemsActivity::class.java },
                Triple("Stock", "Purchases & levels") { StockActivity::class.java },
                Triple("Reports", "GST, profit, day book") { ReportsActivity::class.java },
                Triple("Invoices", "Reprint & share") { InvoicesActivity::class.java },
                Triple("Settings", "Shop, users, backup") { SettingsActivity::class.java },
                Triple("Connect phones", "Owner & staff sync") { SyncActivity::class.java },
                Triple("Returns", "DOA & brand claims") { ReturnsActivity::class.java },
                Triple("Khata", "Customer credit") { KhataActivity::class.java },
                Triple("Schemes", "Company offers") { SchemesActivity::class.java },
                Triple("Claims", "What brands owe") { ClaimsActivity::class.java },
                Triple("Margin", "Discount & profit") { MarginActivity::class.java },
                Triple("Challans", "Goods out, no sale") { ChallansActivity::class.java },
                Triple("Company", "Outlets & GSTINs") { CompanyActivity::class.java },
                Triple("Transfers", "Stock between outlets") { TransfersActivity::class.java },
                Triple("Stock pool", "Every outlet") { PoolActivity::class.java },
                Triple("Unfinished bills", "Express to complete") { IncompleteActivity::class.java },
                Triple("Stock audit", "Count before billing") { StockCheckActivity::class.java },
                Triple("Needs attention", "What is wrong today") { ExceptionsActivity::class.java },
                Triple("How to use", "Simple guide") { HelpActivity::class.java }
            )
            // a cashier sees a short list; a manager more; the owner everything
            val allowed: List<String> = when {
                Session.isOwner() -> allTiles.map { it.first }
                Session.isManager() -> listOf("New bill", "Items", "Stock", "Invoices", "Reports", "Returns",
                    "Khata", "Transfers", "Unfinished bills", "Stock audit", "Needs attention", "Challans", "Settings", "How to use")
                else -> listOf("New bill", "Items", "Stock", "Invoices", "Stock audit", "Unfinished bills", "How to use")
            }
            val actions = allTiles.filter { allowed.contains(it.first) } { HelpActivity::class.java }
            )
            var i = 0
            while (i < actions.size) {
                val row = Ui.row(this)
                for (k in 0..1) {
                    val idx = i + k
                    if (idx >= actions.size) { row.addView(LinearLayout(this), LinearLayout.LayoutParams(0, 1, 1f)); continue }
                    val (t, sub, cls) = actions[idx]
                    val tile = Ui.card(this)
                    tile.gravity = Gravity.CENTER_VERTICAL
                    tile.addView(Ui.tv(this, t, 16f, Ui.INK, true))
                    tile.addView(Ui.gap(this, 2f))
                    tile.addView(Ui.tv(this, sub, 11f, Ui.MUTED))
                    tile.setPadding(dp(14f), dp(18f), dp(14f), dp(18f))
                    tile.setOnClickListener { startActivity(Intent(this, cls())) }
                    row.addView(tile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    if (k == 0) row.addView(Ui.gap(this, 0f).also { it.layoutParams = LinearLayout.LayoutParams(dp(10f), 1) })
                }
                root.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 10f))
                i += 2
            }

            root.addView(Ui.gap(this, 10f))
            val low = db.items(lowOnly = true, limit = 5)
            if (low.isNotEmpty()) {
                val c2 = Ui.card(this)
                c2.addView(Ui.tv(this, "Low stock", 13f, Ui.DANGER, true))
                for (it2 in low) c2.addView(Ui.kv(this, it2.fullName(), Money.qty(it2.stock) + " " + it2.unit))
                root.addView(c2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        }
    }

    override fun onResume() { super.onResume(); }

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
