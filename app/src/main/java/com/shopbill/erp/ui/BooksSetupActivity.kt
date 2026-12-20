package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * P2S2: what the shop already had, and which months are closed for good.
 *
 * Two things decide whether the books can be trusted at the end of a year. The opening
 * balances say where the shop started — cash, bank, stock on the shelf, money owed to it
 * and money it owes — as one balanced entry. The month locks say which months have been
 * filed: a locked month cannot have a bill cancelled or a day re-closed inside it.
 */
class BooksSetupActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private lateinit var cash: android.widget.EditText
    private lateinit var bank: android.widget.EditText
    private lateinit var stock: android.widget.EditText
    private lateinit var receivable: android.widget.EditText
    private lateinit var payable: android.widget.EditText
    private lateinit var capitalView: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Books setup", back = true) { root ->
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()
        val owner = Session.isOwner()
        val opening = db.openingBalances()
        val fy = db.financialYearStart()

        box.addView(Ui.tv(this, "Opening balances", 14f, Ui.INK, true))
        box.addView(Ui.tv(this, "What the shop held on " +
            SimpleDateFormat("dd MMM yyyy", Locale.US).format(java.util.Date(fy)) +
            ", the day this year's books start. Enter it once; it posts as one balanced entry.", 11f, Ui.MUTED))
        box.addView(Ui.gap(this, 8f))

        val card = Ui.card(this)
        cash = Ui.field(this, card, "Cash in hand", if (opening[0] > 0) Money.fmt(opening[0]) else "", decimal = true)
        bank = Ui.field(this, card, "Bank and UPI", if (opening[1] > 0) Money.fmt(opening[1]) else "", decimal = true)
        stock = Ui.field(this, card, "Stock on the shelf, at cost", if (opening[2] > 0) Money.fmt(opening[2]) else "", decimal = true)
        receivable = Ui.field(this, card, "Customers owe you (khata)", if (opening[3] > 0) Money.fmt(opening[3]) else "", decimal = true)
        payable = Ui.field(this, card, "You owe suppliers", if (opening[4] > 0) Money.fmt(opening[4]) else "", decimal = true)
        capitalView = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        card.addView(capitalView)
        for (f in listOf(cash, bank, stock, receivable, payable)) {
            f.addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) { renderCapital() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        box.addView(card)
        box.addView(Ui.gap(this, 8f))
        renderCapital()

        if (owner) {
            val save = Ui.btn(this, "Save opening balances", true)
            save.setOnClickListener { saveOpening() }
            box.addView(save, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        } else {
            box.addView(Ui.tv(this, "Only the owner can set opening balances.", 11f, Ui.DANGER))
        }
        box.addView(Ui.gap(this, 16f))

        // ---- month locks ----
        box.addView(Ui.tv(this, "Locked months", 14f, Ui.INK, true))
        box.addView(Ui.tv(this, "A locked month is filed. Nothing inside it can be cancelled, re-closed or reopened without unlocking it first \u2014 which is recorded against your name.", 11f, Ui.MUTED))
        box.addView(Ui.gap(this, 8f))

        val locks = try { db.lockedMonths() } catch (e: Exception) { emptyList<Array<String>>() }
        val lockCard = Ui.card(this)
        if (locks.isEmpty()) {
            lockCard.addView(Ui.tv(this, "No month is locked. Nothing has been filed yet.", 12f, Ui.MUTED))
        } else {
            for (l in locks) {
                val row = Ui.row(this)
                row.addView(Ui.tv(this, l[0] + "  \u00b7  " + l[1], 12f, Ui.INK),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                if (owner) {
                    val un = Ui.btn(this, "Unlock", false)
                    un.setOnClickListener { unlock(l[0]) }
                    row.addView(un, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                }
                lockCard.addView(row)
                if (l[2].isNotBlank()) lockCard.addView(Ui.tv(this, "by " + l[2], 10f, Ui.MUTED))
            }
        }
        box.addView(lockCard)
        box.addView(Ui.gap(this, 8f))
        if (owner) {
            val lock = Ui.btn(this, "Lock a month that has ended", false)
            lock.setOnClickListener { pickMonth() }
            box.addView(lock, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        box.addView(Ui.gap(this, 12f))
        box.addView(Ui.tv(this, "The month you are billing in cannot be locked: that would stop your own counter. Lock a month after you have filed it.", 11f, Ui.MUTED))
    }

    private fun renderCapital() {
        if (!this::capitalView.isInitialized) return
        capitalView.removeAllViews()
        val d = Money.p(cash.text.toString()) + Money.p(bank.text.toString()) +
            Money.p(stock.text.toString()) + Money.p(receivable.text.toString())
        val c = Money.p(payable.text.toString())
        val capital = d - c
        capitalView.addView(Ui.kv(this, "What you hold", "\u20B9" + Money.fmt(d)))
        capitalView.addView(Ui.kv(this, "What you owe", "\u20B9" + Money.fmt(c)))
        capitalView.addView(Ui.kv(this, if (capital < 0) "Shortfall to be met" else "Your capital",
            "\u20B9" + Money.fmt(if (capital < 0) -capital else capital), true))
    }

    private fun saveOpening() {
        val err = db.saveOpeningBalances(
            Money.p(cash.text.toString()), Money.p(bank.text.toString()), Money.p(stock.text.toString()),
            Money.p(receivable.text.toString()), Money.p(payable.text.toString()), Session.user)
        if (err != null) { Ui.toast(this, err); return }
        Ui.toast(this, "Opening balances saved and posted")
        render()
    }

    private fun pickMonth() {
        val months = ArrayList<String>()
        val c = Calendar.getInstance()
        c.set(Calendar.DAY_OF_MONTH, 1)
        c.add(Calendar.MONTH, -1)
        for (i in 0 until 12) {
            months.add(SimpleDateFormat("yyyy-MM", Locale.US).format(c.time))
            c.add(Calendar.MONTH, -1)
        }
        android.app.AlertDialog.Builder(this).setTitle("Which month is filed?")
            .setItems(months.toTypedArray()) { _, i ->
                val err = db.lockMonth(months[i], Session.user)
                if (err != null) { Ui.toast(this, err); return@setItems }
                Ui.toast(this, months[i] + " locked")
                render()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun unlock(month: String) {
        android.app.AlertDialog.Builder(this)
            .setTitle("Unlock " + month + "?")
            .setMessage("Unlocking reopens a filed month. It is recorded against your name, and anything cancelled or re-closed inside it will show in the audit trail.")
            .setPositiveButton("Unlock") { _, _ ->
                val err = db.unlockMonth(month, Session.user)
                if (err != null) { Ui.toast(this, err); return@setPositiveButton }
                Ui.toast(this, month + " unlocked")
                render()
            }
            .setNegativeButton("Keep it locked", null).show()
    }
}
