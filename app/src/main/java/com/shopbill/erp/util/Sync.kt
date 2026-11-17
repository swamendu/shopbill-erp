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

    /** Step one: ask the server to print a one-time code for this phone. */
    fun enrolStart(ctx: Context, url: String, deviceId: String, name: String, onDone: (String) -> Unit) {
        pool.execute {
            val msg = try {
                post(url.trimEnd('/') + "/enrol/start", "", JSONObject()
                    .put("deviceId", deviceId).put("name", name).toString())
                "Code sent to the server. Read it from the server screen."
            } catch (e: Exception) {
                "Could not reach the server: " + (e.message ?: "")
            }
            android.os.Handler(ctx.mainLooper).post { onDone(msg) }
        }
    }

    /** Step two: swap the code for a device token, which is what the phone uses from then on. */
    fun enrolConfirm(ctx: Context, url: String, deviceId: String, code: String, onDone: (String?, String) -> Unit) {
        pool.execute {
            var token: String? = null
            var msg = ""
            try {
                val r = post(url.trimEnd('/') + "/enrol/confirm", "", JSONObject()
                    .put("deviceId", deviceId).put("code", code).toString())
                token = r.optString("token")
                msg = if (token.isNullOrBlank()) "The server refused the code" else "This phone is enrolled"
            } catch (e: Exception) {
                msg = "Enrolment failed: " + (e.message ?: "no connection")
            }
            val t = token
            android.os.Handler(ctx.mainLooper).post { onDone(t, msg) }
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
