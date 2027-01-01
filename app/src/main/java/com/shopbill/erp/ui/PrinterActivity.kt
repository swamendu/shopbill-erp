package com.shopbill.erp.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import com.shopbill.erp.print.BluetoothPrint
import com.shopbill.erp.print.Receipts
import com.shopbill.erp.util.Money

/**
 * P7S10: the printer is chosen once.
 *
 * P7S9 printed through a device list every time, which meant scrolling past a watch, a
 * speaker and a car to find the printer. Now the shop's printers are remembered: the first
 * one added becomes the default, a bill prints to it without asking, and the list can hold
 * several (a counter printer and a kitchen printer) with one marked default. Removing a
 * printer is one tap, and the default moves to the next one rather than leaving none.
 */
class PrinterActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private var lastInvoice = 0L
    private var pending: (() -> Unit)? = null

    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) runPending() else Ui.toast(this, "Bluetooth permission is needed to reach the printer")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lastInvoice = intent.getLongExtra("invoiceId", 0L)
        screen("Printers", back = true) { root ->
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()
        val outlet = Session.outletId

        if (lastInvoice > 0L) {
            val inv = db.invoice(lastInvoice)
            val card = Ui.card(this)
            card.addView(Ui.kv(this, "Bill", inv?.number ?: "?"))
            card.addView(Ui.kv(this, "Total", "\u20B9" + Money.fmt(inv?.grandTotal ?: 0L), true))
            box.addView(card)
            box.addView(Ui.gap(this, 12f))
        }

        box.addView(Ui.tv(this, "Saved printers", 13f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        val saved = try { db.printers(outlet) } catch (e: Exception) { emptyList<Array<String>>() }
        if (saved.isEmpty()) {
            val card = Ui.card(this)
            card.addView(Ui.tv(this, "No printer saved yet. Pair the printer in Android's Bluetooth settings, then add it here once — after that every bill prints to it without asking.", 12f, Ui.MUTED))
            box.addView(card)
        } else {
            for (p in saved) {
                val card = Ui.card(this)
                val line = Ui.row(this)
                line.addView(Ui.tv(this, p[1], 13f, Ui.INK, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f))
                line.addView(Ui.tv(this, if (p[3] == "default") "default" else "", 11f, Ui.BRAND, true),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.6f))
                card.addView(line)
                card.addView(Ui.tv(this, p[2], 11f, Ui.MUTED))
                val acts = Ui.row(this)
                val go = Ui.tv(this, if (lastInvoice > 0L) "print this bill" else "print a test line", 12f, Ui.BRAND)
                go.setOnClickListener { if (lastInvoice > 0L) printBill(p) else printTest(p) }
                acts.addView(go, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                if (p[3] != "default") {
                    val mk = Ui.tv(this, "make default", 12f, Ui.MUTED)
                    mk.setOnClickListener { db.setDefaultPrinter(p[0].toLong(), outlet); render() }
                    acts.addView(mk, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                }
                val rm = Ui.tv(this, "remove", 12f, Ui.DANGER)
                rm.setOnClickListener { db.deletePrinter(p[0].toLong(), outlet); render() }
                acts.addView(rm, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f))
                card.addView(acts)
                box.addView(card)
                box.addView(Ui.gap(this, 8f))
            }
        }

        box.addView(Ui.gap(this, 10f))
        val add = Ui.btn(this, "+ Add a paired printer", true)
        add.setOnClickListener { withPermission { pickPaired { dev ->
            db.savePrinter(dev.name ?: "Printer", dev.address, outlet)
            Ui.toast(this, (dev.name ?: "Printer") + " saved")
            render()
        } } }
        box.addView(add, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val note = Ui.card(this)
        note.addView(Ui.tv(this, "Only the printer you add here is used. The other Bluetooth devices on the phone — a watch, a speaker — never appear on a bill again.", 11f, Ui.MUTED))
        box.addView(note)
    }

    private fun withPermission(then: () -> Unit) {
        pending = then
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) { then(); return }
        val ok = checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        if (ok) then() else askPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
    }

    private fun runPending() {
        val p = pending
        pending = null
        p?.invoke()
    }

    private fun pickPaired(then: (android.bluetooth.BluetoothDevice) -> Unit) {
        val adapter = try { BluetoothAdapter.getDefaultAdapter() } catch (e: SecurityException) { null }
        if (adapter == null) { Ui.toast(this, "This phone has no Bluetooth adapter"); return }
        if (!adapter.isEnabled) { Ui.toast(this, "Turn Bluetooth on first"); return }
        val paired = try { adapter.bondedDevices?.toList() ?: emptyList() } catch (e: SecurityException) {
            Ui.toast(this, "Android did not allow reading the paired devices"); return
        }
        if (paired.isEmpty()) { Ui.toast(this, "No paired device. Pair the printer in Android settings first"); return }
        val names = paired.map { (it.name ?: "unnamed device") + "  \u00B7  " + it.address }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Which printer?")
            .setItems(names) { _, i -> then(paired[i]) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun printBill(p: Array<String>) {
        if (lastInvoice <= 0L) { Ui.toast(this, "Open a bill first, from Invoices"); return }
        val inv = db.invoice(lastInvoice) ?: run { Ui.toast(this, "That bill is no longer on file"); return }
        val payload = Receipts.forInvoice(db, inv)
        send(p[2], payload, "Sent " + payload.size + " bytes to " + p[1])
        db.audit("Printed", inv.number + " on " + p[1] + " by " + Session.user)
    }

    private fun printTest(p: Array<String>) {
        val payload = Receipts.testLine()
        send(p[2], payload, "Test sent to " + p[1])
    }

    private fun send(address: String, payload: ByteArray, ok: String) {
        Thread {
            val err = BluetoothPrint.send(address, payload)
            runOnUiThread { Ui.toast(this, err ?: ok) }
        }.start()
    }
}
