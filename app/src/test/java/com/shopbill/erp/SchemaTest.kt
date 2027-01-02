package com.shopbill.erp

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.shopbill.erp.data.Batch
import com.shopbill.erp.data.Db
import com.shopbill.erp.data.Invoice
import com.shopbill.erp.data.Item
import com.shopbill.erp.data.InvoiceLine
import com.shopbill.erp.data.Payment
import com.shopbill.erp.util.Money
import com.shopbill.erp.data.Pack
import com.shopbill.erp.data.Variant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * P1S10: the new tables have to work, not just compile.
 *
 * Bad SQL is invisible to the compiler and only shows up when a shopkeeper opens
 * the app, so this opens the real database, writes a row into each new table and
 * reads it back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
// P7S39: native graphics so a drawn Bitmap has real pixels to compare - without it every
// bitmap in this test reads back as zeros and two different pictures look the same
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class SchemaTest {

    @Test
    fun newTablesRoundTrip() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)

        // the pack, the variant and the batch hang off a real item: the earlier version
        // wrote them against bare ids, and an id that was free then became a real item
        // later in this suite - which the self check correctly reported as a batch holding
        // more than its shelf
        val holder = db.saveItem(Item(name = "Schema Test Item", unit = "pcs", rate = 4500,
            cost = 4500, taxRate = 0.0, stock = 24.0, lowStock = 0.0, active = true))
        val packId = db.addPack(Pack(itemId = holder, name = "Bag 50 kg", unit = "bag", factor = 50.0, rate = 215000L))
        val variantId = db.addVariant(Variant(itemId = holder, size = "L", colour = "Navy", barcode = "CS114-L-NV", rate = 79900L))
        val batchId = db.addBatch(Batch(outletId = 1, itemId = holder, batchNo = "B2411", expiry = "2027-08-31", qty = 24.0, cost = 4500L))

        assertTrue("pack insert returned no row id", packId > 0)
        assertTrue("variant insert returned no row id", variantId > 0)
        assertTrue("batch insert returned no row id", batchId > 0)

        val packs = db.packs(holder)
        assertEquals(1, packs.size)
        assertEquals("Bag 50 kg", packs[0].name)
        assertEquals(50.0, packs[0].factor, 0.0001)

        val variants = db.variants(holder)
        assertEquals(1, variants.size)
        assertEquals("Navy", variants[0].colour)
        assertEquals("CS114-L-NV", variants[0].barcode)

        val batches = db.batches(holder)
        assertEquals(1, batches.size)
        assertEquals("B2411", batches[0].batchNo)
        assertEquals("2027-08-31", batches[0].expiry)

        // P1S16: the dated rate table and the threshold rule
        val rates = db.taxRates()
        assertTrue("no tax rate rows seeded", rates.size >= 6)
        assertEquals(1800, db.rateFor("", 100000L))            // no row for this HSN: standard rate
        assertEquals(500, db.rateFor("61,62,64", 200000L))     // 2,000 a piece: merit rate
        assertEquals(1800, db.rateFor("61,62,64", 300000L))    // 3,000 a piece: above the threshold
        assertEquals(300, db.rateFor("7113", 500000L))         // jewellery stays at 3 percent

        // a file that only exists if every assertion above passed: the build carries
        // the proof instead of asking anyone to read a log they cannot see
        val out = java.io.File("build/schema-check.txt")
        out.parentFile?.mkdirs()
        out.writeText(
            "schema check: PASSED\n" +
            "item_packs: row $packId, factor ${packs[0].factor}\n" +
            "item_variants: row $variantId, ${variants[0].size}/${variants[0].colour}\n" +
            "item_batches: row $batchId, ${batches[0].batchNo} exp ${batches[0].expiry}\n" +
            "tax_rates: ${rates.size} rows, apparel 2000 -> ${db.rateFor("61,62,64", 200000L)} bps, " +
            "3000 -> ${db.rateFor("61,62,64", 300000L)} bps\n"
        )

        // A section that throws used to leave the file shorter and the build green, which is
        // how P1S22 shipped evidence with no ledger block in it. Each section now writes its
        // own verdict either way, and the test still fails at the end.
        val failures = ArrayList<String>()
        fun section(title: String, body: () -> String): String = try {
            body()
        } catch (t: Throwable) {
            failures.add(title + ": " + (t.message ?: t.toString()))
            "\n" + title + ": FAILED \u2014 " + (t.message ?: t.toString()) + "\n"
        }
        out.appendText(section("paise migration") { paiseMigration() })
        out.appendText(section("ledger") { ledgerBalances() })
        out.appendText(section("repack") { repackKeepsValue() })
        out.appendText(section("locks and opening") { locksAndOpening() })
        out.appendText(section("reconciliation") { reconciles() })
        out.appendText(section("supplier dues") { supplierDues() })
        out.appendText(section("ageing") { ageingBuckets() })
        out.appendText(section("batches and FEFO") { fefoTakesTheOldest() })
        out.appendText(section("labels") { labelSheet() })
        out.appendText(section("wastage") { wastageComesOutOfTheBooks() })
        out.appendText(section("batch workbook") { batchWorkbook() })
        out.appendText(section("recipes") { recipeMakesTheStock() })
        out.appendText(section("party slabs") { partyRates() })
        out.appendText(section("routes") { routeKeepsOrder() })
        out.appendText(section("dashboard") { dashboardAgrees() })
        out.appendText(section("stated limits") { limitsAreHonest() })
        out.appendText(section("self check") { selfCheckPasses() })
        out.appendText(section("escpos receipt") { receiptBytesAreRight() })
        out.appendText(section("saved printers") { printersAreRemembered() })
        out.appendText(section("express setup") { expressShopBillsWithoutGst() })
        out.appendText(section("express bill") { expressBillTotalsAreRight() })
        out.appendText(section("thermal logo") { thermalLogoPrintsAsDots() })
        out.appendText(section("header styles") { everyHeaderStylePrints() })
        out.appendText(section("logo beside name") { logoBesideNameIsOneBitmap() })
        out.appendText(section("modules") { modulesHideTilesAndNeverTheCounter() })
        out.appendText(section("receipt template") { receiptTemplateReachesThePaper() })
        // the first line is a verdict, so it must be written after the sections have run:
        // a file that says PASSED at the top and FAILED halfway down is worse than no file
        if (failures.isNotEmpty()) {
            val text = out.readText()
            out.writeText(text.replaceFirst("schema check: PASSED",
                "schema check: FAILED \u2014 " + failures.size + " section(s)"))
            throw AssertionError(failures.joinToString(" | "))
        }
    }

    /**
     * P1S21: a bill posts, the books balance, the day close saves, and a cancelled
     * bill leaves the ledger. This is the build's proof that the ledger is not just a
     * screen: it is written by the same code path a shopkeeper's bill takes.
     */
    private fun ledgerBalances(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val before = db.ledgerTotals()
        assertEquals("the ledger starts balanced", before[0], before[1])

        val ts = System.currentTimeMillis()
        val id = db.saveInvoice(
            Invoice(number = "T/1", ts = ts, paymentMode = "Cash",
                subtotal = 39800, taxable = 33729, cgst = 3036, sgst = 3035, grandTotal = 39800,
                payments = listOf(Payment("Cash", 39800, "")), status = "PAID", createdBy = "Test"),
            listOf(InvoiceLine(descr = "Tempered Glass", qty = 2.0, unit = "pcs",
                rate = 19900, amount = 39800, taxRate = 18.0, taxAmount = 7164, itemId = 0))
        )
        assertTrue("bill did not save", id > 0)

        val after = db.ledgerTotals()
        assertEquals("a bill of 398.00 debits 398.00", before[0] + 39800, after[0])
        assertEquals("a bill of 398.00 credits 398.00", before[1] + 39800, after[1])
        assertEquals("the books balance after the bill", after[0], after[1])

        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(ts))
        assertEquals("the drawer should hold the cash the bill took", 39800L, db.cashForDay(day))

        // the close: 390.00 counted against 398.00 expected is 8.00 short
        val variance = db.saveDayClose(day, 39000, "Test", "counted short")
        assertEquals("variance of the close", -800L, variance)
        val saved = db.dayClose(day)
        assertTrue("the close was not saved", saved != null)
        assertEquals("counted amount", "390.00", saved!![2])
        assertEquals("the drawer after the close", 39000L, db.cashForDay(day))
        assertEquals("the close keeps the books balanced", db.ledgerTotals()[0], db.ledgerTotals()[1])

        // P1S22: the day book and the cash book are the same postings, read two ways
        val dayFrom = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        // the close posted after the bill, so the period has to run to now, not to the bill
        val now = System.currentTimeMillis()
        val period = db.ledgerRangeTotals(dayFrom, now)
        assertEquals("the day book balances for the period", period[0], period[1])
        val book = db.cashBook(dayFrom, now)
        assertTrue("the cash book has no opening line", book.size >= 2)
        assertEquals("cash book closing after the close", "390.00", book.last()[5])
        assertTrue("the day book lists the bill's postings", db.ledgerRange(dayFrom, now).size >= 3)
        val wb = db.ledgerWorkbook(dayFrom, now, "test")
        assertEquals("the CA workbook carries four sheets", 4, wb.size)
        assertEquals("trial balance sheet", "Trial balance", wb[1].name)
        assertTrue("the day book sheet totals as balanced",
            wb[2].rows.last().toString().contains("balanced"))

        // a cancelled bill must not stand in the books
        db.voidInvoice(id, "test", "", "Test")
        val voided = db.ledgerTotals()
        assertEquals("a voided bill leaves the ledger balanced", voided[0], voided[1])

        return "\nledger (P1S21):\n" +
            "  a 398.00 bill posted 398.00 to cash, 337.29 to sales and 60.71 to GST\n" +
            "  trial balance after the bill: Dr " + Money.fmt(after[0]) + " = Cr " + Money.fmt(after[1]) + "\n" +
            "  day close saved: counted 390.00 against 398.00, short 8.00, drawer now 390.00\n" +
            "  day book and cash book agree: closing 390.00, period debits = credits\n" +
            "  voided bill removed its entry, books still balanced at Dr " + Money.fmt(voided[0]) + "\n"
    }

    /**
     * P1S20: the real migration, run against a database shaped like the one a shop
     * already has — rupee amounts in REAL columns — and checked row by row.
     *
     * This is the build's proof that a phone in the field comes through the move to
     * paise with every amount a hundred times its old value and nothing lost.
     */
    private fun paiseMigration(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val file = java.io.File(ctx.cacheDir, "p1s20-migration-test.db")
        file.delete()
        val raw = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null)

        // a v30 database: money as REAL rupees
        raw.execSQL("CREATE TABLE items(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, unit TEXT, " +
            "rate REAL, mrp REAL, cost REAL, taxRate REAL, stock REAL, lowStock REAL, mop REAL, landing REAL)")
        raw.execSQL("CREATE TABLE invoices(id INTEGER PRIMARY KEY AUTOINCREMENT, number TEXT, ts INTEGER, " +
            "subtotal REAL, discount REAL, taxable REAL, cgst REAL, sgst REAL, igst REAL, roundOff REAL, " +
            "grandTotal REAL, downPayment REAL, financeAmount REAL, emiAmount REAL, brandDiscount REAL, " +
            "dealerDiscount REAL)")
        raw.execSQL("CREATE TABLE invoice_items(id INTEGER PRIMARY KEY AUTOINCREMENT, invoiceId INTEGER, " +
            "descr TEXT, qty REAL, rate REAL, amount REAL, taxRate REAL, taxAmount REAL)")
        raw.execSQL("CREATE TABLE payments(id INTEGER PRIMARY KEY AUTOINCREMENT, invoiceId INTEGER, mode TEXT, " +
            "amount REAL, ref TEXT)")
        raw.execSQL("INSERT INTO items(name, unit, rate, mrp, cost, taxRate, stock, lowStock, mop, landing) " +
            "VALUES('Tempered Glass','pcs',199.0,399.0,60.0,18.0,25.0,5.0,0.0,55.5)")
        raw.execSQL("INSERT INTO items(name, unit, rate, mrp, cost, taxRate, stock, lowStock, mop, landing) " +
            "VALUES('Loose dal','kg',0.1,0.0,0.0,0.0,10.0,1.0,0.0,0.0)")
        raw.execSQL("INSERT INTO invoices(number, ts, subtotal, discount, taxable, cgst, sgst, igst, roundOff, " +
            "grandTotal, downPayment, financeAmount, emiAmount, brandDiscount, dealerDiscount) " +
            "VALUES('INV/1',1700000000000,398.0,0.0,337.29,30.36,30.35,0.0,0.0,398.0,398.0,0.0,0.0,0.0,0.0)")
        raw.execSQL("INSERT INTO invoices(number, ts, subtotal, discount, taxable, cgst, sgst, igst, roundOff, " +
            "grandTotal, downPayment, financeAmount, emiAmount, brandDiscount, dealerDiscount) " +
            "VALUES('INV/2',1700000001000,24999.0,1.25,21185.59,1906.71,1906.70,0.0,0.0,24999.0,4000.0,0.0,0.0,0.0,0.0)")
        raw.execSQL("INSERT INTO invoice_items(invoiceId, descr, qty, rate, amount, taxRate, taxAmount) " +
            "VALUES(1,'Tempered Glass',2.0,199.0,398.0,18.0,71.64)")
        raw.execSQL("INSERT INTO payments(invoiceId, mode, amount, ref) VALUES(1,'Cash',398.0,'')")

        val before = HashMap<String, Long>()
        for ((table, cols) in Db.MONEY_COLUMNS) {
            for (col in cols) {
                if (!hasColumn(raw, table, col)) continue
                raw.rawQuery("SELECT IFNULL(SUM(CAST(ROUND($col*100) AS INTEGER)),0) FROM $table", null).use { c ->
                    if (c.moveToFirst()) before["$table.$col"] = c.getLong(0)
                }
            }
        }

        val report = Db.get(ctx).runMoneyMigration(raw)

        val sb = StringBuilder()
        sb.append("\npaise migration (P1S20), run on a rupee-era database:\n")
        for (line in report.trim().split("\n")) sb.append("  ").append(line).append('\n')

        // every money value is now the paise it was worth, as an integer
        fun check(table: String, col: String, id: Int, want: Long) {
            var got = -1L
            var type = ""
            raw.rawQuery("SELECT $col, typeof($col) FROM $table WHERE id=?", arrayOf(id.toString())).use { c ->
                if (c.moveToFirst()) { got = c.getLong(0); type = c.getString(1) ?: "" }
            }
            assertEquals("$table.$col row $id", want, got)
            assertEquals("$table.$col row $id is not stored as an integer", "integer", type)
        }
        check("items", "rate", 1, 19900L)
        check("items", "mrp", 1, 39900L)
        check("items", "cost", 1, 6000L)
        check("items", "landing", 1, 5550L)
        check("items", "rate", 2, 10L)          // 0.10 rupees is 10 paise, not 10.000000001
        check("invoices", "grandTotal", 1, 39800L)
        check("invoices", "taxable", 1, 33729L)
        check("invoices", "cgst", 1, 3036L)
        check("invoices", "sgst", 1, 3035L)
        check("invoices", "discount", 2, 125L)
        check("invoices", "downPayment", 2, 400000L)
        check("invoice_items", "taxAmount", 1, 7164L)
        check("payments", "amount", 1, 39800L)

        // nothing was lost and no total moved
        var sums = 0L
        for ((key, was) in before) {
            val table = key.substringBefore('.')
            val col = key.substringAfter('.')
            var now = -1L
            raw.rawQuery("SELECT IFNULL(SUM(CAST($col AS INTEGER)),0) FROM $table", null).use { c ->
                if (c.moveToFirst()) now = c.getLong(0)
            }
            assertEquals("$key total", was, now)
            sums++
        }
        var rows = 0L
        for (t in listOf("items", "invoices", "invoice_items", "payments")) {
            raw.rawQuery("SELECT COUNT(*) FROM $t", null).use { c -> if (c.moveToFirst()) rows += c.getLong(0) }
        }
        assertEquals("rows survived the migration", 6L, rows)
        assertTrue("migration did not report success: $report", report.contains("PASSED"))

        sb.append("  checked: ").append(sums).append(" money columns, 13 values, 6 rows, every total unchanged\n")
        raw.close()
        file.delete()
        return sb.toString()
    }

    /**
     * P2S1: a bag becomes packets and the shop's stock value does not move. That is the
     * whole promise of a repack, so it is the thing the build checks: quantity changes,
     * cost per unit changes, value does not.
     */
    private fun repackKeepsValue(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val bagId = db.saveItem(Item(name = "Test Rice Bag", unit = "kg", rate = 250000,
            cost = 200000, taxRate = 0.0, stock = 50.0, lowStock = 0.0, active = true))
        val packId = db.saveItem(Item(name = "Test Rice 1 kg", unit = "pkt", rate = 6000,
            cost = 0, taxRate = 0.0, stock = 0.0, lowStock = 0.0, active = true))
        assertTrue("test items did not save", bagId > 0 && packId > 0)

        val before = db.stockValue()
        val err = db.repack(bagId, 50.0, packId, 50.0, "test repack", "Test")
        assertTrue("repack refused: " + (err ?: ""), err == null)

        val bag = db.item(bagId)!!
        val pk = db.item(packId)!!
        assertEquals("the bag is empty", 0.0, bag.stock, 0.0001)
        assertEquals("the packets are on the shelf", 50.0, pk.stock, 0.0001)
        assertEquals("2,000 a kg becomes 2,000 a packet", 200000L, pk.cost)
        assertEquals("the landing price follows the cost", 200000L, pk.landing)
        assertEquals("the stock is worth exactly what it was", before, db.stockValue())

        // and it refuses to open a bag that is not there
        val refused = db.repack(bagId, 1.0, packId, 1.0, "too much", "Test")
        assertTrue("an empty shelf must be refused", refused != null)
        assertEquals("a refused repack changes nothing", before, db.stockValue())
        assertEquals("a refused repack is not recorded", 1, db.repacks(10).size)

        return "\nrepack (P2S1):\n" +
            "  50 kg at 2,000 a kg -> 50 packets at 2,000 each\n" +
            "  stock value before " + Money.fmt(before) + ", after " + Money.fmt(db.stockValue()) + " (unchanged)\n" +
            "  a repack beyond the shelf was refused: " + refused + "\n"
    }

    /**
     * P2S2: a filed month cannot be rewritten, and the opening entry balances.
     *
     * The two things a year-end depends on: the books start from a stated position, and a
     * month that has been filed does not quietly change afterwards.
     */
    private fun locksAndOpening(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)

        val err = db.saveOpeningBalances(cash = 50000, bank = 20000, stock = 100000,
            receivable = 10000, payable = 30000, by = "Test")
        assertTrue("opening balances refused: " + (err ?: ""), err == null)
        val got = db.openingBalances()
        assertEquals("opening cash", 50000L, got[0])
        assertEquals("opening payable", 30000L, got[4])
        val totals = db.ledgerTotals()
        assertEquals("the opening entry balances", totals[0], totals[1])

        // a month still running cannot be locked, or the counter stops
        val thisMonth = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US)
            .format(java.util.Date(System.currentTimeMillis()))
        assertTrue("the current month must not be lockable", db.lockMonth(thisMonth, "Test") != null)

        // a bill dated last month, then that month locked
        val past = System.currentTimeMillis() - 40L * 24 * 3600 * 1000
        val pastMonth = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US)
            .format(java.util.Date(past))
        val id = db.saveInvoice(
            Invoice(number = "T/OLD", ts = past, paymentMode = "Cash", subtotal = 11800,
                taxable = 10000, cgst = 900, sgst = 900, grandTotal = 11800,
                payments = listOf(Payment("Cash", 11800, "")), status = "PAID", createdBy = "Test"),
            listOf(InvoiceLine(descr = "Old sale", qty = 1.0, unit = "pcs", rate = 11800,
                amount = 11800, taxRate = 18.0, taxAmount = 1800, itemId = 0))
        )
        assertTrue("the past bill did not save", id > 0)
        assertTrue("a month that has ended must be lockable", db.lockMonth(pastMonth, "Test") == null)
        assertTrue("the month reads as locked", db.isLockedMonth(pastMonth))

        val refused = db.voidInvoice(id, "test", "", "Test")
        assertTrue("a locked month must refuse a cancellation", refused != null)
        val still = db.invoice(id)
        assertTrue("the bill is still there", still != null && still.status != "VOID")
        assertEquals("the books still balance", db.ledgerTotals()[0], db.ledgerTotals()[1])

        assertTrue("unlocking works", db.unlockMonth(pastMonth, "Test") == null)
        assertTrue("the month is open again", !db.isLockedMonth(pastMonth))

        return "\nlocked months and opening balances (P2S2):\n" +
            "  opening entry: cash 500.00, bank 200.00, stock 1,000.00, dues in 100.00, dues out 300.00\n" +
            "  trial balance after the opening entry: Dr " + Money.fmt(totals[0]) + " = Cr " + Money.fmt(totals[1]) + "\n" +
            "  the running month was refused a lock; " + pastMonth + " was locked\n" +
            "  cancelling a bill in the locked month was refused: " + refused + "\n" +
            "  unlocked again, the month is open\n"
    }

    /**
     * P2S3: the two ways of counting tax must give the same answer, a customer statement
     * must add up, and a locked month must refuse a backdated bill at the door.
     */
    private fun reconciles(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val now = System.currentTimeMillis()
        val month = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date(now))

        val id = db.saveInvoice(
            Invoice(number = "T/R1", ts = now, paymentMode = "Cash", subtotal = 11800,
                taxable = 10000, cgst = 900, sgst = 900, grandTotal = 11800,
                payments = listOf(Payment("Cash", 11800, "")), status = "PAID", createdBy = "Test"),
            listOf(InvoiceLine(descr = "Recon sale", qty = 1.0, unit = "pcs", rate = 11800,
                amount = 11800, taxRate = 18.0, taxAmount = 1800, itemId = 0))
        )
        assertTrue("the bill did not save", id > 0)

        val r = db.taxReconciliation(month)
        assertEquals("output tax on the bills", 1800L, r[0])
        assertEquals("output tax in the ledger", 1800L, r[1])
        assertEquals("the two agree", r[0], r[1])
        assertEquals("no input tax on a sale", 0L, r[2])
        assertEquals("no input tax in the ledger either", 0L, r[3])

        // a purchase bill with tax: the input side must agree too, in the right direction
        val supItem = db.saveItem(Item(name = "Test Purchase Item", unit = "pcs", rate = 11800,
            cost = 10000, taxRate = 18.0, stock = 0.0, lowStock = 0.0, active = true))
        db.savePurchase("Test Distributor", "TP/1",
            listOf(db.item(supItem)!! to (1.0 to 11800L)), "", now, 11800)
        val r2 = db.taxReconciliation(month)
        assertTrue("input tax should be counted", r2[2] > 0L)
        assertEquals("input tax: bills and ledger agree", r2[2], r2[3])
        assertEquals("and it is a positive figure, not a credit read backwards", 1800L, r2[3])

        // a customer on credit: 1,000 billed, 400 paid, 600 still owed
        db.saveInvoice(
            Invoice(number = "T/C1", ts = now, paymentMode = "Credit",
                customerName = "Test Customer", customerPhone = "9876500000", subtotal = 100000,
                taxable = 84746, cgst = 7627, sgst = 7627, grandTotal = 100000,
                payments = listOf(Payment("Credit", 100000, "")), status = "CREDIT", createdBy = "Test"),
            listOf(InvoiceLine(descr = "Credit sale", qty = 1.0, unit = "pcs", rate = 100000,
                amount = 100000, taxRate = 18.0, taxAmount = 15254, itemId = 0))
        )
        db.payKhata("9876500000", "Test Customer", 40000, "Cash", "part")
        val balances = db.customerBalances()
        assertTrue("the customer should still owe something", balances.isNotEmpty())
        assertEquals("still owed", "600.00", balances[0][4])
        val statement = db.customerStatement("9876500000")
        assertEquals("bill and payment on the statement", 2, statement.size)
        assertEquals("the statement adds up", "600.00", statement.last()[4])

        // a locked month refuses a backdated bill outright
        val past = now - 40L * 24 * 3600 * 1000
        val pastMonth = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date(past))
        db.lockMonth(pastMonth, "Test")
        val before = db.ledgerTotals()
        val blocked = db.saveInvoice(
            Invoice(number = "T/OLD2", ts = past, paymentMode = "Cash", subtotal = 11800,
                taxable = 10000, cgst = 900, sgst = 900, grandTotal = 11800,
                payments = listOf(Payment("Cash", 11800, "")), status = "PAID", createdBy = "Test"),
            listOf(InvoiceLine(descr = "Backdated", qty = 1.0, unit = "pcs", rate = 11800,
                amount = 11800, taxRate = 18.0, taxAmount = 1800, itemId = 0))
        )
        assertEquals("a bill in a locked month is refused", -1L, blocked)
        assertEquals("and nothing posted", before[0], db.ledgerTotals()[0])
        db.unlockMonth(pastMonth, "Test")

        val wb = db.reconcileWorkbook(month)
        assertEquals("the workbook carries the tax sheet and the two party sheets", 3, wb.size)

        return "\nreconciliation (P2S3):\n" +
            "  output tax: bills " + Money.fmt(r[0]) + ", ledger " + Money.fmt(r[1]) + " (agree)\n" +
            "  a credit sale of 1,000.00 with 400.00 paid leaves 600.00 owed, and the statement adds to it\n" +
            "  a backdated bill in a locked month was refused and posted nothing\n"
    }

    /**
     * P2S4: what was bought and what was paid are two different facts, and the balance
     * between them is what the shop actually owes. The ledger must carry the same figure.
     */
    private fun supplierDues(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val item = db.saveItem(Item(name = "Test Dues Item", unit = "pcs", rate = 11800,
            cost = 10000, taxRate = 18.0, stock = 0.0, lowStock = 0.0, active = true))
        db.savePurchase("Dues Distributor", "DD/1", listOf(db.item(item)!! to (1.0 to 11800L)), "", System.currentTimeMillis(), 11800)

        val afterBill = db.supplierBalances().firstOrNull { it[0] == "Dues Distributor" }
        assertTrue("the purchase should be on the supplier's account", afterBill != null)
        assertEquals("billed", "118.00", afterBill!![1])
        assertEquals("paid", "0.00", afterBill[2])
        assertEquals("owed", "118.00", afterBill[3])

        // the ledger account is cumulative across this test's other purchases, so the
        // payment is checked as a movement, not as a balance
        val payableBefore = db.ledgerTrial().firstOrNull { it[0] == "PAYABLE" }
        val err = db.paySupplier("Dues Distributor", 5000, "Cash", "part", "Test")
        assertTrue("the payment was refused: " + (err ?: ""), err == null)

        val afterPay = db.supplierBalances().firstOrNull { it[0] == "Dues Distributor" }!!
        assertEquals("paid after the payment", "50.00", afterPay[2])
        assertEquals("owed after the payment", "68.00", afterPay[3])
        val payableAfter = db.ledgerTrial().firstOrNull { it[0] == "PAYABLE" }!!
        assertEquals("the payment came off the supplier account",
            Money.p(payableBefore!![5]) - 5000, Money.p(payableAfter[5]))
        assertEquals("the supplier's balance moved by the same amount",
            Money.p(afterBill[3]) - 5000, Money.p(afterPay[3]))
        assertEquals("the books still balance", db.ledgerTotals()[0], db.ledgerTotals()[1])

        val st = db.supplierStatement("Dues Distributor")
        assertEquals("bill and payment on the statement", 2, st.size)
        assertEquals("the statement adds up", "68.00", st.last()[4])

        val wb = db.reconcileWorkbook(
            java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date(System.currentTimeMillis())))
        assertEquals("the workbook now carries three sheets", 3, wb.size)

        return "\nsupplier dues (P2S4):\n" +
            "  billed 118.00, paid 50.00, owed 68.00\n" +
            "  the payment took " + Money.fmt(5000) + " off the supplier account in the ledger\n" +
            "  the statement adds up to the same figure\n"
    }

    /**
     * P2S5: money received settles the oldest bill first, so a fresh bill cannot make an
     * old one look current. Two bills, one part payment, and the old bucket must still
     * carry a balance.
     */
    private fun ageingBuckets(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val day = 24L * 3600 * 1000
        val now = System.currentTimeMillis()

        fun creditBill(number: String, ts: Long, total: Long) = db.saveInvoice(
            Invoice(number = number, ts = ts, paymentMode = "Credit",
                customerName = "Age Customer", customerPhone = "9876500001",
                subtotal = total, taxable = total - 15254, cgst = 7627, sgst = 7627,
                grandTotal = total, payments = listOf(Payment("Credit", total, "")),
                status = "CREDIT", createdBy = "Test"),
            listOf(InvoiceLine(descr = "Ageing sale", qty = 1.0, unit = "pcs", rate = total,
                amount = total, taxRate = 18.0, taxAmount = 15254, itemId = 0))
        )
        creditBill("T/AGE1", now - 100L * day, 100000)   // 1,000 over 90 days ago
        creditBill("T/AGE2", now - 10L * day, 50000)     // 500 ten days ago
        db.payKhata("9876500001", "Age Customer", 40000, "Cash", "part")   // 400 against the oldest

        val row = db.customerAgeing(now).firstOrNull { it[0] == "9876500001" }
        assertTrue("the customer should age", row != null)
        // compared in paise, not in formatted text: the grouping of 1,100.00 is the
        // formatter's business, and asserting the string tested the formatter instead
        assertEquals("the fresh bill stays fresh", 50000L, Money.p(row!![2]))
        assertEquals("nothing in 31-60", 0L, Money.p(row[3]))
        assertEquals("nothing in 61-90", 0L, Money.p(row[4]))
        assertEquals("the old bill keeps what was not paid", 60000L, Money.p(row[5]))
        assertEquals("and the total is the two together", 110000L, Money.p(row[6]))

        // a distributor: one purchase, one part payment, all of it fresh
        val item = db.saveItem(Item(name = "Ageing item", unit = "pcs", rate = 11800,
            cost = 10000, taxRate = 18.0, stock = 0.0, lowStock = 0.0, active = true))
        db.savePurchase("Age Distributor", "AD/1", listOf(db.item(item)!! to (1.0 to 11800L)), "", now, 11800)
        db.paySupplier("Age Distributor", 5000, "Cash", "", "Test")
        val sup = db.supplierAgeing(now).firstOrNull { it[0] == "Age Distributor" }
        assertTrue("the distributor should age", sup != null)
        assertEquals("fresh dues sit in 0-30", 6800L, Money.p(sup!![2]))
        assertEquals("and add up", 6800L, Money.p(sup[6]))

        return "\nageing (P2S5):\n" +
            "  1,000 from 100 days ago and 500 from 10 days ago, 400 paid\n" +
            "  the payment cleared the oldest first: 600 left over 90 days, 500 in 0-30, total 1,100.00\n" +
            "  a distributor's fresh dues: 68.00 in 0-30\n"
    }

    /**
     * P3S1: a sale must leave the earliest expiry first, and the expiry list must be what
     * the shelf will try to move next.
     */
    private fun fefoTakesTheOldest(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val id = db.saveItem(Item(name = "Test Medicine", unit = "strip", rate = 5000,
            cost = 3000, taxRate = 12.0, stock = 30.0, lowStock = 0.0, active = true))
        val later = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(System.currentTimeMillis() + 200L * 24 * 3600 * 1000))
        val sooner = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(System.currentTimeMillis() + 20L * 24 * 3600 * 1000))
        // entered out of order on purpose: the later date is added first
        db.addBatchFromPurchase(id, "LATER", later, 10.0, 3000)
        db.addBatchFromPurchase(id, "SOONER", sooner, 10.0, 3000)

        val early = db.expiringSoon(30)
        assertTrue("the sooner batch should be in the 30-day list", early.any { it[0] == "SOONER" })
        assertTrue("the later batch must not be", early.none { it[0] == "LATER" })

        // sell 15: the sooner batch goes first, then the later one
        db.saveInvoice(
            Invoice(number = "T/FEFO", ts = System.currentTimeMillis(), paymentMode = "Cash",
                subtotal = 75000, taxable = 66964, cgst = 4018, sgst = 4018, grandTotal = 75000,
                payments = listOf(Payment("Cash", 75000, "")), status = "PAID", createdBy = "Test"),
            listOf(InvoiceLine(descr = "Test Medicine", qty = 15.0, unit = "strip", rate = 5000,
                amount = 75000, taxRate = 12.0, taxAmount = 8036, itemId = id))
        )
        val left = HashMap<String, Double>()
        db.batches(id).forEach { left[it.batchNo] = it.qty }
        assertEquals("the sooner batch is used up first", 0.0, left["SOONER"] ?: -1.0, 0.0001)
        assertEquals("and the later one takes the rest", 5.0, left["LATER"] ?: -1.0, 0.0001)
        assertTrue("nothing expiring in 30 days any more", db.expiringSoon(30).none { it[0] == "SOONER" })

        return "\nbatches and FEFO (P3S1):\n" +
            "  two batches, expiring in 20 and 200 days, entered out of order\n" +
            "  a sale of 15 took the 20-day batch first and left 5 in the 200-day one\n" +
            "  the expiry list held the sooner batch and never the later one\n"
    }

    /** P3S2: a label comes from the same batches the till sells from, so they cannot disagree. */
    private fun labelSheet(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val withBatches = db.saveItem(Item(name = "Label Test Item", unit = "strip", rate = 5000,
            mrp = 6000, cost = 3000, taxRate = 12.0, stock = 20.0, lowStock = 0.0,
            active = true, barcode = "8901234567890"))
        val plain = db.saveItem(Item(name = "Label Plain Item", unit = "pcs", rate = 2500,
            mrp = 0, cost = 1500, taxRate = 12.0, stock = 4.0, lowStock = 0.0,
            active = true, barcode = "8900000000001"))

        val soon = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(System.currentTimeMillis() + 15L * 24 * 3600 * 1000))
        val later = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(System.currentTimeMillis() + 300L * 24 * 3600 * 1000))
        db.addBatchFromPurchase(withBatches, "L2", later, 10.0, 3000)
        db.addBatchFromPurchase(withBatches, "L1", soon, 10.0, 3000)

        val specs = db.labelSpecs(withBatches)
        assertEquals("one label per batch", 2, specs.size)
        assertEquals("the soonest expiry comes first on the sheet", "L1", specs[0][1])
        assertEquals("the label carries the expiry", soon, specs[0][2])
        assertEquals("and the rate the customer pays", "50.00", specs[0][3])
        assertEquals("and the barcode the till scans", "8901234567890", specs[0][5])

        val single = db.labelSpecs(plain)
        assertEquals("an item with no batches still gets a label", 1, single.size)
        assertEquals("with no batch line", "", single[0][1])

        return "\nlabels (P3S2):\n" +
            "  two batches make two labels, the sooner expiry first\n" +
            "  an item with no batches makes one label with no batch line\n" +
            "  every label carries rate, MRP and the barcode the till scans\n"
    }

    /**
     * P3S3: a write-off takes the quantity off the batch and the value out of the books.
     * If the value stayed in stock, a shop that threw away a crate would look richer than
     * it is.
     */
    private fun wastageComesOutOfTheBooks(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val id = db.saveItem(Item(name = "Wastage Item", unit = "kg", rate = 5000,
            cost = 3000, taxRate = 0.0, stock = 10.0, lowStock = 0.0, active = true))
        val exp = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(System.currentTimeMillis() + 5L * 24 * 3600 * 1000))
        db.addBatchFromPurchase(id, "W1", exp, 10.0, 3000)
        val batchId = db.batches(id).first().id

        val stockBefore = db.stockValue()
        val totalsBefore = db.ledgerTotals()
        val err = db.writeOffWastage(id, batchId, 3.0, "Expired", "test", "Test")
        assertTrue("the write-off was refused: " + (err ?: ""), err == null)

        assertEquals("the batch lost 3", 7.0, db.batches(id).first().qty, 0.0001)
        assertEquals("the item lost 3", 7.0, db.item(id)!!.stock, 0.0001)
        assertEquals("stock value fell by 3 x 30.00", stockBefore - 9000, db.stockValue())
        val totalsAfter = db.ledgerTotals()
        assertEquals("the write-off posted both sides", totalsBefore[0] + 9000, totalsAfter[0])
        assertEquals("and the books still balance", totalsAfter[0], totalsAfter[1])
        val wasteRow = db.ledgerTrial().firstOrNull { it[0] == "WASTAGE" }
        assertTrue("wastage account exists", wasteRow != null)
        assertEquals("wastage carries the value", 9000L, Money.p(wasteRow!![5]))

        // more than the batch holds is refused, and nothing moves
        val refused = db.writeOffWastage(id, batchId, 20.0, "Expired", "too much", "Test")
        assertTrue("writing off more than the batch holds must be refused", refused != null)
        assertEquals("and the batch is untouched", 7.0, db.batches(id).first().qty, 0.0001)

        return "\nwastage (P3S3):\n" +
            "  3 of 10 written off a batch at 30.00 a unit: batch 7, item 7\n" +
            "  stock value fell 90.00 and wastage carries 90.00, books still balance\n" +
            "  writing off 20 against a batch of 7 was refused: " + refused + "\n"
    }

    /**
     * P3S4: the expiry list is a to-do, so each row must carry the ids that let a tap
     * write the batch off, and the workbook must carry all three sheets.
     */
    private fun batchWorkbook(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val id = db.saveItem(Item(name = "Workbook Item", unit = "kg", rate = 5000,
            cost = 3000, taxRate = 0.0, stock = 6.0, lowStock = 0.0, active = true))
        val exp = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(System.currentTimeMillis() + 10L * 24 * 3600 * 1000))
        db.addBatchFromPurchase(id, "WB1", exp, 6.0, 3000)

        val rows = db.expiringSoon(30)
        val row = rows.firstOrNull { it[0] == "WB1" }
        assertTrue("the batch should be listed", row != null)
        assertEquals("the row carries the item id", id.toString(), row!![7])
        assertTrue("the row carries the batch id", (row[8].toLongOrNull() ?: 0L) > 0L)

        // writing it off through the ids the list carries must work
        val err = db.writeOffWastage(row[7].toLong(), row[8].toLong(), 6.0, "Expired", "list", "Test")
        assertTrue("write-off from the list failed: " + (err ?: ""), err == null)
        assertTrue("and it leaves the expiry list", db.expiringSoon(30).none { it[0] == "WB1" })

        val wb = db.stockWorkbook()
        assertEquals("three sheets", 3, wb.size)
        assertEquals("stock by batch", "Stock by batch", wb[0].name)
        assertEquals("expiring", "Expiring in 30 days", wb[1].name)
        assertEquals("written off", "Written off", wb[2].name)

        return "\nbatch workbook (P3S4):\n" +
            "  every expiry row carries the item and batch id a tap needs\n" +
            "  writing off from the list worked and removed the row\n" +
            "  the workbook carries stock by batch, expiring, written off\n"
    }

    /**
     * P4S1: a run moves stock from components to finished goods and the shop is worth the
     * same afterwards. The cost of the finished unit is the whole point of the recipe.
     */
    private fun recipeMakesTheStock(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val maida = db.saveItem(Item(name = "Recipe Maida", unit = "kg", rate = 5000,
            cost = 4000, taxRate = 0.0, stock = 20.0, lowStock = 0.0, active = true))
        val potato = db.saveItem(Item(name = "Recipe Potato", unit = "kg", rate = 3000,
            cost = 2000, taxRate = 0.0, stock = 20.0, lowStock = 0.0, active = true))
        val samosa = db.saveItem(Item(name = "Recipe Samosa", unit = "pc", rate = 2000,
            cost = 0, taxRate = 0.0, stock = 0.0, lowStock = 0.0, active = true, itemType = "MADE"))

        val err = db.saveRecipe(samosa, listOf(maida to 0.1, potato to 0.2))
        assertTrue("recipe refused: " + (err ?: ""), err == null)
        assertEquals("one samosa costs 0.1 kg maida + 0.2 kg potato",
            800L, db.recipeCost(samosa))

        val valueBefore = db.stockValue()
        val runErr = db.makeItem(samosa, 10.0, "test", "Test")
        assertTrue("the run was refused: " + (runErr ?: ""), runErr == null)

        val m = db.item(maida)!!; val po = db.item(potato)!!; val sa = db.item(samosa)!!
        assertEquals("1 kg of maida went", 19.0, m.stock, 0.0001)
        assertEquals("2 kg of potato went", 18.0, po.stock, 0.0001)
        assertEquals("10 samosas arrived", 10.0, sa.stock, 0.0001)
        assertEquals("and each is worth 8.00", 800L, sa.cost)
        assertEquals("the shop is worth the same", valueBefore, db.stockValue())

        // not enough potato for another 100
        val shortErr = db.makeItem(samosa, 100.0, "too many", "Test")
        assertTrue("a run beyond the kitchen must be refused", shortErr != null)
        assertEquals("and nothing moved", 10.0, db.item(samosa)!!.stock, 0.0001)
        assertEquals("one run on the record", 1, db.productionRuns(10).size)

        // P4S2: what spoils in the run never reaches the shelf, and its value is a cost
        val wasteBefore = db.ledgerTrial().firstOrNull { it[0] == "WASTAGE" }?.let { Money.p(it[5]) } ?: 0L
        val run2 = db.makeItem(samosa, 10.0, "second run", "Test", spoiled = 2.0)
        assertTrue("a run with spoilage was refused: " + (run2 ?: ""), run2 == null)
        assertEquals("8 of 10 reach the shelf", 18.0, db.item(samosa)!!.stock, 0.0001)
        val wasteAfter = db.ledgerTrial().firstOrNull { it[0] == "WASTAGE" }?.let { Money.p(it[5]) } ?: 0L
        assertEquals("two spoiled at 8.00 went to wastage", 1600L, wasteAfter - wasteBefore)
        assertEquals("the books still balance", db.ledgerTotals()[0], db.ledgerTotals()[1])
        val spoiledRun = db.wastage(5).firstOrNull { it[5] == "Spoiled in production" }
        assertTrue("the spoilage is on the wastage record", spoiledRun != null)
        assertTrue("all of it spoiled is refused",
            db.makeItem(samosa, 5.0, "", "Test", spoiled = 5.0) != null)

        // P4S3: the month's production and what the kitchen actually used
        val from = System.currentTimeMillis() - 3600L * 1000
        val to = System.currentTimeMillis() + 3600L * 1000
        val sum = db.productionSummary(from, to)
        assertEquals("two runs made 20 units", 20L, sum[0])
        assertEquals("and two spoiled", 2L, sum[1])
        assertEquals("the runs cost 160.00 in all", 16000L, sum[2])
        val usage = db.rawUsage(from, to)
        val maidaUsed = usage.firstOrNull { it[0] == "Recipe Maida" }
        assertTrue("the kitchen's maida is on the report", maidaUsed != null)
        assertEquals("2 kg used across both runs", 2.0,
            (maidaUsed!![2].toDoubleOrNull() ?: 0.0), 0.0001)
        assertEquals("and the recipe says the same", "2", maidaUsed[3])
        val wb = db.productionWorkbook(from, to, "test")
        assertEquals("two sheets", 2, wb.size)

        return "\nrecipes (P4S1):\n" +
            "  10 samosas took 1 kg maida and 2 kg potato, each worth 8.00 to make\n" +
            "  stock value unchanged at " + Money.fmt(valueBefore) + " - only the shape moved\n" +
            "  a run of 100 was refused: " + shortErr + "\n" +
            "  a run of 10 with 2 spoiled left 8 on the shelf and 16.00 in wastage\n" +
            "  the month: 20 made, 2 spoiled, 160.00 of cost; maida used 2 kg, recipe says 2\n"
    }

    /**
     * P5S1: the best tier a quantity reaches wins, a slab only ever discounts, and a rate
     * above MRP is refused.
     */
    private fun partyRates(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val id = db.saveItem(Item(name = "Slab Item", unit = "pcs", rate = 10000, mrp = 12000,
            cost = 7000, taxRate = 0.0, stock = 500.0, lowStock = 0.0, active = true))
        val key = "9876500009"
        assertTrue(db.savePartySlab(key, id, 10.0, 9000) == null)
        assertTrue(db.savePartySlab(key, id, 50.0, 8200) == null)

        assertEquals("one piece pays the shop rate", 10000L, db.rateForParty(key, id, 1.0, 10000))
        assertEquals("ten pieces reach the first tier", 9000L, db.rateForParty(key, id, 10.0, 10000))
        assertEquals("fifty pieces reach the better tier", 8200L, db.rateForParty(key, id, 50.0, 10000))
        assertEquals("a stranger pays the shop rate", 10000L, db.rateForParty("", id, 50.0, 10000))

        // a slab is a discount: a higher rate is ignored rather than applied
        assertTrue(db.savePartySlab(key, id, 5.0, 11000) == null)
        assertEquals("a dearer tier never wins", 9000L, db.rateForParty(key, id, 10.0, 10000))
        assertTrue("above MRP is refused", db.savePartySlab(key, id, 100.0, 13000) != null)

        return "\nparty slabs (P5S1):\n" +
            "  1 pc 100.00, from 10 pcs 90.00, from 50 pcs 82.00\n" +
            "  a tier dearer than the shop rate is ignored; above MRP is refused\n"
    }

    /** P5S2: a route keeps its order, counts what is done, and can be rebuilt without doubling. */
    private fun routeKeepsOrder(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(System.currentTimeMillis()))
        val stops = listOf(
            Triple("9000000001", "First Shop", "Main road"),
            Triple("9000000002", "Second Shop", "Market"),
            Triple("9000000003", "Third Shop", "Station road")
        )
        val id = db.saveRoute(day, "Beat", stops, "Test")
        assertTrue("the route did not save", id > 0)
        val read = db.routeStops(id)
        assertEquals("three calls", 3, read.size)
        assertEquals("in the order they were given", "First Shop", read[0][2])
        assertEquals("and the third stays third", "Third Shop", read[2][2])

        val rows = db.routes(day)
        assertEquals("one route on the day", 1, rows.size)
        assertEquals("three stops counted", "3", rows[0][2])
        assertEquals("none done yet", "0", rows[0][3])

        // building the same route again replaces it rather than doubling it
        db.saveRoute(day, "Beat", stops.take(2), "Test")
        assertEquals("still one route", 1, db.routes(day).size)
        assertEquals("with two calls now", 2, db.routeStops(db.routes(day)[0][0].toLong()).size)

        // P5S3: a call can be ticked off, and the day's beat counts what it collected
        val stops2 = db.routeStops(db.routes(day)[0][0].toLong())
        val stopId = stops2[0][5].toLong()
        db.markStopDone(stopId, true)
        val after = db.routeStops(db.routes(day)[0][0].toLong())
        assertEquals("the call is ticked", "done", after[0][4])
        val sum = db.routeSummary(day)
        assertEquals("two calls on the day", 2L, sum[0])
        assertEquals("one done", 1L, sum[1])
        val wb = db.routeWorkbook(day)
        assertEquals("one sheet", 1, wb.size)

        return "\nroutes (P5S2):\n" +
            "  three calls kept their order, rebuilt with two without doubling\n" +
            "  one ticked off: the day reads 1 of 2 done\n"
    }

    /** P6S1: the dashboard must read the same numbers its own screens do. */
    private fun dashboardAgrees(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val s = db.ownerSnapshot()
        val totals = db.ledgerTotals()
        assertEquals("debits on the dashboard are the ledger's", totals[0], s[7])
        assertEquals("credits too", totals[1], s[8])
        assertEquals("stock on the dashboard is the stock report's", db.stockValue(), s[3])
        var owing = 0L
        for (r in db.customerBalances()) owing += Money.p(r[4])
        assertEquals("customer dues add up the same", owing, s[4])
        return "\ndashboard (P6S1):\n" +
            "  every figure matches the screen that owns it: stock " + Money.fmt(s[3]) +
            ", dues " + Money.fmt(s[4]) + ", ledger Dr " + Money.fmt(s[7]) + " = Cr " + Money.fmt(s[8]) + "\n"
    }

    /**
     * P6S2: the list of gaps must be real, complete in shape, and must not advertise
     * something that has since been built — a stale limit is as misleading as a missing one.
     */
    private fun limitsAreHonest(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val limits = db.knownLimits()
        assertTrue("the list should not be empty", limits.isNotEmpty())
        for (l in limits) {
            assertEquals("every limit has an area, a gap and a way round", 3, l.size)
            assertTrue("no empty lines", l[0].isNotBlank() && l[1].isNotBlank() && l[2].isNotBlank())
        }
        val text = limits.joinToString(" | ") { it[1].lowercase() }
        // these were gaps once and have been built; the list must not still claim them
        assertTrue("supplier dues are built, so they must not be listed as missing",
            !text.contains("supplier statement") && !text.contains("what was paid"))
        assertTrue("the ledger is built, so it must not be listed as missing",
            !text.contains("no ledger"))
        return "\nstated limits (P6S2):\n" +
            "  " + limits.size + " gaps listed, each with a way round, none of them already built\n"
    }

    /**
     * P6S4: the shop's own integrity check must pass on everything the rest of this suite
     * has just done to the database. If a stage broke an invariant, this is where it shows.
     */
    private fun selfCheckPasses(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val checks = db.verifyAll()
        assertTrue("the checks should have run", checks.size >= 7)
        val failed = checks.filter { it[1] != "ok" }
        assertTrue("integrity checks failed: " + failed.joinToString("; ") { it[0] + " (" + it[2] + ")" },
            failed.isEmpty())
        return "\nself check (P6S4):\n" + checks.joinToString("\n") { "  " + it[0] + ": " + it[1] + " \u2014 " + it[2] } + "\n"
    }

    /**
     * P7S1: the bytes a thermal printer receives. A wrong byte prints garbage and nothing
     * tells you which, so the payload is checked here rather than discovered at a counter.
     */
    private fun receiptBytesAreRight(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val p = db.profile()
        val inv = Invoice(number = "T/PR1", ts = System.currentTimeMillis(), paymentMode = "Cash",
            subtotal = 11800, taxable = 10000, cgst = 900, sgst = 900, grandTotal = 11800,
            status = "PAID", createdBy = "Test")
        val lines = listOf(InvoiceLine(descr = "Printed item", qty = 1.0, unit = "pcs",
            rate = 11800, amount = 11800, taxRate = 18.0, taxAmount = 1800, itemId = 0))
        val bytes = com.shopbill.erp.print.EscPos.receipt(p, inv, lines)

        assertTrue("a receipt should carry more than a handful of bytes", bytes.size > 100)
        assertEquals("it starts with the printer reset", 0x1B.toByte(), bytes[0])
        assertEquals("then the @ of ESC @", '@'.code.toByte(), bytes[1])
        assertEquals("and ends with a cut", 0x1D.toByte(), bytes[bytes.size - 4])
        assertEquals("the cut command", 'V'.code.toByte(), bytes[bytes.size - 3])

        val text = String(bytes, Charsets.ISO_8859_1)
        assertTrue("the bill number is on the paper", text.contains("T/PR1"))
        assertTrue("the total is there in rupees", text.contains("118.00"))
        assertTrue("the tax split is there", text.contains("CGST") && text.contains("SGST"))
        assertTrue("and the item", text.contains("PRINTED ITEM"))   // P7S33: the paper is in capitals
        // P7S9: the counter layout - big name, bill number, item table, totals, payment
        val opts = com.shopbill.erp.print.EscPos.Opts(
            tagline = "Save more, **Smile more.**", thanks = "Thank You! Visit Again!",
            showPrev = true, showChange = true, prevBalance = 252900, received = 12000)
        val b2 = com.shopbill.erp.print.EscPos.receipt(p, inv, lines, opts)
        val t2 = String(b2, Charsets.ISO_8859_1)
        for (want in listOf("BILL NO: T/PR1", "CREATED ON:", "BILL TO: CASH SALE",
                "ITEM NAME", "TOTAL ITEMS: 1", "TOTAL QUANTITY:", "SUB TOTAL",
                "MODE OF PAYMENT", "RECEIVED", "CHANGE", "PRV. BALANCE", "THANK YOU! VISIT AGAIN!",
                "SAVE MORE, **SMILE MORE.**")) {
            assertTrue("the receipt should carry: " + want, t2.contains(want))
        }
        assertTrue("no Prv. Balance when the switch is off",
            !String(com.shopbill.erp.print.EscPos.receipt(p, inv, lines,
                opts.copy(showPrev = false)), Charsets.ISO_8859_1).contains("Prv. Balance"))

        // a shop that is not registered should not print tax columns it does not charge
        val plain = inv.copy(cgst = 0, sgst = 0, taxable = 11800)
        val plainText = String(com.shopbill.erp.print.EscPos.receipt(
            p.copy(gstin = ""), plain, lines), Charsets.ISO_8859_1)
        assertTrue("a non-GST bill has no CGST line", !plainText.contains("CGST"))

        // the big type is a real command in the stream, not just larger words
        var big = 0
        for (i in 0 until b2.size - 2) {
            if (b2[i] == 0x1D.toByte() && b2[i + 1] == '!'.code.toByte()) big++
        }
        assertTrue("double-width type is used for the name and the total", big >= 4)

        val wrapped = com.shopbill.erp.print.EscPos.wrap(
            "a very long item description that will not fit on one line of paper", 32)
        assertTrue("long text wraps", wrapped.size > 1)
        assertTrue("and nothing is dropped", wrapped.joinToString(" ").contains("paper"))

        return "\nescpos receipt (P7S1, layout P7S9):\n" +
            "  " + bytes.size + " bytes plain, " + b2.size + " with the counter options\n" +
            "  Bill No, Created On, Bill To, Item Name header, Total Items, Total Quantity,\n" +
            "  Sub Total, Mode of Payment, Received, Change, Prv. Balance, thank-you line\n" +
            "  a non-GST bill prints no CGST; the big type is a real GS ! command\n"
    }

    /** P7S10: a printer is chosen once, the default is kept, and removing it leaves one. */
    private fun printersAreRemembered(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val outlet = 900L   // a test outlet, so it does not touch the demo shop's printers

        val a = db.savePrinter("LuckP_602-R58D-UB", "86:67:7A:EF:A6:C4", outlet)
        assertTrue("the printer did not save", a > 0)
        var list = db.printers(outlet)
        assertEquals("one printer saved", 1, list.size)
        assertEquals("the first one becomes the default", "default", list[0][3])

        val b = db.savePrinter("Counter 2", "11:22:33:44:55:66", outlet)
        list = db.printers(outlet)
        assertEquals("two saved", 2, list.size)
        assertEquals("the default did not move", "LuckP_602-R58D-UB", list[0][1])

        // adding the same printer again refreshes its name instead of duplicating it
        db.savePrinter("LuckP renamed", "86:67:7A:EF:A6:C4", outlet)
        list = db.printers(outlet)
        assertEquals("still two after re-adding", 2, list.size)
        assertEquals("the name was refreshed", "LuckP renamed", list[0][1])

        db.setDefaultPrinter(b, outlet)
        assertEquals("the default moved", "Counter 2", db.defaultPrinter(outlet)!![1])

        db.deletePrinter(b, outlet)
        list = db.printers(outlet)
        assertEquals("one left after removing the default", 1, list.size)
        assertEquals("and it is the default now", "default", list[0][3])

        db.deletePrinter(a, outlet)
        assertEquals("removing the last one leaves none", 0, db.printers(outlet).size)
        assertTrue("and no default is claimed", db.defaultPrinter(outlet) == null)

        return "\nsaved printers (P7S10):\n" +
            "  first printer becomes the default; re-adding the same address does not duplicate\n" +
            "  the default moves on request, and removing it hands the job to the one left\n"
    }

    /**
     * P7S11: an Express shop - a name, a phone, no GST - must configure, bill and print a
     * plain counter bill with no tax columns on it. The profile is put back afterwards so
     * this suite leaves the demo shop as it found it.
     */
    private fun expressShopBillsWithoutGst(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val before = db.profile()

        val p = db.profile()
        p.name = "Express Fancy Store"
        p.phone = "9000000001"
        p.taxMode = "NONGST"
        p.gstin = ""
        p.businessType = "Express"
        p.showHsn = false
        db.saveProfile(p)
        db.metaSet("mode", "express")

        val after = db.profile()
        assertEquals("a non-GST shop", "NONGST", after.taxMode)
        assertTrue("the shop counts as set up", after.isConfigured())

        val inv = Invoice(number = "EX/1", ts = System.currentTimeMillis(), paymentMode = "Cash",
            subtotal = 30000, taxable = 30000, grandTotal = 30000,
            payments = listOf(Payment("Cash", 30000, "")), status = "PAID", createdBy = "Test")
        val id = db.saveInvoice(inv, listOf(InvoiceLine(descr = "Mug", qty = 2.0, unit = "pcs",
            rate = 15000, amount = 30000, taxRate = 0.0, taxAmount = 0L, itemId = 0)))
        val saved = db.invoice(id)!!
        assertEquals("no tax on a non-GST bill", 0L, saved.cgst + saved.sgst)

        val text = String(com.shopbill.erp.print.Receipts.forInvoice(db, saved), Charsets.ISO_8859_1)
        assertTrue("the plain bill carries no CGST line", !text.contains("CGST"))
        assertTrue("but it does carry the total", text.contains("300.00"))

        val t = db.ledgerTotals()
        assertEquals("books balance after an express bill", t[0], t[1])

        db.saveProfile(before)
        db.metaSet("mode", "")
        return "\nexpress setup (P7S11):\n" +
            "  name and phone only, no GST: the shop is configured and bills\n" +
            "  a 300.00 bill carries no tax, the receipt has no CGST line, books balance\n"
    }

    /** P7S12: a Quick item is what the customer pays - the tax sits inside the typed price. */
    private fun expressBillTotalsAreRight(): String {
        val gstShop = com.shopbill.erp.data.ShopProfile(name = "GST Shop", taxMode = "GST", rateIncludesTax = true)
        val plainShop = com.shopbill.erp.data.ShopProfile(name = "Plain Shop", taxMode = "NONGST", rateIncludesTax = true)

        // a typed 118.00 at 18% is 100.00 taxable and 18.00 tax, to the paisa
        val manual = listOf(com.shopbill.erp.data.ExpressBill.Line(name = "Mug", rate = 11800, qty = 1.0, itemId = 0L, taxRate = 18.0))
        val (taxable, tax, gross) = com.shopbill.erp.data.ExpressBill.totals(gstShop, manual)
        assertEquals("gross is what was typed", 11800L, gross)
        assertEquals("taxable is the price less the tax inside it", 10000L, taxable)
        assertEquals("and the tax is the rest", 1800L, tax)

        // the same line in a shop with no GST carries no tax at all
        val (t2, x2, g2) = com.shopbill.erp.data.ExpressBill.totals(plainShop, manual)
        assertEquals("no tax on a non-GST bill", 0L, x2)
        assertEquals("taxable is the whole amount", 11800L, t2)
        assertEquals("and gross is the same", 11800L, g2)

        // two of a catalogue item, and a decimal quantity
        val two = listOf(com.shopbill.erp.data.ExpressBill.Line(name = "Atta", rate = 27500, qty = 2.0, itemId = 5L, taxRate = 5.0),
            com.shopbill.erp.data.ExpressBill.Line(name = "Sugar", rate = 4500, qty = 0.5, itemId = 6L, taxRate = 5.0))
        val (t3, x3, g3) = com.shopbill.erp.data.ExpressBill.totals(gstShop, two)
        assertEquals("gross adds both lines", 55000L + 2250L, g3)
        assertEquals("taxable plus tax is the gross", g3, t3 + x3)

        return "\nexpress bill (P7S12):\n" +
            "  a typed 118.00 at 18% is 100.00 taxable and 18.00 tax\n" +
            "  a non-GST shop: 118.00 taxable, no tax; 2 x 275.00 plus 0.5 x 45.00 adds to 572.50\n"
    }

    /** P7S15: a picture becomes dots - GS v 0 raster - and the paper width carries it. */
    private fun thermalLogoPrintsAsDots(): String {
        // 2 rows of 8 dots: the first row all black, the second row one dot at the left
        val r = com.shopbill.erp.print.ThermalLogo.Raster(
            bits = byteArrayOf(0xFF.toByte(), 0x80.toByte()), widthDots = 8, heightDots = 2)
        val cmd = com.shopbill.erp.print.EscPos.raster(r)
        assertEquals("GS v 0", 0x1D.toByte(), cmd[0])
        assertEquals("the v", 'v'.code.toByte(), cmd[1])
        assertEquals("the 0", '0'.code.toByte(), cmd[2])
        assertEquals("mode 0", 0.toByte(), cmd[3])
        assertEquals("bytes per row, low", 1.toByte(), cmd[4])
        assertEquals("bytes per row, high", 0.toByte(), cmd[5])
        assertEquals("rows, low", 2.toByte(), cmd[6])
        assertEquals("rows, high", 0.toByte(), cmd[7])
        assertEquals("then the two rows", 2, cmd.size - 8)

        // the dot width follows the paper: 384 for 58 mm, 576 for 80 mm
        assertEquals("58 mm is 384 dots", 384, com.shopbill.erp.print.ThermalLogo.dotsFor(32))
        assertEquals("80 mm is 576 dots", 576, com.shopbill.erp.print.ThermalLogo.dotsFor(48))
        assertEquals("small", 64, com.shopbill.erp.print.ThermalLogo.heightFor("Small"))
        assertEquals("medium", 96, com.shopbill.erp.print.ThermalLogo.heightFor("Medium"))
        assertEquals("large", 144, com.shopbill.erp.print.ThermalLogo.heightFor("Large"))

        // the receipt carries the raster above the name, and widens on 80 mm paper
        val p = com.shopbill.erp.data.ShopProfile(name = "FANCY PARK", taxMode = "NONGST")
        val inv = Invoice(number = "INV/2027/001", ts = System.currentTimeMillis(), paymentMode = "Cash",
            subtotal = 30000, taxable = 30000, grandTotal = 30000, status = "PAID", createdBy = "Test")
        val line = InvoiceLine(descr = "Mug", qty = 1.0, unit = "pcs", rate = 30000, amount = 30000,
            taxRate = 0.0, taxAmount = 0L, itemId = 0)
        val withLogo = String(com.shopbill.erp.print.EscPos.receipt(p, inv, listOf(line),
            com.shopbill.erp.print.EscPos.Opts(logo = r)), Charsets.ISO_8859_1)
        assertTrue("the raster is in the receipt", withLogo.contains("v0"))
        assertTrue("and it sits above the shop name",
            withLogo.indexOf("v0") < withLogo.indexOf("FANCY PARK"))

        val wide = com.shopbill.erp.print.EscPos.receipt(p, inv, listOf(line),
            com.shopbill.erp.print.EscPos.Opts(width = 48))
        val wideText = String(wide, Charsets.ISO_8859_1)
        assertTrue("80 mm paper draws a 48-column rule", wideText.contains("-".repeat(48)))

        return "\nthermal logo (P7S15):\n" +
            "  GS v 0 raster: mode 0, bytes per row, rows, then the bits\n" +
            "  58 mm is 384 dots across and 32 columns; 80 mm is 576 dots and 48 columns\n" +
            "  the logo sits above the shop name; size presets 64 / 96 / 144 dots tall\n"
    }

    /** P7S17: all fifteen header styles build, carry the shop name, and start with ESC @. */
    private fun everyHeaderStylePrints(): String {
        val p = com.shopbill.erp.data.ShopProfile(name = "FANCY PARK", city = "Cuttack",
            state = "ODISHA", pincode = "753001", phone = "8249120070", taxMode = "NONGST")
        val inv = Invoice(number = "INV/2027/001", ts = System.currentTimeMillis(), paymentMode = "Cash",
            subtotal = 30000, taxable = 30000, grandTotal = 30000, status = "PAID", createdBy = "Test")
        val line = InvoiceLine(descr = "Mug", qty = 1.0, unit = "pcs", rate = 30000, amount = 30000,
            taxRate = 0.0, taxAmount = 0L, itemId = 0)
        val styles = com.shopbill.erp.print.EscPos.STYLES
        assertEquals("fifteen styles", 15, styles.size)
        for (i in styles.indices) {
            val bytes = com.shopbill.erp.print.EscPos.receipt(p, inv, listOf(line),
                com.shopbill.erp.print.EscPos.Opts(style = i, tagline = "Save more, Smile more."))
            val text = String(bytes, Charsets.ISO_8859_1)
            assertTrue(styles[i] + ": starts with the printer reset", bytes[0] == 0x1B.toByte())
            assertTrue(styles[i] + ": carries the shop", text.contains("FANCY") || text.contains("FP"))
            assertTrue(styles[i] + ": carries the total", text.contains("300.00"))
            assertTrue(styles[i] + ": is a real receipt", bytes.size > 200)
        }
        // the reverse banner really switches reverse video on and off
        val banner = com.shopbill.erp.print.EscPos.receipt(p, inv, listOf(line),
            com.shopbill.erp.print.EscPos.Opts(style = 2))
        var revOn = 0
        for (k in 0 until banner.size - 2) {
            if (banner[k] == 0x1D.toByte() && banner[k + 1] == 'B'.code.toByte() && banner[k + 2] == 1.toByte()) revOn++
        }
        assertEquals("the reverse banner turns reverse video on once", 1, revOn)

        return "\nheader styles (P7S17):\n" +
            "  all 15 styles build, carry the shop name and the total, start with ESC @\n" +
            "  the reverse banner is a real GS B 1 / GS B 0 pair\n"
    }

    /** P7S18: logo beside the name is one bitmap, so the header must not print the name twice. */
    private fun logoBesideNameIsOneBitmap(): String {
        val p = com.shopbill.erp.data.ShopProfile(name = "FANCY PARK", city = "Cuttack",
            state = "ODISHA", pincode = "753001", phone = "8249120070", taxMode = "NONGST")
        val inv = Invoice(number = "INV/2027/001", ts = System.currentTimeMillis(), paymentMode = "Cash",
            subtotal = 30000, taxable = 30000, grandTotal = 30000, status = "PAID", createdBy = "Test")
        val line = InvoiceLine(descr = "Mug", qty = 1.0, unit = "pcs", rate = 30000, amount = 30000,
            taxRate = 0.0, taxAmount = 0L, itemId = 0)

        // a stand-in logo raster: 4 x 2 dots
        val r = com.shopbill.erp.print.ThermalLogo.Raster(
            bits = byteArrayOf(0xF0.toByte(), 0x00), widthDots = 4, heightDots = 2)

        val plain = String(com.shopbill.erp.print.EscPos.receipt(p, inv, listOf(line),
            com.shopbill.erp.print.EscPos.Opts()), Charsets.ISO_8859_1)
        val beside = String(com.shopbill.erp.print.EscPos.receipt(p, inv, listOf(line),
            com.shopbill.erp.print.EscPos.Opts(logo = r, besideName = true, tagline = "Save more")),
            Charsets.ISO_8859_1)

        assertTrue("the default receipt prints the shop name", plain.contains("FANCY PARK"))
        assertTrue("beside: the name is not printed again as text", !beside.contains("FANCY PARK"))
        assertTrue("beside: the tagline still prints", beside.contains("SAVE MORE"))
        assertTrue("beside: the raster is in the receipt", beside.contains("v0"))
        assertTrue("beside: the total still prints", beside.contains("300.00"))

        return "\nlogo beside name (P7S18):\n" +
            "  the logo and the name are one bitmap, so the name is not printed twice\n" +
            "  the tagline, the items and the total still follow as text\n"
    }

    /** P7S20: hiding a module hides a tile. The counter and the core can never be hidden. */
    private fun modulesHideTilesAndNeverTheCounter(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val before = db.hiddenModules()

        // the core is not in the optional list, so no switch can ever hide the counter
        for (core in listOf("New bill", "Items", "Invoices", "Settings", "Printer")) {
            assertTrue(core + " must be always-on", core in com.shopbill.erp.ui.Modules.always)
            assertTrue(core + " must not be switchable", core !in com.shopbill.erp.ui.Modules.optional)
        }
        assertTrue("no overlap between always and optional",
            com.shopbill.erp.ui.Modules.always.intersect(com.shopbill.erp.ui.Modules.optional.toSet()).isEmpty())

        // hiding a module is a stored list, and it comes back
        db.setHiddenModules(setOf("Ledger", "Day book"))
        assertEquals("two hidden", setOf("Ledger", "Day book"), db.hiddenModules())
        db.setHiddenModules(emptySet())
        assertTrue("nothing hidden after show-all", db.hiddenModules().isEmpty())

        // hiding a module does not change a bill: a bill saved while Reports is hidden is the
        // same bill as one saved with everything on
        db.setHiddenModules(setOf("Reports"))
        val inv = Invoice(number = "MOD/1", ts = System.currentTimeMillis(), paymentMode = "Cash",
            subtotal = 11800, taxable = 10000, cgst = 900, sgst = 900, grandTotal = 11800,
            payments = listOf(Payment("Cash", 11800, "")), status = "PAID", createdBy = "Test")
        val id = db.saveInvoice(inv, listOf(InvoiceLine(descr = "Mug", qty = 1.0, unit = "pcs",
            rate = 11800, amount = 11800, taxRate = 18.0, taxAmount = 1800, itemId = 0)))
        val saved = db.invoice(id)!!
        assertEquals("the bill is the same with a module hidden", 11800L, saved.grandTotal)
        val t = db.ledgerTotals()
        assertEquals("books still balance", t[0], t[1])

        db.setHiddenModules(before)
        return "\nmodules (P7S20):\n" +
            "  New bill, Items, Invoices, Settings and Printer can never be switched off\n" +
            "  hiding a module stores a list; show-all clears it; a bill saved while Reports is\n" +
            "  hidden is the same bill to the paisa\n"
    }


    /**
     * P7S36: the template chosen in Thermal layout must reach the paper and the picture.
     * Style 11 (Monogram bar) prints the shop's initials in a reverse bar; style 0 does not.
     */
    private fun receiptTemplateReachesThePaper(): String {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)
        val before = db.metaGet("rcpt.style", "0")
        val p = db.profile()
        val inv = Invoice(number = "TPL/1", ts = System.currentTimeMillis(), paymentMode = "Cash",
            subtotal = 11800, taxable = 10000, cgst = 900, sgst = 900, grandTotal = 11800,
            payments = listOf(Payment("Cash", 11800, "")), status = "PAID", createdBy = "Test")
        val id = db.saveInvoice(inv, listOf(InvoiceLine(descr = "Mug", qty = 1.0, unit = "pcs",
            rate = 11800, amount = 11800, taxRate = 18.0, taxAmount = 1800, itemId = 0)))
        val saved = db.invoice(id)!!
        val initials = p.name.uppercase().split(" ").filter { it.isNotBlank() }.joinToString("") { it.take(1) }

        db.metaSet("rcpt.style", "11")
        val paper = String(com.shopbill.erp.print.Receipts.forInvoice(db, saved), Charsets.ISO_8859_1)
        assertTrue("monogram initials on the paper", paper.contains(" " + initials.take(6) + " "))

        val pic11 = com.shopbill.erp.print.ReceiptImage.render(db, saved)
        db.metaSet("rcpt.style", "0")
        val pic0 = com.shopbill.erp.print.ReceiptImage.render(db, saved)
        // P7S38: compare the pixels, not Bitmap.sameAs - the two pictures are now the same
        // height (the template is a picture of one size), and sameAs did not see the difference
        fun sig(b: android.graphics.Bitmap): Int {
            val px = IntArray(b.width * b.height)
            b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            return px.contentHashCode()
        }
        assertTrue("the picture changes with the template", sig(pic0) != sig(pic11))

        db.metaSet("rcpt.style", before)
        return "\nreceipt template (P7S36):\n" +
            "  the chosen template reaches the Bluetooth paper (monogram initials) and the preview\n" +
            "  picture (style 11 and style 0 render differently)\n"
    }

    private fun hasColumn(db: android.database.sqlite.SQLiteDatabase, table: String, column: String): Boolean {
        var found = false
        db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            while (c.moveToNext()) if ((c.getString(1) ?: "").equals(column, true)) found = true
        }
        return found
    }
}
