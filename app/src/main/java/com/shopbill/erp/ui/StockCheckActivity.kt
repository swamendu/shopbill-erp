package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.data.Item
import com.shopbill.erp.util.Money
import com.shopbill.erp.util.Sec

/**
 * Opening stock audit at IMEI level. Serial items must be scanned or the audit is incomplete,
 * and an incomplete audit needs a manager's countersignature before billing that brand.
 */
class StockCheckActivity : BaseActivity() {

    private val scanned = HashMap<Long, ArrayList<String>>()
    private val counts = LinkedHashMap<Item, EditText>()
    private lateinit var status: LinearLayout
    private var scanTarget: Item? = null
    private val scanSerial = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { res ->
        val r = com.google.zxing.integration.android.IntentIntegrator.parseActivityResult(
            android.app.Activity.RESULT_OK, res.resultCode, res.data)
        val code = r?.contents?.trim()
        val it = scanTarget
        if (!code.isNullOrBlank() && it != null) {
            val list = scanned.getOrPut(it.id) { ArrayList() }
            if (!list.contains(code)) list.add(code)
            render()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val outlet = db.currentOutlet()
        val brand = Session.brand
        val last = if (outlet != null) db.lastStockCheck(outlet.id) else 0L
        val days = if (last > 0) ((System.currentTimeMillis() - last) / (24 * 3600 * 1000)).toInt() else -1
        screen("Opening stock audit", back = true) { root ->
            val head = Ui.card(this)
            head.addView(Ui.tv(this, (outlet?.name ?: "This outlet") + (if (brand.isNotBlank()) "  \\u00B7  " + brand else ""), 14f, Ui.INK, true))
            head.addView(Ui.tv(this, if (days < 0) "Never audited at this outlet."
                else "Last audit " + (if (days == 0) "today" else days.toString() + " day(s) ago") + ". Needed every 7 days.", 12f, Ui.MUTED))
            if (db.firstCheckHere(outlet?.id ?: 0L, Session.user)) {
                head.addView(Ui.tv(this, "This is your first count here, so it becomes your baseline \\u2014 anything already missing is not put on you.", 11f, Ui.BRAND))
            }
            root.addView(head)
            root.addView(Ui.gap(this, 10f))
            status = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(status)
            root.addView(Ui.gap(this, 10f))

            val items = db.items("", 0, false, 500).filter { brand.isBlank() || it.brand.equals(brand, true) }
            val serialItems = items.filter { it.trackSerial }
            val plainItems = items.filter { !it.trackSerial }

            if (serialItems.isNotEmpty()) {
                root.addView(Ui.tv(this, "Phones \\u2014 scan every IMEI on the shelf", 13f, Ui.INK, true))
                root.addView(Ui.tv(this, "Any handset not scanned counts as missing, and the audit stays incomplete until a manager countersigns.", 11f, Ui.MUTED))
                root.addView(Ui.gap(this, 6f))
                for (item in serialItems) {
                    val c = Ui.card(this)
                    c.addView(Ui.tv(this, item.fullName(), 13f, Ui.INK, true))
                    val have = scanned[item.id]?.size ?: 0
                    c.addView(Ui.tv(this, "Book: " + Money.qty(item.stock) + "  \\u00B7  scanned " + have, 11f,
                        if (have >= item.stock.toInt()) Ui.BRAND else Ui.DANGER))
                    val scan = Ui.btn(this, "Scan an IMEI", false)
                    scan.setOnClickListener {
                        scanTarget = item
                        val integ = com.google.zxing.integration.android.IntentIntegrator(this)
                        integ.setDesiredBarcodeFormats(com.google.zxing.integration.android.IntentIntegrator.ALL_CODE_TYPES)
                        integ.setPrompt("Scan the IMEI")
                        integ.initiateScan()
                    }
                    c.addView(scan)
                    val manual = Ui.et(this, "Or type the IMEI and press +", "")
                    val add = Ui.btn(this, "+", false)
                    add.setOnClickListener {
                        val v = manual.text.toString().trim()
                        if (v.isNotBlank()) {
                            val list = scanned.getOrPut(item.id) { ArrayList() }
                            if (!list.contains(v)) list.add(v)
                            manual.setText("")
                            render()
                        }
                    }
                    c.addView(manual); c.addView(add)
                    root.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    root.addView(Ui.gap(this, 6f))
                }
            }

            if (plainItems.isNotEmpty()) {
                root.addView(Ui.tv(this, "Other items \\u2014 count and type the number", 13f, Ui.INK, true))
                for (item in plainItems) {
                    val c = Ui.card(this)
                    c.addView(Ui.tv(this, item.fullName(), 13f, Ui.INK, true))
                    c.addView(Ui.tv(this, "Book: " + Money.qty(item.stock) + " " + item.unit, 11f, Ui.MUTED))
                    val f = Ui.et(this, "Counted", Money.qty(item.stock), decimal = true)
                    c.addView(f)
                    counts[item] = f
                    root.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    root.addView(Ui.gap(this, 6f))
                }
            }

            val save = Ui.btn(this, "Finish the audit", true)
            save.setOnClickListener { finishAudit() }
            root.addView(save, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            render()
        }
    }

    private fun render() {
        if (!this::status.isInitialized) return
        status.removeAllViews()
        val brand = Session.brand
        val items = db.items("", 0, false, 500).filter { brand.isBlank() || it.brand.equals(brand, true) }
        var short = 0
        for (it in items.filter { it.trackSerial }) {
            val have = scanned[it.id]?.size ?: 0
            if (have < it.stock.toInt()) short += (it.stock.toInt() - have)
        }
        val c = Ui.card(this)
        c.addView(Ui.tv(this, if (short == 0) "All scanned" else short.toString() + " handset(s) not scanned", 13f,
            if (short == 0) Ui.BRAND else Ui.DANGER, true))
        c.addView(Ui.tv(this, if (short == 0) "You can finish the audit and bill." else "A manager must countersign before you can bill this brand.", 11f, Ui.MUTED))
        status.addView(c)
    }

    private fun finishAudit() {
        val outlet = db.currentOutlet() ?: return
        val brand = Session.brand
        val items = db.items("", 0, false, 500).filter { brand.isBlank() || it.brand.equals(brand, true) }
        var short = 0
        for (it in items.filter { it.trackSerial }) {
            val list = scanned[it.id] ?: ArrayList()
            for (s in list) db.addSerial(it.id, s)
            val have = list.size
            if (have < it.stock.toInt()) short += (it.stock.toInt() - have)
        }
        for ((it, f) in counts) {
            val seen = Ui.num(f.text.toString())
            if (Math.abs(seen - it.stock) > 0.0001) db.adjustStock(it.id, seen - it.stock, "ADJUST", "", "opening audit")
        }
        val baseline = db.firstCheckHere(outlet.id, Session.user)
        val complete = short == 0
        val note = items.count { it.trackSerial }.toString() + " phone model(s), " + short + " short"

        if (!complete && !Session.isManager()) {
            askManager("A manager must countersign " + short + " missing handset(s)") { approver ->
                db.recordStockCheck(outlet.id, note, brand, true, baseline, approver, short)
                Ui.toast(this, "Audit accepted, countersigned by " + approver)
                finish()
            }
            return
        }
        db.recordStockCheck(outlet.id, note, brand, true, baseline, Session.user, short)
        Ui.toast(this, if (short > 0) "Audit saved with " + short + " short" else "Audit complete")
        finish()
    }

    private fun askManager(title: String, onOk: (String) -> Unit) {
        val users = db.users().filter { it.role != "CASHIER" }
        if (users.isEmpty()) { Ui.toast(this, "No manager account exists to countersign"); return }
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        v.addView(Ui.tv(this, "Missing stock is not blamed on you \\u2014 it is recorded against the outlet on today's date, so the CCTV can be checked.", 11f, Ui.MUTED))
        val sp = Ui.spinner(this, users.map { it.name })
        v.addView(sp)
        val pin = Ui.field(this, v, "Manager PIN", "", numeric = true)
        val d = AlertDialog.Builder(this).setTitle(title).setView(v)
            .setPositiveButton("Countersign", null).setNegativeButton("Cancel", null).create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val u = users[sp.selectedItemPosition]
                if (Sec.verify(pin.text.toString(), u.salt, u.pinHash)) { d.dismiss(); onOk(u.name) }
                else pin.error = "Wrong PIN"
            }
        }
        d.show()
    }
}
