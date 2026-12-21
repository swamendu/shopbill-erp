package com.shopbill.erp.ui

import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import com.shopbill.erp.util.Money as M
import com.shopbill.erp.util.Xlsx
import java.util.Calendar
import com.shopbill.erp.data.Item
import com.shopbill.erp.util.Money

/**
 * P4S1: what a made item is made of, and the run that makes it.
 *
 * A samosa is not a thing you buy; it is maida, potato and oil in a proportion. Once the
 * recipe is written down, three things follow that were guesses before: what one costs to
 * make, whether the kitchen has enough to make it, and where the raw material went. The
 * run itself moves stock from components to finished goods and posts nothing to the
 * ledger, because the shop is worth the same before and after — only the shape changed.
 */
class RecipeActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private var made: Item? = null
    private val lines = ArrayList<Pair<Long, Double>>()   // component id, qty per unit

    private val exportSheet = registerForActivityResult(ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri)?.use { out ->
                Xlsx.write(out, db.productionWorkbook(monthStart(), System.currentTimeMillis(), monthLabel()))
            }
            Ui.toast(this, "Workbook saved")
        } catch (e: Exception) {
            Ui.toast(this, "Could not write the file: " + (e.message ?: ""))
        }
    }

    private fun monthStart(): Long = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun monthLabel(): String = java.text.SimpleDateFormat("MMM yyyy", java.util.Locale.US)
        .format(java.util.Date())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Recipes", back = true) { root ->
            val pick = Ui.btn(this, "Choose what is made", false)
            pick.setOnClickListener {
                val items = db.items("", 0, false, 400)
                if (items.isEmpty()) { Ui.toast(this, "Add an item first, in Items"); return@setOnClickListener }
                val names = items.map { it.fullName() }.toTypedArray()
                android.app.AlertDialog.Builder(this).setTitle("Which item is made?")
                    .setItems(names) { _, i ->
                        made = items[i]
                        lines.clear()
                        db.recipe(items[i].id).forEach { lines.add(it.first.id to it.second) }
                        render()
                    }
                    .setNegativeButton("Cancel", null).show()
            }
            root.addView(pick, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 12f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()
        val madeItem = made
        if (madeItem == null) {
            val card = Ui.card(this)
            card.addView(Ui.tv(this, "Pick the item you make — a samosa, a thali, a mix — then add what one unit of it consumes.", 12f, Ui.MUTED))
            box.addView(card)
            return
        }

        box.addView(Ui.tv(this, madeItem.fullName(), 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))

        val card = Ui.card(this)
        if (lines.isEmpty()) {
            card.addView(Ui.tv(this, "No recipe yet. Add the first component below.", 12f, Ui.MUTED))
        } else {
            for (l in lines) {
                val comp = db.item(l.first)
                card.addView(Ui.kv(this, (comp?.fullName() ?: "?"), Money.qty(l.second) + " " + (comp?.unit ?: "")))
            }
            card.addView(Ui.rule(this))
            card.addView(Ui.kv(this, "Cost to make one", "\u20B9" + Money.fmt(db.recipeCost(madeItem.id)), true))
        }
        box.addView(card)
        box.addView(Ui.gap(this, 8f))

        val add = Ui.btn(this, "+ Add a component", false)
        add.setOnClickListener { addComponent(madeItem) }
        box.addView(add, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 10f))

        if (lines.isNotEmpty()) {
            val save = Ui.btn(this, "Save this recipe", false)
            save.setOnClickListener {
                val err = db.saveRecipe(madeItem.id, lines)
                if (err != null) { Ui.toast(this, err); return@setOnClickListener }
                Ui.toast(this, "Recipe saved")
            }
            box.addView(save, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.addView(Ui.gap(this, 10f))

            val make = Ui.btn(this, "Make a batch", true)
            make.setOnClickListener { askRun(madeItem) }
            box.addView(make, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        box.addView(Ui.gap(this, 14f))

        val sum = try { db.productionSummary(monthStart(), System.currentTimeMillis()) } catch (e: Exception) { arrayOf(0L, 0L, 0L) }
        val mc = Ui.card(this)
        mc.addView(Ui.tv(this, monthLabel(), 13f, Ui.INK, true))
        mc.addView(Ui.kv(this, "Units made", Money.qty(sum[0].toDouble())))
        mc.addView(Ui.kv(this, "Spoiled in the run", Money.qty(sum[1].toDouble())))
        mc.addView(Ui.kv(this, "Cost of what was made", "\u20B9" + Money.fmt(sum[2]), true))
        box.addView(mc)
        box.addView(Ui.gap(this, 8f))
        val export = Ui.btn(this, "Export production for your CA", false)
        export.setOnClickListener {
            try { exportSheet.launch("ShopBill-production.xlsx") }
            catch (e: Exception) { Ui.toast(this, "Could not open the file picker") }
        }
        box.addView(export, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 14f))

        box.addView(Ui.tv(this, "Recent runs", 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 6f))
        val runs = try { db.productionRuns(10) } catch (e: Exception) { emptyList<Array<String>>() }
        val rc = Ui.card(this)
        if (runs.isEmpty()) {
            rc.addView(Ui.tv(this, "Nothing made yet.", 12f, Ui.MUTED))
        } else {
            for (r in runs) {
                rc.addView(Ui.tv(this, r[1] + "  \u00b7  " + r[2] + "  \u00b7  \u20B9" + r[3] + " each", 12f, Ui.INK))
                rc.addView(Ui.tv(this, r[0] + "  \u00b7  " + r[4] + " of stock  \u00b7  " + r[5], 10f, Ui.MUTED))
            }
        }
        box.addView(rc)
    }

    private fun addComponent(madeItem: Item) {
        val items = db.items("", 0, false, 400).filter { it.id != madeItem.id }
        if (items.isEmpty()) { Ui.toast(this, "No other item to use as a component"); return }
        val names = items.map { it.fullName() + "  \u00b7  " + Money.qty(it.stock) + " " + it.unit }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("What does one " + madeItem.unit + " use?")
            .setItems(names) { _, i ->
                val comp = items[i]
                val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
                val qty = Ui.field(this, v, "How much " + comp.unit + " per " + madeItem.unit, "", decimal = true)
                android.app.AlertDialog.Builder(this).setTitle(comp.fullName()).setView(v)
                    .setPositiveButton("Add") { _, _ ->
                        val q = Ui.num(qty.text.toString())
                        if (q <= 0.0) { Ui.toast(this, "Enter a quantity"); return@setPositiveButton }
                        lines.removeAll { it.first == comp.id }
                        lines.add(comp.id to q)
                        render()
                    }.setNegativeButton("Cancel", null).show()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun askRun(it: Item) {
        val short = db.recipeShortfall(it.id, 1.0)
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
        v.addView(Ui.tv(this, "One " + it.unit + " costs \u20B9" + Money.fmt(db.recipeCost(it.id)) + " to make.", 12f, Ui.MUTED))
        if (short.isNotEmpty()) {
            v.addView(Ui.tv(this, "Not enough " + short[0][0] + " for even one: needs " + short[0][1] +
                " " + short[0][3] + ", has " + short[0][2] + ".", 12f, Ui.DANGER))
        }
        val qty = Ui.field(this, v, "How many " + it.unit + " are being made", "", decimal = true)
        val spoiled = Ui.field(this, v, "How many came out spoiled (optional)", "", decimal = true)
        val note = Ui.field(this, v, "Note (optional)", "")
        android.app.AlertDialog.Builder(this).setTitle("Make " + it.name).setView(v)
            .setPositiveButton("Make") { _, _ ->
                val q = Ui.num(qty.text.toString())
                if (q <= 0.0) { Ui.toast(this, "Enter how many"); return@setPositiveButton }
                val err = db.makeItem(it.id, q, note.text.toString().trim(), Session.user,
                    Ui.num(spoiled.text.toString()))
                if (err != null) { Ui.toast(this, err); return@setPositiveButton }
                Ui.toast(this, "Made \u2014 components out, finished goods in")
                made = db.item(it.id)
                render()
            }.setNegativeButton("Cancel", null).show()
    }
}
