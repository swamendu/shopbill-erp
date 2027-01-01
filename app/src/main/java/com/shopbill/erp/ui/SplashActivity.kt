package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity

class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Handler(Looper.getMainLooper()).postDelayed({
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
        }, 250)
    }
}
