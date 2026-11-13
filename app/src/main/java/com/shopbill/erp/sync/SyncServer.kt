package com.shopbill.erp.sync

import android.content.Context
import com.shopbill.erp.data.Db
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

/**
 * Tiny LAN-only HTTP server that the owner's phone runs so staff phones on the same
 * Wi-Fi can fetch the catalogue and push their bills. No cloud, no internet.
 */
class SyncServer(
    private val ctx: Context,
    private val pinProvider: () -> String,
    private val log: (String) -> Unit
) {
    private var serverSocket: ServerSocket? = null
    private var thread: Thread? = null

    @Volatile
    var running = false
        private set

    var port: Int = 8765
        private set

    fun start(): Boolean {
        if (running) return true
        return try {
            val ss = ServerSocket(port)
            serverSocket = ss
            running = true
            thread = Thread {
                while (running) {
                    try {
                        val client = ss.accept()
                        Thread { handle(client) }.start()
                    } catch (e: Exception) {
                        if (running) log("Connection problem: " + (e.message ?: "unknown"))
                    }
                }
            }.also { it.start() }
            log("Sharing started on port $port")
            true
        } catch (e: Exception) {
            log("Could not start sharing: " + (e.message ?: "unknown"))
            running = false
            false
        }
    }

    fun stop() {
        running = false
        try { serverSocket?.close() } catch (e: Exception) { }
        serverSocket = null
        thread = null
        log("Sharing stopped")
    }

    private fun handle(client: Socket) {
        try {
            client.soTimeout = 10000
            val input = BufferedInputStream(client.getInputStream())
            val head = readHead(input) ?: return
            val lines = head.split("\r\n")
            val requestLine = lines.firstOrNull() ?: return
            val parts = requestLine.split(" ")
            val path = parts.getOrElse(1) { "/" }.substringBefore('?')
            var contentLength = 0
            var pin = ""
            for (l in lines.drop(1)) {
                val idx = l.indexOf(':')
                if (idx <= 0) continue
                when (l.substring(0, idx).trim().lowercase()) {
                    "content-length" -> contentLength = l.substring(idx + 1).trim().toIntOrNull() ?: 0
                    "x-pin" -> pin = l.substring(idx + 1).trim()
                }
            }
            val body = if (contentLength > 0) readBody(input, contentLength) else ""
            val db = Db.get(ctx)
            val p = db.profile()
            when (path) {
                "/info" -> respond(client, 200, JSONObject()
                    .put("app", "shopbill").put("shop", p.name).put("device", p.deviceName).toString())
                "/pull" -> {
                    if (pin != pinProvider()) { respond(client, 403, "{\"error\":\"wrong pin\"}"); return }
                    log("A staff phone fetched the item list")
                    respond(client, 200, db.exportCatalogue())
                }
                "/push" -> {
                    if (pin != pinProvider()) { respond(client, 403, "{\"error\":\"wrong pin\"}"); return }
                    val added = db.mergeIncoming(body)
                    log("Received " + added + " new bill(s) from a staff phone")
                    respond(client, 200, "{\"added\":" + added + "}")
                }
                else -> respond(client, 404, "{\"error\":\"not found\"}")
            }
        } catch (e: Exception) {
            log("Request failed: " + (e.message ?: "unknown"))
        } finally {
            try { client.close() } catch (e: Exception) { }
        }
    }

    private fun readHead(input: InputStream): String? {
        val sb = StringBuilder()
        while (sb.length < 8192) {
            val b = input.read()
            if (b < 0) return null
            sb.append(b.toChar())
            if (sb.endsWith("\r\n\r\n")) return sb.toString()
        }
        return null
    }

    private fun readBody(input: InputStream, len: Int): String {
        val buf = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = input.read(buf, read, len - read)
            if (n < 0) break
            read += n
        }
        return String(buf, 0, read, Charsets.UTF_8)
    }

    private fun respond(client: Socket, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val head = "HTTP/1.1 " + code + " " + (if (code == 200) "OK" else "Error") + "\r\n" +
            "Content-Type: application/json; charset=utf-8\r\n" +
            "Content-Length: " + bytes.size + "\r\n" +
            "Connection: close\r\n\r\n"
        val out: OutputStream = client.getOutputStream()
        out.write(head.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    companion object {
        fun localIp(): String {
            try {
                for (iface in NetworkInterface.getNetworkInterfaces()) {
                    if (!iface.isUp || iface.isLoopback) continue
                    for (addr in iface.inetAddresses) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            val host = addr.hostAddress
                            if (host != null && !host.startsWith("127.")) return host
                        }
                    }
                }
            } catch (e: Exception) { }
            return ""
        }
    }
}
