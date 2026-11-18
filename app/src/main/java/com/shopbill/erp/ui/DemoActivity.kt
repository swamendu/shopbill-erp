package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout

/** The demo picker: choose a trade, choose the role you want to see, start. */
class DemoActivity : BaseActivity() {

    private val trades = arrayOf("Mobile shop", "Electronics & appliances", "Grocery / kirana",
        "Chaat & food counter", "Sweet shop", "Variety / general store",
        "Gift & fancy shop", "Hardware")
    private val tradeKeys = arrayOf("mobile", "electronics", "grocery", "chaat", "sweet", "variety", "gift", "hardware")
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
            root.addView(Ui.gap(this, 12f))
            list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(list)
            render()
        }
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
