package com.shopbill.erp.ui

import com.shopbill.erp.data.Invoice
import com.shopbill.erp.data.InvoiceLine

/**
 * P7S34: the bill as it stands in the cart - not saved - so the preview can show exactly
 * what the printer would print, before the counter commits it.
 */
object DraftBill {
    var inv: Invoice? = null
    var lines: List<InvoiceLine> = emptyList()
}
