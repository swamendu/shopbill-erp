package com.shopbill.erp.util

import android.content.Context
import com.shopbill.erp.data.Db
import org.json.JSONObject
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Talks to the shop's own sync server. Nothing here runs unless the owner configures a URL. */
object Sync {

    private val pool = Executors.newSingleThreadExecutor()

    fun configured(db: Db): Boolean = db.profile().syncUrl.isNotBlank()

    /** Runs a two-way sync in the background and reports the outcome on the main thread. */
    fun run(ctx: Context, db: Db, onDone: (String) -> Unit) {
        val p = db.profile()
        if (p.syncUrl.isBlank()) { onDone("No sync server configured"); return }
        pool.execute {
            val msg = try {
                val base = p.syncUrl.trimEnd('/')
                val since = p.lastSyncAt
                val out = db.outgoing(since)

                val pushed = post("$base/sync", p.syncToken, out)
                val applied = db.incoming(pushed.toString())
                val pulled = post("$base/pull", p.syncToken,
                    JSONObject().put("since", since).put("deviceId", p.deviceId).toString())
                db.applyPool(pulled.toString())
                val appliedDown = db.incoming(pulled.toString())
                db.setLastSync(System.currentTimeMillis())
                "Synced \\u2014 sent, received $appliedDown change(s)"
            } catch (e: Exception) {
                "Sync failed: " + (e.message ?: "no connection")
            }
            android.os.Handler(ctx.mainLooper).post { onDone(msg) }
        }
    }

    private fun post(url: String, token: String, body: String): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer $token")
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use(BufferedReader::readText) ?: "{}"
        if (code !in 200..299) throw RuntimeException("server said $code")
        return JSONObject(text)
    }
}
