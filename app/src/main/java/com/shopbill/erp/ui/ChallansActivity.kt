package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.data.Challan
import com.shopbill.erp.data.ChallanLine
import com.shopbill.erp.data.Item
import com.shopbill.erp.pdf.ChallanPdf
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChallansActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private val df = SimpleDateFormat("dd-MMM-yy", Locale.US)
    private val lines = ArrayList<ChallanLine>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Delivery challans", back = true) { root ->
            root.addView(Ui.tv(this, "Goods that leave the shop without a sale: branch transfer, a DOA unit going back to the company, or goods out on approval.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 8f))
            val add = Ui.btn(this, "New challan", true)
            add.setOnClickListener { newChallan() }
            root.addView(add, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun reasonText(r: String) = when (r) {
        "BRANCH" -> "Branch transfer"; "DOA" -> "To the company (DOA)"
        "APPROVAL" -> "Sale on approval"; "REPAIR" -> "For repair"
        "EXHIBITION" -> "Exhibition"; else -> "Other"
    }

    private fun render() {
        box.removeAllViews()
        val list = db.challans()
        if (list.isEmpty()) {
            box.addView(Ui.tv(this, "No challans yet.", 12f, Ui.MUTED))
            return
        }
        for (ch in list) {
            val card = Ui.card(this)
            card.addView(Ui.tv(this, ch.number + "  \u00B7  " + ch.consigneeName, 13f, Ui.INK, true))
            card.addView(Ui.tv(this, reasonText(ch.reason) + "  \u00B7  " + df.format(Date(ch.ts)) +
                (if (ch.status == "RETURNED") "  \u00B7  came back" else ""), 11f, Ui.MUTED))
            card.setOnClickListener { open(ch) }
            box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 8f))
        }
    }

    private fun open(ch: Challan) {
        val opts = if (ch.status == "RETURNED") arrayOf("Print / share", "View")
        else arrayOf("Print / share", "Goods came back (put stock back)", "View")
        AlertDialog.Builder(this).setTitle(ch.number).setItems(opts) { _, which ->
            when (which) {
                0 -> {
                    val full = db.challan(ch.id) ?: return@setItems
                    val f = ChallanPdf.render(this, profile, full)
                    startActivity(Intent(this, PdfViewerActivity::class.java)
                        .putExtra("path", f.absolutePath)
                        .putExtra("title", "Challan " + ch.number))
                }
                1 -> if (ch.status != "RETURNED") {
                    confirm("Goods came back", "Put these items back into stock and close " + ch.number + "?") {
                        db.returnChallan(ch.id); render()
                    }
                } else {
                    val full = db.challan(ch.id) ?: return@setItems
                    for (l in full.lines) {
                        AlertDialog.Builder(this).setTitle(ch.number)
                            .setMessage(full.consigneeName + "\n" + reasonText(full.reason) + "\n\n" +
                                full.lines.joinToString("\n") { it.descr + "  \u00D7 " + Money.qty(it.qty) + " " + it.unit })
                            .setPositiveButton("OK", null).show()
                        return@setItems
                    }
                }
            }
        }.show()
    }

    private fun newChallan() {
        lines.clear()
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val who = Ui.field(this, v, "Send to (outlet, company or customer)", "")
        val gstin = Ui.field(this, v, "Their GSTIN (optional)", "")
        val addr = Ui.field(this, v, "Their address (optional)", "", multiline = true)
        v.addView(Ui.label(this, "Why are the goods going out?"))
        val reasons = listOf("Branch transfer", "To the company (DOA)", "Sale on approval", "For repair", "Exhibition")
        val codes = listOf("BRANCH", "DOA", "APPROVAL", "REPAIR", "EXHIBITION")
        val sp = Ui.spinner(this, reasons, reasons[0])
        v.addView(sp)
        val transporter = Ui.field(this, v, "Transporter (optional)", "")
        val vehicle = Ui.field(this, v, "Vehicle number (optional)", "")
        val eway = Ui.field(this, v, "E-way bill number (optional)", "")
        val itemBtn = Ui.btn(this, "Add an item", false)
        val itemList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        itemBtn.setOnClickListener {
            pickItem("Which item is going out?") { it -> addLine(it, itemList) }
        }
        v.addView(itemBtn); v.addView(itemList)
        AlertDialog.Builder(this).setTitle("New challan").setView(v)
            .setPositiveButton("Issue") { _, _ ->
                val name = who.text.toString().trim()
                if (name.isEmpty()) { Ui.toast(this, "Say who the goods are going to"); return@setPositiveButton }
                if (lines.isEmpty()) { Ui.toast(this, "Add at least one item"); return@setPositiveButton }
                db.saveChallan(Challan(
                    consigneeName = name, consigneeGstin = gstin.text.toString().trim().uppercase(),
                    consigneeAddress = addr.text.toString().trim(),
                    reason = codes[sp.selectedItemPosition],
                    transporter = transporter.text.toString().trim(),
                    vehicle = vehicle.text.toString().trim(),
                    ewayBill = eway.text.toString().trim(),
                    lines = ArrayList(lines)
                ))
                Ui.toast(this, "Challan issued and stock reduced")
                render()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun addLine(item: Item, parent: LinearLayout) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        v.addView(Ui.tv(this, "In stock: " + Money.qty(item.stock) + " " + item.unit, 11f, Ui.MUTED))
        val qty = Ui.field(this, v, "How many?", "1", decimal = true)
        val serial = Ui.field(this, v, "Serial / IMEI (optional)", "")
        val value = Ui.field(this, v, "Declared value each (optional)", "", decimal = true)
        AlertDialog.Builder(this).setTitle(item.fullName()).setView(v)
            .setPositiveButton("Add") { _, _ ->
                val q = Ui.num(qty.text.toString())
                if (q <= 0) { Ui.toast(this, "Quantity must be more than zero"); return@setPositiveButton }
                val l = ChallanLine(itemId = item.id, descr = item.fullName(), hsn = item.hsn,
                    qty = q, unit = item.unit, serial = serial.text.toString().trim(),
                    value = Ui.num(value.text.toString()) * q)
                lines.add(l)
                parent.addView(Ui.tv(this, l.descr + "  \u00D7 " + Money.qty(q) + " " + item.unit, 12f, Ui.INK))
            }.setNegativeButton("Cancel", null).show()
    }
}
