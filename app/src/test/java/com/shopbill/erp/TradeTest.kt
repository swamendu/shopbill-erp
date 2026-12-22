package com.shopbill.erp

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.shopbill.erp.data.Db
import com.shopbill.erp.data.Invoice
import com.shopbill.erp.data.InvoiceLine
import com.shopbill.erp.data.Payment
import com.shopbill.erp.util.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * P7S5: every trade, through a week's worth of the things that actually happen.
 *
 * P7S4 put each trade through one cash bill, which proves the catalogue seeds and a bill
 * saves — nothing more. This drives the paths that break in real shops and differ by trade:
 * weight sold in decimals, a sale on credit with a part payment, a UPI and a card bill, a
 * cancelled bill putting stock back, a purchase from a distributor, and a day close that
 * must agree with the drawer. After all of it, the shop's own seven checks and the tax
 * reconciliation must still agree with the documents.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w360dp-h640dp-xhdpi")
class TradeTest {

    private val trades = listOf("grocery", "chaat", "sweet", "variety", "gift", "hardware")

    @Test
    fun everyTradeSurvivesAWeek() {
        val report = StringBuilder("trade check (P7S5): each trade through a week of real work\n\n")
        val failures = ArrayList<String>()

        for (trade in trades) {
            val lines = ArrayList<String>()
            try {
                val ctx: Context = ApplicationProvider.getApplicationContext()
                val db = Db.get(ctx)
                db.seedDemo(trade)

                val items = db.items("", 0, false, 80)
                assertTrue(trade + ": no items", items.size >= 4)
                val item = items.firstOrNull { it.rate > 0L && it.stock >= 5.0 }
                    ?: throw AssertionError(trade + ": nothing with 5 in stock to trade with")
                val start = item.stock
                val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val month = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

                // 1. cash, two whole units
                val cashId = bill(db, trade, item, 2.0, "Cash")
                assertEquals(trade + ": cash bill took two", start - 2.0, db.item(item.id)!!.stock, 0.0001)

                // 2. UPI, half a unit — weight and loose goods are sold in decimals
                bill(db, trade, item, 0.5, "UPI")
                assertEquals(trade + ": half a unit came off the shelf", start - 2.5,
                    db.item(item.id)!!.stock, 0.0001)

                // 3. credit, one unit, then a part payment against it
                val cust = "98765" + trade.hashCode().toString().takeLast(5).padStart(5, '0')
                bill(db, trade, item, 1.0, "Credit", customer = "Test " + trade, phone = cust)
                val owedBefore = balanceOf(db, cust)
                assertTrue(trade + ": a credit bill should leave something owed", owedBefore > 0L)
                db.payKhata(cust, "Test " + trade, owedBefore / 2, "Cash", "part")
                assertEquals(trade + ": the part payment halved the balance", owedBefore - owedBefore / 2,
                    balanceOf(db, cust))

                // 4. card, one unit
                bill(db, trade, item, 1.0, "Card")

                // 5. cancel the cash bill: stock comes back, the books stay whole
                val stockBeforeVoid = db.item(item.id)!!.stock
                val err = db.voidInvoice(cashId, "Test / training bill", "", "Test")
                assertTrue(trade + ": void refused: " + (err ?: ""), err == null)
                assertEquals(trade + ": cancelling put two back", stockBeforeVoid + 2.0,
                    db.item(item.id)!!.stock, 0.0001)

                // 6. a purchase from a distributor: stock up, input tax posted
                val stockBeforeBuy = db.item(item.id)!!.stock
                db.savePurchase("Distributor " + trade, "PO/" + trade,
                    listOf(item to (5.0 to item.cost)), "", System.currentTimeMillis(), item.cost * 5)
                assertEquals(trade + ": the purchase landed", stockBeforeBuy + 5.0,
                    db.item(item.id)!!.stock, 0.0001)

                // 7. the day close must agree with the drawer, and a shortfall must show
                val expected = db.cashForDay(day)
                val variance = db.saveDayClose(day, expected - 100L, "Test", "short by one rupee")
                assertEquals(trade + ": the close reported the shortfall", -100L, variance)

                // 8. the shop's own seven checks, after all of that
                val bad = db.verifyAll().filter { it[1] != "ok" }
                assertTrue(trade + ": self check failed on " + bad.joinToString("; ") { it[0] + " (" + it[2] + ")" },
                    bad.isEmpty())

                // 9. the books still agree with the documents on tax
                val tax = db.taxReconciliation(month)
                assertEquals(trade + ": output tax on bills vs the ledger", tax[0], tax[1])
                assertEquals(trade + ": input tax on purchases vs the ledger", tax[2], tax[3])

                val totals = db.ledgerTotals()
                assertEquals(trade + ": books balance at the end", totals[0], totals[1])
                assertEquals(trade + ": the reconciliation workbook still builds", 3, db.reconcileWorkbook(month).size)

                lines.add("stock " + num(start) + " -> " + num(db.item(item.id)!!.stock) +
                    " after cash, UPI (0.5), credit, card, void and a purchase")
                lines.add("credit: owed " + fmt(owedBefore) + ", paid half, then a short close of 1.00")
                lines.add("books Dr " + fmt(totals[0]) + " = Cr " + fmt(totals[1]) +
                    ", output tax " + fmt(tax[0]) + " = " + fmt(tax[1]) +
                    ", input tax " + fmt(tax[2]) + " = " + fmt(tax[3]))
            } catch (t: Throwable) {
                failures.add(trade + ": " + (t.message ?: t.toString()))
                lines.add("FAILED - " + (t.message ?: t.toString()))
            }
            report.append(trade.uppercase()).append("\n")
            for (l in lines) report.append("  ").append(l).append("\n")
            report.append("\n")
        }

        report.append(if (failures.isEmpty())
            "every trade survived a week: " + trades.size + " of " + trades.size + "\n"
        else "FAILED - " + failures.size + " trade(s): " + failures.joinToString("; ") + "\n")
        val out = File("build/trade-check.txt")
        out.parentFile?.mkdirs()
        out.writeText(report.toString())
        if (failures.isNotEmpty()) throw AssertionError(failures.joinToString("; "))
    }

