package com.shopbill.erp.ui

import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import com.shopbill.erp.util.Xlsx
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * P5S2: the day's beat.
 *
 * A route is the calls in the order they will be made, each with what that party still
 * owes — because a call without a reason is a wasted trip. Stops tick off as they are
 * done, and the list is rebuilt from the customers on file rather than hand-typed, so it
 * cannot go stale.
 */
class RouteActivity : BaseActivity() {

    private lateinit var box: LinearLayout

    private val exportSheet = registerForActivityResult(ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri)?.use { out -> Xlsx.write(out, db.routeWorkbook(today())) }
            Ui.toast(this, "Route sheet saved")
        } catch (e: Exception) {
            Ui.toast(this, "Could not write the file: " + (e.message ?: ""))
        }
    }

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Routes", back = true) { root ->
            val build = Ui.btn(this, "Build today's route from the customers who owe", true)
            build.setOnClickListener { buildRoute() }
            root.addView(build, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 12f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()
        box.addView(Ui.tv(this, SimpleDateFormat("EEE, dd MMM yyyy", Locale.US).format(Date()), 13f, Ui.MUTED))
        box.addView(Ui.gap(this, 8f))

        val sum = try { db.routeSummary(today()) } catch (e: Exception) { arrayOf(0L, 0L, 0L) }
        if (sum[0] > 0L) {
            val sc = Ui.card(this)
            sc.addView(Ui.tv(this, "Today's beat", 13f, Ui.INK, true))
            sc.addView(Ui.kv(this, "Calls done", sum[1].toString() + " of " + sum[0]))
            sc.addView(Ui.kv(this, "Collected from these parties", "\u20B9" + Money.fmt(sum[2]), true))
            box.addView(sc)
            box.addView(Ui.gap(this, 8f))
            val export = Ui.btn(this, "Export today's route", false)
            export.setOnClickListener {
                try { exportSheet.launch("ShopBill-route-" + today() + ".xlsx") }
                catch (e: Exception) { Ui.toast(this, "Could not open the file picker") }
            }
            box.addView(export, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 10f))
        }

        val routes = try { db.routes(today()) } catch (e: Exception) { emptyList<Array<String>>() }
        if (routes.isEmpty()) {
            val card = Ui.card(this)
            card.addView(Ui.tv(this, "No route for today. Build one from the parties who owe you something.", 12f, Ui.MUTED))
            box.addView(card)
            return
        }
        for (r in routes) {
            val head = Ui.card(this)
            head.addView(Ui.tv(this, r[1], 14f, Ui.INK, true))
            head.addView(Ui.tv(this, r[3] + " of " + r[2] + " calls done", 11f, Ui.MUTED))
            box.addView(head)
            box.addView(Ui.gap(this, 8f))

            val stops = try { db.routeStops(r[0].toLong()) } catch (e: Exception) { emptyList<Array<String>>() }
            val card = Ui.card(this)
            for (s in stops) {
                val due = try { db.routeStopDue(s[1]) } catch (e: Exception) { 0L }
                val line = Ui.row(this)
                line.addView(Ui.tv(this, s[0] + ".  " + s[2], 12f, if (s[4] == "done") Ui.MUTED else Ui.INK),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f))
                line.addView(Ui.tv(this, if (due > 0L) "\u20B9" + Money.fmt(due) else "", 12f, Ui.MUTED),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f))
                line.addView(Ui.tv(this, if (s[4] == "done") "done" else "open", 11f,
                    if (s[4] == "done") Ui.BRAND else Ui.MUTED),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f))
                card.addView(line)
                if (s[3].isNotBlank()) card.addView(Ui.tv(this, s[3], 10f, Ui.MUTED))
                line.setOnClickListener {
                    val stopId = s.getOrNull(5)?.toLongOrNull() ?: 0L
                    if (stopId <= 0L) return@setOnClickListener
                    db.markStopDone(stopId, s[4] != "done")
                    render()
                }
            }
            box.addView(card)
            box.addView(Ui.gap(this, 10f))
        }
        val note = Ui.card(this)
        note.addView(Ui.tv(this, "The route is rebuilt from the customers on file each time, so it cannot list someone twice or keep a party who has settled.", 11f, Ui.MUTED))
        box.addView(note)
    }

    private fun buildRoute() {
        val owing = try { db.customerBalances() } catch (e: Exception) { emptyList<Array<String>>() }
        if (owing.isEmpty()) { Ui.toast(this, "Nobody owes you anything \u2014 there is no reason for the calls"); return }
        val names = owing.map { it[1] + "  \u00B7  \u20B9" + it[4] }.toTypedArray()
        val checked = BooleanArray(owing.size) { true }
        android.app.AlertDialog.Builder(this)
            .setTitle("Who is on today's route?")
            .setMultiChoiceItems(names, checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton("Build") { _, _ ->
                val stops = ArrayList<Triple<String, String, String>>()
                owing.forEachIndexed { i, r ->
                    if (checked[i]) stops.add(Triple(r[0], r[1], ""))
                }
                if (stops.isEmpty()) { Ui.toast(this, "Pick at least one call"); return@setPositiveButton }
                db.saveRoute(today(), "Beat", stops, Session.user)
                Ui.toast(this, stops.size.toString() + " calls on the route")
                render()
            }
            .setNegativeButton("Cancel", null).show()
    }
}
