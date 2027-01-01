package com.shopbill.erp.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout

/**
 * P7S11: the door at first run.
 *
 * Most outlets are a counter with a phone and a printer — no GST, no schemes, no books.
 * Asking them to walk through a full setup wizard before the first bill is the wrong way
 * round, so the first screen is a choice: Express takes four fields and lands on billing;
 * Full is the wizard that already exists, for a shop that wants GST, stock and books.
 */
class StartActivity : BaseActivity() {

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
            root.addView(Ui.tv(this, "Four fields and you are billing. Everything else can be turned on later from Settings.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))

            val fName = Ui.field(this, root, "Shop name", "")
            val fPhone = Ui.field(this, root, "Phone", "", numeric = true)
            val fAddr = Ui.field(this, root, "Address (optional)", "")

            val gstBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val cbGst = Ui.check(this, "GST registered", false) { v ->
                gstBox.visibility = if (v) View.VISIBLE else View.GONE
            }
            root.addView(cbGst)
            gstBox.visibility = View.GONE
            root.addView(gstBox)
            val fGstin = Ui.field(this, gstBox, "GSTIN", "")
            root.addView(Ui.gap(this, 12f))

            val go = Ui.btn(this, "Start billing", true)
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
                p.taxMode = if (gst) "GST" else "NONGST"
                p.gstin = if (gst) gstin else ""
                p.businessType = "Express"
                p.invoicePrefix = "INV"
                p.rateIncludesTax = true
                p.showHsn = gst
                p.enabledUnits = "pcs,kg,g,litre,ml,packet,box,dozen"
                db.saveProfile(p)
                db.metaSet("mode", "express")
                Ui.toast(this, "Saved — add a printer from Setup when you have one")

                startActivity(Intent(this, ExpressBillingActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                })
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
