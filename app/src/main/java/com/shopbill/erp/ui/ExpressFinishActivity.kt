package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout

/**
 * P7S26: the second half of the express setup - the printer and the receipt, done once.
 *
 * The shop details were the first screen. This one carries the two things a counter needs
 * before its first bill: a printer it can reach, and the look of the receipt (the thermal
 * logo and the header style). Everything can be changed later from Settings, but a shop
 * that sets it up here never has to look for it.
 */
class ExpressFinishActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Printer and receipt", back = true) { root ->
            root.addView(Ui.tv(this, "One-time setup. You can change any of this later from Settings.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 12f))

            val prn = db.defaultPrinter(Session.outletId)
            val printerCard = Ui.card(this)
            printerCard.addView(Ui.tv(this, "Printer", 14f, Ui.INK, true))
            printerCard.addView(Ui.tv(this,
                if (prn == null) "No printer yet. Pair it in Android Bluetooth, then add it here and send a test line."
                else "Default printer: " + prn[1] + ". A bill prints on it with no question asked.",
                12f, Ui.MUTED))
            root.addView(printerCard)
            root.addView(Ui.gap(this, 8f))

            val bPrinter = Ui.btn(this, if (prn == null) "Add a printer and send a test line" else "Printers and test line", true)
            bPrinter.setOnClickListener {
                startActivity(Intent(this, PrinterActivity::class.java))
            }
            root.addView(bPrinter, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 12f))

            val lookCard = Ui.card(this)
            lookCard.addView(Ui.tv(this, "Receipt look", 14f, Ui.INK, true))
            lookCard.addView(Ui.tv(this, "The thermal logo is your picture turned into black-and-white dots; the header style is the look of the top of the receipt. Both are previewed before you choose.", 12f, Ui.MUTED))
            root.addView(lookCard)
            root.addView(Ui.gap(this, 8f))

            val bLogo = Ui.btn(this, "Thermal layout \u2014 logo, template, paper", false)
            bLogo.setOnClickListener {
                startActivity(Intent(this, ThermalLogoActivity::class.java))
            }
            root.addView(bLogo, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 16f))

            val go = Ui.btn(this, "Start billing", true)
            go.setOnClickListener {
                startActivity(Intent(this, ExpressBillingActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                })
                finish()
            }
            root.addView(go, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 10f))

            root.addView(Ui.tv(this, "Without a printer the bill still saves; it prints later from Invoices.", 11f, Ui.MUTED))
        }
    }
}
