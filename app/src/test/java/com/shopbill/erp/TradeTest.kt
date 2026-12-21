package com.shopbill.erp

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.shopbill.erp.data.Db
import com.shopbill.erp.data.Invoice
import com.shopbill.erp.data.InvoiceLine
import com.shopbill.erp.data.Payment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * P7S3: every trade the app offers, exercised end to end.
 *
 * The demo chooser offers nine trades, and each one seeds a different catalogue, a
 * different set of units and a different tax mix. A stage can pass on grocery and be broken
 * on a chaat counter — a made item with no stock, a weight unit that does not bill — so
 * this seeds each trade in turn and puts it through the same day: open the shop, bill an
 * item, check the shelf moved, check the books balance, then run the shop's own integrity
 * check.
 *
 * What it does not do is press buttons: it drives the same Db calls the screens call, so a
 * broken screen layout would still pass. The screenshots are the check for that.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w360dp-h640dp-xhdpi")
class TradeTest {

    private val trades = listOf("mobile", "electronics", "grocery", "chaat", "sweet",
        "variety", "gift", "hardware", "computers")

    @Test
    fun everyTradeCanRunADay() {
        val report = StringBuilder("trade check (P7S3): every trade runs a day\n\n")
        val failures = ArrayList<String>()

        for (trade in trades) {
            val lines = ArrayList<String>()
            try {
                val ctx: Context = ApplicationProvider.getApplicationContext()
                val db = Db.get(ctx)

                // 1. the shop opens with its own catalogue
                db.seedDemo(trade)
                val items = db.items("", 0, false, 80)
                assertTrue("no items seeded for " + trade, items.size >= 4)

                // 2. something on the shelf that can actually be sold today
                val item = items.firstOrNull { it.rate > 0L && it.stock >= 2.0 }
                    ?: throw AssertionError(trade + " has nothing in stock to bill")
                val stockBefore = item.stock

                // 3. bill two of it, the way the counter does
                val amount = item.rate * 2
                val id = db.saveInvoice(
                    Invoice(number = "T/" + trade.uppercase(), ts = System.currentTimeMillis(),
                        paymentMode = "Cash", subtotal = amount, taxable = amount, grandTotal = amount,
                        payments = listOf(Payment("Cash", amount, "")), status = "PAID",
                        createdBy = "Test"),
                    listOf(InvoiceLine(descr = item.name, qty = 2.0, unit = item.unit, rate = item.rate,
                        amount = amount, taxRate = item.taxRate, taxAmount = 0L, itemId = item.id)))
                assertTrue("the bill did not save for " + trade, id > 0)

                // 4. the shelf moved by exactly what was sold
                val after = db.item(item.id) ?: throw AssertionError("item vanished")
                assertEquals(trade + ": stock after the bill", stockBefore - 2.0, after.stock, 0.0001)

                // 5. the books took it and still balance
                val totals = db.ledgerTotals()
                assertEquals(trade + ": books balance", totals[0], totals[1])

                // 6. and the shop's own check agrees
                val checks = db.verifyAll()
                val bad = checks.filter { it[1] != "ok" }
                assertTrue(trade + ": self check failed on " + bad.joinToString("; ") { it[0] + " (" + it[2] + ")" },
                    bad.isEmpty())

                // 7. the catalogue matches the trade it claims to be
                when (trade) {
                    "chaat", "sweet" -> assertTrue(trade + " should have raw or made items",
                        items.any { it.itemType == "RAW" || it.itemType == "MADE" })
                    "grocery" -> assertTrue("grocery should trade in weight",
                        items.any { it.unit == "kg" || it.unit == "g" || it.unit == "litre" })
                    "mobile", "electronics", "computers" -> assertTrue(trade + " should track serials",
                        items.any { it.trackSerial })
                }

                lines.add("items " + items.size + ", billed " + item.name + " x2 at " + fmt(item.rate) +
                    ", stock " + num(stockBefore) + " -> " + num(after.stock))
                lines.add("books Dr " + fmt(totals[0]) + " = Cr " + fmt(totals[1]) + ", self check " +
                    checks.size + " of " + checks.size + " ok")
            } catch (t: Throwable) {
                failures.add(trade + ": " + (t.message ?: t.toString()))
                lines.add("FAILED - " + (t.message ?: t.toString()))
            }
            report.append(trade.uppercase()).append("\n")
            for (l in lines) report.append("  ").append(l).append("\n")
            report.append("\n")
        }

        report.append(if (failures.isEmpty()) "every trade ran a day: " + trades.size + " of " + trades.size + "\n"
                      else "FAILED - " + failures.size + " trade(s): " + failures.joinToString("; ") + "\n")
        val out = File("build/trade-check.txt")
        out.parentFile?.mkdirs()
        out.writeText(report.toString())
        if (failures.isNotEmpty()) throw AssertionError(failures.joinToString("; "))
    }

    private fun fmt(p: Long): String = com.shopbill.erp.util.Money.fmt(p)
    private fun num(d: Double): String = com.shopbill.erp.util.Money.qty(d)
}
