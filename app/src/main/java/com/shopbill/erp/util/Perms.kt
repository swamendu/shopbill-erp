package com.shopbill.erp.util

/**
 * What a person may do, decided by the owner rather than implied by a job title.
 * A role is only a starting point: it pre-ticks a sensible set which the owner then edits.
 */
object Perms {

    // key, label, group
    val ALL: List<Triple<String, String, String>> = listOf(
        Triple("bill", "Make a bill", "Billing"),
        Triple("express", "Make an express bill", "Billing"),
        Triple("anyBrand", "Bill any brand", "Billing"),
        Triple("unbranded", "Bill items with no brand", "Billing"),
        Triple("discount", "Give a discount", "Billing"),
        Triple("belowLanding", "Discount below the landing price", "Billing"),
        Triple("credit", "Sell on credit (khata)", "Billing"),
        Triple("void", "Cancel a bill", "Billing"),
        Triple("completeOthers", "Finish someone else's bill", "Billing"),

        Triple("stockView", "See stock", "Stock"),
        Triple("purchase", "Record a purchase", "Stock"),
        Triple("adjust", "Adjust stock", "Stock"),
        Triple("audit", "Do the stock audit", "Stock"),
        Triple("transfer", "Move stock between outlets", "Stock"),
        Triple("challan", "Issue a delivery challan", "Stock"),

        Triple("reports", "See reports", "Money"),
        Triple("margin", "See margin and profit", "Money"),
        Triple("khata", "Record khata payments", "Money"),
        Triple("schemes", "Manage schemes and claims", "Money"),

        Triple("items", "Add or change items", "Admin"),
        Triple("users", "Manage users", "Admin"),
        Triple("settings", "Open settings", "Admin"),
        Triple("backup", "Back up and restore", "Admin"),
        Triple("company", "Manage outlets and GSTINs", "Admin"),
        Triple("sync", "Set up server sync", "Admin"),
        Triple("outletLoan", "Allow someone to bill at another outlet", "Admin")
    )

    private val SALES = setOf("bill", "express", "stockView")
    private val MANAGER = setOf("bill", "express", "anyBrand", "unbranded", "discount", "credit", "void",
        "completeOthers", "stockView", "purchase", "adjust", "audit", "transfer", "challan",
        "reports", "margin", "khata", "schemes", "items", "outletLoan")
    private val DUTY = setOf("bill", "express", "anyBrand", "unbranded", "discount", "credit",
        "completeOthers", "stockView", "purchase", "adjust", "audit", "khata")
    private val STOCKMGR = setOf("stockView", "purchase", "adjust", "audit", "transfer", "challan", "outletLoan")

    fun preset(role: String): Set<String> = when (role) {
        "OWNER" -> ALL.map { it.first }.toSet()
        "AREA" -> MANAGER
        "MANAGER" -> MANAGER
        "DUTY" -> DUTY
        "STOCK" -> STOCKMGR
        else -> SALES
    }

    fun parse(text: String): Set<String> =
        if (text.isBlank()) emptySet() else text.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun join(keys: Set<String>): String = keys.joinToString(",")

    fun label(key: String): String = ALL.firstOrNull { it.first == key }?.second ?: key

    fun groups(): List<String> = ALL.map { it.third }.distinct()
}
