package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts

/**
 * P7S11: the door at first run.
 *
 * Most outlets are a counter with a phone and a printer — no GST, no schemes, no books.
 * Asking them to walk through a full setup wizard before the first bill is the wrong way
 * round, so the first screen is a choice: Express takes four fields and lands on billing;
 * Full is the wizard that already exists, for a shop that wants GST, stock and books.
 */
class StartActivity : BaseActivity() {

    /**
     * P7S13: a phone that already holds a backup does not need to set the shop up at all.
     * The file is read here, before there is a shop to restore into - that is the point.
     */
    private val restoreFrom = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri: android.net.Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            val raw = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
            if (com.shopbill.erp.util.Safe.isEncrypted(raw)) {
                askPassphrase { pass ->
                    try {
                        db.importJson(com.shopbill.erp.util.Safe.decrypt(raw, pass))
                        restored()
                    } catch (e: Exception) { Ui.toast(this, "Wrong passphrase, or the file is damaged") }
                }
            } else {
                db.importJson(String(raw, Charsets.UTF_8))
                restored()
            }
        } catch (e: Exception) {
            Ui.toast(this, "Could not read that file")
        }
    }

    private fun restored() {
        Ui.toast(this, "Restored \u2014 opening your shop")
        startActivity(android.content.Intent(this, SplashActivity::class.java).apply {
            flags = android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK or android.content.Intent.FLAG_ACTIVITY_NEW_TASK
        })
        finish()
    }

    private fun askPassphrase(then: (String) -> Unit) {
        val box = android.widget.EditText(this).apply {
            hint = "Passphrase for this backup"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setPadding(40, 30, 40, 30)
        }
        android.app.AlertDialog.Builder(this).setTitle("Backup passphrase").setView(box)
            .setPositiveButton("Restore") { _, _ -> then(box.text.toString()) }
            .setNegativeButton("Cancel", null).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("ShopBill ERP", back = false) { root ->
            root.addView(Ui.tv(this, "How will you bill?", 20f, Ui.INK, true))
            root.addView(Ui.gap(this, 6f))
            root.addView(Ui.tv(this, "You can change your mind later — nothing here is locked in.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 16f))

            val express = Ui.card(this)
            express.addView(Ui.tv(this, "Express billing", 16f, Ui.INK, true))
            express.addView(Ui.tv(this, "Shop name, phone and address — then straight to billing. No GST, no HSN, no schemes. " +
                "Books, ledger and day close stay in the menu if you ever want them.", 12f, Ui.MUTED))
            val bEx = Ui.btn(this, "Express — just billing", true)
            bEx.setOnClickListener { startActivity(Intent(this, ExpressSetupActivity::class.java)) }
            express.addView(bEx, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(express)
            root.addView(Ui.gap(this, 14f))

            val full = Ui.card(this)
            full.addView(Ui.tv(this, "Full setup", 16f, Ui.INK, true))
            full.addView(Ui.tv(this, "The whole wizard: GST and tax rates, units and categories, items, stock, users and PIN. " +
                "Takes a few minutes and is worth it for a registered shop.", 12f, Ui.MUTED))
            val bFull = Ui.btn(this, "Full setup", false)
            bFull.setOnClickListener { startActivity(Intent(this, SetupActivity::class.java)) }
            full.addView(bFull, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(full)
            root.addView(Ui.gap(this, 14f))

            val restore = Ui.card(this)
            restore.addView(Ui.tv(this, "Restore from a backup", 16f, Ui.INK, true))
            restore.addView(Ui.tv(this, "Already have a ShopBill backup on this phone? Pick the file and the shop comes back as it was \u2014 items, bills, khata and settings. No setup needed.", 12f, Ui.MUTED))
            val bRes = Ui.btn(this, "Choose a backup file", false)
            bRes.setOnClickListener { restoreFrom.launch(arrayOf("application/octet-stream", "application/json", "*/*")) }
            restore.addView(bRes, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(restore)
        }
    }
}

/**
 * P7S11: Express setup — one screen, four fields, then the bill screen.
 */
class ExpressSetupActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Express setup", back = true) { root ->
            root.addView(Ui.tv(this, "Fill the shop once. Next you pick the printer and the receipt look \u2014 then it is just billing.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))

            val fName = Ui.field(this, root, "Shop name", "")
            val fPhone = Ui.field(this, root, "Phone", "", numeric = true)
            val fAddr = Ui.field(this, root, "Address line 1", "")
            val fAddr2 = Ui.field(this, root, "Address line 2 (optional)", "")
            val fCity = Ui.field(this, root, "City", "")
            val fState = Ui.field(this, root, "State", "")
            val fPin = Ui.field(this, root, "PIN code", "", numeric = true)
            val fEmail = Ui.field(this, root, "Email (optional)", "")

            val gstBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val cbGst = Ui.check(this, "GST registered", false) { v ->
                gstBox.visibility = if (v) View.VISIBLE else View.GONE
            }
            root.addView(cbGst)
            gstBox.visibility = View.GONE
            root.addView(gstBox)
            val fGstin = Ui.field(this, gstBox, "GSTIN", "")
            root.addView(Ui.gap(this, 12f))

            val go = Ui.btn(this, "Next \u2014 printer and receipt", true)
            go.setOnClickListener {
                val name = fName.text.toString().trim()
                if (name.isBlank()) { Ui.toast(this, "Shop name is required"); return@setOnClickListener }
                val gst = cbGst.isChecked
                val gstin = fGstin.text.toString().trim().uppercase()
                if (gst && gstin.length < 15) { Ui.toast(this, "A GSTIN is 15 characters"); return@setOnClickListener }

                val p = db.profile()
                p.name = name
                p.phone = fPhone.text.toString().trim()
                p.addr1 = fAddr.text.toString().trim()
                p.addr2 = fAddr2.text.toString().trim()
                p.city = fCity.text.toString().trim()
                p.state = fState.text.toString().trim()
                p.pincode = fPin.text.toString().trim()
                p.email = fEmail.text.toString().trim()
                p.taxMode = if (gst) "GST" else "NONGST"
                p.gstin = if (gst) gstin else ""
                p.businessType = "Express"
                p.invoicePrefix = "INV"
                p.rateIncludesTax = true
                p.showHsn = gst
                p.enabledUnits = "pcs,kg,g,litre,ml,packet,box,dozen"
                db.saveProfile(p)
                db.metaSet("mode", "express")

                startActivity(Intent(this, ExpressFinishActivity::class.java))
                finish()
            }
            root.addView(go, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            root.addView(Ui.gap(this, 12f))
            val note = Ui.card(this)
            note.addView(Ui.tv(this, "No GST means the bill prints a plain counter bill: shop name, items, total, payment. " +
                "Switch GST on later in Settings and the tax lines appear from then on.", 11f, Ui.MUTED))
            root.addView(note)
        }
    }
}
