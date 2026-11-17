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
    private lateinit var incBox: LinearLayout
    private val df = SimpleDateFormat("dd-MMM-yyyy", Locale.US)

    private val pickSheet = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
            importSchemes(com.shopbill.erp.util.XlsxRead.rows(bytes))
        } catch (e: Exception) {
            Ui.toast(this, "Could not read that file: " + (e.message ?: ""))
        }
    }

    private fun parseDate(t: String): Long? {
        val s = t.trim().replace("/", "-").replace(".", "-")
        for (f in listOf("dd-MM-yyyy", "d-M-yyyy", "dd-MM-yy")) {
            try {
                val d = SimpleDateFormat(f, Locale.US).apply { isLenient = false }.parse(s)
                if (d != null) return d.time
            } catch (e: Exception) { }
        }
        return null
    }

    private fun importSchemes(rows: List<List<String>>) {
        if (rows.size < 2) { Ui.toast(this, "That sheet has no data rows"); return }
        val head = rows[0].map { it.trim().lowercase() }
        fun col(vararg names: String): Int = head.indexOfFirst { h -> names.any { h == it || h.contains(it) } }
        val iCompany = col("company", "brand")
        val iModel = col("model", "item", "product")
        val iName = col("scheme", "name")
        val iFrom = col("from", "start")
        val iTo = col("to", "end", "valid")
        val iCb = col("cash brand", "cash company")
        val iCd = col("cash dealer", "cash your")
        val iFb = col("finance brand", "fin brand")
        val iFd = col("finance dealer", "fin dealer")
        val iCode = col("code")
        if (iModel < 0) { Ui.toast(this, "The sheet needs a Model column"); return }
        val items = db.items("", 0, false, 2000)
        var added = 0; var missed = 0
        for (r in rows.drop(1)) {
            val model = r.getOrNull(iModel)?.trim() ?: ""
            if (model.isBlank()) continue
            val it = items.firstOrNull { it.fullName().equals(model, true) }
                ?: items.firstOrNull { it.fullName().contains(model, true) }
            if (it == null) { missed++; continue }
            val start = if (iFrom >= 0) parseDate(r.getOrNull(iFrom) ?: "") ?: System.currentTimeMillis() else System.currentTimeMillis()
            val end = if (iTo >= 0) parseDate(r.getOrNull(iTo) ?: "") ?: (start + 30L * 24 * 3600 * 1000) else (start + 30L * 24 * 3600 * 1000)
            fun n(i: Int): Double = if (i >= 0) Ui.num(r.getOrNull(i)) else 0.0
            db.saveScheme(Scheme(
                company = if (iCompany >= 0) r.getOrNull(iCompany)?.trim() ?: "" else "",
                itemId = it.id, modelName = it.fullName(),
                name = if (iName >= 0) r.getOrNull(iName)?.trim() ?: "" else "",
                startTs = start, endTs = end,
                cashBrand = n(iCb), cashDealer = n(iCd), finBrand = n(iFb), finDealer = n(iFd),
                needsCode = if (iCode >= 0) (r.getOrNull(iCode)?.trim()?.lowercase() in listOf("yes", "y", "true", "1")) else false
            ))
            added++
        }
        db.audit("Schemes imported", added.toString() + " scheme(s)")
        Ui.toast(this, added.toString() + " scheme(s) imported" + (if (missed > 0) ", " + missed + " model(s) not found" else ""))
        render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Schemes", back = true) { root ->
            root.addView(Ui.tv(this, "A scheme runs for a date range on one model. Brand money is free to give \u2014 it comes back from the company. Dealer money is yours, and the bill asks for your PIN.", 12f, Ui.MUTED))
            root.addView(Ui.gap(this, 8f))
            val add = Ui.btn(this, "Add a scheme", true)
            add.setOnClickListener { edit(null) }
            root.addView(add, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            val imp = Ui.btn(this, "Import schemes from Excel (.xlsx)", false)
            imp.setOnClickListener { pickSheet.launch(arrayOf(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel", "*/*")) }
            root.addView(imp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.tv(this, "Header row: Company, Model, Scheme, From, To, Cash brand, Cash dealer, Finance brand, Finance dealer, Needs code. Dates as dd-MM-yyyy.", 11f, Ui.MUTED))
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()

            root.addView(Ui.gap(this, 16f))
            root.addView(Ui.tv(this, "Back-end incentives", 15f, Ui.INK, true))
            root.addView(Ui.tv(this, "Money the company pays you later for selling a number of units in a window \u2014 for example \u20B9200 a unit on 0\u20135 units. It never touches the customer\u2019s price.", 11f, Ui.MUTED))
            root.addView(Ui.gap(this, 8f))
            val addInc = Ui.btn(this, "Add an incentive", false)
            addInc.setOnClickListener { editIncentive(null) }
            root.addView(addInc, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 10f))
            incBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(incBox)
            renderIncentives()
        }
    }

    override fun onResume() {
        super.onResume()
        if (this::box.isInitialized) render()
        if (this::incBox.isInitialized) renderIncentives()
    }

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
            val scopeName = if (s.outletId == 0L) "all outlets"
                else (db.outlets().firstOrNull { it.id == s.outletId }?.name ?: ("outlet " + s.outletId))
            card.addView(Ui.tv(this, (if (s.company.isNotBlank()) s.company + "  \u00B7  " else "") + (s.name.ifBlank { "Scheme" }) + "  \u00B7  " + scopeName, 12f, Ui.MUTED))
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

    private fun renderIncentives() {
        if (!this::incBox.isInitialized) return
        incBox.removeAllViews()
        val rows = db.incentiveProgress()
        if (rows.isEmpty()) {
            incBox.addView(Ui.tv(this, "No incentives entered.", 12f, Ui.MUTED))
            return
        }
        for (r in rows) {
            val card = Ui.card(this)
            card.addView(Ui.tv(this, r[1], 13f, Ui.INK, true))
            card.addView(Ui.tv(this, (if (r[0].isNotBlank()) r[0] + "  \u00B7  " else "") + "sold " + r[2] + " of slab " + r[3], 11f, Ui.MUTED))
            card.addView(Ui.kv(this, if (r[5] == "EARNED") "Earned" else "Not reached yet", "\u20B9" + r[4], r[5] == "EARNED"))
            incBox.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            incBox.addView(Ui.gap(this, 6f))
        }
    }

    private fun editIncentive(existing: com.shopbill.erp.data.Incentive?) {
        val items = db.items("", 0, false, 500)
        if (items.isEmpty()) { Ui.toast(this, "Add items first"); return }
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        val company = Ui.field(this, v, "Company", existing?.company ?: "")
        v.addView(Ui.label(this, "Model"))
        val names = items.map { it.fullName() }
        val sp = Ui.spinner(this, names, existing?.modelName ?: names[0])
        v.addView(sp)
        val name = Ui.field(this, v, "Name (e.g. Nov volume scheme)", existing?.name ?: "")
        var start = existing?.startTs ?: System.currentTimeMillis()
        var end = existing?.endTs ?: (System.currentTimeMillis() + 30L * 24 * 3600 * 1000)
        val startBtn = Ui.btn(this, "From " + df.format(Date(start)), false)
        val endBtn = Ui.btn(this, "To " + df.format(Date(end)), false)
        startBtn.setOnClickListener { pickDate(start) { start = it; startBtn.text = "From " + df.format(Date(it)) } }
        endBtn.setOnClickListener { pickDate(end) { end = it; endBtn.text = "To " + df.format(Date(it)) } }
        v.addView(startBtn); v.addView(endBtn)
        val perUnit = Ui.field(this, v, "Rupees per unit", if ((existing?.perUnit ?: 0.0) > 0) Money.qty(existing!!.perUnit) else "", decimal = true)
        val from = Ui.field(this, v, "Slab starts at (units)", (existing?.slabFrom ?: 0).toString(), numeric = true)
        val to = Ui.field(this, v, "Slab ends at (0 = no upper limit)", (existing?.slabTo ?: 0).toString(), numeric = true)
        AlertDialog.Builder(this).setTitle(if (existing == null) "New incentive" else "Edit incentive").setView(v)
            .setPositiveButton("Save") { _, _ ->
                val idx = sp.selectedItemPosition.coerceIn(0, items.size - 1)
                val it: Item = items[idx]
                db.saveIncentive(com.shopbill.erp.data.Incentive(
                    id = existing?.id ?: 0, company = company.text.toString().trim(),
                    itemId = it.id, modelName = it.fullName(), name = name.text.toString().trim(),
                    startTs = start, endTs = end, perUnit = Ui.num(perUnit.text.toString()),
                    slabFrom = Ui.num(from.text.toString()).toInt(), slabTo = Ui.num(to.text.toString()).toInt()
                ))
                renderIncentives()
            }.setNegativeButton("Cancel", null).show()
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
        val outs = db.outlets()
        val scopeNames = ArrayList<String>()
        scopeNames.add("All outlets in the company")
        for (o in outs) scopeNames.add(o.name + (if (o.code.isNotBlank()) " (" + o.code + ")" else ""))
        var scopeOutlet = existing?.outletId ?: 0L
        v.addView(Ui.label(this, "Who does this scheme apply to?"))
        val scopeSp = Ui.spinner(this, scopeNames,
            if (scopeOutlet == 0L) scopeNames[0] else (outs.firstOrNull { it.id == scopeOutlet }?.name ?: scopeNames[0]))
        scopeSp.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(a: android.widget.AdapterView<*>?, vv: android.view.View?, pos: Int, id: Long) {
                scopeOutlet = if (pos == 0) 0L else outs[pos - 1].id
            }
            override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
        }
        v.addView(scopeSp)
        v.addView(Ui.tv(this, "An outlet scheme beats a company-wide one \u2014 that is how an exclusive store keeps its own percentages.", 11f, Ui.MUTED))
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
                    needsCode = needsCode, outletId = scopeOutlet,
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
