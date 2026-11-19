package com.shopbill.erp.util

/** Plain-language explanations shown once per screen inside the demo app. */
object DemoHelp {

    val text = mapOf(
        "New bill" to "",
        "Items" to "Your products. Add a phone once, paste its IMEIs, and the app knows exactly which handsets you hold. Prices live here: MRP is the legal ceiling, MOP is what the company wants you to sell at, landing price is what the stock cost you.",
        "Stock" to "Goods coming in. When a supplier delivers, record it here and your stock goes up. Suppliers are saved, so next time the GSTIN fills itself in.",
        "Reports" to "Sales, profit and GST for any period. If your shop is registered as composition, the financial-year ceiling appears at the top.",
        "Invoices" to "Every bill you have made. Tap one to look at it again. In the demo, printing and sharing are switched off.",
        "Khata" to "Customers who owe you money. Record a payment and the app settles the oldest bills first.",
        "Schemes" to "Company offers. Each scheme says how much the company pays and how much you pay, separately for cash and for finance. Below it, the volume incentives the company pays you per unit.",
        "Claims" to "Money the companies still owe you for schemes and upgrade offers. When a credit note arrives, record it and the outstanding drops.",
        "Margin" to "What the shop actually kept, and how much of your own money went out as discount.",
        "Challans" to "Goods leaving the shop with no sale: to another outlet, back to the company, or out on approval. Stock goes down; it comes back when the goods return.",
        "Company" to "The shape of the business: registrations, outlets under each, and the DMS codes the brands assign. The tree at the top shows who reports to whom.",
        "Transfers" to "Move stock between outlets of the same registration. You get a code and a QR; the other outlet enters it and the stock lands there. No internet needed.",
        "Stock pool" to "What every outlet holds, with the time it was last reported. A number from ten minutes ago is worth acting on; one from yesterday is a guess.",
        "Unfinished bills" to "Express bills still waiting for their details. Anyone with authority can finish them, even if the person who billed has left.",
        "Stock audit" to "Count the shelf before billing. Scan every IMEI; anything not scanned counts as missing and a manager countersigns it.",
        "Needs attention" to "Everything that is wrong today, worst first. Each line takes you to the screen that fixes it.",
        "Settings" to "Shop details, users, backup, and the sync server. In the demo, the sync and backup options are disabled.",
        "Returns" to "A handset coming back as dead on arrival, and the claim that follows it to the brand.",
        "Help" to "This guide.",
        "How to use" to "One line on every part of the app, written plainly."
    )

    /** The counter help, worded for what this shop actually sells. */
    fun newBillText(hasFinance: Boolean, hasSerials: Boolean): String {
        val money = if (hasFinance) "Cash, UPI, Card, Credit or Finance" else "Cash, UPI, Card or Credit"
        val express = if (hasSerials)
            "Tick Express bill when the counter is busy: it saves with just the name, phone and IMEI, and you finish the details later from Unfinished bills."
        else
            "Tick Express bill when the counter is busy: it saves with just the name and phone, and you finish the details later from Unfinished bills."
        return "This is the counter. Pick or scan an item, take the money in the " + money +
            " boxes, and save. In the demo the bill is saved but cannot be printed or shared.\n\n" + express
    }

    fun forTitle(title: String): String? {
        val clean = title.substringBefore(" \u00B7").trim()
        return text[clean]
    }
}
