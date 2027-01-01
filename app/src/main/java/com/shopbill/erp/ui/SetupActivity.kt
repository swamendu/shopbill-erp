package com.shopbill.erp.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.data.ShopProfile
import com.shopbill.erp.data.User
import com.shopbill.erp.util.Catalog
import com.shopbill.erp.util.Sec
import java.io.File
import java.io.FileOutputStream

class SetupActivity : BaseActivity() {

    private var step = 0
    private lateinit var footerBar: LinearLayout
    private var typeQuery = ""
    private var typesOpen = false
    private lateinit var typeListBox: LinearLayout
    private var draft = ShopProfile()
    private val selectedUnits = LinkedHashSet<String>()
    private var logoPath = ""

    private lateinit var fName: EditText
    private lateinit var fAddr1: EditText
    private lateinit var fAddr2: EditText
    private lateinit var fCity: EditText
    private lateinit var fState: EditText
    private lateinit var fPin: EditText
    private lateinit var fPhone: EditText
    private lateinit var fEmail: EditText
    private lateinit var fGstin: EditText
    private lateinit var fPrefix: EditText
    private lateinit var fTemplate: EditText
    private lateinit var fNext: EditText
    private lateinit var fJuris: EditText
    private lateinit var fDecl: EditText
    private lateinit var fFooter: EditText
    private lateinit var fOwner: EditText
    private lateinit var fPin1: EditText
    private lateinit var fPin2: EditText
    private var taxMode = "GST"
    private var rateIncl = false
    private var logoView: TextView? = null

