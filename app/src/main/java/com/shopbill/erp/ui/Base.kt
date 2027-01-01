package com.shopbill.erp.ui

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.shopbill.erp.data.Db
import com.shopbill.erp.data.ShopProfile

abstract class BaseActivity : AppCompatActivity() {

    protected lateinit var body: LinearLayout
    protected val db: Db by lazy { Db.get(this) }
    protected val profile: ShopProfile by lazy { db.profile() }

    /** the palette this screen was actually drawn with */
    private var builtTheme = ""
    private var builtNight = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val sp = db.profile()
            Ui.apply(sp.theme, sp.night)
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Ui.PAPER))
        } catch (e: Exception) {
        }
        if (profile.preventScreenshots) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
    }

    protected fun dp(v: Float): Int = Ui.dp(this, v)

    /**
     * P7S19: an optional fingerprint before something that cannot be undone - a cancelled
     * bill, an erased shop, a restore. Off by default; when on, a failed or missing sensor
     * never blocks the action, it just asks again.
     */
    protected fun guardFingerprint(onOk: () -> Unit) {
        if (android.os.Build.VERSION.SDK_INT < 28 || !db.metaBool("sec.fingerprintConfirm", false)) {
            onOk(); return
        }
        try {
            val exec = mainExecutor
            val prompt = android.hardware.biometrics.BiometricPrompt.Builder(this)
                .setTitle("Confirm it is you")
                .setNegativeButton("Cancel", exec,
                    android.content.DialogInterface.OnClickListener { _, _ -> })
                .build()
            prompt.authenticate(android.os.CancellationSignal(), exec,
                object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) { onOk() }
                })
        } catch (e: Exception) { onOk() }
    }

    protected fun screen(title: String, back: Boolean = true, showLock: Boolean = false,
                         footer: ((LinearLayout) -> Unit)? = null, content: (LinearLayout) -> Unit) {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.PAPER) }
        root.addView(topBar(title, back, showLock))
        val scroll = ScrollView(this).apply { isFillViewport = true }
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(14f), dp(16f), dp(28f))
        }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        if (footer != null) {
            val bar = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Ui.WHITE)
                setPadding(dp(14f), dp(10f), dp(14f), dp(12f))
            }
            footer(bar)
            root.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        setContentView(root)
        content(body)
        if (com.shopbill.erp.BuildConfig.DEMO_APP) maybeExplain(title)
        builtTheme = Ui.themeName
        builtNight = Ui.night
    }

    /** a screen can ask for one extra word in the top bar, right of the title */
    protected open fun topBarAction(): Pair<String, () -> Unit>? = null

    private fun topBar(title: String, back: Boolean, showLock: Boolean): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Ui.BRAND)
            setPadding(dp(10f), dp(12f), dp(14f), dp(12f))
        }
        if (back) {
            val b = TextView(this).apply {
                text = "\u2190"
                textSize = 22f
                setTextColor(Ui.WHITE)
                setPadding(dp(6f), 0, dp(10f), 0)
                setOnClickListener { finish() }
            }
            bar.addView(b)
        }
        val t = TextView(this).apply {
            text = title
            textSize = 17f
            setTextColor(Ui.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        bar.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        // the family marker, on every screen: a cashier always knows which counter mode this is
        try {
            val fam = com.shopbill.erp.ui.design.Tokens.familyFor(profile.businessType)
            val chip = com.shopbill.erp.ui.design.Components.familyCodeChip(this, fam)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.rightMargin = dp(6f)
            bar.addView(chip, lp)
        } catch (e: Exception) { }
        topBarAction()?.let { (label, action) ->
            val a = TextView(this).apply {
                text = label
                textSize = 12f
                setTextColor(Ui.WHITE)
                setPadding(dp(10f), dp(4f), dp(6f), dp(4f))
                setOnClickListener { action() }
            }
            bar.addView(a)
        }
        if (com.shopbill.erp.BuildConfig.DEMO_APP) {
            val help = TextView(this).apply {
                text = "?"
                textSize = 15f
                setTextColor(Ui.WHITE)
                setPadding(dp(10f), dp(2f), dp(10f), dp(2f))
                setOnClickListener { showHelp(title) }
            }
            bar.addView(help)
        }
        if (showLock) {
            val l = TextView(this).apply {
                text = "LOCK"
                textSize = 12f
                setTextColor(Ui.WHITE)
                setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
                setOnClickListener {
                    startActivity(Intent(this@BaseActivity, LockActivity::class.java).apply {
                        putExtra("target", "home")
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    })
                }
            }
            bar.addView(l)
        }
        return bar
    }

    protected fun add(v: View, h: Float = 10f) {
        body.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        body.addView(Ui.gap(this, h))
    }

    protected fun title(text: String, size: Float = 16f) {
        body.addView(Ui.tv(this, text, size, Ui.INK, true))
        body.addView(Ui.gap(this, 8f))
    }

    protected fun note(text: String) {
        body.addView(Ui.tv(this, text, 12f, Ui.MUTED))
        body.addView(Ui.gap(this, 8f))
    }

    protected fun pickItem(title: String, onPick: (com.shopbill.erp.data.Item) -> Unit) {
        val items = db.items(limit = 200)
        if (items.isEmpty()) { Ui.toast(this, "Add items first"); return }
        val labels = items.map { it.fullName() + "  (" + com.shopbill.erp.util.Money.qty(it.stock) + " " + it.unit + ")" }.toTypedArray()
        AlertDialog.Builder(this).setTitle(title).setItems(labels) { _, which -> onPick(items[which]) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun helpKey(title: String) = "demohelp_" + title.substringBefore(" \u00B7").trim().replace(" ", "_")

    private fun maybeExplain(title: String) {
        val text = helpText(title) ?: return
        val prefs = getSharedPreferences("demohelp", MODE_PRIVATE)
        if (prefs.getBoolean(helpKey(title), false)) return
        prefs.edit().putBoolean(helpKey(title), true).apply()
        android.os.Handler(mainLooper).postDelayed({ showHelp(title) }, 350)
    }

    private fun helpText(title: String): String? {
        val clean = title.substringBefore(" \u00B7").trim()
        if (clean == "New bill") {
            val p = db.profile()
            val serials = try { db.items("", 0, false, 500).any { it.trackSerial } } catch (e: Exception) { false }
            return com.shopbill.erp.util.DemoHelp.newBillText(p.useFinance, serials)
        }
        return com.shopbill.erp.util.DemoHelp.forTitle(title)
    }

    private fun showHelp(title: String) {
        val text = helpText(title) ?: return
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(text)
            .setPositiveButton("Got it", null)
            .show()
    }

    protected fun confirm(title: String, msg: String, yes: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(msg)
            .setPositiveButton("Yes") { _, _ -> yes() }
            .setNegativeButton("Cancel", null).show()
    }

    protected fun alert(title: String, msg: String) {
        AlertDialog.Builder(this).setTitle(title).setMessage(msg).setPositiveButton("OK", null).show()
    }

    override fun onResume() {
        super.onResume()
        try {
            val sp = db.profile()
            if (sp.theme != builtTheme || sp.night != builtNight) {
                Ui.apply(sp.theme, sp.night)
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Ui.PAPER))
                window.decorView.post { recreate() }
            }
        } catch (e: Exception) {
        }
    }
}
