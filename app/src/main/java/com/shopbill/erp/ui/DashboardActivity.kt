package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.util.Money

/**
 * P6S1: the whole shop on one screen.
 *
 * Five phases of work end here: a shopkeeper opening this in the morning sees what came in
 * yesterday's drawer, what the shelves are worth, who owes them, who they owe, what the
 * month's GST comes to, whether the books balance, and how many calls are still open. Every
 * figure is read from the screen that owns it rather than recalculated, so this page cannot
 * tell a different story from the pages it summarises.
 */
class DashboardActivity : BaseActivity() {

    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen("Owner dashboard", back = true) { root ->
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun render() {
        box.removeAllViews()
        val s = try { db.ownerSnapshot() } catch (e: Exception) { Array(10) { 0L } }

        val today = Ui.card(this)
        today.addView(Ui.tv(this, "Today", 12f, Ui.MUTED))
        today.addView(Ui.tv(this, "\u20B9" + Money.fmt(s[0]), 26f, Ui.INK, true))
        today.addView(Ui.tv(this, s[1].toString() + " bills  \u00b7  cash in the drawer \u20B9" + Money.fmt(s[2]), 12f, Ui.MUTED))
        box.addView(today)
        box.addView(Ui.gap(this, 12f))

        val money = Ui.card(this)
        money.addView(Ui.tv(this, "What the shop is holding", 13f, Ui.INK, true))
        money.addView(Ui.kv(this, "Stock at cost", "\u20B9" + Money.fmt(s[3])))
        money.addView(Ui.kv(this, "Customers owe you", "\u20B9" + Money.fmt(s[4])))
        money.addView(Ui.kv(this, "You owe distributors", "\u20B9" + Money.fmt(s[5])))
        val net = s[4] - s[5]
        money.addView(Ui.kv(this, if (net < 0) "Net position (you owe)" else "Net position (owed to you)",
            "\u20B9" + Money.fmt(if (net < 0) -net else net), true))
        box.addView(money)
        box.addView(Ui.gap(this, 12f))

        val books = Ui.card(this)
        books.addView(Ui.tv(this, "The books", 13f, Ui.INK, true))
        books.addView(Ui.kv(this, "GST this month (net)", "\u20B9" + Money.fmt(if (s[6] < 0) -s[6] else s[6])))
        if (s[7] == s[8]) {
            books.addView(Ui.tv(this, "Ledger balances: Dr " + Money.fmt(s[7]) + " = Cr " + Money.fmt(s[8]), 12f, Ui.BRAND, true))
        } else {
            books.addView(Ui.tv(this, "Ledger out by \u20B9" + Money.fmt(Math.abs(s[7] - s[8])) +
                " \u2014 open Ledger and send that screen to your accountant.", 12f, Ui.DANGER, true))
        }
        box.addView(books)
        box.addView(Ui.gap(this, 12f))

        val day = Ui.card(this)
        day.addView(Ui.tv(this, "Today's beat", 13f, Ui.INK, true))
        day.addView(Ui.kv(this, "Calls still open", s[9].toString(), s[9] > 0))
        box.addView(day)
        box.addView(Ui.gap(this, 12f))

        val note = Ui.card(this)
        note.addView(Ui.tv(this, "Every figure here is read from the screen that owns it \u2014 stock from the stock report, dues from the ageing tables, GST from the reconciliation, the balance line from the trial balance. If a number here ever disagrees with its own screen, that is a defect worth reporting, not a rounding difference.", 11f, Ui.MUTED))
        box.addView(note)
    }
}
