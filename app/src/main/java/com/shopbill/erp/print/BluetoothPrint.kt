package com.shopbill.erp.print

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.OutputStream
import java.util.UUID

/**
 * P7S10: the one place that writes bytes to a thermal printer.
 *
 * Kept out of the screens so that printing a bill from Invoices and printing a test line
 * from Setup go through the same code: the same socket fallback, the same paced write, the
 * same message when it fails. Returns null on success, or the sentence to show the shopkeeper.
 */
object BluetoothPrint {

    private val spp = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun device(address: String): BluetoothDevice? = try {
        BluetoothAdapter.getDefaultAdapter()?.getRemoteDevice(address)
    } catch (e: Exception) { null }

    fun send(address: String, payload: ByteArray): String? {
        val dev = device(address) ?: return "That printer is no longer paired with this phone"
        var socket: BluetoothSocket? = null
        try {
            socket = dev.createRfcommSocketToServiceRecord(spp)
            try {
                socket.connect()
            } catch (e: Exception) {
                // some cheap 58 mm printers only accept an unauthenticated RFCOMM link
                try { socket.close() } catch (x: Exception) { }
                socket = dev.createInsecureRfcommSocketToServiceRecord(spp)
                socket.connect()
            }
            writePaced(socket, payload)
            return null
        } catch (e: SecurityException) {
            return "Android blocked the connection to the printer"
        } catch (e: Exception) {
            return "Could not reach the printer: " + (e.message ?: e.javaClass.simpleName) +
                ". Check it is switched on and paired."
        } finally {
            try { socket?.close() } catch (e: Exception) { }
        }
    }

    /**
     * Write the bytes the way a cheap 58 mm Bluetooth module can take them: init, let the
     * head settle, then 96-byte pieces with a pause, flush, and hold the link open a second
     * before closing, because the module drops what is still in its buffer when the link
     * goes down.
     */
    private fun writePaced(socket: BluetoothSocket, payload: ByteArray) {
        val out: OutputStream = socket.outputStream
        out.write(EscPos.init())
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
}
