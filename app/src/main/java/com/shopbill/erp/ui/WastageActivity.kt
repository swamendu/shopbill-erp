package com.shopbill.erp.ui

import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import com.shopbill.erp.util.Xlsx
import com.shopbill.erp.data.Batch
import com.shopbill.erp.data.Item
import com.shopbill.erp.util.Money

/**
 * P3S3: goods that left the shelf without a sale.
 *
 * Expired, broken, leaked — the shop has already paid for it, so the only question is
 * whether the books know. A write-off here takes the quantity off the batch and the item,
 * posts the value out of stock and into wastage, and keeps a reason. The batch list below
 * it is the same stock, seen the way a shelf is actually organised.
 */
class WastageActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private var picked: Item? = null

    private val exportSheet = registerForActivityResult(ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri)?.use { out -> Xlsx.write(out, db.stockWorkbook()) }
            Ui.toast(this, "Workbook saved")
        } catch (e: Exception) {
            Ui.toast(this, "Could not write the file: " + (e.message ?: ""))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Wastage", back = true) { root ->
            val pick = Ui.btn(this, "Choose an item", false)
            pick.setOnClickListener {
                val items = db.items("", 0, false, 400)
                if (items.isEmpty()) { Ui.toast(this, "Add an item first, in Items"); return@setOnClickListener }
                val names = items.map { it.fullName() + "  \u00b7  " + Money.qty(it.stock) + " " + it.unit }.toTypedArray()
                android.app.AlertDialog.Builder(this).setTitle("Which item?")
                    .setItems(names) { _, i -> picked = items[i]; ask(i) }
                    .setNegativeButton("Cancel", null).show()
            }
            root.addView(pick, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 8f))
            val export = Ui.btn(this, "Export batch stock, expiry and write-offs", false)
            export.setOnClickListener {
                try { exportSheet.launch("ShopBill-batches.xlsx") }
                catch (e: Exception) { Ui.toast(this, "Could not open the file picker") }
            }
            root.addView(export, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 12f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    /** The batch has to be chosen before the quantity, or the write-off lands on no shelf. */
    private fun ask(index: Int) {
        val it = db.items("", 0, false, 400).getOrNull(index) ?: return
        val batches: List<Batch> = try { db.batches(it.id).filter { b -> b.qty > 0 } } catch (e: Exception) { emptyList() }
        if (batches.isEmpty()) { writeOff(it, 0L, "", it.stock); return }
        val labels = batches.map { b ->
            (if (b.batchNo.isNotBlank()) b.batchNo else "batch " + b.id) +
                (if (b.expiry.isNotBlank()) "  \u00b7  exp " + b.expiry else "") +
                "  \u00b7  " + Money.qty(b.qty) + " " + it.unit
        }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle(it.name + " \u2014 which batch?")
            .setItems(labels) { _, which ->
                val b = batches[which]
                writeOff(it, b.id, b.batchNo, b.qty)
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun writeOff(it: Item, batchId: Long, batchNo: String, max: Double) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        v.addView(Ui.tv(this, it.fullName() + (if (batchNo.isNotBlank()) "  \u00b7  batch " + batchNo else ""), 13f, Ui.INK, true))
        v.addView(Ui.tv(this, "On the shelf: " + Money.qty(max) + " " + it.unit + "  \u00b7  cost \u20B9" + Money.fmt(it.cost) + " each", 11f, Ui.MUTED))
        val qty = Ui.field(this, v, "How much is being written off", "", decimal = true)
        v.addView(Ui.label(this, "Why"))
        val reasons = listOf("Expired", "Broken / damaged", "Leaked or spoiled", "Pest or rodent", "Sample / personal use", "Other")
        val sp = Ui.spinner(this, reasons)
        v.addView(sp)
        val note = Ui.field(this, v, "Anything to add? (optional)", "")
        android.app.AlertDialog.Builder(this).setTitle("Write off").setView(v)
            .setPositiveButton("Write off") { _, _ ->
                val q = Ui.num(qty.text.toString())
                if (q <= 0.0) { Ui.toast(this, "Enter how much"); return@setPositiveButton }
                val err = db.writeOffWastage(it.id, batchId, q, reasons[sp.selectedItemPosition],
                    note.text.toString().trim(), Session.user)
                if (err != null) { Ui.toast(this, err); return@setPositiveButton }
                Ui.toast(this, "Written off \u2014 \u20B9" + Money.fmt(Money.mul(it.cost, q)) + " out of stock")
                picked = db.item(it.id)
                render()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun render() {
        box.removeAllViews()

        val rows = try { db.wastage(15) } catch (e: Exception) { emptyList<Array<String>>() }
        box.addView(Ui.tv(this, "Written off recently", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        val card = Ui.card(this)
        if (rows.isEmpty()) {
            card.addView(Ui.tv(this, "Nothing written off yet.", 12f, Ui.MUTED))
        } else {
            var total = 0L
            for (r in rows) {
                total += Money.p(r[4])
                card.addView(Ui.tv(this, r[1] + (if (r[2].isNotBlank()) "  \u00b7  " + r[2] else ""), 12f, Ui.INK))
                card.addView(Ui.tv(this, r[0] + "  \u00b7  " + r[3] + "  \u00b7  \u20B9" + r[4] + "  \u00b7  " + r[5] + "  \u00b7  " + r[6], 10f, Ui.MUTED))
            }
            card.addView(Ui.rule(this))
            card.addView(Ui.kv(this, "Value written off", "\u20B9" + Money.fmt(total), true))
        }
        box.addView(card)
        box.addView(Ui.gap(this, 14f))

        box.addView(Ui.tv(this, "Stock by batch", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        val stock = try { db.stockByBatch() } catch (e: Exception) { emptyList<Array<String>>() }
        val sCard = Ui.card(this)
        if (stock.isEmpty()) {
            sCard.addView(Ui.tv(this, "No batch has stock. A batch appears when a purchase line carries an expiry date.", 12f, Ui.MUTED))
        } else {
            var value = 0L
            for (s in stock) {
                value += Money.p(s[5])
                val line = Ui.row(this)
                line.addView(Ui.tv(this, s[0] + (if (s[2].isNotBlank()) "  \u00b7  " + s[2] else ""), 11f, Ui.INK),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f))
                line.addView(Ui.tv(this, s[4] + " " + s[1], 11f, Ui.MUTED),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f))
                line.addView(Ui.tv(this, s[5], 11f, Ui.INK, true),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f))
                sCard.addView(line)
                if (s[3].isNotBlank()) sCard.addView(Ui.tv(this, "expires " + s[3], 10f, Ui.MUTED))
            }
            sCard.addView(Ui.rule(this))
            sCard.addView(Ui.kv(this, "Batch stock at cost", "\u20B9" + Money.fmt(value), true))
        }
        box.addView(sCard)
    }
}
