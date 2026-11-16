package com.shopbill.erp.ui

import android.app.DatePickerDialog
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.data.Item
import com.shopbill.erp.data.Scheme
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Company schemes: what the brand funds, what the shop funds, and until when. */
class SchemesActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private val df = SimpleDateFormat("dd-MMM-yyyy", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Schemes", back = true) { root ->
            root.addView(Ui.tv(this, "A scheme runs for a date range on one model. Brand money is free to give \u2014 it comes back from the company. Dealer money is yours, and the bill asks for your PIN.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 8f))
            val add = Ui.btn(this, "Add a scheme", true)
            add.setOnClickListener { edit(null) }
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
        val now = System.currentTimeMillis()
        val all = db.schemes()
        if (all.isEmpty()) {
            val c = Ui.card(this)
            c.addView(Ui.tv(this, "No schemes entered", 14f, Ui.INK, true))
            c.addView(Ui.tv(this, "Until you add one, every discount on a bill counts as your own money and asks for your PIN. That is the safe default.", 12f, Ui.MUTED))
            box.addView(c)
            return
        }
        for (s in all) {
            val live = now in s.startTs..s.endTs
            val card = Ui.card(this)
            card.addView(Ui.tv(this, s.modelName.ifBlank { "Model " + s.itemId }, 14f, Ui.INK, true))
            card.addView(Ui.tv(this, (if (s.company.isNotBlank()) s.company + "  \u00B7  " else "") + (s.name.ifBlank { "Scheme" }), 12f, Ui.MUTED))
            card.addView(Ui.tv(this, df.format(Date(s.startTs)) + "  to  " + df.format(Date(s.endTs)) +
                (if (live) "   \u00B7  running now" else ""), 11f, if (live) Ui.BRAND else Ui.MUTED))
            card.addView(Ui.tv(this, "Cash \u20B9" + Money.fmt(s.cashBrand + s.cashDealer) +
                " (brand \u20B9" + Money.fmt(s.cashBrand) + " + yours \u20B9" + Money.fmt(s.cashDealer) + ")", 11f, Ui.MUTED))
            if (s.finBrand + s.finDealer > 0) card.addView(Ui.tv(this, "Finance \u20B9" + Money.fmt(s.finBrand + s.finDealer) +
                " (brand \u20B9" + Money.fmt(s.finBrand) + " + yours \u20B9" + Money.fmt(s.finDealer) + ")", 11f, Ui.MUTED))
            card.setOnClickListener { edit(s) }
            card.setOnLongClickListener {
                if (!Session.isOwner()) Ui.toast(this, "Only the owner can delete a scheme")
                else confirm("Delete scheme", "Remove this scheme?") { db.deleteScheme(s.id); render() }
                true
            }
            box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 8f))
        }
    }

    private fun edit(existing: Scheme?) {
        val items = db.items("", 0, false, 500)
        if (items.isEmpty()) { Ui.toast(this, "Add items first"); return }
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val company = Ui.field(this, v, "Company (Samsung, Oppo, LG...)", existing?.company ?: "")
        v.addView(Ui.label(this, "Model"))
        val names = items.map { it.fullName() }
        val sp = Ui.spinner(this, names, existing?.modelName ?: names[0])
        v.addView(sp)
        val name = Ui.field(this, v, "Scheme name (e.g. Scheme 3)", existing?.name ?: "")
        var start = existing?.startTs ?: System.currentTimeMillis()
        var end = existing?.endTs ?: (System.currentTimeMillis() + 14L * 24 * 3600 * 1000)
        val startBtn = Ui.btn(this, "From " + df.format(Date(start)), false)
        val endBtn = Ui.btn(this, "To " + df.format(Date(end)), false)
        startBtn.setOnClickListener {
            pickDate(start) { start = it; startBtn.text = "From " + df.format(Date(it)) }
        }
        endBtn.setOnClickListener {
            pickDate(end) { end = it; endBtn.text = "To " + df.format(Date(it)) }
        }
        v.addView(startBtn); v.addView(endBtn)
        val cashBrand = Ui.field(this, v, "Cash scheme \u2014 company's share (\u20B9)", if ((existing?.cashBrand ?: 0.0) > 0) Money.qty(existing!!.cashBrand) else "0", decimal = true)
        val cashDealer = Ui.field(this, v, "Cash scheme \u2014 your share (\u20B9)", if ((existing?.cashDealer ?: 0.0) > 0) Money.qty(existing!!.cashDealer) else "0", decimal = true)
        val finBrand = Ui.field(this, v, "Finance scheme \u2014 company's share (\u20B9)", if ((existing?.finBrand ?: 0.0) > 0) Money.qty(existing!!.finBrand) else "0", decimal = true)
        val finDealer = Ui.field(this, v, "Finance scheme \u2014 your share (\u20B9)", if ((existing?.finDealer ?: 0.0) > 0) Money.qty(existing!!.finDealer) else "0", decimal = true)
        var needsCode = existing?.needsCode ?: false
        v.addView(Ui.check(this, "This scheme needs an upgrade code from the company rep", needsCode) { b -> needsCode = b })
        val notes = Ui.field(this, v, "Notes (optional)", existing?.notes ?: "")
        AlertDialog.Builder(this).setTitle(if (existing == null) "New scheme" else "Edit scheme").setView(v)
            .setPositiveButton("Save") { _, _ ->
                val idx = sp.selectedItemPosition.coerceIn(0, items.size - 1)
                val it: Item = items[idx]
                db.saveScheme(Scheme(
                    id = existing?.id ?: 0, company = company.text.toString().trim(),
                    itemId = it.id, modelName = it.fullName(), name = name.text.toString().trim(),
                    startTs = start, endTs = end,
                    cashBrand = Ui.num(cashBrand.text.toString()), cashDealer = Ui.num(cashDealer.text.toString()),
                    finBrand = Ui.num(finBrand.text.toString()), finDealer = Ui.num(finDealer.text.toString()),
                    needsCode = needsCode,
                    notes = notes.text.toString().trim()
                ))
                db.audit("Scheme saved", it.fullName() + " \u2014 " + name.text.toString().trim())
                render()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun pickDate(at: Long, onPick: (Long) -> Unit) {
        val c = Calendar.getInstance().apply { timeInMillis = at }
        DatePickerDialog(this, { _, y, m, d ->
            val cal = Calendar.getInstance()
            cal.set(y, m, d, 0, 0, 0); cal.set(Calendar.MILLISECOND, 0)
            onPick(cal.timeInMillis)
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }
}
