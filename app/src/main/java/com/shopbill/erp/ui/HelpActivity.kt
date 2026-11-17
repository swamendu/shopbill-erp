package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout

/** A plain-language guide, written for someone who does not read much English. */
class HelpActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("How to use", back = true) { root ->
            val steps = listOf(
                "New bill" to "Sell something. Pick the item, take the money, press Save & print. The customer gets a bill.",
                "Express bill" to "When the counter is very busy. Tick Express bill, put the customer's name and phone, and save. Fill the rest later. Finance bills cannot be express.",
                "Items" to "Your products. Add a product once with its price and stock.",
                "Stock" to "Goods coming in. When a supplier delivers, record it here so your stock goes up.",
                "Opening stock check" to "Before billing, count what is on the shelf. If something is missing you will see it the same day.",
                "Unfinished bills" to "Bills that still need details. Anyone with authority can finish them.",
                "Reports" to "Your sales, profit and GST for any period.",
                "Khata" to "Customers who owe you money, and payments they make.",
                "Challans" to "Goods going out without a sale \\u2014 to another outlet, or back to the company.",
                "Transfers" to "Move stock between your outlets. You get a code, the other outlet types it.",
                "Schemes" to "Company offers: how much discount the company pays and how much you pay.",
                "Margin" to "How much money you actually kept after discounts.",
                "Settings" to "Shop details, users, backup and the sync server."
            )
            for ((title, text) in steps) {
                val c = Ui.card(this)
                c.addView(Ui.tv(this, title, 14f, Ui.INK, true))
                c.addView(Ui.tv(this, text, 12f, Ui.MUTED))
                root.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 8f))
            }
            val c = Ui.card(this)
            c.addView(Ui.tv(this, "If something goes wrong", 14f, Ui.INK, true))
            c.addView(Ui.tv(this, "Your data is safe on this phone. Take a backup from Settings every week. If the app is slow, use Refresh app in Settings \\u2014 it does not delete anything.", 12f, Ui.MUTED))
            root.addView(c)
        }
    }
}
