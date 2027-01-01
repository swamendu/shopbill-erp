package com.shopbill.erp.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import com.shopbill.erp.print.EscPos
import java.io.OutputStream
import java.util.UUID

/**
 * P7S1: print a bill on a 58 mm Bluetooth printer.
 *
 * The radio is the only part of this that cannot be proved from a build server, so it is
 * kept small and separate: find the paired printer, open one RFCOMM socket, write the bytes
 * [EscPos] built, close. Every failure — no adapter, no permission, no printer, a socket
 * that will not open — says which one it was, because "could not print" tells a shopkeeper
 * nothing at the counter.
 */
class PrinterActivity : BaseActivity() {

    private val spp = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private lateinit var box: LinearLayout
    private var lastInvoice = 0L

    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) listPrinters() else Ui.toast(this, "Bluetooth permission is needed to reach the printer")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lastInvoice = intent.getLongExtra("invoiceId", 0L)
        screen("Print a bill", back = true) { root ->
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    private fun render() {
        box.removeAllViews()
        val card = Ui.card(this)
        card.addView(Ui.tv(this, "A 58 mm ESC/POS printer paired in Android's Bluetooth settings will appear here. The app sends the receipt directly; nothing goes through the internet.", 11f, Ui.MUTED))
        box.addView(card)
        box.addView(Ui.gap(this, 10f))

        val go = Ui.btn(this, "Find paired printers", true)
        go.setOnClickListener { ensurePermission() }
        val test = Ui.btn(this, "Send a test line", false)
        test.setOnClickListener { ensurePermission { pickPrinter { sendTest(it) } } }
        box.addView(go, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 12f))

        if (lastInvoice <= 0L) {
            val note = Ui.card(this)
            note.addView(Ui.tv(this, "Open a bill from Invoices and choose Print on the thermal printer, so this screen knows which bill to send.", 11f, Ui.MUTED))
            box.addView(note)
        } else {
            val inv = db.invoice(lastInvoice)
            val note = Ui.card(this)
            note.addView(Ui.kv(this, "Bill", inv?.number ?: "?"))
            note.addView(Ui.kv(this, "Total", "\u20B9" + com.shopbill.erp.util.Money.fmt(inv?.grandTotal ?: 0L), true))
            box.addView(note)
        }
    }

    private var afterPermission: (() -> Unit)? = null

    private fun ensurePermission(then: () -> Unit = { listPrinters() }) {
        afterPermission = then
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) { then(); return }
        val ok = checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        if (ok) then() else askPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
    }

    private fun pickPrinter(then: (android.bluetooth.BluetoothDevice) -> Unit) {
        val adapter = try { BluetoothAdapter.getDefaultAdapter() } catch (e: SecurityException) { null }
        if (adapter == null) { Ui.toast(this, "This phone has no Bluetooth adapter"); return }
        if (!adapter.isEnabled) { Ui.toast(this, "Turn Bluetooth on first"); return }
        val paired = try { adapter.bondedDevices?.toList() ?: emptyList() } catch (e: SecurityException) {
            Ui.toast(this, "Android did not allow reading the paired devices"); return
        }
        if (paired.isEmpty()) { Ui.toast(this, "No paired device. Pair the printer in Android settings first"); return }
        val names = paired.map { (it.name ?: "unnamed device") + "  \u00b7  " + it.address }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Which printer?")
            .setItems(names) { _, i -> then(paired[i]) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun listPrinters() {
        val adapter = try { BluetoothAdapter.getDefaultAdapter() } catch (e: SecurityException) { null }
        if (adapter == null) { Ui.toast(this, "This phone has no Bluetooth adapter"); return }
        if (!adapter.isEnabled) { Ui.toast(this, "Turn Bluetooth on first"); return }
        val paired = try { adapter.bondedDevices?.toList() ?: emptyList() } catch (e: SecurityException) {
            Ui.toast(this, "Android did not allow reading the paired devices"); return
        }
        // every bonded device is shown: a printer whose name Android has not read yet still
        // has an address, and filtering on a null name is how a paired printer goes missing
        val printers = paired
        if (printers.isEmpty()) {
            Ui.toast(this, "No paired device. Pair the printer in Android settings first")
            return
        }
        val names = printers.map { (it.name ?: "unnamed device") + "  \u00b7  " + it.address }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Which printer?")
            .setItems(names) { _, i -> send(printers[i]) }
            .setNegativeButton("Cancel", null).show()
    }

    /**
     * P7S8: write the bytes the way a cheap 58 mm Bluetooth module can actually take them.
     *
     * These printers carry a small serial buffer and drop what is still in it if the link
     * goes down right after the write — the socket reports success, the paper stays blank.
     * So: init first and let the head settle, write in small pieces with a pause between
     * them, flush, then hold the link open for a second before closing.
     */
    private fun sendBytes(socket: BluetoothSocket, payload: ByteArray) {
        val out: OutputStream = socket.outputStream
        out.write(com.shopbill.erp.print.EscPos.init())
        out.flush()
        Thread.sleep(150)
        var i = 2
        while (i < payload.size) {
            val n = Math.min(96, payload.size - i)
            out.write(payload, i, n)
            out.flush()
            i += n
            Thread.sleep(25)
        }
        Thread.sleep(900)
    }

    /** A one-line print that needs no bill: the fastest way to tell the link from the bill. */
    private fun sendTest(device: android.bluetooth.BluetoothDevice) {
        Thread {
            var socket: BluetoothSocket? = null
            try {
                socket = device.createRfcommSocketToServiceRecord(spp)
                try { socket.connect() } catch (e: Exception) {
                    try { socket.close() } catch (x: Exception) { }
                    socket = device.createInsecureRfcommSocketToServiceRecord(spp)
                    socket.connect()
                }
                val msg = com.shopbill.erp.print.EscPos.init() +
                    com.shopbill.erp.print.EscPos.alignCentre() +
                    com.shopbill.erp.print.EscPos.bold(true) +
                    com.shopbill.erp.print.EscPos.text("ShopBill test print") +
                    com.shopbill.erp.print.EscPos.bold(false) +
                    com.shopbill.erp.print.EscPos.text("If this line prints, the link works.") +
                    com.shopbill.erp.print.EscPos.feed(3) +
                    com.shopbill.erp.print.EscPos.cut()
                sendBytes(socket, msg)
                runOnUiThread { Ui.toast(this, "Test sent to " + (device.name ?: device.address)) }
            } catch (e: Exception) {
                runOnUiThread { Ui.toast(this, "Test failed: " + (e.message ?: e.javaClass.simpleName)) }
            } finally { try { socket?.close() } catch (e: Exception) { } }
        }.start()
    }

    private fun send(device: android.bluetooth.BluetoothDevice) {
        if (lastInvoice <= 0L) { Ui.toast(this, "Open a bill first, from Invoices"); return }
        val inv = db.invoice(lastInvoice) ?: run { Ui.toast(this, "That bill is no longer on file"); return }
        val lines = db.invoiceLines(lastInvoice)

        // P7S9: the options the receipt prints that are not on the bill itself
        val phone = inv.customerPhone
        val owingNow = if (phone.isBlank()) 0L else
            db.customerBalances().firstOrNull { it[0] == phone }?.let { com.shopbill.erp.util.Money.p(it[4]) } ?: 0L
        val unpaid = (inv.grandTotal - inv.payments.sumOf { it.amount }).coerceAtLeast(0L)
        val opts = EscPos.Opts(
            tagline = db.metaGet("rcpt.tagline", ""),
            thanks = db.metaGet("rcpt.thanks", "Thank You! Visit Again!"),
            showPrev = db.metaBool("rcpt.showPrev", false),
            showChange = db.metaBool("rcpt.showChange", true),
            prevBalance = (owingNow - unpaid).coerceAtLeast(0L),
            received = inv.payments.sumOf { it.amount }
        )
        val payload = EscPos.receipt(db.profile(), inv, lines, opts)

        Thread {
            var socket: BluetoothSocket? = null
            try {
                socket = device.createRfcommSocketToServiceRecord(spp)
                try {
                    socket.connect()
                } catch (e: Exception) {
                    // some cheap 58 mm printers only accept an unauthenticated RFCOMM link
                    try { socket.close() } catch (x: Exception) { }
                    socket = device.createInsecureRfcommSocketToServiceRecord(spp)
                    socket.connect()
                }
                sendBytes(socket, payload)
                runOnUiThread { Ui.toast(this, "Sent " + payload.size + " bytes to " + device.name) }
                db.audit("Printed", inv.number + " on " + (device.name ?: "printer") + " by " + Session.user)
            } catch (e: SecurityException) {
                runOnUiThread { Ui.toast(this, "Android blocked the connection to the printer") }
            } catch (e: Exception) {
                runOnUiThread {
                    Ui.toast(this, "Could not reach the printer: " + (e.message ?: e.javaClass.simpleName) +
                        ". Check it is switched on and paired.")
                }
            } finally {
                try { socket?.close() } catch (e: Exception) { }
            }
        }.start()
    }
}
