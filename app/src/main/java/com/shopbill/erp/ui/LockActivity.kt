package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.data.Db
import com.shopbill.erp.util.Sec

class LockActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = intent.getStringExtra("target") ?: "home"
        screen("Unlock", back = false) { root ->
            root.addView(Ui.tv(this, profile.name.ifBlank { "ShopBill ERP" }, 22f, Ui.INK, true))
            root.addView(Ui.gap(this, 4f))
            root.addView(Ui.tv(this, "Select your profile to continue", 13f, Ui.MUTED))
            if (com.shopbill.erp.BuildConfig.DEMO_APP) {
                root.addView(Ui.gap(this, 6f))
                root.addView(Ui.tv(this, "Demo PIN for every profile: 0000", 12f, Ui.BRAND, true))
            }
            root.addView(Ui.gap(this, 18f))

            val users = db.users()
            if (users.isEmpty()) {
                root.addView(Ui.tv(this, "No profiles found. Please complete setup.", 14f, Ui.DANGER))
                return@screen
            }
            for (u in users) {
                val card = Ui.card(this)
                card.addView(Ui.tv(this, u.name.ifBlank { "User" }, 16f, Ui.INK, true))
                val label = when (u.role) {
                    "OWNER" -> "Owner"
                    "AREA" -> "Area manager"
                    "MANAGER" -> "Outlet manager"
                    "DUTY" -> "Duty manager"
                    "STOCK" -> "Stock manager"
                    else -> "Sales user"
                }
                card.addView(Ui.tv(this, label + (if (u.brand.isNotBlank()) "  \u00B7  " + u.brand else ""), 12f, Ui.MUTED))
                card.setOnClickListener { askPin(u.id, u.name, u.role, target) }
                // P7S19: the phone's own fingerprint unlocks the owner's profile; staff
                // keep their PIN, because Android cannot tell one finger from another
                if (u.role == "OWNER" && db.metaBool("sec.fingerprint", false) &&
                    android.os.Build.VERSION.SDK_INT >= 28) {
                    card.addView(Ui.tv(this, "Tap here, then use fingerprint", 11f, Ui.BRAND))
                    card.setOnClickListener { askFingerprint(u, target) }
                    card.setOnLongClickListener { askPin(u.id, u.name, u.role, target); true }
                }
                root.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(Ui.gap(this, 10f))
            }
        }
    }

    /** P7S19: Android's BiometricPrompt, on the owner's card only, with the PIN behind it. */
    private fun askFingerprint(u: com.shopbill.erp.data.User, target: String) {
        if (android.os.Build.VERSION.SDK_INT < 28) { askPin(u.id, u.name, u.role, target); return }
        try {
            val exec = mainExecutor
            val prompt = android.hardware.biometrics.BiometricPrompt.Builder(this)
                .setTitle("Unlock " + profile.name.ifBlank { "ShopBill ERP" })
                .setSubtitle("Fingerprint for " + u.name)
                .setNegativeButton("Use PIN", exec,
                    android.content.DialogInterface.OnClickListener { _, _ ->
                        askPin(u.id, u.name, u.role, target)
                    })
                .build()
            prompt.authenticate(android.os.CancellationSignal(), exec,
                object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) {
                        unlockAs(u, target)
                    }
                    override fun onAuthenticationError(code: Int, msg: CharSequence?) {
                        // the finger failed or the sensor is locked - the PIN is the way in
                    }
                })
        } catch (e: Exception) {
            Ui.toast(this, "Fingerprint is not available on this phone")
            askPin(u.id, u.name, u.role, target)
        }
    }

    private fun unlockAs(u: com.shopbill.erp.data.User, target: String) {
        Session.role = u.role
        Session.user = u.name
        Session.brand = u.brand
        Session.perms = com.shopbill.erp.util.Perms.parse(u.perms).ifEmpty {
            com.shopbill.erp.util.Perms.preset(u.role)
        }
        val next = if (target == "billing") BillingActivity::class.java else HomeActivity::class.java
        startActivity(Intent(this, next))
        finish()
    }

    private fun askPin(id: Long, name: String, role: String, target: String) {
        val box = LinearLayout(this).apply { setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val pin = EditText(this).apply {
            hint = "4-6 digit PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setSingleLine()
        }
        box.addView(pin)
        val d = AlertDialog.Builder(this)
            .setTitle("PIN for $name")
            .setView(box)
            .setPositiveButton("Unlock", null)
            .setNegativeButton("Cancel", null)
            .create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val u = db.users().firstOrNull { it.id == id }
                if (u != null && Sec.verify(pin.text.toString(), u.salt, u.pinHash)) {
                    d.dismiss()
                    Session.role = role
                    Session.user = name
                    Session.brand = u.brand
                    Session.perms = com.shopbill.erp.util.Perms.parse(u.perms).ifEmpty {
                        com.shopbill.erp.util.Perms.preset(u.role)
                    }
                    val next = if (target == "billing") BillingActivity::class.java else HomeActivity::class.java
                    startActivity(Intent(this, next))
                    finish()
                } else {
                    pin.error = "Wrong PIN"
                }
            }
        }
        d.show()
    }
}

object Session {
    var role: String = "OWNER"
    var user: String = "Owner"
    var outletId: Long = 0
    var brand: String = ""
    var outletName: String = ""
    /** what this person may do, loaded at login */
    var perms: Set<String> = emptySet()
    /** set while this person is billing at another outlet on a granted loan */
    var loanOutletId: Long = 0
    var loanOutletName: String = ""
    var loanHomeName: String = ""
    fun can(key: String): Boolean = role == "OWNER" || perms.contains(key)
    fun canBillBrand(brand: String): Boolean = can("anyBrand") || brand.isBlank() && can("unbranded") || (this.brand.isNotBlank() && this.brand.equals(brand, true))
    fun isOwner(): Boolean = role == "OWNER"
    fun isArea(): Boolean = role == "AREA"
    fun isStockManager(): Boolean = role == "STOCK" || role == "OWNER" || role == "MANAGER"
    fun isDuty(): Boolean = role == "DUTY"
    fun isManager(): Boolean = role == "MANAGER" || role == "AREA" || role == "DUTY" || isOwner()
    fun canVoid(): Boolean = role == "MANAGER" || role == "AREA" || role == "DUTY" || isOwner()
}
