package com.shopbill.erp.sync

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object SyncClient {

    fun normalize(base: String): String {
        var b = base.trim()
        if (!b.startsWith("http://") && !b.startsWith("https://")) b = "http://" + b
        if (!b.contains(":")) b = b + ":8765"
        return b.trimEnd('/')
    }

    fun request(base: String, path: String, pin: String, body: String?): String {
        val url = URL(normalize(base) + path)
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 6000
        conn.readTimeout = 20000
        conn.requestMethod = if (body == null) "GET" else "POST"
        if (pin.isNotBlank()) conn.setRequestProperty("X-Pin", pin)
        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        conn.disconnect()
        if (code !in 200..299) throw IOException("HTTP " + code + (if (text.isBlank()) "" else ": " + text))
        return text
    }
}
