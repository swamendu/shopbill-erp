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
    var rateIncludesTax: Boolean = true,
    var showLogo: Boolean = true,
    var showHsn: Boolean = true,
    var upiId: String = "",
    var preventScreenshots: Boolean = false,
    var enabledUnits: String = "pcs,kg,g,litre,ml,packet,box,dozen",
    var deviceRole: String = "OWNER",
    var deviceName: String = "",
    var deviceId: String = "",
    var syncPin: String = "",
    var demoMode: Boolean = false,
    var theme: String = "Green",
    var night: Boolean = false,
    var useFinance: Boolean = true,
    var useKycPhoto: Boolean = true,
    var gstRegime: String = "REGULAR",
    var invoiceCumChallan: Boolean = false,
    var syncUrl: String = "",
    var syncToken: String = "",
    var lastSyncAt: Long = 0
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
    var itemType: String = "RESALE",
    var mop: Double = 0.0,
    var landing: Double = 0.0,
    var serials: List<String> = emptyList(),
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
    var favourite: Boolean = false,
    var defective: Double = 0.0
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
    var customerId: Long = 0,
    var customerAddress: String = "",
    var customerPhoto: String = "",
    var upiRef: String = "",
    var financeCompany: String = "",
    var financeRef: String = "",
    var downPayment: Double = 0.0,
    var downPaymentMode: String = "",
    var financeAmount: Double = 0.0,
    var emiAmount: Double = 0.0,
    var emiMonths: Int = 0,
    var emiStart: Long = 0,
    var voidReason: String = "",
    var voidNote: String = "",
    var voidAt: Long = 0,
    var voidBy: String = "",
    var saleHead: String = "GOODS",
    var gstRegime: String = "",
    var schemeName: String = "",
    var brandDiscount: Double = 0.0,
    var dealerDiscount: Double = 0.0,
    var schemeCompany: String = "",
    var upgradeCode: String = "",
    var outletId: Long = 0,
    var incomplete: Boolean = false,
    var completedBy: String = "",
    var cashDeposit: String = "",
    var dutyFrom: String = "",
    var lines: List<InvoiceLine> = emptyList(),
    var payments: List<Payment> = emptyList()
)

data class Payment(
    var mode: String = "",
    var amount: Double = 0.0,
    var ref: String = ""
)

data class Customer(
    var id: Long = 0,
    var name: String = "",
    var phone: String = "",
    var address: String = "",
    var gstin: String = "",
    var photoPath: String = "",
    var createdAt: Long = 0
)

data class ReturnRec(
    var id: Long = 0,
    var invoiceId: Long = 0,
    var invoiceNumber: String = "",
    var itemId: Long = 0,
    var descr: String = "",
    var serial: String = "",
    var qty: Double = 0.0,
    var reason: String = "",
    var brand: String = "",
    var claimStatus: String = "PENDING",
    var note: String = "",
    var ts: Long = 0,
    var createdBy: String = ""
)

data class User(var id: Long = 0, var name: String = "", var role: String = "CASHIER", var pinHash: String = "", var salt: String = "", var active: Boolean = true, var brand: String = "", var perms: String = "")

data class Supplier(
    var id: Long = 0,
    var name: String = "",
    var gstin: String = "",
    var phone: String = "",
    var address: String = "",
    var brand: String = ""
)

data class Scheme(
    var id: Long = 0,
    var company: String = "",
    var itemId: Long = 0,
    var modelName: String = "",
    var name: String = "",
    var startTs: Long = 0,
    var endTs: Long = 0,
    var cashBrand: Double = 0.0,
    var cashDealer: Double = 0.0,
    var finBrand: Double = 0.0,
    var finDealer: Double = 0.0,
    var needsCode: Boolean = false,
    var outletId: Long = 0,
    var incomplete: Boolean = false,
    var completedBy: String = "",
    var cashDeposit: String = "",
    var dutyFrom: String = "",
    var notes: String = ""
)

data class Incentive(
    var id: Long = 0,
    var company: String = "",
    var itemId: Long = 0,
    var modelName: String = "",
    var name: String = "",
    var startTs: Long = 0,
    var endTs: Long = 0,
    var perUnit: Double = 0.0,
    var slabFrom: Int = 0,
    var slabTo: Int = 0,
    var notes: String = ""
)

data class ChallanLine(
    var itemId: Long = 0,
    var descr: String = "",
    var hsn: String = "",
    var qty: Double = 0.0,
    var unit: String = "pcs",
    var serial: String = "",
    var value: Double = 0.0
)

data class Challan(
    var id: Long = 0,
    var number: String = "",
    var ts: Long = 0,
    var consigneeName: String = "",
    var consigneeGstin: String = "",
    var consigneeAddress: String = "",
    var reason: String = "BRANCH",
    var transporter: String = "",
    var vehicle: String = "",
    var ewayBill: String = "",
    var declaredValue: Double = 0.0,
    var notes: String = "",
    var status: String = "OPEN",
    var createdBy: String = "",
    var lines: List<ChallanLine> = emptyList()
)

data class Gstin(
    var id: Long = 0,
    var label: String = "",
    var number: String = "",
    var state: String = "",
    var address: String = "",
    var active: Boolean = true
)

data class Outlet(
    var id: Long = 0,
    var gstinId: Long = 0,
    var name: String = "",
    var code: String = "",
    var dmsCode: String = "",
    var dmsParent: String = "",
    var brand: String = "",
    var address: String = "",
    var active: Boolean = true
)

data class Transfer(
    var id: Long = 0,
    var seq: Int = 0,
    var fromOutletId: Long = 0,
    var toOutletId: Long = 0,
    var itemId: Long = 0,
    var itemName: String = "",
    var qty: Double = 0.0,
    var serial: String = "",
    var carriedBy: String = "",
    var note: String = "",
    var code: String = "",
    var bucket: Long = 0,
    var ts: Long = 0,
    var status: String = "OUT",
    var issuedBy: String = "",
    var acceptedBy: String = ""
)

/** A selling or purchase pack: 1 bag = 50 kg, 1 dozen = 12 pcs. */
data class Pack(
    var id: Long = 0,
    var itemId: Long = 0,
    var name: String = "",
    var unit: String = "pcs",
    var factor: Double = 1.0,
    var rate: Double = 0.0,
    var mrp: Double = 0.0,
    var barcode: String = ""
)

/** One size and colour of a parent style. */
data class Variant(
    var id: Long = 0,
    var itemId: Long = 0,
    var size: String = "",
    var colour: String = "",
    var barcode: String = "",
    var rate: Double = 0.0,
    var mrp: Double = 0.0,
    var stock: Double = 0.0
)

/** One expiry-dated batch of a stocked item. */
data class Batch(
    var id: Long = 0,
    var outletId: Long = 0,
    var itemId: Long = 0,
    var batchNo: String = "",
    var expiry: String = "",
    var qty: Double = 0.0,
    var cost: Double = 0.0
)