    /** The counter's own sequence: build the lines, then save the bill. */
    private fun bill(db: Db, trade: String, item: com.shopbill.erp.data.Item, qty: Double,
                     mode: String, customer: String = "", phone: String = ""): Long {
        val amount = Money.mul(item.rate, qty)
        val tax = if (item.taxRate > 0) Money.pct(amount, item.taxRate * 100.0 / (100.0 + item.taxRate)) else 0L
        val taxable = amount - tax
        val half = Money.half(tax)
        val id = db.saveInvoice(
            Invoice(number = "T/" + trade.take(3).uppercase() + "/" + mode.take(2), ts = System.currentTimeMillis(),
                customerName = customer, customerPhone = phone, paymentMode = mode,
                subtotal = amount, taxable = taxable, cgst = half, sgst = tax - half,
                grandTotal = amount,
                payments = listOf(Payment(if (mode == "Credit") "Credit" else mode, amount, "")),
                status = if (mode == "Credit") "CREDIT" else "PAID", createdBy = "Test"),
            listOf(InvoiceLine(descr = item.name, qty = qty, unit = item.unit, rate = item.rate,
                amount = amount, taxRate = item.taxRate, taxAmount = tax, itemId = item.id)))
        assertTrue(trade + ": " + mode + " bill did not save", id > 0)
        return id
    }

    private fun balanceOf(db: Db, key: String): Long =
        db.customerBalances().firstOrNull { it[0] == key }?.let { Money.p(it[4]) } ?: 0L

    private fun fmt(p: Long): String = Money.fmt(p)
    private fun num(d: Double): String = Money.qty(d)
}
