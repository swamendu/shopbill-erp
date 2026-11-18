package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/** Shown while the demo builds itself, so the screen never goes white. */
class DemoBuildActivity : BaseActivity() {

    private val trades = arrayOf("Mobile shop", "Electronics & appliances", "Grocery / kirana",
        "Chaat & food counter", "Sweet shop", "Variety / general store",
        "Gift & fancy shop", "Hardware", "Computer peripherals")
    private val tradeKeys = arrayOf("mobile", "electronics", "grocery", "chaat", "sweet", "variety", "gift", "hardware", "computers")
    private val roleNames = arrayOf("Owner", "Area manager", "Outlet manager",
        "Sales user", "Duty manager", "Stock manager")
    private val roleKeys = arrayOf("OWNER", "AREA", "MANAGER", "CASHIER", "DUTY", "STOCK")

    private lateinit var stepView: TextView
    private lateinit var bar: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val trade = intent.getIntExtra("trade", 0)
        val role = intent.getIntExtra("role", 0)
        val started = System.currentTimeMillis()

        screen("Building your demo", back = false) { root ->
            root.addView(Ui.gap(this, 30f))
            root.addView(Ui.tv(this, trades.getOrElse(trade) { "Demo shop" }, 24f, Ui.INK, true))
            root.addView(Ui.gap(this, 6f))
            root.addView(Ui.tv(this, "seen as " + roleNames.getOrElse(role) { "Owner" }, 15f, Ui.BRAND, true))
            root.addView(Ui.gap(this, 26f))

            bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                isIndeterminate = false
                max = 100
                progress = 5
            }
            root.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(6f)))
            root.addView(Ui.gap(this, 14f))

            stepView = Ui.tv(this, "Starting\u2026", 13f, Ui.MUTED)
            root.addView(stepView)
            root.addView(Ui.gap(this, 26f))
            root.addView(Ui.tv(this, "This takes a few seconds. We are writing a full year of sample trading: stock, bills, khata, challans and company schemes.", 11f, Ui.MUTED))

            // paint this screen first, then do the work off the UI thread
            Handler(Looper.getMainLooper()).postDelayed({
                Thread {
                    var failure: String? = null
                    try {
                        com.shopbill.erp.data.Db.seedStep = { step ->
                            runOnUiThread {
                                stepView.text = step
                                bar.progress = (bar.progress + 11).coerceAtMost(95)
                            }
                        }
                        db.seedDemo(tradeKeys.getOrElse(trade) { "mobile" })
                        com.shopbill.erp.data.Db.seedStep = null
                    } catch (e: Throwable) {
                        failure = e.message ?: e.toString()
                    }
                    val elapsed = System.currentTimeMillis() - started
                    val wait = (900 - elapsed).coerceAtLeast(0)
                    Handler(Looper.getMainLooper()).postDelayed({
                        if (failure == null) {
                            Session.role = roleKeys.getOrElse(role) { "OWNER" }
                            Session.user = roleNames.getOrElse(role) { "Owner" }
                            Session.brand = if (roleKeys.getOrElse(role) { "" } == "CASHIER" && tradeKeys.getOrElse(trade) { "" } == "mobile") "SAMSUNG" else ""
                            Session.outletId = 0
                            bar.progress = 100
                            startActivity(Intent(this, HomeActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            })
                            finish()
                        } else {
                            stepView.text = "Could not build the demo: " + failure
                            stepView.setTextColor(Ui.DANGER)
                            bar.progress = 0
                        }
                    }, wait)
                }.start()
            }, 120)
        }
    }
}
