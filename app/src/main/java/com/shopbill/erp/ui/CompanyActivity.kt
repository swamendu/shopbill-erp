package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.data.Gstin
import com.shopbill.erp.data.Outlet

/** Company structure: registrations, outlets and the DMS codes the brands assign. */
class CompanyActivity : BaseActivity() {

    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db.seedCompanyStructure()
        screen("Company", back = true) { root ->
            val tree = Ui.card(this)
            tree.addView(Ui.tv(this, "Who reports to whom", 13f, Ui.INK, true))
            tree.addView(Ui.tv(this, "Owner \u2014 the whole company", 12f, Ui.INK))
            tree.addView(Ui.tv(this, "    Area manager \u2014 4 or 5 outlets", 12f, Ui.MUTED))
            tree.addView(Ui.tv(this, "        Outlet manager \u2014 one outlet", 12f, Ui.MUTED))
            tree.addView(Ui.tv(this, "            Sales user \u2014 bills, adds stock", 12f, Ui.MUTED))
            tree.addView(Ui.tv(this, "            Stock manager \u2014 audits, stock control", 12f, Ui.MUTED))
            tree.addView(Ui.tv(this, "            Duty manager \u2014 covers when the manager is away", 12f, Ui.MUTED))
            tree.addView(Ui.tv(this, "Each level sees one ring wider than the one below it.", 11f, Ui.BRAND))
            root.addView(tree)
            root.addView(Ui.gap(this, 10f))
            root.addView(Ui.tv(this, "One company can hold several GST registrations, and each registration several outlets. Stock moves freely inside a registration and never between two of them.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 8f))
            val add = Ui.btn(this, "Add a GST registration", true)
            add.setOnClickListener { editGstin(null) }
            root.addView(add, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()
        val regs = db.gstins()
        if (regs.isEmpty()) {
            box.addView(Ui.tv(this, "No registrations yet.", 12f, Ui.MUTED))
            return
        }
        for (g in regs) {
            val card = Ui.card(this)
            card.addView(Ui.tv(this, g.label.ifBlank { "Registration" }, 14f, Ui.INK, true))
            card.addView(Ui.tv(this, "GSTIN " + g.number.ifBlank { "not set" } + (if (g.state.isNotBlank()) "  \u00B7  " + g.state else ""), 12f, Ui.MUTED))
            val fp = db.groupKeyFingerprint(g.id)
            card.addView(Ui.tv(this, if (fp == null) "Transfer key: not set up" else "Transfer key: " + fp,
                11f, if (fp == null) Ui.DANGER else Ui.BRAND))
            card.setOnClickListener { editGstin(g) }
            card.setOnLongClickListener {
                if (!Session.isOwner()) Ui.toast(this, "Only the owner can remove a registration")
                else confirm("Remove registration", "Remove " + g.label + " and all its outlets? Bills already issued are not touched.") {
                    db.deleteGstin(g.id); render()
                }
                true
            }
            box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 6f))

            val outs = db.outlets(g.id)
            for (o in outs) {
                val oc = Ui.card(this)
                oc.addView(Ui.tv(this, "   " + o.name + (if (o.code.isNotBlank()) "  (" + o.code + ")" else ""), 13f, Ui.INK))
                val dms = when {
                    o.dmsCode.isBlank() -> "No DMS code"
                    o.dmsParent.isNotBlank() && o.dmsParent != o.dmsCode -> "DMS " + o.dmsCode + "  \u00B7  under " + o.dmsParent
                    else -> "DMS " + o.dmsCode
                }
                oc.addView(Ui.tv(this, "   " + dms + (if (o.brand.isNotBlank()) "  \u00B7  " + o.brand else ""), 11f, Ui.MUTED))
                oc.setOnClickListener { editOutlet(g.id, o) }
                oc.setOnLongClickListener {
                    if (!Session.isOwner()) Ui.toast(this, "Only the owner can remove an outlet")
                    else confirm("Remove outlet", "Remove " + o.name + "?") { db.deleteOutlet(o.id); render() }
                    true
                }
                box.addView(oc, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                box.addView(Ui.gap(this, 6f))
            }
            if (Session.isOwner()) {
                val keyBtn = Ui.btn(this, if (db.groupKeyFingerprint(g.id) == null)
                    "Set up the transfer key for " + g.label else "Transfer key options \u2014 " + g.label, false)
                keyBtn.setOnClickListener { keyMenu(g) }
                box.addView(keyBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                box.addView(Ui.gap(this, 6f))
            }
            val addOut = Ui.btn(this, "Add an outlet under " + g.label, false)
            addOut.setOnClickListener { editOutlet(g.id, null) }
            box.addView(addOut, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 14f))
        }
    }

    private fun keyMenu(g: Gstin) {
        val has = db.groupKeyFingerprint(g.id) != null
        val opts = if (has) arrayOf("Show the setup code", "Replace the key", "How this works")
        else arrayOf("Create a new key", "Join with a setup code from another phone", "How this works")
        AlertDialog.Builder(this).setTitle(g.label).setItems(opts) { _, which ->
            when {
                !has && which == 0 -> createKey(g)
                !has && which == 1 -> joinKey(g)
                has && which == 0 -> showCode(g)
                has && which == 1 -> confirm("Replace the key?",
                    "Every other phone in this registration will have to be re-joined with the new code, or transfers between them will stop verifying.") { createKey(g) }
                else -> howItWorks()
            }
        }.show()
    }

    private fun howItWorks() {
        AlertDialog.Builder(this).setTitle("How the transfer key works")
            .setMessage("All the outlets in one registration share a secret. It lets one outlet prove to another that a transfer is genuine, with no internet on either phone.\n\n" +
                "Set it up on one phone, then take the setup code to every other phone in this registration and use \u2018Join\u2019. The fingerprint on each phone must read the same.\n\n" +
                "The secret is stored encrypted by a key held in this phone\u2019s keystore. It never leaves the phone except as the setup code you choose to share.")
            .setPositiveButton("OK", null).show()
    }

    private fun createKey(g: Gstin) {
        val secret = com.shopbill.erp.util.TransferKeys.newSecret()
        db.saveGroupKey(g.id, com.shopbill.erp.util.TransferKeys.seal(secret))
        db.audit("Transfer key created", g.label)
        Ui.toast(this, "Key created")
        render()
        showCode(g)
    }

    private fun showCode(g: Gstin) {
        val blob = db.groupKeyBlob(g.id) ?: return
        val secret = com.shopbill.erp.util.TransferKeys.open(blob) ?: return
        val code = com.shopbill.erp.util.TransferKeys.encode(secret)
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        v.addView(Ui.tv(this, "Fingerprint " + com.shopbill.erp.util.TransferKeys.fingerprint(secret), 13f, Ui.BRAND, true))
        v.addView(Ui.tv(this, "Enter this code on every other phone in " + g.label + ". It is the same secret \u2014 treat it like a password.", 11f, Ui.MUTED))
        val codeView = Ui.tv(this, code, 13f, Ui.INK)
        codeView.setTextIsSelectable(true)
        v.addView(codeView)
        AlertDialog.Builder(this).setTitle("Setup code").setView(v)
            .setPositiveButton("Copy") { _, _ ->
                val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("ShopBill key", code))
                Ui.toast(this, "Copied")
            }.setNegativeButton("Close", null).show()
    }

    private fun joinKey(g: Gstin) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val field = Ui.field(this, v, "Setup code from the first phone", "")
        AlertDialog.Builder(this).setTitle("Join " + g.label).setView(v)
            .setPositiveButton("Join") { _, _ ->
                val secret = com.shopbill.erp.util.TransferKeys.decode(field.text.toString())
                if (secret == null) { Ui.toast(this, "That code is not valid \u2014 check for missing characters"); return@setPositiveButton }
                db.saveGroupKey(g.id, com.shopbill.erp.util.TransferKeys.seal(secret))
                db.audit("Transfer key joined", g.label + " " + com.shopbill.erp.util.TransferKeys.fingerprint(secret))
                Ui.toast(this, "Joined. Fingerprint " + com.shopbill.erp.util.TransferKeys.fingerprint(secret))
                render()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun editGstin(existing: Gstin?) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val label = Ui.field(this, v, "Name for this registration (e.g. Main / Exclusive)", existing?.label ?: "")
        val number = Ui.field(this, v, "GSTIN", existing?.number ?: "")
        val state = Ui.field(this, v, "State", existing?.state ?: "")
        val address = Ui.field(this, v, "Address", existing?.address ?: "", multiline = true)
        AlertDialog.Builder(this).setTitle(if (existing == null) "New registration" else "Edit registration").setView(v)
            .setPositiveButton("Save") { _, _ ->
                val n = number.text.toString().trim()
                if (n.length in 1..14) { Ui.toast(this, "A GSTIN is 15 characters"); return@setPositiveButton }
                db.saveGstin(Gstin(id = existing?.id ?: 0, label = label.text.toString().trim(),
                    number = n, state = state.text.toString().trim(), address = address.text.toString().trim()))
                db.audit("Registration saved", label.text.toString().trim() + " " + n)
                render()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun editOutlet(gstinId: Long, existing: Outlet?) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val name = Ui.field(this, v, "Outlet name", existing?.name ?: "")
        val code = Ui.field(this, v, "Short code (used in bill numbers, e.g. M1)", existing?.code ?: "")
        val brand = Ui.field(this, v, "Brand / format (e.g. Samsung Exclusive)", existing?.brand ?: "")
        val dms = Ui.field(this, v, "DMS code for this outlet", existing?.dmsCode ?: "")
        val parent = Ui.field(this, v, "Mother DMS code (if this is a child outlet)", existing?.dmsParent ?: "")
        val addr = Ui.field(this, v, "Address", existing?.address ?: "", multiline = true)
        v.addView(Ui.tv(this, "Schemes and prices follow the DMS code, so an exclusive store keeps its own percentages.", 11f, Ui.MUTED))
        AlertDialog.Builder(this).setTitle(if (existing == null) "New outlet" else "Edit outlet").setView(v)
            .setPositiveButton("Save") { _, _ ->
                val n = name.text.toString().trim()
                if (n.isEmpty()) { Ui.toast(this, "Give the outlet a name"); return@setPositiveButton }
                db.saveOutlet(Outlet(id = existing?.id ?: 0, gstinId = gstinId, name = n,
                    code = code.text.toString().trim(), dmsCode = dms.text.toString().trim(),
                    dmsParent = parent.text.toString().trim(), brand = brand.text.toString().trim(),
                    address = addr.text.toString().trim()))
                db.audit("Outlet saved", n + " under registration " + gstinId)
                render()
            }.setNegativeButton("Cancel", null).show()
    }
}
