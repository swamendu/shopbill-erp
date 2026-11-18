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
            val p = com.shopbill.erp.data.Db.get(this).profile()
            val next = if (p.demoMode) HomeActivity::class.java
                else if (com.shopbill.erp.BuildConfig.DEMO_APP) SetupActivity::class.java
                else if (p.isConfigured()) LockActivity::class.java
                else SetupActivity::class.java
            startActivity(Intent(this, next))
            finish()
        }, 250)
    }
}
