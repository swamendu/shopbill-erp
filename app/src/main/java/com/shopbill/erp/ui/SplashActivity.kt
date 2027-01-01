package com.shopbill.erp.ui

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/**
 * P7S21: the splash - the name comes forward out of the distance and settles on the screen.
 *
 * The background is the Indian tricolour in a vertical gradient: saffron at the top, white
 * through the middle, green at the bottom. The name starts small and faint and grows to full
 * size with a slight overshoot, so it lands rather than simply appears. Nothing is loaded
 * behind it - the app is offline - so the animation is short and the shop is open in under
 * two seconds.
 */
class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this)
        root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(
            0xFFFF9933.toInt(),   // saffron
            0xFFFFE7C2.toInt(),
            0xFFFFFFFF.toInt(),   // white
            0xFFDCEFDD.toInt(),
            0xFF138808.toInt()    // green
        ))

        // a soft white plate so the dark name stays readable over the white band
        val plate = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(40, 28, 40, 28)
            background = GradientDrawable().apply {
                setColor(0xE6FFFFFF.toInt())
                cornerRadius = 28f
            }
        }

        val title = TextView(this).apply {
            text = "ShopBill ERP"
            textSize = 36f
            setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD))
            setTextColor(0xFF0B3D2E.toInt())
            gravity = Gravity.CENTER
        }
        val sub = TextView(this).apply {
            text = "Billing, stock and books \u2014 offline"
            textSize = 13f
            setTextColor(0xFF5B6B63.toInt())
            gravity = Gravity.CENTER
        }
        plate.addView(title)
        plate.addView(sub)

        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.CENTER
        root.addView(plate, lp)
        setContentView(root)

        // the zoom: far away and faint, then forward with a small overshoot
        plate.scaleX = 0.2f
        plate.scaleY = 0.2f
        plate.alpha = 0f
        plate.animate()
            .scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(900)
            .setInterpolator(OvershootInterpolator(1.4f))
            .start()

        Handler(Looper.getMainLooper()).postDelayed({ route() }, 1700)
    }

    private fun route() {
        val db = com.shopbill.erp.data.Db.get(this)
        val p = db.profile()
        if (p.demoMode && db.demoNeedsHistory()) {
            try { db.repairDemo() } catch (e: Exception) { }
        }
        val express = db.metaGet("mode", "") == "express"
        val next = if (p.demoMode) LockActivity::class.java
            else if (com.shopbill.erp.BuildConfig.DEMO_APP) DemoActivity::class.java
            else if (p.isConfigured()) if (express) ExpressBillingActivity::class.java else LockActivity::class.java
            else StartActivity::class.java
        startActivity(Intent(this, next))
        finish()
    }
}
