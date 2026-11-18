package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout

/** The demo picker: choose a trade, choose the role you want to see, start. */
class DemoActivity : BaseActivity() {

    private val trades = arrayOf("Mobile shop", "Electronics & appliances", "Grocery / kirana",
        "Chaat & food counter", "Sweet shop", "Variety / general store",
        "Gift & fancy shop", "Hardware", "Computer peripherals")
    private val tradeKeys = arrayOf("mobile", "electronics", "grocery", "chaat", "sweet", "variety", "gift", "hardware", "computers")
    private val roleNames = arrayOf("Owner", "Area manager", "Outlet manager",
        "Sales user", "Duty manager", "Stock manager")
    private val roleKeys = arrayOf("OWNER", "AREA", "MANAGER", "CASHIER", "DUTY", "STOCK")
    private val roleHelp = arrayOf(
        "Sees the whole company",
        "Sees 4 or 5 outlets",
        "Sees one outlet",
        "Bills and adds stock",
        "Covers when the manager is away",
        "Audits and controls stock")

    private var trade = -1
    private var role = -1
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        trade = intent.getIntExtra("trade", -1)
        role = intent.getIntExtra("role", -1)
        screen("ShopBill Demo", back = true, footer = { bar ->
            val start = Ui.btn(this, "Start the demo", true)
            start.setOnClickListener { startDemo() }
            bar.addView(start)
        }) { root ->
            root.addView(Ui.tv(this, "Try ShopBill with sample data. Nothing here is your shop, and no bill can be printed or shared.", 12f, Ui.MUTED))
            val manual = Ui.btn(this, "How to use this demo", false)
            manual.setOnClickListener { demoManual() }
            root.addView(manual, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 12f))
            list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(list)
            render()
        }
    }

    private fun demoManual() {
        val text = """
            WHAT THIS APP IS
            ShopBill Demo is a practice copy of ShopBill ERP. It is filled with sample shops, sample items and sample bills. Nothing you do here touches a real shop, and no bill can be printed, downloaded or shared.

            HOW TO USE IT
            1. Pick a trade at the top - mobile, electronics, grocery, chaat, sweet, variety, gift or hardware.
            2. Pick who you want to see the app as. The app changes completely: a sales user sees seven tiles, an owner sees everything.
            3. Press Start the demo. It builds a fresh sample shop for that trade and that role.
            4. A "?" appears at the top of every screen. Tap it any time to read what that screen does.
            5. EXIT at the top right brings you back here to pick another trade or another role.
            6. In the main app, the same screens hold your real data.

            WHAT IS SAMPLE DATA
            - The shop, the outlets, the items, the bills, the customers, the suppliers and the schemes are all invented.
            - GSTINs start with 21DEMO so they can never be mistaken for real ones.
            - Bills are view-only on purpose: a practice bill must never be passed off as a real one.

            THE SIX ROLES
            Owner - the whole company, all outlets, margin, claims, users and settings.
            Area manager - four or five outlets and their exceptions, nothing outside that.
            Outlet manager - one outlet: billing, stock, returns, finishing other people's bills.
            Sales user - bills and adds stock. Cannot cancel a bill, approve a discount or see reports.
            Duty manager - manager cover when the manager is away. Every action is marked in the activity log.
            Stock manager - raises audits, counts stock, countersigns shortages. Cannot approve discounts.

            WHEN YOU ARE DONE
            Press EXIT and try another trade, or install ShopBill ERP and set up your real shop.
        """.trimIndent()
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("How to use this demo")
            .setMessage(text)
            .setPositiveButton("Got it", null)
            .show()
    }

    private fun render() {
        list.removeAllViews()

        list.addView(Ui.tv(this, "1. Choose a trade", 14f, Ui.INK, true))
        list.addView(Ui.gap(this, 6f))
        var i = 0
        while (i < trades.size) {
            val row = Ui.row(this)
            for (k in 0..1) {
                val idx = i + k
                if (idx >= trades.size) { row.addView(android.view.View(this), LinearLayout.LayoutParams(0, 1, 1f)); continue }
                val sel = trade == idx
                val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12f), dp(10f), dp(12f), dp(10f)) }
                c.background = Ui.rounded(if (sel) Ui.SOFT else Ui.WHITE, 10f, this, if (sel) 2 else 1, if (sel) Ui.BRAND else Ui.LINE)
                c.addView(Ui.tv(this, trades[idx], 12f, Ui.INK, true))
                c.setOnClickListener { trade = idx; render() }
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                lp.setMargins(dp(4f), dp(4f), dp(4f), dp(4f))
                row.addView(c, lp)
            }
            list.addView(row)
            i += 2
        }

        list.addView(Ui.gap(this, 14f))
        list.addView(Ui.tv(this, "2. See the app as", 14f, Ui.INK, true))
        list.addView(Ui.gap(this, 6f))
        for (r in roleNames.indices) {
            val sel = role == r
            val c = Ui.card(this)
            c.background = Ui.rounded(if (sel) Ui.SOFT else Ui.WHITE, 10f, this, if (sel) 2 else 1, if (sel) Ui.BRAND else Ui.LINE)
            c.addView(Ui.tv(this, roleNames[r], 13f, Ui.INK, true))
            c.addView(Ui.tv(this, roleHelp[r], 11f, Ui.MUTED))
            c.setOnClickListener { role = r; render() }
            list.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            list.addView(Ui.gap(this, 6f))
        }

        if (trade >= 0 && role >= 0) {
            list.addView(Ui.gap(this, 6f))
            list.addView(Ui.tv(this, "Ready: " + trades[trade] + " as " + roleNames[role], 12f, Ui.BRAND, true))
        } else {
            list.addView(Ui.tv(this, "Pick a trade and a role, then press Start.", 12f, Ui.MUTED))
        }
    }

    private fun startDemo() {
        if (trade < 0) { Ui.toast(this, "Choose a trade first"); return }
        if (role < 0) { Ui.toast(this, "Choose who you want to see the app as"); return }
        db.seedDemo(tradeKeys[trade])
        Session.role = roleKeys[role]
        Session.user = roleNames[role]
        Session.brand = if (roleKeys[role] == "CASHIER" && tradeKeys[trade] == "mobile") "SAMSUNG" else ""
        Session.outletId = 0
        startActivity(Intent(this, HomeActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }
}
