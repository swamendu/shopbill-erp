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

    // P7S33: whatever was typed, the paper is in capitals - shop name, items, customer,
    // payment mode, thanks. One hook here covers every line the receipt prints.
    fun text(s: String): ByteArray = (s.uppercase(java.util.Locale.ROOT) + "\n").toByteArray(Charsets.ISO_8859_1)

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

    /** White on black - the reverse video that makes a banner or a stamp. */
    fun reverse(on: Boolean): ByteArray =
        byteArrayOf(GS.toByte(), 'B'.code.toByte(), if (on) 1 else 0)

    /** P7S17: the fifteen header styles a shop can pick for the top of its receipt. */
    val STYLES = listOf(
        "Big name (default)", "Big initials box", "Reverse banner", "Double rule",
        "Rule + tagline", "Star frame", "Underlined name", "Framed header",
        "Two-line name", "Chevron", "Dotted divider", "Monogram bar",
        "Est. block", "Side bar", "Picture logo"
    )

    /** Double width and height, the way a shop name and the bill number are printed big. */
    fun big(on: Boolean): ByteArray =
        byteArrayOf(GS.toByte(), '!'.code.toByte(), if (on) 0x11 else 0x00)

    private fun col(s: String, w: Int): String = s.take(w).padStart(w)

    /** What the receipt prints that is not on the bill itself. */
    data class Opts(
        val tagline: String = "",
        val thanks: String = "",
        val showPrev: Boolean = false,
        val showChange: Boolean = true,
        val prevBalance: Long = 0L,
        val received: Long = 0L,
        /** 32 columns on 58 mm paper, 48 on 80 mm. */
        val width: Int = WIDTH,
        /** P7S15: the logo as a 1-bit bitmap, printed above the name or below the address. */
        val logo: ThermalLogo.Raster? = null,
        val logoTop: Boolean = true,
        /** P7S17: which of the fifteen header styles to print. */
        val style: Int = 0,
        /** P7S18: the logo and the shop name are one bitmap, so the header skips the name. */
        val besideName: Boolean = false
    )

    /**
     * P7S15: a picture on the paper. GS v 0 raster: one bit per dot, row by row, the bytes
     * of a row padded to the byte.
     */
    fun raster(r: ThermalLogo.Raster): ByteArray {
        val out = ByteArrayOutputStream()
        val bpr = (r.widthDots + 7) / 8
        out.write(GS)
        out.write('v'.code); out.write('0'.code); out.write(0)
        out.write(bpr and 0xFF); out.write((bpr shr 8) and 0xFF)
        out.write(r.heightDots and 0xFF); out.write((r.heightDots shr 8) and 0xFF)
        out.write(r.bits)
        return out.toByteArray()
    }

    /**
     * P7S17: the top of the receipt, in whichever of the fifteen styles the shop picked.
     * Every style is made from the printer's own text features - big type, reverse video,
     * rules and boxes - so none of them needs a picture and all of them print on any ESC/POS
     * machine.
     */
    private fun writeHeader(out: ByteArrayOutputStream, p: ShopProfile, o: Opts, W: Int) {
        val name = p.name.ifBlank { "Shop" }.uppercase()
        val tagline = o.tagline
        fun centre(text: String) = text(text)

        when (o.style) {
            1 -> {   // big initials box
                val inner = name.take(W - 4)
                val bar = "+" + "-".repeat(inner.length + 2) + "+"
                out.write(text(bar)); out.write(text("| " + inner + " |")); out.write(text(bar))
                if (tagline.isNotBlank()) out.write(text(tagline.take(W)))
            }
            2 -> {   // reverse banner
                out.write(reverse(true))
                for (l in wrap(name, W / 2)) { out.write(big(true)); out.write(text(l)); out.write(big(false)) }
                out.write(reverse(false))
                if (tagline.isNotBlank()) out.write(text(tagline.take(W)))
            }
            3 -> {   // double rule
                out.write(big(true))
                for (l in wrap(name, W / 2)) out.write(text(l))
                out.write(big(false))
                out.write(text("=".repeat(W)))
            }
            4 -> {   // rule + tagline
                out.write(big(true))
                for (l in wrap(name, W / 2)) out.write(text(l))
                out.write(big(false))
                out.write(text("-".repeat(W)))
                if (tagline.isNotBlank()) out.write(text(tagline.take(W)))
            }
            5 -> {   // star frame
                out.write(bold(true))
                out.write(text("*** " + name.take(W - 8) + " ***"))
                out.write(bold(false))
                if (tagline.isNotBlank()) out.write(text(tagline.take(W)))
            }
            6 -> {   // underlined name
                out.write(big(true))
                for (l in wrap(name, W / 2)) { out.write(text(l)); out.write(text("-".repeat(l.length))) }
                out.write(big(false))
                if (tagline.isNotBlank()) out.write(text(tagline.take(W)))
            }
            7 -> {   // framed header: name, city and phone in a box
                val line2 = listOf(p.city, p.state, p.pincode).filter { it.isNotBlank() }.joinToString(" ") +
                    (if (p.phone.isNotBlank()) "  \u00b7  " + p.phone else "")
                val width = maxOf(name.length, line2.length).coerceAtMost(W - 4)
                val bar = "+" + "-".repeat(width + 2) + "+"
                out.write(text(bar))
                out.write(text("| " + name.take(width).padEnd(width) + " |"))
                if (line2.isNotBlank()) out.write(text("| " + line2.take(width).padEnd(width) + " |"))
                out.write(text(bar))
            }
            8 -> {   // two-line name
                val cut = name.indexOf(' ')
                val first = if (cut > 0) name.substring(0, cut) else name.take(W / 2)
                val second = if (cut > 0) name.substring(cut + 1) else name.drop(W / 2)
                out.write(big(true))
                out.write(text(first.take(W / 2)))
                if (second.isNotBlank()) out.write(text(second.take(W / 2)))
                out.write(big(false))
                out.write(text("-".repeat(W)))
            }
            9 -> {   // chevron
                out.write(bold(true))
                out.write(text(">>> " + name.take(W - 8) + " <<<"))
                out.write(bold(false))
                if (tagline.isNotBlank()) out.write(text(tagline.take(W)))
            }
            10 -> {  // dotted divider
                out.write(bold(true)); out.write(text(name.take(W))); out.write(bold(false))
                out.write(text("\u00b7  \u00b7  \u00b7  \u00b7  \u00b7  \u00b7  \u00b7"))
                if (tagline.isNotBlank()) out.write(text(tagline.take(W)))
            }
            11 -> {  // monogram bar
                val initials = name.split(" ").filter { it.isNotBlank() }.joinToString("") { it.take(1) }
                out.write(reverse(true)); out.write(big(true))
                out.write(text(" " + initials.take(6) + " "))
                out.write(big(false)); out.write(reverse(false))
                out.write(text(name.take(W)))
            }
            12 -> {  // Est. block
                out.write(big(true))
                for (l in wrap(name, W / 2)) out.write(text(l))
                out.write(big(false))
                val yr = java.text.SimpleDateFormat("yyyy", java.util.Locale.US).format(java.util.Date())
                out.write(text("Est. " + yr + (if (p.city.isNotBlank()) "  \u00b7  " + p.city else "").take(W)))
            }
            13 -> {  // side bar
                out.write(bold(true))
                out.write(text("|  " + name.take(W - 8) + "  |"))
                out.write(bold(false))
                if (tagline.isNotBlank()) out.write(text(tagline.take(W)))
            }
            14 -> {  // picture logo: the logo, then the name plainly
                out.write(bold(true)); out.write(text(name.take(W))); out.write(bold(false))
                if (tagline.isNotBlank()) out.write(text(tagline.take(W)))
            }
            else -> { // big name, the default
                out.write(big(true))
                for (l in wrap(name, W / 2)) out.write(text(l))
                out.write(big(false))
                if (tagline.isNotBlank()) for (l in wrap(tagline, W)) out.write(text(l))
            }
        }
    }

    /**
     * P7S9: the counter bill, laid out like the one a fancy store already prints.
     *
     * Big shop name, tagline, the bill number in large type, address and phone and email,
     * then Bill No / Created On / Bill To, an item table with a header, Total Items and
     * Total Quantity, Sub Total and a big Total, Mode of Payment, Received, Change, and the
     * customer's previous balance when there is one. GST lines appear only on a GST bill, so
     * a shop that is not registered does not print tax columns it does not charge.
     */
    fun receipt(p: ShopProfile, inv: Invoice, lines: List<InvoiceLine>, o: Opts = Opts()): ByteArray {
        val out = ByteArrayOutputStream()
        val W = o.width.coerceAtLeast(20)
        val when_ = java.text.SimpleDateFormat("dd/MM/yy hh:mm a", java.util.Locale.US)
            .format(java.util.Date(inv.ts))

        out.write(init())
        out.write(alignCentre())
        if (o.logoTop && o.logo != null) { out.write(raster(o.logo)); out.write(feed(1)) }
        if (o.besideName) {
            // the name is printed inside the bitmap beside the logo - only the tagline is left
            if (o.tagline.isNotBlank()) for (l in wrap(o.tagline, W)) out.write(text(l))
        } else {
            writeHeader(out, p, o, W)
        }

        // the bill number big when it is short enough to fit at double width, else plainly
        val num = inv.number.substringAfterLast('/').ifBlank { inv.number }
        if (num.length <= W / 2) {
            out.write(feed(1))
            out.write(big(true))
            out.write(text(num))
            out.write(big(false))
        }
        out.write(feed(1))
        val place = listOf(p.addr1, p.addr2, listOf(p.city, p.state, p.pincode)
            .filter { it.isNotBlank() }.joinToString(" "))
            .filter { it.isNotBlank() }
        for (l in place) for (w in wrap(l, W)) out.write(text(w))
        if (p.phone.isNotBlank()) out.write(text("Phone: " + p.phone))
        if (p.email.isNotBlank()) out.write(text("Email: " + p.email))
        if (!o.logoTop && o.logo != null) {
            out.write(alignCentre()); out.write(raster(o.logo)); out.write(feed(1)); out.write(alignLeft())
        }

        out.write(alignLeft())
        out.write(text(""))
        out.write(text("Bill No: " + inv.number))
        out.write(text("Created On: " + when_))
        out.write(text("Bill To: " + inv.customerName.ifBlank { "Cash Sale" }))
        // P7S28: the phone, when it was typed - name and phone are optional, but a phone that
        // was given must print. It was dropped before, which lost the counter's way to call back
        if (inv.customerPhone.isNotBlank()) out.write(text("Phone: " + inv.customerPhone))
        out.write(text(""))
        out.write(text(col("Item Name", W - 20) + col("Qty", 4) + col("Rate", 8) + col("Total", 8)))
        out.write(text("-".repeat(W)))

        var qtyTotal = 0.0
        for (l in lines) {
            for (t in wrap(l.descr, W)) out.write(text(t))
            out.write(text(" ".repeat(W - 20) + col(Money.qty(l.qty), 4) + col(Money.fmt(l.rate), 8) +
                col(Money.fmt(l.amount), 8)))
            qtyTotal += l.qty
        }
        out.write(text("-".repeat(W)))
        out.write(text("Total Items: " + lines.size))
        out.write(text("Total Quantity: " + Money.qty(qtyTotal)))
        out.write(text(row("Sub Total", Money.fmt(inv.subtotal), W)))

        val isGst = inv.cgst != 0L || inv.sgst != 0L || inv.igst != 0L || p.gstin.isNotBlank()
        if (isGst) {
            if (p.gstin.isNotBlank()) out.write(text("GSTIN: " + p.gstin))
            out.write(text(row("Taxable", Money.fmt(inv.taxable))))
            if (inv.cgst != 0L) out.write(text(row("CGST", Money.fmt(inv.cgst))))
            if (inv.sgst != 0L) out.write(text(row("SGST", Money.fmt(inv.sgst))))
            if (inv.igst != 0L) out.write(text(row("IGST", Money.fmt(inv.igst))))
            if (inv.roundOff != 0L) out.write(text(row("Round off", Money.fmt(inv.roundOff))))
        }
        out.write(big(true))
        out.write(text(row("Total", Money.fmt(inv.grandTotal), W / 2)))
        out.write(big(false))
        out.write(text(row("Mode of Payment", inv.paymentMode, W)))
        if (o.received > 0L) out.write(text(row("Received", Money.fmt(o.received), W)))
        if (o.showChange && o.received > inv.grandTotal) {
            out.write(text(row("Change", Money.fmt(o.received - inv.grandTotal), W)))
        }
        if (o.showPrev && o.prevBalance > 0L) {
            out.write(text(row("Prv. Balance", Money.fmt(o.prevBalance), W)))
        }
        out.write(feed(2))
        out.write(alignCentre())
        for (l in wrap(o.thanks.ifBlank { "Thank You! Visit Again!" }, W)) out.write(text(l))
        out.write(feed(3))
        out.write(cut())
        return out.toByteArray()
    }
}
