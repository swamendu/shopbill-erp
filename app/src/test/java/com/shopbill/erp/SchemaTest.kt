package com.shopbill.erp

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.shopbill.erp.data.Batch
import com.shopbill.erp.data.Db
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
class SchemaTest {

    @Test
    fun newTablesRoundTrip() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val db = Db.get(ctx)

        val packId = db.addPack(Pack(itemId = 7, name = "Bag 50 kg", unit = "bag", factor = 50.0, rate = 215000L))
        val variantId = db.addVariant(Variant(itemId = 9, size = "L", colour = "Navy", barcode = "CS114-L-NV", rate = 79900L))
        val batchId = db.addBatch(Batch(outletId = 1, itemId = 12, batchNo = "B2411", expiry = "2027-08-31", qty = 24.0, cost = 4500L))

        assertTrue("pack insert returned no row id", packId > 0)
        assertTrue("variant insert returned no row id", variantId > 0)
        assertTrue("batch insert returned no row id", batchId > 0)

        val packs = db.packs(7)
        assertEquals(1, packs.size)
        assertEquals("Bag 50 kg", packs[0].name)
        assertEquals(50.0, packs[0].factor, 0.0001)

        val variants = db.variants(9)
        assertEquals(1, variants.size)
        assertEquals("Navy", variants[0].colour)
        assertEquals("CS114-L-NV", variants[0].barcode)

        val batches = db.batches(12)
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

        out.appendText(paiseMigration())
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

    private fun hasColumn(db: android.database.sqlite.SQLiteDatabase, table: String, column: String): Boolean {
        var found = false
        db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            while (c.moveToNext()) if ((c.getString(1) ?: "").equals(column, true)) found = true
        }
        return found
    }
}
