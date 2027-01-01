package com.shopbill.erp.print

import com.shopbill.erp.data.Db
import com.shopbill.erp.data.Invoice
import com.shopbill.erp.util.Money

/**
 * P7S10: the payloads the printer screens send, in one place.
 *
 * A bill printed from Invoices and a bill printed from the Printer screen must be the same
 * paper, so the bytes are built here and nowhere else.
 */
object Receipts {

    fun forInvoice(db: Db, inv: Invoice): ByteArray {
        val lines = db.invoiceLines(inv.id)
        val phone = inv.customerPhone
        val owingNow = if (phone.isBlank()) 0L else
            db.customerBalances().firstOrNull { it[0] == phone }?.let { Money.p(it[4]) } ?: 0L
        val unpaid = (inv.grandTotal - inv.payments.sumOf { it.amount }).coerceAtLeast(0L)
        // P7S15: the paper width decides the columns and the dot width of the logo
        val widthChars = db.metaGet("rcpt.width", "32").toIntOrNull() ?: 32
        val dots = ThermalLogo.dotsFor(widthChars)
        val place = db.metaGet("rcpt.logoPlace", "Above")
        val logoPath = db.metaGet("rcpt.logoPath", "")
        val logo = if (logoPath.isNotBlank() && place != "Off")
            ThermalLogo.load(logoPath, dots, ThermalLogo.heightFor(db.metaGet("rcpt.logoSize", "Medium")),
                db.metaGet("rcpt.logoStyle", "Threshold"), db.metaBool("rcpt.logoCircle", false))
        else null

        val beside = place == "Beside" && logo != null
        val combined = if (beside) ThermalLogo.beside(logo!!, db.profile().name.uppercase(), dots) else null

        val opts = EscPos.Opts(
            tagline = db.metaGet("rcpt.tagline", ""),
            thanks = db.metaGet("rcpt.thanks", "Thank You! Visit Again!"),
            showPrev = db.metaBool("rcpt.showPrev", false),
            showChange = db.metaBool("rcpt.showChange", true),
            prevBalance = (owingNow - unpaid).coerceAtLeast(0L),
            received = inv.payments.sumOf { it.amount },
            width = widthChars,
            logo = combined ?: logo,
            logoTop = place != "Below",
            besideName = combined != null,
            style = (db.metaGet("rcpt.style", "0").toIntOrNull() ?: 0)
                .coerceIn(0, EscPos.STYLES.size - 1)
        )
        return EscPos.receipt(db.profile(), inv, lines, opts)
    }

    /** A two-line print that needs no bill: the fastest way to tell the link from the payload. */
    fun testLine(): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        out.write(EscPos.init())
        out.write(EscPos.alignCentre())
        out.write(EscPos.bold(true))
        out.write(EscPos.text("ShopBill test print"))
        out.write(EscPos.bold(false))
        out.write(EscPos.text("If this line prints, the link works."))
        out.write(EscPos.feed(3))
        out.write(EscPos.cut())
        return out.toByteArray()
    }
}