    private val pickLogo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                if (bmp != null) {
                    val side = minOf(bmp.width, bmp.height)
                    val sq = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
                    val scaled = Bitmap.createScaledBitmap(sq, 512, 512, true)
                    val f = File(filesDir, "logo.png")
                    FileOutputStream(f).use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    logoPath = f.absolutePath
                    logoView?.text = "Logo added (512x512)"
                    logoView?.setTextColor(Ui.BRAND)
                }
            } catch (e: Exception) {
                Ui.toast(this, "Could not read image")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedUnits.addAll(listOf("pcs", "kg", "g", "litre", "ml", "packet", "box", "dozen"))
        screen("Shop setup", back = false, footer = { bar -> footerBar = bar }) { render() }
    }

    private fun render() {
        body.removeAllViews()
        body.addView(Ui.tv(this, "Step ${step + 1} of 5", 12f, Ui.MUTED))
        body.addView(Ui.gap(this, 6f))
        when (step) {
            0 -> stepType()
            1 -> stepIdentity()
            2 -> stepInvoice()
            3 -> stepUnits()
            4 -> stepPin()
        }
    }

    private fun nav(nextLabel: String = "Next", showBack: Boolean = true, onNext: () -> Unit) {
        val row = Ui.row(this)
        if (showBack && step > 0) {
            val b = Ui.btn(this, "Back", false)
            b.setOnClickListener { step--; render() }
            row.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Ui.gap(this, 0f).also { it.layoutParams = LinearLayout.LayoutParams(dp(10f), 1) })
        }
        val n = Ui.btn(this, nextLabel, true)
        n.setOnClickListener { onNext() }
        row.addView(n, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (this::footerBar.isInitialized) {
            footerBar.removeAllViews()
            footerBar.addView(row)
        } else {
            body.addView(row)
        }
    }

    // ---------- step 0 ----------
    private fun demoChooser() {
        val names = arrayOf("Grocery / kirana",
            "Chaat & food counter", "Sweet shop", "Variety / general store",
            "Gift & fancy shop", "Hardware")
        val keys = arrayOf("grocery", "chaat", "sweet", "variety", "gift", "hardware")
        startActivity(android.content.Intent(this, DemoActivity::class.java))
        finish()
    }

    private fun demoRoleChooser(trade: String) {
        val roles = arrayOf(
            "Owner \u2014 sees the whole company",
            "Area manager \u2014 sees 4 or 5 outlets",
            "Outlet manager \u2014 sees one outlet",
            "Sales user \u2014 bills and adds stock",
            "Duty manager \u2014 manager cover when the manager is away",
            "Stock manager \u2014 audits and stock control"
        )
        val keys = arrayOf("OWNER", "AREA", "MANAGER", "CASHIER", "DUTY", "STOCK")
        val names = arrayOf("Owner", "Area Manager", "Outlet Manager", "Sales User", "Duty Manager", "Stock Manager")
        AlertDialog.Builder(this).setTitle("See the app as \u2014").setItems(roles) { _, which ->
            db.seedDemo(trade)
            Session.role = keys[which]
            Session.user = names[which]
            Session.brand = ""
            startActivity(android.content.Intent(this, HomeActivity::class.java).apply {
                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
            })
            finish()
        }.setNegativeButton("Cancel", null).show()
    }

    /**
     * P7S14: the shop-type step was a wall of tiles. Express billing and Restore from a
     * backup are the two things a person actually wants on this screen; the other twenty
     * shop types sit behind one drop-down that opens when they are asked for.
     */
    private val restoreFrom = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri: android.net.Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            val raw = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
            if (com.shopbill.erp.util.Safe.isEncrypted(raw)) {
                askRestorePassphrase { pass ->
                    try {
                        db.importJson(com.shopbill.erp.util.Safe.decrypt(raw, pass))
                        afterRestore()
                    } catch (e: Exception) { Ui.toast(this, "Wrong passphrase, or the file is damaged") }
                }
            } else {
                db.importJson(String(raw, Charsets.UTF_8))
                afterRestore()
            }
        } catch (e: Exception) { Ui.toast(this, "Could not read that file") }
    }

    private fun afterRestore() {
        Ui.toast(this, "Restored \u2014 opening your shop")
        startActivity(android.content.Intent(this, SplashActivity::class.java).apply {
            flags = android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK or android.content.Intent.FLAG_ACTIVITY_NEW_TASK
        })
        finish()
    }

    private fun askRestorePassphrase(then: (String) -> Unit) {
        val box = android.widget.EditText(this).apply {
            hint = "Passphrase for this backup"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setPadding(40, 30, 40, 30)
        }
        android.app.AlertDialog.Builder(this).setTitle("Backup passphrase").setView(box)
            .setPositiveButton("Restore") { _, _ -> then(box.text.toString()) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun stepType() {
        body.addView(Ui.tv(this, "What kind of shop is this?", 18f, Ui.INK, true))
        body.addView(Ui.gap(this, 4f))
        body.addView(Ui.tv(this, "This only decides default units and categories. You can change everything later.", 12f, Ui.MUTED))
        body.addView(Ui.gap(this, 10f))
        val demo = Ui.btn(this, "Try the demo first \u2014 sample shop, no setup", true)
        demo.setOnClickListener { demoChooser() }
        if (!com.shopbill.erp.BuildConfig.DEMO_APP) demo.visibility = android.view.View.GONE
        body.addView(demo, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        if (com.shopbill.erp.BuildConfig.DEMO_APP) {
            body.addView(Ui.tv(this, "The demo has sample items, customers, bills, a finance sale and a DOA return. You can clear it any time from Settings.", 11f, Ui.MUTED))
        } else {
            body.addView(Ui.tv(this, "You can change any of this later from Settings.", 11f, Ui.MUTED))
        }
        body.addView(Ui.gap(this, 12f))

        // the two things worth a tap on this screen
        val ex = Ui.card(this)
        ex.addView(Ui.tv(this, "Express billing", 15f, Ui.INK, true))
        ex.addView(Ui.tv(this, "Shop name and phone, then straight to billing \u2014 no GST, no HSN, no schemes.", 11f, Ui.MUTED))
        ex.setOnClickListener {
            startActivity(android.content.Intent(this, ExpressSetupActivity::class.java))
            finish()
        }
        body.addView(ex)
        body.addView(Ui.gap(this, 10f))

        val res = Ui.card(this)
        res.addView(Ui.tv(this, "Restore from a backup", 15f, Ui.INK, true))
        res.addView(Ui.tv(this, "Already have a ShopBill backup? Pick the file and the shop comes back as it was \u2014 no setup needed.", 11f, Ui.MUTED))
        res.setOnClickListener { restoreFrom.launch(arrayOf("application/octet-stream", "application/json", "*/*")) }
        body.addView(res)
        body.addView(Ui.gap(this, 14f))

        // every other shop type, behind one drop-down
        val chosen = draft.businessType.ifBlank { "Choose your shop type" }
        val dd = Ui.btn(this, chosen + (if (typesOpen) "   \u25B4" else "   \u25BE"), false)
        dd.setOnClickListener { typesOpen = !typesOpen; render() }
        body.addView(dd, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        if (typesOpen) {
            body.addView(Ui.gap(this, 8f))
            val search = Ui.et(this, "Search shop type")
            search.setText(typeQuery)
            search.addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(e: Editable?) { typeQuery = e?.toString() ?: ""; renderTypeList() }
                override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}
                override fun onTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}
            })
            body.addView(search)
            body.addView(Ui.gap(this, 8f))
            typeListBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            body.addView(typeListBox)
            renderTypeList()
        }
        nav("Next") {
            if (draft.businessType.isBlank()) draft.businessType = "Other"
            typesOpen = false
            step = 1; render()
        }
    }

    private fun sectionLabel(text: String) {
        val t = Ui.tv(this, text, 11f, Ui.MUTED, true)
        t.setPadding(0, dp(6f), 0, dp(6f))
        typeListBox.addView(t)
    }

    private fun pickType(name: String) {
        val p = Catalog.PRESETS.firstOrNull { it.name == name } ?: return
        draft.businessType = p.name
        selectedUnits.clear()
        selectedUnits.addAll(p.units)
        // P7S14: choosing a type closes the drop-down, so the screen goes back to two cards
        // and the chosen type on the button
        typesOpen = false
        typeQuery = ""
        render()
    }

    private fun typeCard(p: Catalog.Preset) {
        val c = Ui.card(this)
        val sel = draft.businessType == p.name
        c.background = Ui.rounded(if (sel) Ui.SOFT else Ui.WHITE, 12f, this, if (sel) 2 else 1, if (sel) Ui.BRAND else Ui.LINE)
        c.addView(Ui.tv(this, p.name, 15f, Ui.INK, true))
        c.addView(Ui.tv(this, "Units: " + p.units.joinToString(", "), 11f, Ui.MUTED))
        c.setOnClickListener {
            draft.businessType = p.name
            selectedUnits.clear()
            selectedUnits.addAll(p.units)
            render()
        }
        typeListBox.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        typeListBox.addView(Ui.gap(this, 8f))
    }

    private fun gridOf(cards: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
        var i = 0
        while (i < cards.size) {
            val row = Ui.row(this)
            for (k in 0..1) {
                val idx = i + k
                if (idx >= cards.size) {
                    row.addView(android.view.View(this), LinearLayout.LayoutParams(0, 1, 1f))
                    continue
                }
                val (name, units) = cards[idx]
                val sel = selected == name
                val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12f), dp(10f), dp(12f), dp(10f)) }
                c.background = Ui.rounded(if (sel) Ui.SOFT else Ui.WHITE, 10f, this, if (sel) 2 else 1, if (sel) Ui.BRAND else Ui.LINE)
                c.addView(Ui.tv(this, name, 13f, Ui.INK, true))
                c.addView(Ui.tv(this, units, 10f, Ui.MUTED))
                c.setOnClickListener { onPick(name) }
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                lp.setMargins(dp(4f), dp(4f), dp(4f), dp(4f))
                row.addView(c, lp)
            }
            typeListBox.addView(row)
            i += 2
        }
    }

    private fun renderTypeList() {
        typeListBox.removeAllViews()
        val q = typeQuery.trim().lowercase()
        if (q.isEmpty()) {
            val popular = Catalog.PRESETS.filter { it.popular }
            if (popular.isNotEmpty()) {
                sectionLabel("POPULAR")
                gridOf(popular.map { it.name to ("Units: " + it.units.joinToString(", ")) }, draft.businessType) { name -> pickType(name) }
            }
            sectionLabel("ALL SHOP TYPES")
            gridOf(Catalog.PRESETS.filter { !it.popular }.map { it.name to ("Units: " + it.units.joinToString(", ")) },
                draft.businessType) { name -> pickType(name) }
        } else {
            val matches = Catalog.PRESETS.filter { it.name.lowercase().contains(q) }
            if (matches.isEmpty()) typeListBox.addView(Ui.tv(this, "No match \u2014 use \u2018Something else\u2019 below.", 12f, Ui.MUTED))
            gridOf(matches.map { it.name to ("Units: " + it.units.joinToString(", ")) }, draft.businessType) { name -> pickType(name) }
        }
        val other = Ui.card(this)
        val selOther = draft.businessType == "Other"
        other.background = Ui.rounded(if (selOther) Ui.SOFT else Ui.WHITE, 12f, this, if (selOther) 2 else 1, if (selOther) Ui.BRAND else Ui.LINE)
        other.addView(Ui.tv(this, "Something else \u2014 I will set it up myself", 15f, Ui.INK, true))
        other.addView(Ui.tv(this, "Type your own trade name, then tick the units you sell in.", 11f, Ui.MUTED))
        other.setOnClickListener {
            draft.businessType = "Other"
            selectedUnits.clear()
            render()
        }
        typeListBox.addView(other, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        typeListBox.addView(Ui.gap(this, 8f))
    }

    // ---------- step 1 ----------
    private fun stepIdentity() {
        body.addView(Ui.tv(this, "Shop identity", 18f, Ui.INK, true))
        body.addView(Ui.gap(this, 4f))
        body.addView(Ui.tv(this, "This prints on the top-left of every invoice.", 12f, Ui.MUTED))
        body.addView(Ui.gap(this, 12f))

        fName = Ui.field(this, body, "Shop name *", draft.name)
        fAddr1 = Ui.field(this, body, "Address line 1", draft.addr1)
        fAddr2 = Ui.field(this, body, "Address line 2", draft.addr2)
        fCity = Ui.field(this, body, "City", draft.city)
        fState = Ui.field(this, body, "State", draft.state)
        fPin = Ui.field(this, body, "PIN code", draft.pincode, numeric = true)
        fPhone = Ui.field(this, body, "Phone", draft.phone)
        fEmail = Ui.field(this, body, "Email", draft.email)
        fGstin = Ui.field(this, body, "GSTIN (leave blank if not registered)", draft.gstin)

        body.addView(Ui.gap(this, 6f))
        body.addView(Ui.label(this, "Logo (optional, square)"))
        val logoCard = Ui.card(this)
        logoView = Ui.tv(this, if (logoPath.isBlank()) "Tap to choose logo image" else "Logo added (512x512)", 14f, if (logoPath.isBlank()) Ui.MUTED else Ui.BRAND, true)
        logoCard.gravity = Gravity.CENTER
        logoCard.setPadding(dp(14f), dp(24f), dp(14f), dp(24f))
        logoCard.addView(logoView)
        logoCard.setOnClickListener { pickLogo.launch("image/*") }
        body.addView(logoCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        nav("Next") {
            draft.name = fName.text.toString().trim()
            draft.addr1 = fAddr1.text.toString().trim()
            draft.addr2 = fAddr2.text.toString().trim()
            draft.city = fCity.text.toString().trim()
            draft.state = fState.text.toString().trim()
            draft.pincode = fPin.text.toString().trim()
            draft.phone = fPhone.text.toString().trim()
            draft.email = fEmail.text.toString().trim()
            draft.gstin = fGstin.text.toString().trim().uppercase()
            draft.logoPath = logoPath
            if (draft.name.isBlank()) { Ui.toast(this, "Shop name is required"); return@nav }
            step = 2; render()
        }
    }

    // ---------- step 2 ----------
    private fun stepInvoice() {
        body.addView(Ui.tv(this, "Tax & invoice settings", 18f, Ui.INK, true))
        body.addView(Ui.gap(this, 12f))

        body.addView(Ui.label(this, "Tax mode"))
        val modes = listOf("GST invoice", "Non-GST simple bill")
        val sp = Ui.spinner(this, modes, if (taxMode == "GST") modes[0] else modes[1])
        body.addView(sp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        sp.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) { taxMode = if (pos == 0) "GST" else "NONGST" }
            override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
        }

        fPrefix = Ui.field(this, body, "Invoice number prefix", draft.invoicePrefix.ifBlank { "INV" })
        fTemplate = Ui.field(this, body, "Number format ({PREFIX} {YYYY} {YY} {MM} {FY} {SEQ})", draft.invoiceTemplate)
        fNext = Ui.field(this, body, "Next invoice number", draft.nextNumber.toString(), numeric = true)
        fJuris = Ui.field(this, body, "Jurisdiction city (Subject to ___ Jurisdiction)", draft.jurisdiction)
        fDecl = Ui.field(this, body, "Declaration text", draft.declaration, multiline = true)
        fFooter = Ui.field(this, body, "Footer line", draft.footerNote)

        body.addView(Ui.gap(this, 8f))
        val cb = CheckBox(this).apply {
            text = "Item rates include GST (back-calculate tax)"
            isChecked = draft.rateIncludesTax
            setOnCheckedChangeListener { _, v -> rateIncl = v }
        }
        body.addView(cb)

        nav("Next") {
            draft.taxMode = taxMode
            draft.invoicePrefix = fPrefix.text.toString().trim()
            draft.invoiceTemplate = fTemplate.text.toString().trim().ifBlank { "{PREFIX}/{YYYY}/{SEQ}" }
            draft.nextNumber = Ui.num(fNext.text.toString()).toLong().let { if (it < 1) 1 else it }
            draft.jurisdiction = fJuris.text.toString().trim()
            draft.declaration = fDecl.text.toString().trim()
            draft.footerNote = fFooter.text.toString().trim()
            draft.rateIncludesTax = rateIncl
            step = 3; render()
        }
    }

    // ---------- step 3 ----------
    private fun stepUnits() {
        body.addView(Ui.tv(this, "Units & categories", 18f, Ui.INK, true))
        body.addView(Ui.gap(this, 4f))
        body.addView(Ui.tv(this, "Tick every unit your shop sells in. Decimal units allow 0.750 kg etc.", 12f, Ui.MUTED))
        body.addView(Ui.gap(this, 12f))

        val card = Ui.card(this)
        for (u in Catalog.UNITS) {
            val cb = CheckBox(this).apply {
                text = u.label + if (u.decimal) "   (decimal)" else ""
                isChecked = selectedUnits.contains(u.code)
                setOnCheckedChangeListener { _, v -> if (v) selectedUnits.add(u.code) else selectedUnits.remove(u.code) }
            }
            card.addView(cb)
        }
        body.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        body.addView(Ui.gap(this, 14f))

        body.addView(Ui.tv(this, "Categories", 15f, Ui.INK, true))
        body.addView(Ui.gap(this, 6f))
        val cats = db.categories()
        if (cats.isEmpty()) body.addView(Ui.tv(this, "No categories yet.", 13f, Ui.MUTED))
        for (c in cats) {
            val r = Ui.kv(this, c.name, "remove")
            r.setOnClickListener {
                confirm("Remove category", "Remove ${c.name}?") { db.deleteCategory(c.id); render() }
            }
            body.addView(r)
        }
        body.addView(Ui.gap(this, 6f))
        val addBtn = Ui.btn(this, "+ Add category", false)
        addBtn.setOnClickListener { addCategoryDialog() }
        body.addView(addBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        nav("Next") {
            if (selectedUnits.isEmpty()) selectedUnits.add("pcs")
            draft.enabledUnits = selectedUnits.joinToString(",")
            step = 4; render()
        }
    }

    private fun addCategoryDialog() {
        val e = EditText(this).apply { hint = "Category name" }
        AlertDialog.Builder(this).setTitle("New category").setView(e)
            .setPositiveButton("Add") { _, _ ->
                val n = e.text.toString().trim()
                if (n.isNotEmpty() && db.categories().none { it.name.equals(n, true) }) {
                    db.addCategory(n); render()
                }
            }.setNegativeButton("Cancel", null).show()
    }

    // ---------- step 4 ----------
    private fun stepPin() {
        body.addView(Ui.tv(this, "Owner profile & PIN", 18f, Ui.INK, true))
        body.addView(Ui.gap(this, 4f))
        body.addView(Ui.tv(this, "The PIN unlocks the app. It is stored as a PBKDF2 hash, never as plain text.", 12f, Ui.MUTED))
        body.addView(Ui.gap(this, 12f))
        fOwner = Ui.field(this, body, "Owner name")
        fPin1 = Ui.field(this, body, "PIN (4-6 digits)", numeric = true)
        fPin2 = Ui.field(this, body, "Confirm PIN", numeric = true)

        nav("Finish setup") {
            val pin = fPin1.text.toString()
            if (pin.length < 4) { Ui.toast(this, "PIN must be at least 4 digits"); return@nav }
            if (pin != fPin2.text.toString()) { Ui.toast(this, "PINs do not match"); return@nav }
            val salt = Sec.newSalt()
            db.saveProfile(draft)
            db.saveUser(User(name = fOwner.text.toString().trim().ifBlank { "Owner" }, role = "OWNER", pinHash = Sec.hash(pin, salt), salt = salt))
            if (db.categories().isEmpty()) {
                val preset = Catalog.PRESETS.firstOrNull { it.name == draft.businessType }
                preset?.categories?.forEach { db.addCategory(it) }
            }
            Session.role = "OWNER"
            Session.user = fOwner.text.toString().trim().ifBlank { "Owner" }
            startActivity(Intent(this, HomeActivity::class.java))
            finish()
        }
    }
}
