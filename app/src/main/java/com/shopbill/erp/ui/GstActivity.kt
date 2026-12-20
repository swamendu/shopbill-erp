package com.shopbill.erp.ui

import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class GstActivity : BaseActivity() {

    private var cal: Calendar = Calendar.getInstance()
    private var exportKind = "gstr1"
    private var gstinId = 0L

    private val createFile = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            val text = if (exportKind == "gstr1") buildGstr1() else build3b()
            contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            Ui.toast(this, "File saved")
        } catch (e: Exception) {
            Ui.toast(this, "Could not write the file: " + (e.message ?: ""))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = Calendar.getInstance()
        c.set(Calendar.DAY_OF_MONTH, 1)
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        cal = c
        screen("GST filing", back = true) { render() }
    }

    private fun periodLabel(): String = SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)

    private fun fromTs(): Long = cal.timeInMillis
    private fun toTs(): Long {
        val c = cal.clone() as Calendar
        c.add(Calendar.MONTH, 1)
        return c.timeInMillis - 1
    }

    private fun shift(months: Int) {
        cal = (cal.clone() as Calendar).apply { add(Calendar.MONTH, months) }
        render()
    }

    private fun render() {
        body.removeAllViews()
        val rows = db.gstLines(fromTs(), toTs())
        val live = rows.filter { it.status != "VOID" }
        val taxable = live.sumOf { taxableOf(it) }
        val tax = live.sumOf { it.taxAmount }
        val bills = live.map { it.number }.distinct().size
        val cancelled = rows.filter { it.status == "VOID" }.map { it.number }.distinct().size

        val nav = Ui.row(this)
        if (db.gstins().size > 1) {
            val regs = db.gstins()
            val names = ArrayList<String>()
            names.add("All registrations")
            for (g in regs) names.add(g.label + " \u00B7 " + g.number)
            val sp = Ui.spinner(this, names, if (gstinId == 0L) names[0] else
                (regs.firstOrNull { it.id == gstinId }?.let { g -> g.label + " \u00B7 " + g.number } ?: names[0]))
            sp.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                    gstinId = if (pos == 0) 0L else regs[pos - 1].id
                    render()
                }
                override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
            }
            body.addView(Ui.tv(this, "Filing for", 12f, Ui.MUTED))
            body.addView(sp)
            body.addView(Ui.tv(this, "Each registration files its own GSTR-1 and 3B. Pick one to export that registration\u2019s return.", 11f, Ui.MUTED))
            body.addView(Ui.gap(this, 8f))
        }
        val prev = Ui.btn(this, "\u25C0", false)
        prev.setOnClickListener { shift(-1) }
        val next = Ui.btn(this, "\u25B6", false)
        next.setOnClickListener { shift(1) }
        val label = Ui.tv(this, periodLabel(), 16f, Ui.INK, true)
        label.gravity = android.view.Gravity.CENTER
        nav.addView(prev, LinearLayout.LayoutParams(dp(56f), LinearLayout.LayoutParams.WRAP_CONTENT))
        nav.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        nav.addView(next, LinearLayout.LayoutParams(dp(56f), LinearLayout.LayoutParams.WRAP_CONTENT))
        body.addView(nav)
        body.addView(Ui.gap(this, 10f))

        val card = Ui.card(this)
        card.addView(Ui.kv(this, "Taxable value", "\u20B9" + Money.fmt(taxable), true))
        card.addView(Ui.kv(this, "CGST", "\u20B9" + Money.fmt(half(tax))))
        card.addView(Ui.kv(this, "SGST", "\u20B9" + Money.fmt(tax - half(tax))))
        card.addView(Ui.rule(this))
        card.addView(Ui.kv(this, "Total tax payable", "\u20B9" + Money.fmt(tax), true))
        card.addView(Ui.kv(this, "Invoices issued", bills.toString()))
        card.addView(Ui.kv(this, "Invoices cancelled", cancelled.toString()))
        body.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        body.addView(Ui.gap(this, 10f))

        val b2b = live.filter { it.gstin.isNotBlank() }.map { it.number }.distinct().size
        val b2c = bills - b2b
        val info = Ui.card(this)
        info.addView(Ui.tv(this, "Sales split", 13f, Ui.MUTED, true))
        info.addView(Ui.kv(this, "B2B (customer has GSTIN)", b2b.toString() + " bill(s)"))
        info.addView(Ui.kv(this, "B2C (no GSTIN)", b2c.toString() + " bill(s)"))
        body.addView(info, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        body.addView(Ui.gap(this, 14f))

        val g1 = Ui.btn(this, "Export GSTR-1 sheet (CSV)", true)
        g1.setOnClickListener {
            exportKind = "gstr1"
            createFile.launch("GSTR1_" + SimpleDateFormat("MMM_yyyy", Locale.US).format(cal.time) + ".csv")
        }
        body.addView(g1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val g3 = Ui.btn(this, "Export GSTR-3B summary (CSV)", false)
        g3.setOnClickListener {
            exportKind = "gstr3b"
            createFile.launch("GSTR3B_" + SimpleDateFormat("MMM_yyyy", Locale.US).format(cal.time) + ".csv")
        }
        body.addView(g3, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val gItc = Ui.btn(this, "Export input credit register (CSV)", false)
        gItc.setOnClickListener {
            exportKind = "itc"
            createFile.launch("ITC_" + SimpleDateFormat("MMM_yyyy", Locale.US).format(cal.time) + ".csv")
        }
        body.addView(gItc, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        body.addView(Ui.gap(this, 12f))

        val buys = db.purchasesBetween(fromTs(), toTs())
        val itcCard = Ui.card(this)
        itcCard.addView(Ui.tv(this, "Input credit this month", 13f, Ui.INK, true))
        if (buys.isEmpty()) {
            itcCard.addView(Ui.tv(this, "No purchase bills recorded for this month. Record them in Stock \u2192 Purchase entry and add the supplier GSTIN \u2014 that is what lets you claim credit.", 11f, Ui.MUTED))
        } else {
            val claimed = buys.filter { (it[8] as Int) == 1 }
            itcCard.addView(Ui.kv(this, "Purchase bills", buys.size.toString()))
            itcCard.addView(Ui.kv(this, "Taxable value", "\u20B9" + Money.fmt(claimed.sumOf { it[4] as Long })))
            itcCard.addView(Ui.kv(this, "CGST", "\u20B9" + Money.fmt(claimed.sumOf { it[5] as Long })))
            itcCard.addView(Ui.kv(this, "SGST", "\u20B9" + Money.fmt(claimed.sumOf { it[6] as Long })))
            itcCard.addView(Ui.kv(this, "Credit available", "\u20B9" + Money.fmt(
                claimed.sumOf { (it[5] as Long) + (it[6] as Long) + (it[7] as Long) }), true))
            if (buys.size > claimed.size) {
                itcCard.addView(Ui.tv(this, (buys.size - claimed.size).toString() + " bill(s) excluded \u2014 no supplier GSTIN, or the shop is not on regular GST.", 11f, Ui.MUTED))
            }
        }
        body.addView(itcCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        body.addView(Ui.gap(this, 12f))

        val note = Ui.card(this)
        note.addView(Ui.tv(this, "What these files are", 13f, Ui.INK, true))
        note.addView(Ui.tv(this, "The GSTR-1 sheet lists every outward supply the return asks for: B2B invoice-wise, B2C rate-wise, B2C large over \u20B92.5 lakh, an HSN summary and your document series including cancelled bills. Hand the CSV to your CA or accountant.\n\nThe 3B sheet gives your outward liability and, from this version, table 4 input credit worked out from the purchase bills you recorded with a supplier GSTIN. The ITC register lists those bills one by one so your CA can tick them against GSTR-2B.", 12f, Ui.MUTED))
        body.addView(note, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun outletIds(): List<Long> {
        if (gstinId <= 0) return emptyList()
        return db.outlets(gstinId).map { it.id }
    }

    private fun gstinLabel(): String {
        val g = db.gstins().firstOrNull { it.id == gstinId } ?: return ""
        return g.label + " \u00B7 " + g.number
    }

    private fun incl(): Boolean = db.profile().rateIncludesTax
    private fun taxableOf(l: com.shopbill.erp.data.Db.GstLine): Long =
        if (incl()) l.amount - l.taxAmount else l.amount

    /** The two halves of a tax amount, in paise: the second is the remainder, so they add up. */
    private fun half(t: Long): Long = Money.half(t)

    private fun q(v: String): String = "\"" + v.replace("\"", "\"\"") + "\""
    private fun row(vararg cells: String): String = cells.joinToString(",") { q(it) } + "\n"

    private fun buildGstr1(): String {
        val rows = db.gstLines(fromTs(), toTs())
        val live = rows.filter { it.status != "VOID" }
        val p = db.profile()
        val sb = StringBuilder()
        val df = SimpleDateFormat("dd-MM-yyyy", Locale.US)

        sb.append("ShopBill ERP - GSTR-1 working sheet\n")
        sb.append(row("Shop", p.name, "GSTIN", p.gstin, "Period", periodLabel()))
        sb.append("\nSUMMARY\n")
        val liveTax = live.sumOf { it.taxAmount }
        sb.append(row("Taxable value", Money.fmt(live.sumOf { taxableOf(it) }), "CGST", Money.fmt(half(liveTax)),
            "SGST", Money.fmt(liveTax - half(liveTax)), "Total tax", Money.fmt(liveTax)))

        // group by invoice
        val byInvoice = live.groupBy { it.number }
        sb.append("\nB2B INVOICES (Table 4A)\n")
        sb.append(row("GSTIN of recipient", "Invoice No", "Invoice Date", "Invoice Value", "Taxable Value",
            "Rate", "CGST", "SGST", "IGST"))
        for ((number, lines) in byInvoice) {
            if (lines.first().gstin.isBlank()) continue
            for ((rate, rl) in lines.groupBy { it.taxRate }) {
                val t = rl.sumOf { it.taxAmount }
                sb.append(row(lines.first().gstin, number, df.format(java.util.Date(lines.first().ts)),
                    Money.fmt(lines.first().grandTotal), Money.fmt(rl.sumOf { taxableOf(it) }),
                    Money.qty(rate), Money.fmt(half(t)), Money.fmt(t - half(t)), "0.00"))
            }
        }

        sb.append("\nB2C SMALL (Table 5) - rate wise\n")
        sb.append(row("Rate", "Taxable Value", "CGST", "SGST", "IGST"))
        val small = live.filter { it.gstin.isBlank() && it.grandTotal <= Money.p(250000.0) }
        for ((rate, rl) in small.groupBy { it.taxRate }) {
            val t = rl.sumOf { it.taxAmount }
            sb.append(row(Money.qty(rate), Money.fmt(rl.sumOf { taxableOf(it) }), Money.fmt(half(t)), Money.fmt(t - half(t)), "0.00"))
        }

        sb.append("\nB2C LARGE (Table 6) - over 2.5 lakh\n")
        sb.append(row("Invoice No", "Invoice Date", "Customer", "Address", "Invoice Value", "Taxable Value", "Rate", "CGST", "SGST"))
        for ((number, lines) in byInvoice) {
            val first = lines.first()
            if (first.gstin.isNotBlank() || first.grandTotal <= Money.p(250000.0)) continue
            for ((rate, rl) in lines.groupBy { it.taxRate }) {
                val t = rl.sumOf { it.taxAmount }
                sb.append(row(number, df.format(java.util.Date(first.ts)), first.custName,
                    first.custAddr.replace("\n", " "), Money.fmt(first.grandTotal),
                    Money.fmt(rl.sumOf { taxableOf(it) }), Money.qty(rate), Money.fmt(half(t)), Money.fmt(t - half(t))))
            }
        }

        sb.append("\nHSN SUMMARY (Table 12)\n")
        sb.append(row("HSN", "Description", "UQC", "Quantity", "Rate", "Taxable Value", "CGST", "SGST", "IGST", "Total Value"))
        for ((key, hl) in live.groupBy { (if (it.hsn.isBlank()) "0000" else it.hsn) + "|" + it.taxRate }) {
            val hsn = key.split("|")[0]
            val rate = key.split("|")[1]
            val t = hl.sumOf { it.taxAmount }
            sb.append(row(hsn, hl.first().descr, hl.first().unit, Money.qty(hl.sumOf { it.qty }),
                rate, Money.fmt(hl.sumOf { taxableOf(it) }), Money.fmt(half(t)), Money.fmt(t - half(t)), "0.00",
                Money.fmt(hl.sumOf { taxableOf(it) } + t)))
        }

        sb.append("\nDOCUMENT SERIES (Table 13)\n")
        sb.append(row("Series", "Total issued", "Cancelled", "Net issued"))
        val issued = rows.map { it.number }.distinct()
        val cancelled = rows.filter { it.status == "VOID" }.map { it.number }.distinct()
        val prefix = db.profile().invoicePrefix.ifBlank { "INV" }
        sb.append(row(prefix, issued.size.toString(), cancelled.size.toString(), (issued.size - cancelled.size).toString()))

        sb.append("\nRETURNS / CREDIT NOTES (reference only)\n")
        sb.append(row("Bill", "Item", "Qty", "Reason", "Brand", "Claim status", "Date"))
        for (r in db.returns()) {
            if (r.ts < fromTs() || r.ts > toTs()) continue
            sb.append(row(r.invoiceNumber, r.descr, Money.qty(r.qty), r.reason, r.brand, r.claimStatus,
                SimpleDateFormat("dd-MM-yyyy", Locale.US).format(java.util.Date(r.ts))))
        }
        return sb.toString()
    }

    private fun buildItc(): String {
        val p = db.profile()
        val sb = StringBuilder()
        sb.append("ShopBill ERP - Input tax credit register\n")
        sb.append(row("Shop", p.name, "GSTIN", p.gstin, "Period", periodLabel()))
        sb.append(row("Date", "Supplier", "Supplier GSTIN", "Invoice no", "Taxable", "CGST", "SGST", "IGST", "Credit claimed"))
        val df = SimpleDateFormat("dd-MM-yyyy", Locale.US)
        var tc = 0L; var ts = 0L; var ti = 0L
        for (b in db.purchasesBetween(fromTs(), toTs())) {
            val ok = (b[8] as Int) == 1
            sb.append(row(df.format(Date(b[0] as Long)), b[1] as String, b[2] as String, b[3] as String,
                Money.fmt(b[4] as Long),
                if (ok) Money.fmt(b[5] as Long) else "0.00",
                if (ok) Money.fmt(b[6] as Long) else "0.00",
                if (ok) Money.fmt(b[7] as Long) else "0.00",
                if (ok) "Yes" else "No"))
            if (ok) { tc += b[5] as Long; ts += b[6] as Long; ti += b[7] as Long }
        }
        sb.append(row("TOTAL", "", "", "", "", Money.fmt(tc), Money.fmt(ts), Money.fmt(ti), Money.fmt(tc + ts + ti)))
        sb.append("\nCheck these against GSTR-2B before claiming. Bills marked No were excluded because no supplier GSTIN was recorded.\n")
        return sb.toString()
    }

    private fun build3b(): String {
        val rows = db.gstLines(fromTs(), toTs(), outletIds()).filter { it.status != "VOID" }
        val p = db.profile()
        val sb = StringBuilder()
        sb.append("ShopBill ERP - GSTR-3B summary\n")
        sb.append(row("Shop", p.name, "GSTIN", p.gstin, "Period", periodLabel()))
        sb.append("\n3.1 Outward taxable supplies\n")
        sb.append(row("Rate", "Taxable value", "CGST", "SGST", "IGST"))
        for ((rate, rl) in rows.groupBy { it.taxRate }) {
            val t = rl.sumOf { it.taxAmount }
            sb.append(row(Money.qty(rate), Money.fmt(rl.sumOf { taxableOf(it) }), Money.fmt(half(t)), Money.fmt(t - half(t)), "0.00"))
        }
        val t = rows.sumOf { it.taxAmount }
        sb.append(row("TOTAL", Money.fmt(rows.sumOf { taxableOf(it) }), Money.fmt(half(t)), Money.fmt(t - half(t)), "0.00"))
        val buys = db.purchasesBetween(fromTs(), toTs()).filter { (it[8] as Int) == 1 }
        sb.append("\n4. Eligible input tax credit (from purchase bills you recorded)\n")
        sb.append(row("Documents", "Taxable value", "CGST", "SGST", "IGST"))
        sb.append(row(buys.size.toString(),
            Money.fmt(buys.sumOf { it[4] as Long }), Money.fmt(buys.sumOf { it[5] as Long }),
            Money.fmt(buys.sumOf { it[6] as Long }), Money.fmt(buys.sumOf { it[7] as Long })))
        sb.append("\nNote: credit is counted only for purchase bills where you recorded the supplier GSTIN, and only when the shop is on regular GST. Check every invoice against GSTR-2B before claiming.\n")
        return sb.toString()
    }
}
