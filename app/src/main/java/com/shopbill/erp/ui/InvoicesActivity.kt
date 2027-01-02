package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.pdf.InvoicePdf
import com.shopbill.erp.pdf.PdfUtil
import com.shopbill.erp.pdf.ThermalPdf
import com.shopbill.erp.util.Money
import java.util.Calendar
import android.widget.EditText
import com.shopbill.erp.data.InvoiceLine

class InvoicesActivity : BaseActivity() {

    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Invoices", back = true) { root ->
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    private fun render() {
        box.removeAllViews()
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -365)
        val list = db.invoices(cal.timeInMillis, System.currentTimeMillis(), 200)
        if (list.isEmpty()) {
            box.addView(Ui.tv(this, "No invoices in the last year.", 13f, Ui.MUTED))
            return
        }
        for (inv in list) {
            val c = Ui.card(this)
            val top = Ui.row(this)
            top.addView(Ui.tv(this, inv.number, 14f, Ui.INK, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(Ui.tv(this, "\u20B9" + Money.fmt(inv.grandTotal), 14f, Ui.INK, true))
            c.addView(top)
            c.addView(Ui.tv(this, db.tsDateTime(inv.ts) + "  ·  " + inv.paymentMode + (if (inv.customerName.isNotBlank()) "  ·  " + inv.customerName else ""), 11f, Ui.MUTED))
            if (inv.status == "VOID") c.addView(Ui.tv(this, "VOIDED", 11f, Ui.DANGER, true))
            c.setOnClickListener { openActions(inv.id, inv.number) }
            box.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 8f))
        }
    }

    private fun openActions(id: Long, number: String) {
        val inv = db.invoice(id) ?: return
        val pr = db.profile()
        // P7S24: nine items in one list was a wall. The common actions first, the
        // irreversible ones behind More.
        val opts = arrayOf("Print on Bluetooth printer (thermal)", "View bill on screen (PDF)",
            "A4 invoice \u2014 Android print / PDF", "58mm receipt \u2014 Android print / PDF",
            "80mm receipt \u2014 Android print / PDF",
            "Share PDF on WhatsApp", "Receipt preview \u2014 what prints on 58 mm",
            "More \u2014 void or return\u2026")
        if (pr.demoMode) {
            AlertDialog.Builder(this).setTitle(number + "  \u00B7  demo")
                .setMessage("Demo bills can only be looked at. Printing, sharing and downloading are switched off so a practice bill cannot be passed off as a real one.")
                .setPositiveButton("View it") { _, _ ->
                    try {
                        val f = InvoicePdf.render(this, pr, inv)
                        startActivity(android.content.Intent(this, PdfViewerActivity::class.java)
                            .putExtra("path", f.absolutePath).putExtra("title", "Demo bill " + inv.number))
                    } catch (e: Exception) { Ui.toast(this, "Could not open the preview") }
                }
                .setNegativeButton("Close", null).show()
            return
        }
        AlertDialog.Builder(this).setTitle(number + (if (inv.createdBy.isNotBlank()) "  \u00B7  " + inv.createdBy else "")).setItems(opts) { _, which ->
            try {
                when (which) {
                    0 -> {
                        // the saved default printer prints straight away; only a shop with no
                        // printer yet is sent to the printer screen to add one
                        val prn = db.defaultPrinter(Session.outletId)
                        if (prn == null) {
                            startActivity(android.content.Intent(this, PrinterActivity::class.java)
                                .putExtra("invoiceId", id))
                        } else {
                            val payload = com.shopbill.erp.print.Receipts.forInvoice(db, inv)
                            Thread {
                                val err = com.shopbill.erp.print.BluetoothPrint.send(prn[2], payload)
                                runOnUiThread { Ui.toast(this, err ?: ("Sent to " + prn[1])) }
                            }.start()
                        }
                    }
                    1 -> {
                        val f = InvoicePdf.render(this, pr, inv)
                        startActivity(android.content.Intent(this, PdfViewerActivity::class.java)
                            .putExtra("path", f.absolutePath)
                            .putExtra("title", "Bill " + inv.number))
                    }
                    2 -> PdfUtil.print(this, InvoicePdf.render(this, pr, inv), "Invoice $number")
                    3 -> PdfUtil.print(this, ThermalPdf.render(this, pr, inv, 58, db.metaGet("rcpt.style", "0").toIntOrNull() ?: 0), "Receipt $number")
                    4 -> PdfUtil.print(this, ThermalPdf.render(this, pr, inv, 80, db.metaGet("rcpt.style", "0").toIntOrNull() ?: 0), "Receipt $number")
                    5 -> PdfUtil.share(this, InvoicePdf.render(this, pr, inv), "Invoice $number", inv.customerPhone)
                    6 -> startActivity(android.content.Intent(this, ReceiptPreviewActivity::class.java)
                        .putExtra("id", id))
                    7 -> moreActions(id, number)
                }
            } catch (e: Exception) { Ui.toast(this, "Failed: " + e.message) }
        }.setNegativeButton("Close", null).show()
    }

    /** P7S24: the two actions that cannot be undone, kept behind More. */
    private fun moreActions(id: Long, number: String) {
        val items = arrayOf("Void / cancel bill", "Return a unit (DOA)")
        AlertDialog.Builder(this).setTitle(number + "  \u00B7  more").setItems(items) { _, which ->
            when (which) {
                0 -> if (Session.canVoid()) guardFingerprint { voidDialog(id, number) }
                     else Ui.toast(this, "Only the owner or a manager can cancel a bill")
                1 -> if (Session.isManager()) returnDialog(id, number)
                     else Ui.toast(this, "Only the owner or a manager can record a return")
            }
        }.setNegativeButton("Close", null).show()
    }

    private fun voidDialog(id: Long, number: String) {
        val reasons = listOf("Wrong item billed", "Wrong price", "Customer cancelled", "Duplicate bill",
            "Test / training bill", "Other")
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        box.addView(Ui.label(this, "Why is this bill being cancelled?"))
        val sp = Ui.spinner(this, reasons)
        box.addView(sp)
        val note = Ui.field(this, box, "Anything to add? (optional)", "")
        AlertDialog.Builder(this).setTitle("Void " + number).setView(box)
            .setPositiveButton("Void and restore stock") { _, _ ->
                var reason = reasons[sp.selectedItemPosition]
                if (reason == "Other" && note.text.toString().isNotBlank()) reason = note.text.toString().trim()
                val err = db.voidInvoice(id, reason, note.text.toString().trim(), Session.user)
                if (err != null) { Ui.toast(this, err); return@setPositiveButton }
                render()
                Ui.toast(this, "Bill voided \u2014 stock restored")
            }.setNegativeButton("Cancel", null).show()
    }

    private fun returnDialog(id: Long, number: String) {
        val inv = db.invoice(id) ?: return
        if (inv.lines.isEmpty()) return
        val labels = inv.lines.map { it.descr + "  x" + Money.qty(it.qty) }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Which unit is coming back?").setItems(labels) { _, which ->
            val line = inv.lines[which]
            val reasons = listOf("DOA \u2014 dead on arrival", "Customer return", "Warranty replacement", "Other")
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
            box.addView(Ui.label(this, "Reason"))
            val sp = Ui.spinner(this, reasons)
            box.addView(sp)
            val note = Ui.field(this, box, "Note (optional)", "")
            box.addView(Ui.tv(this, "The unit goes to the defective pile, not back to sellable stock. Track the claim in Returns.", 11f, Ui.MUTED))
            AlertDialog.Builder(this).setTitle(line.descr).setView(box)
                .setPositiveButton("Record return") { _, _ ->
                    db.addReturn(inv, line, reasons[sp.selectedItemPosition], note.text.toString().trim(), Session.user)
                    Ui.toast(this, "Return recorded \u2014 see Returns")
                    render()
                }.setNegativeButton("Cancel", null).show()
        }.setNegativeButton("Cancel", null).show()
    }
}
