package com.shopbill.erp.data

data class ShopProfile(
    var name: String = "",
    var addr1: String = "",
    var addr2: String = "",
    var city: String = "",
    var state: String = "",
    var pincode: String = "",
    var phone: String = "",
    var email: String = "",
    var gstin: String = "",
    var logoPath: String = "",
    var businessType: String = "",
    var taxMode: String = "GST",
    var jurisdiction: String = "",
    var declaration: String = "We declare that this invoice shows the actual price of the goods described and that all particulars are true and correct.",
    var footerNote: String = "Computer generated invoice.",
    var invoicePrefix: String = "",
    var invoiceTemplate: String = "{PREFIX}/{YYYY}/{SEQ}",
    var nextNumber: Long = 1,
    var noteDefault: String = "Cash",
    var termsDefault: String = "Cash",
    var stateCode: String = "",
    var rateIncludesTax: Boolean = false,
    var showLogo: Boolean = true,
    var showHsn: Boolean = true,
    var upiId: String = "",
    var preventScreenshots: Boolean = false,
    var enabledUnits: String = "pcs,kg,g,litre,ml,packet,box,dozen",
    var deviceRole: String = "OWNER",
    var deviceName: String = "",
    var deviceId: String = "",
    var syncPin: String = ""
) {
    fun isConfigured(): Boolean = name.trim().isNotEmpty()
    fun addressLines(): List<String> {
        val out = ArrayList<String>()
        if (addr1.isNotBlank()) out.add(addr1.trim())
        if (addr2.isNotBlank()) out.add(addr2.trim())
        val tail = listOf(city, state, pincode).filter { it.isNotBlank() }.joinToString(", ")
        if (tail.isNotBlank()) out.add(tail)
        return out
    }
}

data class Item(
    var id: Long = 0,
    var name: String = "",
    var brand: String = "",
    var variant: String = "",
    var categoryId: Long = 0,
    var hsn: String = "",
    var barcode: String = "",
    var unit: String = "pcs",
    var rate: Double = 0.0,
    var mrp: Double = 0.0,
    var cost: Double = 0.0,
    var taxRate: Double = 18.0,
    var stock: Double = 0.0,
    var lowStock: Double = 0.0,
    var trackSerial: Boolean = false,
    var active: Boolean = true,
    var favourite: Boolean = false
) {
    fun fullName(): String {
        val parts = listOf(brand, name, variant).filter { it.isNotBlank() }
        return parts.joinToString(" ")
    }
}

data class Category(var id: Long = 0, var name: String = "")

data class CartLine(
    var item: Item,
    var qty: Double,
    var rate: Double,
    var serial: String = "",
    var discount: Double = 0.0,
    var overriddenBy: String = ""
) {
    fun gross(): Double = rate * qty
    fun amount(): Double = gross() - discount
}

data class InvoiceLine(
    var descr: String = "",
    var hsn: String = "",
    var qty: Double = 0.0,
    var unit: String = "",
    var rate: Double = 0.0,
    var amount: Double = 0.0,
    var taxRate: Double = 0.0,
    var taxAmount: Double = 0.0,
    var serial: String = "",
    var itemId: Long = 0,
    var overriddenBy: String = ""
)

data class Invoice(
    var id: Long = 0,
    var number: String = "",
    var ts: Long = 0,
    var customerName: String = "",
    var customerPhone: String = "",
    var customerGstin: String = "",
    var paymentMode: String = "Cash",
    var subtotal: Double = 0.0,
    var discount: Double = 0.0,
    var taxable: Double = 0.0,
    var cgst: Double = 0.0,
    var sgst: Double = 0.0,
    var igst: Double = 0.0,
    var roundOff: Double = 0.0,
    var grandTotal: Double = 0.0,
    var notes: String = "",
    var createdBy: String = "",
    var status: String = "PAID",
    var uuid: String = "",
    var deviceId: String = "",
    var lines: List<InvoiceLine> = emptyList()
)

data class User(var id: Long = 0, var name: String = "", var role: String = "CASHIER", var pinHash: String = "", var salt: String = "", var active: Boolean = true)
