package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.util.Perms
import com.shopbill.erp.util.Sec

/** One screen to change everything about a person: name, role, brand, PIN, permissions. */
class UserEditActivity : BaseActivity() {

    private var userId = 0L
    private lateinit var fName: android.widget.EditText
    private lateinit var spRole: android.widget.Spinner
    private lateinit var spBrand: android.widget.Spinner
    private lateinit var fPin: android.widget.EditText
    private var brands: List<String> = listOf("All brands")

    private val roles = listOf("Sales user", "Outlet manager", "Duty manager", "Stock manager", "Area manager", "Owner")
    private val roleKeys = listOf("CASHIER", "MANAGER", "DUTY", "STOCK", "AREA", "OWNER")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        userId = intent.getLongExtra("id", 0L)
        val u = db.users().firstOrNull { it.id == userId }
        if (u == null) { Ui.toast(this, "That person no longer exists"); finish(); return }
        val canEditRole = Session.isOwner()
        val canEdit = Session.isOwner() || Session.isManager() || Session.isStockManager()

        screen(u.name.ifBlank { "User" }, back = true, footer = { bar ->
            val save = Ui.btn(this, "Save", true)
            save.setOnClickListener { saveAll(u) }
            bar.addView(save)
        }) { root ->
            if (!canEdit) {
                root.addView(Ui.tv(this, "Only a manager or the owner can change a person's settings.", 13f, Ui.DANGER))
                return@screen
            }
            root.addView(Ui.tv(this, "Change anything here. The name is stamped on every bill they make.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 12f))

            fName = Ui.field(this, root, "Name", u.name)
            root.addView(Ui.tv(this, "Role", 13f, Ui.INK, true))
            spRole = Ui.spinner(this, roles, roles[roleKeys.indexOf(u.role).coerceAtLeast(0)])
            spRole.isEnabled = canEditRole
            root.addView(spRole)
            if (!canEditRole) root.addView(Ui.tv(this, "Only the owner can change a role.", 11f, Ui.MUTED))

            root.addView(Ui.gap(this, 8f))
            root.addView(Ui.tv(this, "Brand", 13f, Ui.INK, true))
            root.addView(Ui.tv(this, "One brand only. All brands means no restriction.", 11f, Ui.MUTED))
            brands = listOf("All brands") + db.items("", 0, false, 500).map { it.brand }.filter { it.isNotBlank() }.distinct().sorted()
            spBrand = Ui.spinner(this, brands, if (u.brand.isBlank()) "All brands" else u.brand)
            root.addView(spBrand)

            root.addView(Ui.gap(this, 8f))
            fPin = Ui.field(this, root, "New PIN (leave empty to keep the old one)", "", numeric = true)

            root.addView(Ui.gap(this, 14f))
            val perms = Ui.btn(this, "What this person can do", true)
            perms.setOnClickListener {
                startActivity(Intent(this, UserPermsActivity::class.java).putExtra("id", userId))
            }
            root.addView(perms, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 8f))

            val move = Ui.btn(this, "Move to another outlet", false)
            move.setOnClickListener {
                val outs = db.outlets()
                if (outs.isEmpty()) { Ui.toast(this, "Add outlets first"); return@setOnClickListener }
                android.app.AlertDialog.Builder(this).setTitle("Move " + u.name + " to")
                    .setItems(outs.map { it.name }.toTypedArray()) { _, i ->
                        db.setUserOutlet(u.id, outs[i].id)
                        Ui.toast(this, u.name + " now bills at " + outs[i].name)
                    }.setNegativeButton("Cancel", null).show()
            }
            root.addView(move, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 8f))

            val loan = Ui.btn(this, "Let them bill at another outlet today", false)
            loan.setOnClickListener { loanDialog(u) }
            root.addView(loan, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 8f))

            if (Session.isOwner() && u.role != "OWNER") {
                val del = Ui.btn(this, "Remove this person", false)
                del.setOnClickListener {
                    confirm("Remove " + u.name + "?", "Their bills stay in the records. The person can no longer log in.") {
                        db.deleteUser(u.id); finish()
                    }
                }
                root.addView(del, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        }
    }

    private fun loanDialog(u: com.shopbill.erp.data.User) {
        val here = db.currentOutlet() ?: return
        val hosts = db.outlets().filter { it.id != here.id && db.sameRegistration(it.id, here.id) }
        if (hosts.isEmpty()) { Ui.toast(this, "No other outlet under the same GST registration"); return }
        android.app.AlertDialog.Builder(this).setTitle("Bill at which outlet?")
            .setItems(hosts.map { it.name }.toTypedArray()) { _, h ->
                val host = hosts[h]
                confirm("Allow " + u.name + " to bill at " + host.name + " today?",
                    "The bill will carry " + host.name + "'s GSTIN and invoice number, and " + u.name +
                        " will be named as coming from " + here.name + ". It expires at midnight.") {
                    val end = java.util.Calendar.getInstance().apply {
                        add(java.util.Calendar.DAY_OF_YEAR, 1)
                        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    db.grantLoan(u.name, here.id, here.name, host.id, host.name, Session.user, end)
                    Ui.toast(this, u.name + " may bill at " + host.name + " until midnight")
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun saveAll(u: com.shopbill.erp.data.User) {
        val name = fName.text.toString().trim()
        if (name.isBlank()) { fName.error = "Name is required"; return }
        val newRole = if (Session.isOwner()) roleKeys[spRole.selectedItemPosition] else u.role
        val newBrand = if (spBrand.selectedItemPosition <= 0) "" else brands[spBrand.selectedItemPosition]
        val pin = fPin.text.toString().trim()
        var salt = u.salt
        var hash = u.pinHash
        if (pin.isNotBlank()) {
            if (pin.length < 4) { fPin.error = "At least 4 digits"; return }
            salt = java.util.UUID.randomUUID().toString().replace("-", "")
            hash = Sec.hash(pin, salt)
        }
        var perms = u.perms
        if (newRole != u.role) perms = Perms.join(Perms.preset(newRole))
        db.saveUser(u.copy(name = name, role = newRole, brand = newBrand, salt = salt,
            pinHash = hash, perms = perms))
        db.audit("User changed", name + " role " + newRole + (if (pin.isNotBlank()) ", PIN reset" else ""))
        Ui.toast(this, "Saved")
        finish()
    }
}
