package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.util.Money

/**
 * P5S1: the price a party gets, once they buy enough.
 *
 * A wholesale buyer does not argue about every line: "from 10 pieces it is 90, from 50 it
 * is 82". Those tiers belong to the party and the item, not to the shop's list price, so
 * they live here and the counter applies them by itself once the customer is on the bill.
 * A slab can only ever discount: a rate above the item's own rate or above MRP is refused.
 */
class PartySlabsActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private var partyKey = ""
    private var item: com.shopbill.erp.data.Item? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Party slabs", back = true) { root ->
            val pickParty = Ui.btn(this, "Choose the party", false)
            pickParty.setOnClickListener { pickParty() }
            root.addView(pickParty, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(Ui.gap(this, 8f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun pickParty() {
        val rows = try { db.customerBalances() } catch (e: Exception) { emptyList<Array<String>>() }
        val customers = try { db.customers() } catch (e: Exception) { emptyList() }
        val keys = LinkedHashMap<String, String>()
        for (r in rows) keys[r[0]] = r[1]
        for (c in customers) {
            val k = if (c.phone.isNotBlank()) c.phone else c.name
            if (k.isNotBlank()) keys.putIfAbsent(k, c.name.ifBlank { k })
        }
        if (keys.isEmpty()) { Ui.toast(this, "No customers yet \u2014 bill one on credit, or add them in Settings"); return }
        val labels = keys.values.toTypedArray()
        val keyList = keys.keys.toList()
        android.app.AlertDialog.Builder(this).setTitle("Which party?")
            .setItems(labels) { _, i -> partyKey = keyList[i]; item = null; render() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun render() {
        box.removeAllViews()
        if (partyKey.isBlank()) {
            val card = Ui.card(this)
            card.addView(Ui.tv(this, "Pick a party, then give them the rates they buy at. The counter applies them as soon as that customer is on the bill.", 12f, Ui.MUTED))
            box.addView(card)
            return
        }
        box.addView(Ui.tv(this, partyKey, 14f, Ui.INK, true))
        box.addView(Ui.gap(this, 8f))

        val slabs = try { db.partySlabs(partyKey) } catch (e: Exception) { emptyList<Array<String>>() }
        val card = Ui.card(this)
        if (slabs.isEmpty()) {
            card.addView(Ui.tv(this, "No rates set for this party. They pay the shop's own price.", 12f, Ui.MUTED))
        } else {
            var lastItem = ""
            for (s in slabs) {
                if (s[1] != lastItem) {
                    if (lastItem.isNotBlank()) card.addView(Ui.rule(this))
                    card.addView(Ui.tv(this, s[1], 12f, Ui.INK, true))
                    lastItem = s[1]
                }
                card.addView(Ui.kv(this, "from " + s[2], "\u20B9" + s[3]))
            }
        }
        box.addView(card)
        box.addView(Ui.gap(this, 8f))

        val add = Ui.btn(this, "+ Add a rate", true)
        add.setOnClickListener { addSlab() }
        box.addView(add, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(Ui.gap(this, 12f))

        val note = Ui.card(this)
        note.addView(Ui.tv(this, "A rate is applied when the line quantity reaches it, and the best rate the quantity earns is the one used. It can never be above the shop's own price or above MRP.", 11f, Ui.MUTED))
        box.addView(note)
    }

    private fun addSlab() {
        val items = db.items("", 0, false, 400)
        if (items.isEmpty()) { Ui.toast(this, "Add an item first, in Items"); return }
        val names = items.map { it.fullName() + "  \u00b7  \u20B9" + Money.fmt(it.rate) }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Which item?")
            .setItems(names) { _, i ->
                val it = items[i]
                val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(8f), dp(20f), 0) }
                v.addView(Ui.tv(this, "Shop price \u20B9" + Money.fmt(it.rate) + " per " + it.unit +
                    (if (it.mrp > 0L) "  \u00b7  MRP \u20B9" + Money.fmt(it.mrp) else ""), 11f, Ui.MUTED))
                val qty = Ui.field(this, v, "From how many " + it.unit, "", decimal = true)
                val rate = Ui.field(this, v, "Rate for that quantity", "", decimal = true)
                android.app.AlertDialog.Builder(this).setTitle(it.name).setView(v)
                    .setPositiveButton("Add") { _, _ ->
                        val q = Ui.num(qty.text.toString())
                        val r = Money.p(rate.text.toString())
                        val err = db.savePartySlab(partyKey, it.id, q, r)
                        if (err != null) { Ui.toast(this, err); return@setPositiveButton }
                        Ui.toast(this, "Rate added")
                        render()
                    }.setNegativeButton("Cancel", null).show()
            }
            .setNegativeButton("Cancel", null).show()
    }
}
