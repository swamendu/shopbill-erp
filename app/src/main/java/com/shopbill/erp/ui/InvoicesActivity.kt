package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.pdf.InvoicePdf
import com.shopbill.erp.pdf.PdfUtil
import com.shopbill.erp.pdf.ThermalPdf
import com.shopbill.erp.util.Money
import java.util.Calendar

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
        cal.add(Calendar.DAY_OF_YEAR, -90)
        val list = db.invoices(cal.timeInMillis, System.currentTimeMillis(), 200)
        if (list.isEmpty()) {
            box.addView(Ui.tv(this, "No invoices in the last 90 days.", 13f, Ui.MUTED))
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
        val opts = arrayOf("Print / share A4 invoice", "Print 58mm receipt", "Print 80mm receipt", "Share PDF on WhatsApp", "Void invoice")
        AlertDialog.Builder(this).setTitle(number + (if (inv.createdBy.isNotBlank()) "  \u00B7  " + inv.createdBy else "")).setItems(opts) { _, which ->
            try {
                when (which) {
                    0 -> PdfUtil.print(this, InvoicePdf.render(this, pr, inv), "Invoice $number")
                    1 -> PdfUtil.print(this, ThermalPdf.render(this, pr, inv, 58), "Receipt $number")
                    2 -> PdfUtil.print(this, ThermalPdf.render(this, pr, inv, 80), "Receipt $number")
                    3 -> PdfUtil.share(this, InvoicePdf.render(this, pr, inv), "Invoice $number", inv.customerPhone)
                    4 -> confirm("Void invoice", "Void $number and restore stock?") { db.voidInvoice(id); render() }
                }
            } catch (e: Exception) { Ui.toast(this, "Failed: " + e.message) }
        }.setNegativeButton("Close", null).show()
    }
}
