package com.shopbill.erp.print

import com.shopbill.erp.data.Invoice
import com.shopbill.erp.data.InvoiceLine
import com.shopbill.erp.data.ShopProfile
import com.shopbill.erp.util.Money
import java.io.ByteArrayOutputStream

/**
 * P7S1: the bytes a 58 mm thermal printer actually understands.
 *
 * ESC/POS is a small, old, unforgiving language: a wrong byte prints a page of garbage
 * instead of a receipt, and nothing tells you which byte was wrong. So the payload is built
 * here as a pure function of the bill — no sockets, no permissions, no printer — and the
 * build checks it byte by byte. The radio is the part nobody can test from a build server;
 * the payload is the part that can.
 *
 * Commands used: ESC @ (reset), ESC a n (align), ESC E n (bold), ESC d n (feed), GS V
 * (cut). Everything else is text at 32 characters to the line, which is what a 58 mm head
 * gives at the default font.
 */
object EscPos {

    const val WIDTH = 32
    private const val ESC = 0x1B
    private const val GS = 0x1D

    /** Reset the printer: without this a previous job's settings leak into this one. */
    fun init(): ByteArray = byteArrayOf(ESC.toByte(), '@'.code.toByte())

    fun alignLeft(): ByteArray = byteArrayOf(ESC.toByte(), 'a'.code.toByte(), 0)
    fun alignCentre(): ByteArray = byteArrayOf(ESC.toByte(), 'a'.code.toByte(), 1)

    fun bold(on: Boolean): ByteArray =
        byteArrayOf(ESC.toByte(), 'E'.code.toByte(), if (on) 1 else 0)

    fun feed(lines: Int = 1): ByteArray =
        byteArrayOf(ESC.toByte(), 'd'.code.toByte(), lines.coerceIn(0, 255).toByte())

    /** Partial cut, with feed first so the tear-off line lands below the text. */
    fun cut(): ByteArray = byteArrayOf(GS.toByte(), 'V'.code.toByte(), 66, 0)

    fun text(s: String): ByteArray = (s + "\n").toByteArray(Charsets.ISO_8859_1)

    /** One line with the left text and the right text pushed to the two edges. */
    fun row(left: String, right: String, width: Int = WIDTH): String {
        val l = left.take(width)
        val r = right.take(width)
        val gap = width - l.length - r.length
        return if (gap <= 0) (l + " " + r).take(width) else l + " ".repeat(gap) + r
    }

    /** Text broken into lines of the paper's width, so nothing is silently cut off. */
    fun wrap(s: String, width: Int = WIDTH): List<String> {
        val out = ArrayList<String>()
        var line = StringBuilder()
        for (word in s.split(" ")) {
            if (line.isEmpty()) { line.append(word); continue }
            if (line.length + 1 + word.length <= width) line.append(' ').append(word)
            else { out.add(line.toString()); line = StringBuilder(word) }
        }
        if (line.isNotEmpty()) out.add(line.toString())
        return out.ifEmpty { listOf("") }
    }

    /**
     * A whole receipt: shop, bill number, items, tax split, total, payment mode, then the
     * cut. Amounts are formatted from paise by Money.fmt, so the paper and the PDF cannot
     * disagree about a single rupee.
     */
    fun receipt(p: ShopProfile, inv: Invoice, lines: List<InvoiceLine>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(init())
        out.write(alignCentre())
        out.write(bold(true))
        for (l in wrap(p.name.ifBlank { "Shop" })) out.write(text(l))
        out.write(bold(false))
        if (p.addr1.isNotBlank()) for (l in wrap(p.addr1)) out.write(text(l))
        if (p.phone.isNotBlank()) out.write(text(p.phone))
        if (p.gstin.isNotBlank()) out.write(text("GSTIN " + p.gstin))
        out.write(alignLeft())
        out.write(text("-".repeat(WIDTH)))
        out.write(text(row("Bill", inv.number)))
        out.write(text("-".repeat(WIDTH)))

        for (l in lines) {
            for (t in wrap(l.descr)) out.write(text(t))
            out.write(text(row("  " + Money.qty(l.qty) + " " + l.unit + " x " + Money.fmt(l.rate),
                Money.fmt(l.amount))))
        }
        out.write(text("-".repeat(WIDTH)))
        out.write(text(row("Taxable", Money.fmt(inv.taxable))))
        if (inv.cgst != 0L) out.write(text(row("CGST", Money.fmt(inv.cgst))))
        if (inv.sgst != 0L) out.write(text(row("SGST", Money.fmt(inv.sgst))))
        if (inv.igst != 0L) out.write(text(row("IGST", Money.fmt(inv.igst))))
        if (inv.roundOff != 0L) out.write(text(row("Round off", Money.fmt(inv.roundOff))))
        out.write(bold(true))
        out.write(text(row("TOTAL", Money.fmt(inv.grandTotal))))
        out.write(bold(false))
        out.write(text(row("Paid by", inv.paymentMode)))
        if (inv.customerName.isNotBlank()) out.write(text(row("Customer", inv.customerName.take(16))))
        out.write(feed(2))
        out.write(alignCentre())
        if (p.footerNote.isNotBlank()) for (l in wrap(p.footerNote)) out.write(text(l))
        out.write(feed(3))
        out.write(cut())
        return out.toByteArray()
    }
}
