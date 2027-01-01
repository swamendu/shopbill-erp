package com.shopbill.erp.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.graphics.drawable.GradientDrawable
import android.widget.CheckBox
import android.widget.HorizontalScrollView
import android.widget.EditText
import android.widget.LinearLayout
import com.shopbill.erp.util.Money
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.data.User
import com.shopbill.erp.util.Sec
import java.io.File
import java.io.FileOutputStream

class SettingsActivity : BaseActivity() {

    private var logoPath = ""
    private var theme = "Green"
    private var night = false
    private var taxMode = "GST"
    private var gstRegime = "REGULAR"
    private var rateIncl = false
    private var showHsn = true
    private var showLogo = true
    private var noShots = false
    private var cumChallan = false

    private var backupPass = ""

    private val backupTo = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) {
            try {
                val data = com.shopbill.erp.util.Safe.encrypt(db.exportJson(), backupPass)
                contentResolver.openOutputStream(uri)?.use { it.write(data) }
                Ui.toast(this, "Encrypted backup saved \u2014 remember the passphrase")
            } catch (e: Exception) { Ui.toast(this, "Backup failed: " + e.message) }
        }
        backupPass = ""
    }

    private val restoreFrom = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val raw = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                if (com.shopbill.erp.util.Safe.isEncrypted(raw)) askPassphrase("Passphrase for this backup") { pass ->
                    try {
                        val plain = com.shopbill.erp.util.Safe.decrypt(raw, pass)
                        guardFingerprint {
                            db.importJson(plain)
                            Ui.toast(this, "Restored. Reopen the app.")
                            recreate()
                        }
                    } catch (e: Exception) { Ui.toast(this, "Wrong passphrase, or the file is damaged") }
                } else {
                    db.importJson(String(raw, Charsets.UTF_8))
                    Ui.toast(this, "Restored an unencrypted backup. Reopen the app.")
                    recreate()
                }
            } catch (e: Exception) { Ui.toast(this, "Restore failed: " + e.message) }
        }
    }

    private val importItems = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
            val rows = com.shopbill.erp.util.XlsxRead.rows(bytes)
            if (rows.size < 2) { Ui.toast(this, "That sheet has no data rows"); return@registerForActivityResult }
            importRows(rows)
        } catch (e: Exception) {
            Ui.toast(this, "Could not read that file: " + (e.message ?: ""))
        }
    }

    private val pickLogo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                if (bmp != null) {
                    val side = minOf(bmp.width, bmp.height)
                    val sq = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
                    val f = File(filesDir, "logo.png")
                    FileOutputStream(f).use { Bitmap.createScaledBitmap(sq, 512, 512, true).compress(Bitmap.CompressFormat.PNG, 100, it) }
                    logoPath = f.absolutePath
                    Ui.toast(this, "Logo updated — save profile to apply")
                }
            } catch (e: Exception) { Ui.toast(this, "Could not read image") }
        }
    }

    /** P7S15: the picture that becomes the thermal logo, kept small in the app's own folder. */
    private val pickThermalLogo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                if (bmp != null) {
                    val side = minOf(bmp.width, bmp.height)
                    val sq = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
                    val f = File(filesDir, "thermal-logo.png")
                    FileOutputStream(f).use { Bitmap.createScaledBitmap(sq, 384, 384, true).compress(Bitmap.CompressFormat.PNG, 100, it) }
                    db.metaSet("rcpt.logoPath", f.absolutePath)
                    Ui.toast(this, "Logo saved for the thermal receipt")
                    recreate()
                }
            } catch (e: Exception) { Ui.toast(this, "Could not read image") }
        }
    }

    /** One line of receipt text, saved the moment it is typed. */
    private fun editMeta(title: String, key: String, def: String) {
        val box = android.widget.EditText(this).apply {
            setText(db.metaGet(key, def))
            setSingleLine(false)
            setPadding(40, 30, 40, 30)
        }
        android.app.AlertDialog.Builder(this).setTitle(title).setView(box)
            .setPositiveButton("Save") { _, _ ->
                db.metaSet(key, box.text.toString().trim())
                Ui.toast(this, "Saved")
                recreate()
            }
            .setNegativeButton("Cancel", null).show()
    }

    /**
     * P7S2: a section starts with a rule and a heading.
     *
     * Without the rule this was one long form: "Backup & data" sat forty lines below the
     * letterhead with nothing between them but a gap, so the encryption and erase controls
     * read as part of the invoice layout. They were always separate sections; now they look
     * like it.
     */
    private fun section(root: LinearLayout, title: String) {
        root.addView(Ui.rule(this))
        root.addView(Ui.gap(this, 12f))
        root.addView(Ui.tv(this, title, 15f, Ui.INK, true))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = profile
        theme = p.theme
        night = p.night
        logoPath = p.logoPath; taxMode = p.taxMode; rateIncl = p.rateIncludesTax; gstRegime = p.gstRegime
        showHsn = p.showHsn; showLogo = p.showLogo; noShots = p.preventScreenshots
        cumChallan = p.invoiceCumChallan

        screen("Settings", back = true) { root ->
            if (com.shopbill.erp.BuildConfig.DEMO_APP) {
                root.addView(Ui.tv(this, "Demo", 15f, Ui.INK, true))
                root.addView(Ui.tv(this, "Change the trade, or see the app as a different person.", 12f, Ui.MUTED))
                val change = Ui.btn(this, "Change trade or role", true)
                change.setOnClickListener {
                    startActivity(android.content.Intent(this, DemoActivity::class.java))
                    finish()
                }
                root.addView(change, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 14f))
            }
            if (!com.shopbill.erp.BuildConfig.DEMO_APP && (p.demoMode || p.name.startsWith("Demo "))) {
                root.addView(Ui.tv(this, "Demo mode", 15f, Ui.DANGER, true))
                root.addView(Ui.tv(this, "You are exploring sample data. Nothing here is your shop.", 12f, Ui.MUTED))
                root.addView(Ui.gap(this, 6f))
                val exit = Ui.btn(this, "Exit demo and start fresh", true)
                exit.setOnClickListener {
                    confirm("Exit demo", "This deletes the sample shop, bills and customers.") {
                        db.clearDemo()
                        startActivity(Intent(this, SetupActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        })
                        finish()
                    }
                }
                root.addView(exit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 18f))
            }

            // ---- appearance
            section(root, "Appearance")
            root.addView(Ui.gap(this, 4f))
            root.addView(Ui.tv(this, "Pick an accent colour and switch night mode on for a dark screen.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 8f))
            val hs = HorizontalScrollView(this)
            val swatches = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (t in Ui.THEMES) {
                val dot = android.view.View(this)
                val gd = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(t.second)
                    if (t.first == theme) setStroke(dp(3f), Ui.INK) else setStroke(dp(1f), Ui.LINE)
                }
                dot.background = gd
                val lp = LinearLayout.LayoutParams(dp(42f), dp(42f))
                lp.setMargins(0, 0, dp(10f), 0)
                dot.layoutParams = lp
                dot.setOnClickListener {
                    theme = t.first
                    saveAppearance()
                }
                swatches.addView(dot)
            }
            hs.addView(swatches)
            root.addView(hs)
            root.addView(Ui.gap(this, 10f))
            val cbNight = CheckBox(this).apply {
                text = "Night mode (dark screen)"
                isChecked = night
                setOnCheckedChangeListener { _, v -> night = v; saveAppearance() }
            }
            root.addView(cbNight)
            root.addView(Ui.gap(this, 18f))

            if (!Session.isOwner()) {
                section(root, "Staff access")
                root.addView(Ui.gap(this, 4f))
                root.addView(Ui.tv(this, "You can bill, look at stock and take a backup. Shop settings, users, categories, restoring a backup and erasing data belong to the owner.", 12f, Ui.MUTED))
                root.addView(Ui.gap(this, 10f))
                val bk2 = Ui.btn(this, "Back up now", false)
                bk2.setOnClickListener {
                    askPassphrase("Choose a passphrase for the backup") { pass ->
                        backupPass = pass
                        backupTo.launch("shopbill-backup-" + System.currentTimeMillis() + ".sbak")
                    }
                }
                root.addView(bk2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                val rf2 = Ui.btn(this, "Refresh app (keeps your data)", false)
                rf2.setOnClickListener {
                    startActivity(Intent(this, HomeActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                    })
                    finish()
                }
                root.addView(rf2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                return@screen
            }

            // ---- online sync
            // ---- advanced: server sync, hidden unless the owner asks for it
            section(root, "Advanced")
            val adv = getSharedPreferences("advanced", MODE_PRIVATE)
            val showSync = adv.getBoolean("showSync", false) || p.syncUrl.isNotBlank()
            val cbSync = android.widget.CheckBox(this).apply {
                text = "Run several outlets? Turn on server sync"
                isChecked = showSync
                setOnCheckedChangeListener { _, v ->
                    adv.edit().putBoolean("showSync", v).apply()
                    recreate()
                }
            }
            root.addView(cbSync)
            if (showSync) {
                root.addView(Ui.gap(this, 6f))
                root.addView(Ui.tv(this, "Optional. Point this at your own ShopBill server to keep every outlet in step. Leave it empty and the app stays completely offline.", 12f, Ui.MUTED))
                root.addView(Ui.gap(this, 6f))
                val urlField = Ui.field(this, root, "Server address (e.g. https://sync.yourshop.in)", p.syncUrl)
                val tokenField = Ui.field(this, root, "Device token (from the server)", p.syncToken)
                val saveSync = Ui.btn(this, "Save sync settings", false)
                saveSync.setOnClickListener {
                    val np = db.profile().copy(syncUrl = urlField.text.toString().trim(),
                        syncToken = tokenField.text.toString().trim())
                    db.saveProfile(np)
                    Ui.toast(this, "Saved")
                }
                root.addView(saveSync, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 8f))
                val enrol = Ui.btn(this, "Enrol this device (one-time code)", false)
                enrol.setOnClickListener { enrolFlow(urlField) }
                root.addView(enrol, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 8f))
                val now = Ui.btn(this, "Sync now", false)
                now.setOnClickListener {
                    Ui.toast(this, "Syncing...")
                    com.shopbill.erp.util.Sync.run(this, db) { msg -> Ui.toast(this, msg); recreate() }
                }
                root.addView(now, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 6f))
                root.addView(Ui.tv(this, if (p.lastSyncAt > 0)
                    "Last synced " + java.text.SimpleDateFormat("dd-MMM-yy HH:mm", java.util.Locale.US).format(java.util.Date(p.lastSyncAt))
                else "Never synced", 11f, Ui.MUTED))
            }
            root.addView(Ui.gap(this, 16f))

            // ---- shop profile
            section(root, "Shop profile")
            root.addView(Ui.gap(this, 6f))
            val fName = Ui.field(this, root, "Shop name", p.name)
            val fAddr1 = Ui.field(this, root, "Address line 1", p.addr1)
            val fAddr2 = Ui.field(this, root, "Address line 2", p.addr2)
            val fCity = Ui.field(this, root, "City", p.city)
            val fState = Ui.field(this, root, "State", p.state)
            val fPin = Ui.field(this, root, "PIN code", p.pincode, numeric = true)
            val fPhone = Ui.field(this, root, "Phone", p.phone)
            val fEmail = Ui.field(this, root, "Email", p.email)
            val fGstin = Ui.field(this, root, "GSTIN", p.gstin)
            val logoBtn = Ui.btn(this, if (logoPath.isBlank()) "Upload logo" else "Change logo", false)
            logoBtn.setOnClickListener { pickLogo.launch("image/*") }
            root.addView(logoBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 14f))

            // ---- invoice settings
            section(root, "Letterhead & invoice")
            root.addView(Ui.gap(this, 6f))
            val fPrefix = Ui.field(this, root, "Number prefix", p.invoicePrefix)
            val fTemplate = Ui.field(this, root, "Number format", p.invoiceTemplate)
            val fNext = Ui.field(this, root, "Next number", p.nextNumber.toString(), numeric = true)
            val fJuris = Ui.field(this, root, "Jurisdiction city", p.jurisdiction)
            val fDecl = Ui.field(this, root, "Declaration", p.declaration, multiline = true)
            val fFooter = Ui.field(this, root, "Footer line", p.footerNote)

            root.addView(Ui.label(this, "Tax mode"))
            val modes = listOf("GST invoice", "Non-GST simple bill")
            val regimes = listOf("Regular GST \u2014 tax invoice", "Composition \u2014 bill of supply, no tax", "Not registered \u2014 plain bill")
            val spTax = Ui.spinner(this, regimes, regimes[regimeIndex(gstRegime)])
            spTax.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                    gstRegime = listOf("REGULAR", "COMPOSITION", "UNREGISTERED")[pos]
                    taxMode = if (gstRegime == "REGULAR") "GST" else "NONGST"
                }
                override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
            }
            root.addView(spTax)
            root.addView(Ui.tv(this, "Regular: you charge GST on every bill and can claim input credit.\nComposition: you pay a flat percentage of turnover, cannot charge GST on bills and cannot claim credit.\nSet this to whatever your CA advises.", 11f, Ui.MUTED))

            val cbIncl = Ui.check(this, "Prices I type already include GST (MRP pricing)", rateIncl) { v -> rateIncl = v }
            root.addView(cbIncl)
            root.addView(Ui.tv(this, "On: you type \u20B924,999 and the bill total is \u20B924,999 \u2014 the GST is split out inside it.\nOff: the rate you type is the base price and GST is added on top.", 11f, Ui.MUTED))
            val cbHsn = CheckBox(this).apply { text = "Show HSN column values"; isChecked = showHsn; setOnCheckedChangeListener { _, v -> showHsn = v } }
            val cbLogo = CheckBox(this).apply { text = "Print logo on invoice"; isChecked = showLogo; setOnCheckedChangeListener { _, v -> showLogo = v } }
            val cbSec = CheckBox(this).apply { text = "Block screenshots (security)"; isChecked = noShots; setOnCheckedChangeListener { _, v -> noShots = v } }
            root.addView(cbHsn); root.addView(cbLogo); root.addView(cbSec)
            root.addView(Ui.label(this, "What this shop does"))
            val cbCum = Ui.check(this, "Print invoices as \u201CTax Invoice cum Delivery Challan\u201D", cumChallan) { v -> cumChallan = v }
            root.addView(cbCum)
            root.addView(Ui.gap(this, 12f))

            val save = Ui.btn(this, "Save settings", true)
            save.setOnClickListener {
                val np = db.profile()
                np.name = fName.text.toString().trim()
                np.addr1 = fAddr1.text.toString().trim()
                np.addr2 = fAddr2.text.toString().trim()
                np.city = fCity.text.toString().trim()
                np.state = fState.text.toString().trim()
                np.pincode = fPin.text.toString().trim()
                np.phone = fPhone.text.toString().trim()
                np.email = fEmail.text.toString().trim()
                np.gstin = fGstin.text.toString().trim().uppercase()
                np.logoPath = logoPath
                np.invoicePrefix = fPrefix.text.toString().trim()
                np.invoiceTemplate = fTemplate.text.toString().trim()
                np.nextNumber = Ui.num(fNext.text.toString()).toLong().let { if (it < 1) 1 else it }
                np.jurisdiction = fJuris.text.toString().trim()
                np.declaration = fDecl.text.toString().trim()
                np.footerNote = fFooter.text.toString().trim()
                np.taxMode = taxMode
                np.gstRegime = gstRegime
                np.rateIncludesTax = rateIncl
                np.showHsn = showHsn
                np.showLogo = showLogo
                np.preventScreenshots = noShots
                np.invoiceCumChallan = cumChallan
                db.saveProfile(np)
                Ui.toast(this, "Settings saved")
            }
            root.addView(save, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 18f))

            // ---- phones
            section(root, "Receipt (58 mm)")
            root.addView(Ui.gap(this, 6f))
            root.addView(Ui.tv(this, "What the thermal receipt prints beyond the bill itself.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 6f))
            val bTag = Ui.btn(this, "Tagline under the shop name: " + db.metaGet("rcpt.tagline", "(none)"), false)
            bTag.setOnClickListener { editMeta("Tagline under the shop name", "rcpt.tagline", "") }
            root.addView(bTag, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            val bThanks = Ui.btn(this, "Thank-you line: " + db.metaGet("rcpt.thanks", "Thank You! Visit Again!"), false)
            bThanks.setOnClickListener { editMeta("Thank-you line", "rcpt.thanks", "Thank You! Visit Again!") }
            root.addView(bThanks, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            val cbPrev = Ui.check(this, "Print the customer's previous balance", db.metaBool("rcpt.showPrev", false)) { v ->
                db.metaFlag("rcpt.showPrev", v) }
            root.addView(cbPrev)
            val cbChange = Ui.check(this, "Print the Change line when cash tendered is more", db.metaBool("rcpt.showChange", true)) { v ->
                db.metaFlag("rcpt.showChange", v) }
            root.addView(cbChange)

            // P7S15: paper width, and the logo that becomes dots
            val wChars = db.metaGet("rcpt.width", "32").toIntOrNull() ?: 32
            val bWidth = Ui.btn(this, "Paper width: " + (if (wChars >= 40) "80 mm (48 columns)" else "58 mm (32 columns)"), false)
            bWidth.setOnClickListener {
                db.metaSet("rcpt.width", if (wChars >= 40) "32" else "48")
                recreate()
            }
            root.addView(bWidth, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            val bOpen = Ui.btn(this, "Open the thermal logo converter (preview the dots)", false)
            bOpen.setOnClickListener { startActivity(android.content.Intent(this, ThermalLogoActivity::class.java)) }
            root.addView(bOpen, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            val logoSet = db.metaGet("rcpt.logoPath", "")
            val bLogo = Ui.btn(this, if (logoSet.isBlank()) "Thermal logo: none — choose a picture" else "Thermal logo: change the picture", false)
            bLogo.setOnClickListener { pickThermalLogo.launch("image/*") }
            root.addView(bLogo, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            val styleNow = db.metaGet("rcpt.logoStyle", "Threshold")
            val bStyle = Ui.btn(this, "Logo style: " + styleNow + " (tap to change)", false)
            bStyle.setOnClickListener {
                val next = when (styleNow) { "Threshold" -> "Dither"; "Dither" -> "Reverse"; else -> "Threshold" }
                db.metaSet("rcpt.logoStyle", next); recreate()
            }
            root.addView(bStyle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            val sizeNow = db.metaGet("rcpt.logoSize", "Medium")
            val bSize = Ui.btn(this, "Logo size: " + sizeNow + " (tap to change)", false)
            bSize.setOnClickListener {
                val next = when (sizeNow) { "Small" -> "Medium"; "Medium" -> "Large"; else -> "Small" }
                db.metaSet("rcpt.logoSize", next); recreate()
            }
            root.addView(bSize, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            val placeNow = db.metaGet("rcpt.logoPlace", "Above")
            val bPlace = Ui.btn(this, "Logo position: " + placeNow + " (tap to change)", false)
            bPlace.setOnClickListener {
                val next = when (placeNow) { "Above" -> "Below"; "Below" -> "Off"; else -> "Above" }
                db.metaSet("rcpt.logoPlace", next); recreate()
            }
            root.addView(bPlace, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            val cbCircle = Ui.check(this, "Round logo (cut the corners into a circle)", db.metaBool("rcpt.logoCircle", false)) { v ->
                db.metaFlag("rcpt.logoCircle", v) }
            root.addView(cbCircle)
            root.addView(Ui.gap(this, 18f))

            section(root, "Staff phones")
            root.addView(Ui.gap(this, 6f))
            root.addView(Ui.tv(this, "This phone is set up as: " + (if (p.deviceRole == "STAFF") "Staff phone" else "Owner / manager phone"), 12f, Ui.MUTED))
            val syncBtn = Ui.btn(this, "Connect phones (share items, receive bills)", false)
            syncBtn.setOnClickListener { startActivity(Intent(this, SyncActivity::class.java)) }
            root.addView(syncBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 18f))

            // ---- categories
            section(root, "Categories")
            root.addView(Ui.gap(this, 4f))
            root.addView(Ui.tv(this, "Groups for your items. Add, rename or remove them at any time.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 6f))
            for (cat in db.categories()) {
                val row = Ui.row(this)
                row.addView(Ui.tv(this, cat.name, 13f, Ui.INK), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                val ren = Ui.tv(this, "rename", 12f, Ui.BRAND)
                ren.setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
                ren.setOnClickListener { categoryDialog(cat.id, cat.name) }
                row.addView(ren)
                val del = Ui.tv(this, "remove", 12f, Ui.DANGER)
                del.setPadding(0, dp(6f), dp(4f), dp(6f))
                del.setOnClickListener {
                    confirm("Remove category", "Items in " + cat.name + " become uncategorised.") {
                        db.deleteCategory(cat.id); recreate()
                    }
                }
                row.addView(del)
                root.addView(row)
            }
            val addCat = Ui.btn(this, "+ Add category", false)
            addCat.setOnClickListener { categoryDialog(0L, "") }
            root.addView(addCat, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 18f))

            // ---- users
            section(root, "Users & PIN")
            root.addView(Ui.gap(this, 4f))
            root.addView(Ui.tv(this, "Add a profile for each staff member. Their name is stamped on every bill they make.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 6f))
            for (u in db.users()) {
                val card = Ui.card(this)
                val roleText = when (u.role) {
                    "OWNER" -> "Owner"; "AREA" -> "Area manager"; "MANAGER" -> "Outlet manager"
                    "DUTY" -> "Duty manager"; "STOCK" -> "Stock manager"; else -> "Sales user"
                }
                card.addView(Ui.tv(this, u.name, 15f, Ui.INK, true))
                card.addView(Ui.tv(this, roleText + (if (u.brand.isNotBlank()) "  \u00B7  " + u.brand else ""), 12f, Ui.MUTED))
                val row = Ui.row(this)
                val edit = Ui.btn(this, "Edit", true)
                edit.setOnClickListener { openUser(u.id) }
                row.addView(edit, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(Ui.gap(this, 0f).also { it.layoutParams = LinearLayout.LayoutParams(dp(8f), 1) })
                val perm = Ui.btn(this, "Permissions", false)
                perm.setOnClickListener { startActivity(Intent(this, UserPermsActivity::class.java).putExtra("id", u.id)) }
                row.addView(perm, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                card.addView(row)
                root.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 8f))
            }
            val permsBtn = Ui.btn(this, "What each person can do", true)
            permsBtn.setOnClickListener { permsPicker() }
            root.addView(permsBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 6f))
            val loanBtn = Ui.btn(this, "Let someone bill at another outlet today", false)
            loanBtn.setOnClickListener { loanPicker() }
            root.addView(loanBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 8f))
            val logBtn = Ui.btn(this, "Activity log", false)
            logBtn.setOnClickListener { startActivity(Intent(this, AuditActivity::class.java)) }
            root.addView(logBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 8f))
            val duty = Ui.btn(this, "+ Add a duty account (works when no manager is present)", false)
            duty.setOnClickListener { addDutyDialog() }
            root.addView(duty, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            val addUser = Ui.btn(this, "+ Add a user (cashier or manager)", false)
            addUser.setOnClickListener { addUserDialog() }
            root.addView(addUser, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            val chPin = Ui.btn(this, "Change my PIN", false)
            chPin.setOnClickListener { changePinDialog() }
            root.addView(chPin, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 18f))

            // ---- data
            section(root, "Security")
            root.addView(Ui.gap(this, 6f))
            root.addView(Ui.tv(this, "Fingerprint unlocks the owner's profile on this phone. It does not encrypt the database \u2014 the PIN is still the lock.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 6f))
            val cbFp = Ui.check(this, "Unlock with fingerprint (owner's profile)", db.metaBool("sec.fingerprint", false)) { v ->
                db.metaFlag("sec.fingerprint", v) }
            root.addView(cbFp)
            val cbFpConfirm = Ui.check(this, "Ask fingerprint before void, erase or restore", db.metaBool("sec.fingerprintConfirm", false)) { v ->
                db.metaFlag("sec.fingerprintConfirm", v) }
            root.addView(cbFpConfirm)
            root.addView(Ui.gap(this, 18f))

            section(root, "Backup & data")
            root.addView(Ui.gap(this, 6f))
            root.addView(Ui.tv(this, "The app is fully offline. Backups are encrypted with a passphrase you choose \u2014 without it the file cannot be opened, even by us. Keep the passphrase somewhere safe: a lost passphrase means a lost backup.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 6f))
            val refresh = Ui.btn(this, "Refresh app (reload everything, keeps your data)", false)
            refresh.setOnClickListener {
                Ui.toast(this, "Refreshing \u2014 your data is untouched")
                startActivity(Intent(this, HomeActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                })
                finish()
            }
            root.addView(refresh, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.tv(this, "Use this if a screen looks stale or slow. It rebuilds every screen from the saved database \u2014 nothing is deleted.", 11f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))
            val newShop = Ui.btn(this, "Set up a new shop (erases everything)", false)
            if (com.shopbill.erp.BuildConfig.DEMO_APP) newShop.visibility = android.view.View.GONE
            newShop.setOnClickListener {
                confirm("Start a new shop?", "This erases the current shop, its items, bills and customers, then runs the setup wizard again. Take a backup first if you need one.") {
                    guardFingerprint {
                        db.clearDemo()
                        startActivity(Intent(this, SetupActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        })
                        finish()
                    }
                }
            }
            root.addView(newShop, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 10f))
            val bk = Ui.btn(this, "Back up now", false)
            bk.setOnClickListener {
                askPassphrase("Choose a passphrase for the backup") { pass ->
                    backupPass = pass
                    backupTo.launch("shopbill-backup-" + System.currentTimeMillis() + ".sbak")
                }
            }
            root.addView(bk, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            val rs = Ui.btn(this, "Restore from backup", false)
            rs.setOnClickListener { restoreFrom.launch(arrayOf("application/octet-stream", "application/json", "*/*")) }
            val imp = Ui.btn(this, "Import items from Excel (.xlsx)", false)
            imp.setOnClickListener {
                importItems.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-excel", "*/*"))
            }
            root.addView(imp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.tv(this, "The sheet needs a header row. Recognised columns: Name, Barcode, HSN, Unit, Rate, MRP, Cost, Stock, Tax. Only Name is required.", 11f, Ui.MUTED))
            root.addView(rs, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            if (Session.isOwner()) {
                val wipe = Ui.btn(this, "Erase all data", false)
                wipe.setOnClickListener {
                    confirm("Erase everything", "This deletes all items, bills and settings. Take a backup first. Continue?") {
                        db.wipeAll()
                        startActivity(Intent(this, SetupActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK })
                        finish()
                    }
                }
                root.addView(wipe, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            val ratesBtn = Ui.btn(this, "GST rates held by the app", false)
            ratesBtn.setOnClickListener { startActivity(Intent(this, TaxRatesActivity::class.java)) }
            root.addView(ratesBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 16f))
            root.addView(Ui.tv(this, "ShopBill ERP " + com.shopbill.erp.BuildConfig.VERSION_NAME + "  ·  build " + com.shopbill.erp.BuildConfig.VERSION_CODE + "  ·  offline-first, LAN sync only", 11f, Ui.MUTED))
        }
    }

    private fun enrolFlow(urlField: EditText) {
        val url = urlField.text.toString().trim()
        if (url.isEmpty()) { Ui.toast(this, "Enter the server address first"); return }
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        v.addView(Ui.tv(this, "The server prints a 6-digit code on its screen. This phone becomes trusted only when that code is entered here.", 11f, Ui.MUTED))
        val name = Ui.field(this, v, "Name for this phone", (db.currentOutlet()?.name ?: "Shop phone"))
        AlertDialog.Builder(this).setTitle("Enrol this device").setView(v)
            .setPositiveButton("Send code") { _, _ ->
                val dev = db.profile().deviceId
                com.shopbill.erp.util.Sync.enrolStart(this, url, dev, name.text.toString().trim()) { msg ->
                    Ui.toast(this, msg)
                    askCode(url, dev)
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun askCode(url: String, deviceId: String) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val code = Ui.field(this, v, "6-digit code from the server", "", numeric = true)
        AlertDialog.Builder(this).setTitle("Enter the code").setView(v)
            .setPositiveButton("Enrol") { _, _ ->
                com.shopbill.erp.util.Sync.enrolConfirm(this, url, deviceId, code.text.toString().trim()) { token, msg ->
                    if (token != null) {
                        db.saveProfile(db.profile().copy(syncUrl = url, syncToken = token))
                        db.audit("Device enrolled", "server " + url)
                    }
                    Ui.toast(this, msg)
                    recreate()
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun askPassphrase(title: String, onOk: (String) -> Unit) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val f = Ui.field(this, v, "Passphrase", "")
        AlertDialog.Builder(this).setTitle(title).setView(v)
            .setPositiveButton("OK") { _, _ ->
                val p = f.text.toString()
                if (p.length < 6) Ui.toast(this, "Use at least 6 characters")
                else onOk(p)
            }.setNegativeButton("Cancel", null).show()
    }

    private fun importRows(rows: List<List<String>>) {
        val head = rows[0].map { it.trim().lowercase() }
        fun col(vararg names: String): Int = head.indexOfFirst { h -> names.any { h == it || h.contains(it) } }
        val iName = col("name", "item")
        if (iName < 0) { Ui.toast(this, "The sheet needs a column called Name"); return }
        val iBarcode = col("barcode", "code")
        val iHsn = col("hsn", "sac")
        val iUnit = col("unit", "uom")
        val iRate = col("rate", "price", "selling")
        val iMrp = col("mrp")
        val iCost = col("cost", "purchase")
        val iStock = col("stock", "qty", "opening")
        val iTax = col("tax", "gst")
        var added = 0
        for (r in rows.drop(1)) {
            val name = r.getOrNull(iName)?.trim() ?: ""
            if (name.isBlank()) continue
            fun num(i: Int): Double = if (i >= 0) Ui.num(r.getOrNull(i)) else 0.0
            // a sheet holds rupees; money crosses into paise here, at the door
            fun cash(i: Int): Long = if (i >= 0) Money.p(r.getOrNull(i)) else 0L
            db.saveItem(com.shopbill.erp.data.Item(
                name = name,
                barcode = if (iBarcode >= 0) r.getOrNull(iBarcode)?.trim() ?: "" else "",
                hsn = if (iHsn >= 0) r.getOrNull(iHsn)?.trim() ?: "" else "",
                unit = (if (iUnit >= 0) r.getOrNull(iUnit)?.trim() ?: "" else "").ifBlank { "pcs" },
                rate = cash(iRate), mrp = cash(iMrp), cost = cash(iCost),
                stock = num(iStock),
                taxRate = if (iTax >= 0) num(iTax) else 0.0,
                categoryId = 0, active = true
            ))
            added++
        }
        Ui.toast(this, added.toString() + " item(s) imported")
        recreate()
    }

    private fun regimeIndex(r: String): Int = when (r) {
        "COMPOSITION" -> 1
        "UNREGISTERED" -> 2
        else -> 0
    }

    private fun saveAppearance() {
        val np = db.profile().copy(theme = theme, night = night)
        db.saveProfile(np)
        Ui.apply(theme, night)
        recreate()
    }

    private fun categoryDialog(id: Long, current: String) {
        val e = EditText(this).apply { hint = "Category name"; setText(current) }
        AlertDialog.Builder(this)
            .setTitle(if (id == 0L) "New category" else "Rename category")
            .setView(e)
            .setPositiveButton("Save") { _, _ ->
                val n = e.text.toString().trim()
                if (n.isNotEmpty()) {
                    if (id == 0L) db.addCategory(n) else db.renameCategory(id, n)
                    recreate()
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun userMenu(u: User) {
        val opts = arrayOf("Move to another outlet", "Deactivate this user", "Cancel")
        AlertDialog.Builder(this).setTitle(u.name).setItems(opts) { _, which ->
            when (which) {
                0 -> {
                    val outs = db.outlets()
                    if (outs.isEmpty()) { Ui.toast(this, "Add outlets first"); return@setItems }
                    val names = outs.map { it.name + (if (it.code.isNotBlank()) " (" + it.code + ")" else "") }.toTypedArray()
                    AlertDialog.Builder(this).setTitle("Move " + u.name + " to").setItems(names) { _, idx ->
                        db.setUserOutlet(u.id, outs[idx].id)
                        Ui.toast(this, u.name + " now bills at " + outs[idx].name)
                        recreate()
                    }.show()
                }
                1 -> confirm("Deactivate " + u.name + "?",
                    "Their open bills stay with the outlet and can be finished by anyone with authority. History is untouched.") {
                    db.deactivateUser(u.id); recreate()
                }
            }
        }.show()
    }

    private fun openUser(id: Long) {
        startActivity(Intent(this, UserEditActivity::class.java).putExtra("id", id))
    }

    private fun permsPicker() {
        val staff = db.users().filter { it.role != "OWNER" }
        if (staff.isEmpty()) { Ui.toast(this, "Add a user first"); return }
        val names = staff.map { it.name + "  \u00B7  " + it.role.lowercase().replaceFirstChar { c -> c.uppercase() } }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Whose permissions?").setItems(names) { _, which ->
            startActivity(Intent(this, UserPermsActivity::class.java).putExtra("id", staff[which].id))
        }.setNegativeButton("Cancel", null).show()
    }

    private fun loanPicker() {
        if (!(Session.can("outletLoan") || Session.isOwner())) {
            Ui.toast(this, "Only a manager or the owner can do this"); return
        }
        val staff = db.users().filter { it.role != "OWNER" }
        if (staff.isEmpty()) { Ui.toast(this, "Add a user first"); return }
        val here = db.currentOutlet() ?: return
        val hosts = db.outlets().filter { it.id != here.id && db.sameRegistration(it.id, here.id) }
        if (hosts.isEmpty()) {
            Ui.toast(this, "No other outlet under the same GST registration")
            return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Who is going to another outlet?")
            .setItems(staff.map { it.name }.toTypedArray()) { _, which ->
                val person = staff[which]
                android.app.AlertDialog.Builder(this)
                    .setTitle("Bill at which outlet?")
                    .setItems(hosts.map { it.name }.toTypedArray()) { _, h ->
                        val host = hosts[h]
                        confirm("Allow " + person.name + " to bill at " + host.name + " today?",
                            "The bill will carry " + host.name + "'s GSTIN and invoice number, and " +
                                person.name + " will be named on it as coming from " + here.name + ". It expires at midnight.") {
                            val end = java.util.Calendar.getInstance().apply {
                                add(java.util.Calendar.DAY_OF_YEAR, 1)
                                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
                            }.timeInMillis
                            db.grantLoan(person.name, here.id, here.name, host.id, host.name, Session.user, end)
                            Ui.toast(this, person.name + " may bill at " + host.name + " until midnight")
                        }
                    }.setNegativeButton("Cancel", null).show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun addDutyDialog() {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        v.addView(Ui.tv(this, "A duty account can complete bills, approve small discounts and cancel with a reason \u2014 for when no manager is on the floor. Every action under it is marked in the activity log so the owner can see how often it is used.", 11f, Ui.MUTED))
        val pin = Ui.field(this, v, "Duty PIN (4-6 digits)", "", numeric = true)
        AlertDialog.Builder(this).setTitle("Add duty account").setView(v)
            .setPositiveButton("Create") { _, _ ->
                val pn = pin.text.toString()
                if (pn.length < 4) { Ui.toast(this, "A 4+ digit PIN is required"); return@setPositiveButton }
                val salt = Sec.newSalt()
                db.saveUser(User(name = "Duty", role = "MANAGER", pinHash = Sec.hash(pn, salt), salt = salt))
                db.audit("Duty account created", "manager-level fallback")
                recreate()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun addUserDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val name = Ui.field(this, box, "Name", "")
        val brand = Ui.field(this, box, "Brand (Samsung, Oppo, Vivo... leave blank for all)", "")
        val pin = Ui.field(this, box, "PIN (4-6 digits)", "", numeric = true)
        box.addView(Ui.label(this, "What can this person do?"))
        val roles = listOf("Cashier \u2014 billing only", "Manager \u2014 billing, stock, returns, cancelling bills")
        var role = "CASHIER"
        val sp = Ui.spinner(this, roles, roles[0])
        sp.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                role = if (pos == 1) "MANAGER" else "CASHIER"
            }
            override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
        }
        box.addView(sp)
        AlertDialog.Builder(this).setTitle("Add a user").setView(box)
            .setPositiveButton("Add") { _, _ ->
                val n = name.text.toString().trim()
                val pn = pin.text.toString()
                if (n.isEmpty() || pn.length < 4) { Ui.toast(this, "Name and a 4+ digit PIN are required"); return@setPositiveButton }
                val salt = Sec.newSalt()
                db.saveUser(User(name = n, role = role, pinHash = Sec.hash(pn, salt), salt = salt,
                    brand = brand.text.toString().trim()))
                db.audit("User added", n + " as " + (if (role == "MANAGER") "manager" else "cashier"))
                recreate()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun changePinDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val old = Ui.field(this, box, "Current PIN", "", numeric = true)
        val n1 = Ui.field(this, box, "New PIN", "", numeric = true)
        val n2 = Ui.field(this, box, "Confirm new PIN", "", numeric = true)
        AlertDialog.Builder(this).setTitle("Change PIN").setView(box)
            .setPositiveButton("Save") { _, _ ->
                val u = db.users().firstOrNull { it.name == Session.user } ?: db.users().firstOrNull { it.role == "OWNER" } ?: return@setPositiveButton
                if (!Sec.verify(old.text.toString(), u.salt, u.pinHash)) { Ui.toast(this, "Current PIN is wrong"); return@setPositiveButton }
                if (n1.text.toString().length < 4 || n1.text.toString() != n2.text.toString()) { Ui.toast(this, "New PINs do not match"); return@setPositiveButton }
                val salt = Sec.newSalt()
                u.salt = salt; u.pinHash = Sec.hash(n1.text.toString(), salt)
                db.saveUser(u)
                Ui.toast(this, "PIN updated")
            }.setNegativeButton("Cancel", null).show()
    }
}
