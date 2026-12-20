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

        val packId = db.addPack(Pack(itemId = 7, name = "Bag 50 kg", unit = "bag", factor = 50.0, rate = 2150.0))
        val variantId = db.addVariant(Variant(itemId = 9, size = "L", colour = "Navy", barcode = "CS114-L-NV", rate = 799.0))
        val batchId = db.addBatch(Batch(outletId = 1, itemId = 12, batchNo = "B2411", expiry = "2027-08-31", qty = 24.0, cost = 45.0))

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
    }
}
