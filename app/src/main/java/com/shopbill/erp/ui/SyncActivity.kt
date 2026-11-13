package com.shopbill.erp.ui

import android.net.Uri
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import com.shopbill.erp.sync.SyncClient
import com.shopbill.erp.sync.SyncServer

class SyncActivity : BaseActivity() {

    private var server: SyncServer? = null
    private val logLines = ArrayList<String>()
    private var status = ""
    private var lastHost = ""
    private var lastPin = ""

    private val exportBills = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { it.write(db.exportBills(0).toByteArray()) }
                Ui.toast(this, "Bills file saved")
            } catch (e: Exception) { Ui.toast(this, "Export failed: " + e.message) }
        }
    }

    private val importBills = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val txt = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                val added = db.mergeIncoming(txt)
                status = "Imported " + added + " new bill(s) from the file."
                render()
            } catch (e: Exception) { Ui.toast(this, "Import failed: " + e.message) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db.ensureDevice()
        screen("Connect phones", back = true) { render() }
    }

    override fun onDestroy() {
        server?.stop()
        server = null
        super.onDestroy()
    }

    private fun addLog(msg: String) {
        runOnUiThread {
            logLines.add(0, msg)
            while (logLines.size > 12) logLines.removeAt(logLines.size - 1)
            render()
        }
    }

    private fun render() {
        val p = db.profile()
        body.removeAllViews()

        val help = Ui.card(this)
        help.addView(Ui.tv(this, "How this works", 14f, Ui.INK, true))
        help.addView(Ui.tv(this, "The owner\u2019s phone can share the item list with staff phones on the same Wi-Fi, and staff phones send their bills back. No internet and no account is needed \u2014 it works on your shop\u2019s own Wi-Fi. Bills also carry the name of whoever billed them, so the owner can see who sold what.", 12f, Ui.MUTED))
        body.addView(help, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        body.addView(Ui.gap(this, 12f))

        body.addView(Ui.tv(this, "This phone is", 14f, Ui.INK, true))
        body.addView(Ui.gap(this, 6f))
        val row = Ui.row(this)
        val ownerBtn = Ui.btn(this, "Owner / manager", p.deviceRole != "STAFF")
        ownerBtn.setOnClickListener { setRole("OWNER") }
        val staffBtn = Ui.btn(this, "Staff phone", p.deviceRole == "STAFF")
        staffBtn.setOnClickListener { setRole("STAFF") }
        row.addView(ownerBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.gap(this, 0f).also { it.layoutParams = LinearLayout.LayoutParams(dp(8f), 1) })
        row.addView(staffBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        body.addView(row)
        body.addView(Ui.gap(this, 6f))
        body.addView(Ui.tv(this, "Device name: " + p.deviceName + "  ·  PIN " + p.syncPin, 11f, Ui.MUTED))
        body.addView(Ui.gap(this, 14f))

        if (p.deviceRole == "STAFF") staffPanel(p) else ownerPanel(p)

        body.addView(Ui.gap(this, 14f))
        body.addView(Ui.tv(this, "No Wi-Fi right now?", 14f, Ui.INK, true))
        body.addView(Ui.tv(this, "Send the bills as a file through WhatsApp or a pen drive, then open it on the other phone.", 11f, Ui.MUTED))
        body.addView(Ui.gap(this, 6f))
        val exp = Ui.btn(this, "Export bills file", false)
        exp.setOnClickListener { exportBills.launch("shopbill-bills-" + System.currentTimeMillis() + ".json") }
        body.addView(exp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val imp = Ui.btn(this, "Import bills file", false)
        imp.setOnClickListener { importBills.launch(arrayOf("application/json", "*/*")) }
        body.addView(imp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        if (status.isNotBlank()) {
            body.addView(Ui.gap(this, 8f))
            body.addView(Ui.tv(this, status, 12f, Ui.BRAND))
        }
    }

    private fun setRole(role: String) {
        val p = db.profile()
        p.deviceRole = role
        db.saveProfile(p)
        server?.stop(); server = null
        render()
    }

    private fun ownerPanel(p: com.shopbill.erp.data.ShopProfile) {
        body.addView(Ui.tv(this, "Share with staff phones", 14f, Ui.INK, true))
        body.addView(Ui.gap(this, 6f))
        val ip = SyncServer.localIp()
        val card = Ui.card(this)
        card.addView(Ui.tv(this, "Wi-Fi address of this phone", 12f, Ui.MUTED))
        card.addView(Ui.tv(this, if (ip.isBlank()) "Not connected to Wi-Fi" else "$ip:8765", 18f, Ui.INK, true))
        card.addView(Ui.tv(this, "Pairing PIN: " + p.syncPin, 13f, Ui.BRAND, true))
        card.addView(Ui.tv(this, "Both phones must be on the same Wi-Fi.", 11f, Ui.MUTED))
        body.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val sharing = server?.running == true
        val toggle = Ui.btn(this, if (sharing) "Stop sharing" else "Start sharing", !sharing)
        toggle.setOnClickListener {
            if (sharing) { server?.stop(); server = null; render() }
            else {
                val s = SyncServer(this, { db.profile().syncPin }, { msg -> addLog(msg) })
                if (s.start()) { server = s; logLines.add(0, "Waiting for staff phones on this Wi-Fi") }
                render()
            }
        }
        body.addView(toggle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val pinBtn = Ui.btn(this, "Change pairing PIN", false)
        pinBtn.setOnClickListener {
            val box = LinearLayout(this).apply { setPadding(dp(20f), dp(8f), dp(20f), 0) }
            val e = EditText(this).apply { hint = "4-6 digits"; setText(p.syncPin) }
            box.addView(e)
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Pairing PIN").setView(box)
                .setPositiveButton("Save") { _, _ ->
                    val v = e.text.toString().trim()
                    if (v.length >= 4) {
                        val np = db.profile(); np.syncPin = v; db.saveProfile(np); render()
                    } else Ui.toast(this, "Use at least 4 digits")
                }.setNegativeButton("Cancel", null).show()
        }
        body.addView(pinBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        if (logLines.isNotEmpty()) {
            body.addView(Ui.gap(this, 10f))
            body.addView(Ui.tv(this, "Activity", 13f, Ui.INK, true))
            val c = Ui.card(this)
            for (l in logLines) c.addView(Ui.tv(this, l, 12f, Ui.MUTED))
            body.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun staffPanel(p: com.shopbill.erp.data.ShopProfile) {
        body.addView(Ui.tv(this, "Connect to the owner\u2019s phone", 14f, Ui.INK, true))
        body.addView(Ui.gap(this, 6f))
        val host = Ui.field(this, body, "Owner\u2019s Wi-Fi address (shown on the owner\u2019s phone)", lastHost)
        val pin = Ui.field(this, body, "Pairing PIN", lastPin.ifBlank { p.syncPin }, numeric = true)
        val statusView = Ui.tv(this, status, 12f, Ui.BRAND)

        fun capture() {
            lastHost = host.text.toString().trim()
            lastPin = pin.text.toString().trim()
        }

        val pull = Ui.btn(this, "Get items & prices from owner", true)
        pull.setOnClickListener {
            capture()
            if (lastHost.isBlank()) { Ui.toast(this, "Enter the owner\u2019s address"); return@setOnClickListener }
            statusView.text = "Contacting the owner\u2019s phone\u2026"
            Thread {
                try {
                    val json = SyncClient.request(lastHost, "/pull", lastPin, "")
                    val n = db.importCatalogue(json)
                    runOnUiThread { statusView.text = "Item list updated \u2014 " + n + " items received." }
                } catch (e: Exception) {
                    runOnUiThread { statusView.text = "Could not reach the owner\u2019s phone: " + (e.message ?: "unknown") }
                }
            }.start()
        }
        body.addView(pull, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val push = Ui.btn(this, "Send my bills to the owner", false)
        push.setOnClickListener {
            capture()
            if (lastHost.isBlank()) { Ui.toast(this, "Enter the owner\u2019s address"); return@setOnClickListener }
            statusView.text = "Sending bills\u2026"
            Thread {
                try {
                    val payload = db.exportBills(0)
                    val resp = SyncClient.request(lastHost, "/push", lastPin, payload)
                    val added = try { org.json.JSONObject(resp).optInt("added", 0) } catch (e: Exception) { 0 }
                    runOnUiThread { statusView.text = "Sent. The owner\u2019s phone added " + added + " new bill(s)." }
                } catch (e: Exception) {
                    runOnUiThread { statusView.text = "Could not reach the owner\u2019s phone: " + (e.message ?: "unknown") }
                }
            }.start()
        }
        body.addView(push, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        body.addView(Ui.gap(this, 8f))
        body.addView(statusView)
    }
}
