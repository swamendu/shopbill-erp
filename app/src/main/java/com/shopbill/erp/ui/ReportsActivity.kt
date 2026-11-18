package com.shopbill.erp.ui

import android.app.DatePickerDialog
import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import com.shopbill.erp.util.Xlsx
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ReportsActivity : BaseActivity() {

    private var exportFrom = 0L
    private var exportTo = 0L
    private var exportLabel = ""

    private val createSheet = registerForActivityResult(ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri)?.use { out -> Xlsx.write(out, buildWorkbook()) }
            Ui.toast(this, "Excel file saved")
        } catch (e: Exception) {
            Ui.toast(this, "Could not write the file: " + (e.message ?: ""))
        }
    }

    private lateinit var box: LinearLayout
    private var from = 0L
    private var to = 0L
    private var rangeLabel = "Today"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setToday()
        val here = db.currentOutlet()
        screen("Reports" + (if (here != null) " \u00B7 " + here.name else ""), back = true) { root ->
            // owner's view across outlets
            if (Session.isOwner() && db.outlets().size > 1) {
                val rows = db.outletSales(from, to)
                if (rows.isNotEmpty()) {
                    val oc = Ui.card(this)
                    oc.addView(Ui.tv(this, "All outlets \u2014 this period", 13f, Ui.INK, true))
                    var tot = 0.0
                    for (r in rows) {
                        val amt = r[2].replace(",", "").toDoubleOrNull() ?: 0.0
                        tot += amt
                        val line = Ui.row(this)
                        line.addView(Ui.tv(this, r[0], 12f, Ui.INK), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        line.addView(Ui.tv(this, "\u20B9" + r[2] + "  \u00B7  " + r[1] + " bill(s)", 12f, Ui.MUTED))
                        line.setOnClickListener {
                            val id = r[4].toLongOrNull() ?: 0L
                            if (id > 0) {
                                db.stashOutlet()
                                db.loadOutlet(id)
                                recreate()
                            }
                        }
                        oc.addView(line)
                    }
                    oc.addView(Ui.rule(this))
                    oc.addView(Ui.kv(this, "Total across outlets", "\u20B9" + Money.fmt(tot), true))
                    oc.addView(Ui.tv(this, "Tap an outlet to work in it.", 11f, Ui.MUTED))
                    root.addView(oc)
                    root.addView(Ui.gap(this, 12f))
                }
            }

            // the composition ceiling only means something to a composition dealer
            if (db.profile().gstRegime == "COMPOSITION") {
                val fy = Calendar.getInstance().apply {
                    set(Calendar.MONTH, Calendar.APRIL)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                if (Calendar.getInstance().before(fy)) fy.add(Calendar.YEAR, -1)
                val fyBills = db.invoices(fy.timeInMillis, System.currentTimeMillis(), 100000)
                    .filter { it.status != "VOID" }
                val turnover = fyBills.sumOf { it.grandTotal }
                val serviceAmt = fyBills.filter { it.saleHead == "SERVICE" }.sumOf { it.grandTotal }
                val servicePct = if (turnover > 0) serviceAmt * 100.0 / turnover else 0.0
                val limit = if (servicePct > 10.0) 5000000.0 else 15000000.0
                val usedPct = if (limit > 0) turnover * 100.0 / limit else 0.0
                val fyCard = Ui.card(this)
                fyCard.addView(Ui.tv(this, "This financial year", 13f, Ui.INK, true))
                fyCard.addView(Ui.kv(this, "Turnover", "\u20B9" + Money.fmt(turnover)))
                fyCard.addView(Ui.kv(this, "Table service", String.format(Locale.US, "%.1f", servicePct) + "% of turnover"))
                fyCard.addView(Ui.kv(this, "Composition ceiling",
                    "\u20B9" + Money.fmt(limit) + (if (servicePct > 10.0) " (mixed supply)" else "")))
                fyCard.addView(Ui.kv(this, "Used", String.format(Locale.US, "%.1f", usedPct) + "%", true))
                if (usedPct >= 80.0) {
                    fyCard.addView(Ui.tv(this, "Close to the ceiling \u2014 raise this with your CA.", 11f, Ui.DANGER))
                }
                root.addView(fyCard)
                root.addView(Ui.gap(this, 12f))
            }

            val r1 = Ui.row(this)
                for ((label, action) in listOf<Pair<String, () -> Unit>>(
                    "Today" to { setToday() },
                    "7 days" to { setDays(7) },
                    "30 days" to { setDays(30) },
                    "Custom" to { pickCustom() }
                )) {
                    val b = Ui.btn(this, label, false)
                    b.setOnClickListener { action(); render() }
                    r1.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    r1.addView(Ui.gap(this, 0f).also { it.layoutParams = LinearLayout.LayoutParams(dp(6f), 1) })
                }
            root.addView(r1)
            val xlsBtn = Ui.btn(this, "Export Excel \u2014 bills and customers", false)
            xlsBtn.setOnClickListener { pickPeriod() }
            root.addView(xlsBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            val gstBtn = Ui.btn(this, "GST filing \u2014 GSTR-1 and 3B exports", true)
            gstBtn.setOnClickListener { startActivity(android.content.Intent(this, GstActivity::class.java)) }
            root.addView(gstBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 12f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    private fun setToday() {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        from = c.timeInMillis; to = System.currentTimeMillis(); rangeLabel = "Today"
    }

    private fun setDays(d: Int) {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, -(d - 1))
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        from = c.timeInMillis; to = System.currentTimeMillis(); rangeLabel = "Last $d days"
    }

    private fun pickCustom() {
        val c = Calendar.getInstance()
        DatePickerDialog(this, { _, y, m, d ->
            val s = Calendar.getInstance()
            s.set(y, m, d, 0, 0, 0); s.set(Calendar.MILLISECOND, 0)
            val e = Calendar.getInstance()
            e.set(y, m, d, 23, 59, 59); e.set(Calendar.MILLISECOND, 999)
            from = s.timeInMillis; to = e.timeInMillis
            rangeLabel = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(from))
            render()
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun table(headers: List<String>, rows: List<Array<String>>, weights: List<Float>) {
        val card = Ui.card(this)
        val head = Ui.row(this)
        for (i in headers.indices) {
            val t = Ui.tv(this, headers[i], 11f, Ui.MUTED, true)
            head.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weights[i]))
        }
        card.addView(head)
        card.addView(Ui.rule(this))
        for (r in rows) {
            val row = Ui.row(this)
            for (i in r.indices) {
                val t = Ui.tv(this, r[i], 12f, Ui.INK, i == 0)
                t.setPadding(0, dp(5f), 0, dp(5f))
                row.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weights[i]))
            }
            card.addView(row)
        }
        if (rows.isEmpty()) card.addView(Ui.tv(this, "No data for this period.", 12f, Ui.MUTED))
        box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 10f))
    }

    private fun render() {
        box.removeAllViews()
        box.addView(Ui.tv(this, rangeLabel, 13f, Ui.MUTED))
        box.addView(Ui.gap(this, 8f))

        val sales = db.salesBetween(from, to)
        val bills = db.billCountBetween(from, to)
        val profit = db.profitBetween(from, to)
        val card = Ui.card(this)
        card.addView(Ui.tv(this, "Sales summary", 13f, Ui.MUTED, true))
        card.addView(Ui.gap(this, 6f))
        card.addView(Ui.kv(this, "Total sales", "\u20B9" + Money.fmt(sales), true))
        card.addView(Ui.kv(this, "Bills", bills.toString()))
        card.addView(Ui.kv(this, "Average bill", "\u20B9" + Money.fmt(if (bills > 0) sales / bills else 0.0)))
        card.addView(Ui.kv(this, "Estimated gross profit", "\u20B9" + Money.fmt(profit)))
        box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 10f))

        box.addView(Ui.tv(this, "Money collected by tender", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        table(listOf("Mode", "Bills", "Amount"), db.tenderSplit(from, to), listOf(1.4f, 0.6f, 1f))

        box.addView(Ui.tv(this, "GST summary", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        val gstRows = db.gstSummary(from, to).map { arrayOf(it[0] + "%", it[1], it[2], it[3], it[4]) }.toTypedArray()
        table(listOf("Rate", "Taxable", "CGST", "SGST", "Total tax"), gstRows.toList(), listOf(0.6f, 1.2f, 0.9f, 0.9f, 1f))

        box.addView(Ui.tv(this, "Top items", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        table(listOf("Item", "Qty", "Amount"), db.itemWiseSales(from, to, 15), listOf(2.2f, 1f, 1f))

        if (Session.isOwner()) {
            box.addView(Ui.tv(this, "Sales by staff", 14f, Ui.INK, true))
            box.addView(Ui.gap(this, 6f))
            table(listOf("Who billed", "Bills", "Amount"), db.salesByUser(from, to), listOf(2f, 0.7f, 1f))

            box.addView(Ui.tv(this, "Price changes made at the counter", 14f, Ui.INK, true))
            box.addView(Ui.gap(this, 6f))
            val ov = db.priceOverrides(from, to, 25).map { arrayOf(it[0], it[1], it[2], it[3]) }
            table(listOf("Item", "Rate", "Authorised by", "Bill"), ov, listOf(2f, 1f, 1.2f, 1.2f))

            box.addView(Ui.tv(this, "Credit outstanding", 14f, Ui.INK, true))
            box.addView(Ui.gap(this, 6f))
            table(listOf("Customer", "Bills", "Due"), db.creditOutstanding(), listOf(2f, 0.7f, 1f))
        }
    }

    private fun pickPeriod() {
        val opts = arrayOf("Today", "This week", "This month", "This year", "All time")
        AlertDialog.Builder(this).setTitle("Export which period?").setItems(opts) { _, which ->
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            when (which) {
                0 -> { }
                1 -> cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
                2 -> cal.set(Calendar.DAY_OF_MONTH, 1)
                3 -> { cal.set(Calendar.DAY_OF_MONTH, 1); cal.set(Calendar.MONTH, Calendar.JANUARY) }
                4 -> cal.set(2000, Calendar.JANUARY, 1)
            }
            exportFrom = cal.timeInMillis
            exportTo = System.currentTimeMillis()
            exportLabel = opts[which]
            createSheet.launch("ShopBill_" + opts[which].replace(" ", "_") + "_" +
                SimpleDateFormat("ddMMMyyyy", Locale.US).format(java.util.Date(exportTo)) + ".xlsx")
        }.setNegativeButton("Cancel", null).show()
    }

    private fun buildWorkbook(): List<Xlsx.Sheet> {
        val bills = db.invoices(exportFrom, exportTo, 100000)
        val df = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.US)
        val dOnly = SimpleDateFormat("dd-MM-yyyy", Locale.US)

        val billRows = ArrayList<List<Any?>>()
        for (b in bills) {
            billRows.add(listOf(
                df.format(java.util.Date(b.ts)), b.number, b.customerName, b.customerPhone,
                b.customerAddress.replace("\n", " "), b.customerGstin, b.paymentMode,
                Money.r2(b.taxable), Money.r2(b.cgst), Money.r2(b.sgst), Money.r2(b.grandTotal),
                b.status, b.createdBy
            ))
        }

        val byPhone = bills.groupBy { if (it.customerPhone.isNotBlank()) it.customerPhone else it.customerName }
        val custRows = ArrayList<List<Any?>>()
        for (c in db.customers()) {
            val mine = byPhone[c.phone] ?: emptyList()
            custRows.add(listOf(
                c.name, c.phone, c.address.replace("\n", " "), c.gstin,
                mine.size, Money.r2(mine.sumOf { it.grandTotal }),
                if (mine.isEmpty()) "" else dOnly.format(java.util.Date(mine.maxOf { it.ts }))
            ))
        }
        for ((key, mine) in byPhone) {
            if (db.customers().any { it.phone == key }) continue
            custRows.add(listOf(
                mine.first().customerName, mine.first().customerPhone, "", "",
                mine.size, Money.r2(mine.sumOf { it.grandTotal }),
                dOnly.format(java.util.Date(mine.maxOf { it.ts }))
            ))
        }

        val live = bills.filter { it.status != "VOID" }
        val summary = ArrayList<List<Any?>>()
        summary.add(listOf("Period", exportLabel))
        summary.add(listOf("Bills", live.size))
        summary.add(listOf("Cancelled bills", bills.size - live.size))
        summary.add(listOf("Taxable value", Money.r2(live.sumOf { it.taxable })))
        summary.add(listOf("CGST", Money.r2(live.sumOf { it.cgst })))
        summary.add(listOf("SGST", Money.r2(live.sumOf { it.sgst })))
        summary.add(listOf("Total collected", Money.r2(live.sumOf { it.grandTotal })))
        summary.add(listOf("", ""))
        summary.add(listOf("Tender", "Amount"))
        for (t in db.tenderSplit(exportFrom, exportTo)) summary.add(listOf(t[0], t[2]))

        return listOf(
            Xlsx.Sheet("Summary", listOf("Item", "Value"), summary, listOf(28, 20)),
            Xlsx.Sheet("Bills", listOf("Date", "Bill no", "Customer", "Phone", "Address", "GSTIN",
                "Payment", "Taxable", "CGST", "SGST", "Total", "Status", "Billed by"),
                billRows, listOf(18, 16, 22, 14, 34, 18, 12, 12, 10, 10, 12, 10, 14)),
            Xlsx.Sheet("Customers", listOf("Customer", "Phone", "Address", "GSTIN", "Bills",
                "Total spent", "Last bill"), custRows, listOf(22, 14, 34, 18, 8, 14, 14))
        )
    }
}
