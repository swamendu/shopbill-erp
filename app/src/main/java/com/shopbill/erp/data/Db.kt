package com.shopbill.erp.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.shopbill.erp.util.Money
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "shopbill.db", null, DB_VERSION) {

    private var DB_SEQ = 1

    companion object {
        /** P1S20: every money column is whole paise, so the schema changed shape. */
        const val DB_VERSION = 32

        /**
         * Every column that holds money, by table. From P1S20 on each one is an
         * INTEGER count of paise; before that each was a REAL count of rupees.
         * This list is the whole truth about what the migration converts and what
         * the checksum adds up, so it is the one thing to keep complete.
         */
        val MONEY_COLUMNS: Map<String, List<String>> = linkedMapOf(
            "items" to listOf("rate", "mrp", "cost", "mop", "landing"),
            "invoices" to listOf("subtotal", "discount", "taxable", "cgst", "sgst", "igst",
                "roundOff", "grandTotal", "downPayment", "financeAmount", "emiAmount",
                "brandDiscount", "dealerDiscount"),
            "invoice_items" to listOf("rate", "amount", "taxAmount"),
            "payments" to listOf("amount"),
            "purchases" to listOf("total", "taxable", "cgst", "sgst", "igst", "invoiceTotal"),
            "purchase_items" to listOf("cost", "amount"),
            "challans" to listOf("declaredValue"),
            "challan_items" to listOf("value"),
            "incentives" to listOf("perUnit"),
            "claims" to listOf("amount"),
            "credit_notes" to listOf("amount"),
            "schemes" to listOf("cashBrand", "cashDealer", "finBrand", "finDealer"),
            "khata_payments" to listOf("amount"),
            "outlet_price" to listOf("rate"),
            "item_packs" to listOf("rate", "mrp"),
            "item_variants" to listOf("rate", "mrp"),
            "item_batches" to listOf("cost")
        )

        /**
         * P1S21: the accounts every posting lands on. Code is the key; kind decides
         * which side of the trial balance the account sits on when it is read.
         */
        val LEDGER_ACCOUNTS: List<Triple<String, String, String>> = listOf(
            Triple("CASH", "Cash in drawer", "ASSET"),
            Triple("UPI", "UPI and bank", "ASSET"),
            Triple("CARD", "Card settlement", "ASSET"),
            Triple("RECEIVABLE", "Customer credit (khata)", "ASSET"),
            Triple("FINANCE", "Finance receivable", "ASSET"),
            Triple("GST_IN", "GST credit on purchases", "ASSET"),
            Triple("STOCK", "Stock at cost", "ASSET"),
            Triple("PAYABLE", "Supplier dues", "LIABILITY"),
            Triple("GST_OUT", "GST payable on sales", "LIABILITY"),
            Triple("SALES", "Sales", "INCOME"),
            Triple("PURCHASE", "Purchases", "EXPENSE"),
            Triple("DISCOUNT", "Discount given", "EXPENSE"),
            Triple("CASH_VAR", "Cash over or short", "EXPENSE"),
            Triple("ROUNDOFF", "Round off", "INCOME"),
            Triple("WASTAGE", "Wastage written off", "EXPENSE"),
            Triple("OPENING", "Opening balances", "EQUITY")
        )

        /** Every money column name, for reading an older rupee-denominated file. */
        val MONEY_NAMES: Set<String> = MONEY_COLUMNS.values.flatten().toSet()

        /** Set by the migration: what it converted and whether the checksum held. */
        @Volatile var lastMoneyMigration: String = ""

        /** Set when the ledger is first opened on an existing shop. */
        @Volatile var lastLedgerBackfill: String = ""

        var lastSeedError: String = ""
        /** called by the demo seeder so a loading screen can say what it is doing */
        var seedStep: ((String) -> Unit)? = null
        @Volatile private var inst: Db? = null
        fun get(ctx: Context): Db {
            if (inst == null) synchronized(Db::class.java) {
                if (inst == null) inst = Db(ctx)
            }
            return inst!!
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE shop(id INTEGER PRIMARY KEY CHECK(id=1), name TEXT, addr1 TEXT, addr2 TEXT,
            city TEXT, state TEXT, pincode TEXT, phone TEXT, email TEXT, gstin TEXT, logoPath TEXT,
            businessType TEXT, taxMode TEXT, jurisdiction TEXT, declaration TEXT, footerNote TEXT,
            invoicePrefix TEXT, invoiceTemplate TEXT, nextNumber INTEGER, noteDefault TEXT, termsDefault TEXT,
            stateCode TEXT, rateIncludesTax INTEGER, showLogo INTEGER, showHsn INTEGER, upiId TEXT,
            preventScreenshots INTEGER, enabledUnits TEXT, deviceRole TEXT, deviceName TEXT,
            deviceId TEXT, syncPin TEXT, demoMode INTEGER, theme TEXT, night INTEGER, useFinance INTEGER, useKycPhoto INTEGER, gstRegime TEXT)""")
        db.execSQL("""CREATE TABLE users(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, role TEXT,
            pinHash TEXT, salt TEXT, active INTEGER)""")
        db.execSQL("CREATE TABLE categories(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT)")
        db.execSQL("""CREATE TABLE items(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, brand TEXT, variant TEXT,
            categoryId INTEGER, hsn TEXT, barcode TEXT, unit TEXT, rate INTEGER, mrp INTEGER, cost INTEGER, taxRate REAL,
            stock REAL, lowStock REAL, trackSerial INTEGER, active INTEGER, favourite INTEGER, defective REAL,
            itemType TEXT, mop INTEGER, landing INTEGER)""")
        db.execSQL("CREATE TABLE serials(id INTEGER PRIMARY KEY AUTOINCREMENT, itemId INTEGER, serial TEXT, status TEXT, invoiceId INTEGER)")
        db.execSQL("""CREATE TABLE invoices(id INTEGER PRIMARY KEY AUTOINCREMENT, number TEXT, ts INTEGER,
            customerName TEXT, customerPhone TEXT, customerGstin TEXT, paymentMode TEXT, subtotal INTEGER,
            discount INTEGER, taxable INTEGER, cgst INTEGER, sgst INTEGER, igst INTEGER, roundOff INTEGER, grandTotal INTEGER,
            notes TEXT, createdBy TEXT, status TEXT, uuid TEXT, deviceId TEXT,
            customerId INTEGER, customerAddress TEXT, customerPhoto TEXT, upiRef TEXT,
            financeCompany TEXT, financeRef TEXT, downPayment INTEGER, downPaymentMode TEXT,
            financeAmount INTEGER, emiAmount INTEGER, emiMonths INTEGER, emiStart INTEGER,
            voidReason TEXT, voidNote TEXT, voidAt INTEGER, voidBy TEXT, saleHead TEXT, gstRegime TEXT,
            schemeName TEXT, brandDiscount INTEGER, dealerDiscount INTEGER, schemeCompany TEXT, upgradeCode TEXT,
            outletId INTEGER, incomplete INTEGER, completedBy TEXT)""")
        db.execSQL("""CREATE TABLE invoice_items(id INTEGER PRIMARY KEY AUTOINCREMENT, invoiceId INTEGER,
            itemId INTEGER, descr TEXT, hsn TEXT, qty REAL, unit TEXT, rate INTEGER, amount INTEGER, taxRate REAL,
            taxAmount INTEGER, serial TEXT, overriddenBy TEXT)""")
        db.execSQL("CREATE TABLE IF NOT EXISTS outlet_loans(id INTEGER PRIMARY KEY AUTOINCREMENT, userId INTEGER, userName TEXT, fromOutletId INTEGER, fromOutletName TEXT, toOutletId INTEGER, toOutletName TEXT, grantedBy TEXT, grantedAt INTEGER, validUntil INTEGER, revokedAt INTEGER)")
        db.execSQL("CREATE TABLE stock_checks(id INTEGER PRIMARY KEY AUTOINCREMENT, outletId INTEGER, ts INTEGER, byUser TEXT, note TEXT, brand TEXT, complete INTEGER, baseline INTEGER, approvedBy TEXT, shortQty INTEGER)")
        db.execSQL("CREATE TABLE draft(id INTEGER PRIMARY KEY, json TEXT, updatedAt INTEGER)")
        db.execSQL("CREATE TABLE pool(outletId INTEGER, itemId INTEGER, qty REAL, updatedAt INTEGER, PRIMARY KEY(outletId,itemId))")
        db.execSQL("CREATE TABLE transfers(id INTEGER PRIMARY KEY AUTOINCREMENT, seq INTEGER, fromOutletId INTEGER, toOutletId INTEGER, itemId INTEGER, itemName TEXT, qty REAL, serial TEXT, carriedBy TEXT, note TEXT, code TEXT, bucket INTEGER, ts INTEGER, status TEXT, issuedBy TEXT, acceptedBy TEXT)")
        db.execSQL("CREATE TABLE group_keys(gstinId INTEGER PRIMARY KEY, blob TEXT, createdAt INTEGER)")
        db.execSQL("CREATE TABLE outlet_stock(id INTEGER PRIMARY KEY AUTOINCREMENT, outletId INTEGER, itemId INTEGER, qty REAL)")
        db.execSQL("CREATE TABLE outlet_price(id INTEGER PRIMARY KEY AUTOINCREMENT, outletId INTEGER, itemId INTEGER, rate INTEGER)")
        db.execSQL("CREATE TABLE gstins(id INTEGER PRIMARY KEY AUTOINCREMENT, label TEXT, number TEXT, state TEXT, address TEXT, active INTEGER)")
        db.execSQL("CREATE TABLE outlets(id INTEGER PRIMARY KEY AUTOINCREMENT, gstinId INTEGER, name TEXT, code TEXT, dmsCode TEXT, dmsParent TEXT, brand TEXT, address TEXT, active INTEGER)")
        db.execSQL("CREATE TABLE challans(id INTEGER PRIMARY KEY AUTOINCREMENT, number TEXT, ts INTEGER, consigneeName TEXT, consigneeGstin TEXT, consigneeAddress TEXT, reason TEXT, transporter TEXT, vehicle TEXT, ewayBill TEXT, declaredValue INTEGER, notes TEXT, status TEXT, createdBy TEXT)")
        db.execSQL("CREATE TABLE challan_items(id INTEGER PRIMARY KEY AUTOINCREMENT, challanId INTEGER, itemId INTEGER, descr TEXT, hsn TEXT, qty REAL, unit TEXT, serial TEXT, value INTEGER)")
        db.execSQL("CREATE TABLE incentives(id INTEGER PRIMARY KEY AUTOINCREMENT, company TEXT, itemId INTEGER, modelName TEXT, name TEXT, startTs INTEGER, endTs INTEGER, perUnit INTEGER, slabFrom INTEGER, slabTo INTEGER, notes TEXT)")
        db.execSQL("CREATE TABLE claims(id INTEGER PRIMARY KEY AUTOINCREMENT, invoiceId INTEGER, company TEXT, modelName TEXT, ts INTEGER, amount INTEGER, code TEXT, status TEXT, noteId INTEGER)")
        db.execSQL("CREATE TABLE credit_notes(id INTEGER PRIMARY KEY AUTOINCREMENT, company TEXT, noteNo TEXT, ts INTEGER, amount INTEGER, note TEXT)")
        db.execSQL("CREATE TABLE schemes(id INTEGER PRIMARY KEY AUTOINCREMENT, company TEXT, itemId INTEGER, modelName TEXT, name TEXT, startTs INTEGER, endTs INTEGER, cashBrand INTEGER, cashDealer INTEGER, finBrand INTEGER, finDealer INTEGER, notes TEXT)")
        db.execSQL("CREATE TABLE khata_payments(id INTEGER PRIMARY KEY AUTOINCREMENT, customerKey TEXT, customerName TEXT, ts INTEGER, amount INTEGER, mode TEXT, note TEXT, byUser TEXT)")
        db.execSQL("CREATE TABLE audit(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, user TEXT, action TEXT, detail TEXT)")
        db.execSQL("CREATE TABLE suppliers(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, gstin TEXT, phone TEXT, address TEXT)")
        db.execSQL("CREATE TABLE purchases(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, supplier TEXT, billNo TEXT, total INTEGER, createdBy TEXT, supplierGstin TEXT, invoiceDate INTEGER, taxable INTEGER, cgst INTEGER, sgst INTEGER, igst INTEGER, itc INTEGER)")
        db.execSQL("CREATE TABLE purchase_items(id INTEGER PRIMARY KEY AUTOINCREMENT, purchaseId INTEGER, itemId INTEGER, qty REAL, cost INTEGER, amount INTEGER)")
        db.execSQL("CREATE TABLE stock_moves(id INTEGER PRIMARY KEY AUTOINCREMENT, itemId INTEGER, ts INTEGER, qty REAL, type TEXT, ref TEXT, note TEXT)")
        db.execSQL("""CREATE TABLE customers(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, phone TEXT,
            address TEXT, gstin TEXT, photoPath TEXT, createdAt INTEGER)""")
        db.execSQL("""CREATE TABLE returns(id INTEGER PRIMARY KEY AUTOINCREMENT, invoiceId INTEGER,
            invoiceNumber TEXT, itemId INTEGER, descr TEXT, serial TEXT, qty REAL, reason TEXT,
            brand TEXT, claimStatus TEXT, note TEXT, ts INTEGER, createdBy TEXT)""")
        db.execSQL("""CREATE TABLE payments(id INTEGER PRIMARY KEY AUTOINCREMENT, invoiceId INTEGER,
            mode TEXT, amount INTEGER, ref TEXT)""")
        ensureIndexes(db)
    }

    /** Idempotent, so a table rebuilt by the P1S20 migration gets its indexes back. */
    private fun ensureIndexes(db: SQLiteDatabase) {
        val sql = listOf(
            "CREATE INDEX IF NOT EXISTS idx_pay_inv ON payments(invoiceId)",
            "CREATE INDEX IF NOT EXISTS idx_cust_phone ON customers(phone)",
            "CREATE INDEX IF NOT EXISTS idx_items_barcode ON items(barcode)",
            "CREATE INDEX IF NOT EXISTS idx_inv_ts ON invoices(ts)",
            "CREATE INDEX IF NOT EXISTS idx_ii_inv ON invoice_items(invoiceId)",
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_inv_uuid ON invoices(uuid)"
        )
        // a table this database does not carry yet must not stop the rest
        for (q in sql) try { db.execSQL(q) } catch (e: Exception) { }
    }

    private fun ensureColumn(db: SQLiteDatabase, table: String, column: String, type: String) {
        var exists = false
        try {
            db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                while (c.moveToNext()) if ((c.getString(1) ?: "").equals(column, true)) exists = true
            }
        } catch (e: Exception) { return }
        if (!exists) try { db.execSQL("ALTER TABLE $table ADD COLUMN $column $type") } catch (e: Exception) { }
    }

    /** Repairs a database that missed a column somewhere along the way. */
    private fun repairSchema(db: SQLiteDatabase) {
        for (c in listOf("favourite INTEGER", "defective REAL", "itemType TEXT", "mop INTEGER", "landing INTEGER"))
            ensureColumn(db, "items", c.substringBefore(' '), c.substringAfter(' '))
        for (c in listOf("customerAddress TEXT", "customerPhoto TEXT", "upiRef TEXT", "financeCompany TEXT",
                         "financeRef TEXT", "downPayment INTEGER", "downPaymentMode TEXT", "financeAmount INTEGER",
                         "emiAmount INTEGER", "emiMonths INTEGER", "emiStart INTEGER", "voidReason TEXT",
                         "voidNote TEXT", "voidAt INTEGER", "voidBy TEXT", "saleHead TEXT", "gstRegime TEXT",
                         "schemeName TEXT", "brandDiscount INTEGER", "dealerDiscount INTEGER",
                         "schemeCompany TEXT", "upgradeCode TEXT"))
            ensureColumn(db, "invoices", c.substringBefore(' '), c.substringAfter(' '))
        for (c in listOf("theme TEXT", "night INTEGER", "useFinance INTEGER", "useKycPhoto INTEGER",
                         "gstRegime TEXT", "invoiceCumChallan INTEGER"))
            ensureColumn(db, "shop", c.substringBefore(' '), c.substringAfter(' '))
        for (c in listOf("supplierGstin TEXT", "invoiceDate INTEGER", "taxable INTEGER", "cgst INTEGER",
                         "sgst INTEGER", "igst INTEGER", "itc INTEGER"))
            ensureColumn(db, "purchases", c.substringBefore(' '), c.substringAfter(' '))
        for (c in listOf("needsCode INTEGER")) ensureColumn(db, "schemes", c.substringBefore(' '), c.substringAfter(' '))
        ensureColumn(db, "schemes", "outletId", "INTEGER")
        for (c in listOf("nextNumber INTEGER")) ensureColumn(db, "outlets", c.substringBefore(' '), c.substringAfter(' '))
        for (c in listOf("outletId INTEGER")) ensureColumn(db, "invoices", c.substringBefore(' '), c.substringAfter(' '))
        for (c in listOf("incomplete INTEGER", "completedBy TEXT")) ensureColumn(db, "invoices", c.substringBefore(' '), c.substringAfter(' '))
        ensureColumn(db, "users", "outletId", "INTEGER")
        ensureColumn(db, "users", "brand", "TEXT")
        ensureColumn(db, "users", "perms", "TEXT")
        ensureColumn(db, "invoices", "dutyFrom", "TEXT")
        ensureColumn(db, "purchases", "invoiceTotal", "INTEGER")
        ensureColumn(db, "suppliers", "brand", "TEXT")
        ensureColumn(db, "invoices", "cashDeposit", "TEXT")
        for (t in listOf("stock_moves", "transfers", "invoices", "challans")) ensureColumn(db, t, "syncKey", "TEXT")
        for (c in listOf("syncUrl TEXT", "syncToken TEXT", "lastSyncAt INTEGER")) ensureColumn(db, "shop", c.substringBefore(' '), c.substringAfter(' '))
        // P1S10: packs, variants and batches. Created here rather than in a version
        // migration on purpose: this runs on every open, is idempotent, and cannot
        // leave a shop half-upgraded if the app is killed mid-way.
        db.execSQL("CREATE TABLE IF NOT EXISTS item_packs(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "itemId INTEGER, name TEXT, unit TEXT, factor REAL, rate INTEGER, mrp INTEGER, barcode TEXT)")
        db.execSQL("CREATE TABLE IF NOT EXISTS item_variants(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "itemId INTEGER, size TEXT, colour TEXT, barcode TEXT, rate INTEGER, mrp INTEGER, stock REAL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS item_batches(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "outletId INTEGER, itemId INTEGER, batchNo TEXT, expiry TEXT, qty REAL, cost INTEGER)")
        // P2S1: a repack is a document, not an edit. One bag becomes fifty packets and
        // the record says so, because "where did the stock go" must have an answer.
        db.execSQL("CREATE TABLE IF NOT EXISTS repacks(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "ts INTEGER, fromItemId INTEGER, fromName TEXT, fromQty REAL, toItemId INTEGER, " +
            "toName TEXT, toQty REAL, unitCost INTEGER, value INTEGER, wastage REAL, byUser TEXT, note TEXT)")
        // P5S2: a beat is a list of calls in the order they will be made
        db.execSQL("CREATE TABLE IF NOT EXISTS routes(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "day TEXT, name TEXT, createdAt INTEGER, byUser TEXT)")
        db.execSQL("CREATE TABLE IF NOT EXISTS route_stops(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "routeId INTEGER, seq INTEGER, partyKey TEXT, partyName TEXT, address TEXT, done INTEGER)")
        // P5S1: the price a party gets, per item, once they buy enough of it
        db.execSQL("CREATE TABLE IF NOT EXISTS party_slabs(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "partyKey TEXT, itemId INTEGER, minQty REAL, rate INTEGER, updatedAt INTEGER)")
        // P4S1: a made item is defined by what it eats, and every batch made is a document
        db.execSQL("CREATE TABLE IF NOT EXISTS recipe_lines(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "itemId INTEGER, componentId INTEGER, qty REAL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS production_runs(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "ts INTEGER, itemId INTEGER, itemName TEXT, batches REAL, unitCost INTEGER, value INTEGER, " +
            "byUser TEXT, note TEXT)")
        // P3S3: goods that left the shelf without a sale, with a reason on the record
        db.execSQL("CREATE TABLE IF NOT EXISTS wastage(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "ts INTEGER, itemId INTEGER, itemName TEXT, batchId INTEGER, batchNo TEXT, " +
            "qty REAL, value INTEGER, reason TEXT, byUser TEXT, note TEXT)")
        // P2S4: what was paid to a distributor, so "you owe" is a fact and not a guess
        db.execSQL("CREATE TABLE IF NOT EXISTS supplier_payments(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "ts INTEGER, supplierKey TEXT, supplierName TEXT, amount INTEGER, mode TEXT, note TEXT, byUser TEXT)")
        // P2S2: a locked month cannot be rewritten, and a shop that starts mid-year
        // states what it already had before the app ever saw a bill.
        db.execSQL("CREATE TABLE IF NOT EXISTS period_locks(month TEXT PRIMARY KEY, lockedAt INTEGER, " +
            "byUser TEXT, note TEXT)")
        db.execSQL("CREATE TABLE IF NOT EXISTS opening_balances(id INTEGER PRIMARY KEY, ts INTEGER, " +
            "cash INTEGER, bank INTEGER, stock INTEGER, receivable INTEGER, payable INTEGER, byUser TEXT)")
        // P1S21: the ledger. Created here for the same reason as the tables above —
        // this runs on every open, is idempotent, and cannot leave a shop half-posted.
        db.execSQL("CREATE TABLE IF NOT EXISTS ledger_accounts(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "code TEXT UNIQUE, name TEXT, kind TEXT, active INTEGER)")
        db.execSQL("CREATE TABLE IF NOT EXISTS ledger_postings(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "ts INTEGER, day TEXT, accountCode TEXT, debit INTEGER, credit INTEGER, " +
            "refType TEXT, refId TEXT, note TEXT, outletId INTEGER)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_led_day ON ledger_postings(day)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_led_ref ON ledger_postings(refType, refId)")
        db.execSQL("CREATE TABLE IF NOT EXISTS day_closes(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "day TEXT UNIQUE, ts INTEGER, expectedCash INTEGER, countedCash INTEGER, variance INTEGER, " +
            "bills INTEGER, sales INTEGER, byUser TEXT, note TEXT)")
        for ((code, name, kind) in LEDGER_ACCOUNTS) {
            db.execSQL("INSERT OR IGNORE INTO ledger_accounts(code, name, kind, active) VALUES(?,?,?,1)",
                arrayOf<Any>(code, name, kind))
        }
        // P1S16: rates with a date on them, so a change in the law is a row, not a code edit
        db.execSQL("CREATE TABLE IF NOT EXISTS tax_rates(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "hsn TEXT, gstBps INTEGER, thresholdPaise INTEGER, aboveBps INTEGER, effectiveFrom TEXT, note TEXT)")
        val seeded = db.rawQuery("SELECT COUNT(*) FROM tax_rates", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (seeded == 0) {
            // the slabs in force from 22 September 2025, and the apparel rule with its threshold
            fun seedRate(hsn: String, bps: Int, threshold: Int, above: Int, note: String) {
                val cv = android.content.ContentValues()
                cv.put("hsn", hsn)
                cv.put("gstBps", bps)
                cv.put("thresholdPaise", threshold)
                cv.put("aboveBps", above)
                cv.put("effectiveFrom", "2025-09-22")
                cv.put("note", note)
                db.insert("tax_rates", null, cv)
            }
            seedRate("", 0, 0, 0, "Nil")
            seedRate("7113", 300, 0, 0, "Gold, silver and jewellery")
            seedRate("", 500, 0, 0, "Merit rate")
            seedRate("", 1800, 0, 0, "Standard rate")
            seedRate("", 4000, 0, 0, "De-merit rate")
            seedRate("61,62,64", 500, 250000, 1800, "Apparel and footwear above 2500 a piece")
        }
    }


    // ---------------- P1S20: rupees to paise ----------------

    /**
     * The one-time move of every money column from decimal rupees to whole paise.
     *
     * SQLite cannot change a column's type, so each affected table is rebuilt: the
     * table is recreated with its money columns as INTEGER, every other column,
     * every primary key and every row id copied across, and each money value
     * written as CAST(ROUND(col * 100) AS INTEGER). The whole rebuild runs in one
     * transaction, so a phone that dies halfway comes back with the old tables
     * untouched and the migration simply runs again.
     *
     * Totals are checked before and after. For every money column the sum of the
     * old rupee values, expressed in paise, must equal the sum of the new integers
     * exactly; every table's row count must be unchanged too. A lost row or a
     * column converted twice shows up here as a mismatch, not as a bill that is
     * a hundred times wrong.
     */
    private fun migrateMoneyToPaise(db: SQLiteDatabase) {
        val before = moneyChecksum(db, inRupees = true)
        val rowsBefore = moneyRowCounts(db)
        db.beginTransaction()
        try {
            for ((table, cols) in MONEY_COLUMNS) rebuildMoneyTable(db, table, cols.toSet())
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        ensureIndexes(db)
        val after = moneyChecksum(db, inRupees = false)
        val rowsAfter = moneyRowCounts(db)

        val bad = StringBuilder()
        var checked = 0
        for ((key, was) in before) {
            val now = after[key] ?: -1L
            checked++
            if (now != was) bad.append("  MISMATCH ").append(key)
                .append(": rupees*100=").append(was).append(" paise=").append(now).append('\n')
        }
        for ((table, n) in rowsBefore) {
            val now = rowsAfter[table] ?: -1L
            if (now != n) bad.append("  ROWS ").append(table).append(": ").append(n)
                .append(" -> ").append(now).append('\n')
        }
        val ok = bad.isEmpty()
        val total = before.values.sum()
        val text = StringBuilder()
        text.append("paise migration: ").append(if (ok) "PASSED" else "FAILED").append('\n')
        text.append("money columns: ").append(checked).append('\n')
        text.append("totals before, in paise: ").append(total).append('\n')
        text.append("totals after, in paise: ").append(after.values.sum()).append('\n')
        text.append("rows: ").append(rowsBefore.values.sum()).append(" -> ").append(rowsAfter.values.sum()).append('\n')
        if (!ok) text.append(bad)
        lastMoneyMigration = text.toString()
        android.util.Log.i("ShopBill", text.toString().replace('\n', ' '))
        try {
            val cv = ContentValues()
            cv.put("ts", System.currentTimeMillis()); cv.put("user", "SYSTEM")
            cv.put("action", "Money in paise")
            cv.put("detail", if (ok) "migration passed: " + checked + " money columns, " + total + " paise"
                                else "migration FAILED: " + bad.toString().replace('\n', ' '))
            db.insert("audit", null, cv)
        } catch (e: Exception) { }
    }

    /** Sum of every money column, read either as rupee values or as stored paise. */
    private fun moneyChecksum(db: SQLiteDatabase, inRupees: Boolean): LinkedHashMap<String, Long> {
        val out = LinkedHashMap<String, Long>()
        for ((table, cols) in MONEY_COLUMNS) {
            for (col in cols) {
                if (!tableHasColumn(db, table, col)) continue
                // before: each rupee value becomes the paise it will be stored as
                // after: the stored integer, read as it lies (a leftover REAL shows up short)
                val expr = if (inRupees) "CAST(ROUND($col * 100) AS INTEGER)" else "CAST($col AS INTEGER)"
                try {
                    db.rawQuery("SELECT IFNULL(SUM($expr),0) FROM $table", null).use { c ->
                        if (c.moveToNext()) out["$table.$col"] = c.getLong(0)
                    }
                } catch (e: Exception) { out["$table.$col"] = -1L }
            }
        }
        return out
    }

    private fun moneyRowCounts(db: SQLiteDatabase): LinkedHashMap<String, Long> {
        val out = LinkedHashMap<String, Long>()
        for (table in MONEY_COLUMNS.keys) {
            if (!tableExists(db, table)) continue
            try {
                db.rawQuery("SELECT COUNT(*) FROM $table", null).use { c ->
                    if (c.moveToNext()) out[table] = c.getLong(0)
                }
            } catch (e: Exception) { }
        }
        return out
    }

    private fun tableExists(db: SQLiteDatabase, table: String): Boolean {
        var found = false
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table)).use { c ->
            if (c.moveToNext()) found = true
        }
        return found
    }

    private fun tableHasColumn(db: SQLiteDatabase, table: String, column: String): Boolean {
        var found = false
        try {
            db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                while (c.moveToNext()) if ((c.getString(1) ?: "").equals(column, true)) found = true
            }
        } catch (e: Exception) { return false }
        return found
    }

    /**
     * Rebuilds one table with its money columns as INTEGER, copying everything else
     * as it is. The column list comes from PRAGMA, not from a hard-coded list, so a
     * column added by an older repair step cannot be dropped on the way through.
     */
    private fun rebuildMoneyTable(db: SQLiteDatabase, table: String, money: Set<String>) {
        if (!tableExists(db, table)) return
        val names = ArrayList<String>()
        val types = HashMap<String, String>()
        val notNull = HashMap<String, Int>()
        val pk = ArrayList<String>()
        db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            while (c.moveToNext()) {
                val n = c.getString(1) ?: continue
                names.add(n)
                types[n] = (c.getString(2) ?: "").uppercase()
                notNull[n] = c.getInt(3)
                if (c.getInt(5) > 0) pk.add(n)
            }
        }
        if (names.isEmpty() || names.none { it in money }) return
        var autoInc = false
        db.rawQuery("SELECT sql FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table)).use { c ->
            if (c.moveToNext()) autoInc = (c.getString(0) ?: "").contains("AUTOINCREMENT", ignoreCase = true)
        }
        val defs = StringBuilder()
        for (n in names) {
            if (defs.isNotEmpty()) defs.append(", ")
            val singleIntPk = pk.size == 1 && pk[0] == n && types[n] == "INTEGER"
            defs.append(n).append(' ')
            when {
                singleIntPk -> defs.append("INTEGER PRIMARY KEY").append(if (autoInc) " AUTOINCREMENT" else "")
                n in money -> defs.append("INTEGER")
                else -> defs.append(types[n].orEmpty().ifBlank { "TEXT" })
            }
            if (!singleIntPk && (notNull[n] ?: 0) == 1) defs.append(" NOT NULL")
        }
        if (pk.size > 1) defs.append(", PRIMARY KEY(").append(pk.joinToString(", ")).append(')')

        val tmp = table + "__paise"
        db.execSQL("DROP TABLE IF EXISTS $tmp")
        db.execSQL("CREATE TABLE $tmp ($defs)")
        val copy = names.joinToString(", ") { n ->
            if (n in money) "CAST(ROUND($n * 100) AS INTEGER)" else n
        }
        db.execSQL("INSERT INTO $tmp (" + names.joinToString(", ") + ") SELECT " + copy + " FROM " + table)
        db.execSQL("DROP TABLE $table")
        db.execSQL("ALTER TABLE $tmp RENAME TO $table")
    }

    /** Called by the build's schema check: runs the real migration and returns its report. */
    fun runMoneyMigration(db: SQLiteDatabase): String {
        migrateMoneyToPaise(db)
        return lastMoneyMigration
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        try { repairSchema(db) } catch (e: Exception) { }
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if (old < 2) {
            db.execSQL("ALTER TABLE shop ADD COLUMN deviceRole TEXT")
            db.execSQL("ALTER TABLE shop ADD COLUMN deviceName TEXT")
            db.execSQL("ALTER TABLE shop ADD COLUMN deviceId TEXT")
            db.execSQL("ALTER TABLE shop ADD COLUMN syncPin TEXT")
            db.execSQL("ALTER TABLE invoices ADD COLUMN uuid TEXT")
            db.execSQL("ALTER TABLE invoices ADD COLUMN deviceId TEXT")
            db.execSQL("ALTER TABLE invoice_items ADD COLUMN overriddenBy TEXT")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_inv_uuid ON invoices(uuid)")
        }
        if (old < 3) {
            db.execSQL("ALTER TABLE items ADD COLUMN favourite INTEGER")
        }
        if (old < 4) {
            db.execSQL("ALTER TABLE items ADD COLUMN defective REAL")
            db.execSQL("ALTER TABLE shop ADD COLUMN demoMode INTEGER")
            for (col in listOf("customerId INTEGER", "customerAddress TEXT", "customerPhoto TEXT",
                "upiRef TEXT", "financeCompany TEXT", "financeRef TEXT", "downPayment REAL",
                "downPaymentMode TEXT", "financeAmount REAL", "emiAmount REAL", "emiMonths INTEGER",
                "emiStart INTEGER", "voidReason TEXT", "voidNote TEXT", "voidAt INTEGER", "voidBy TEXT")) {
                db.execSQL("ALTER TABLE invoices ADD COLUMN " + col)
            }
            db.execSQL("""CREATE TABLE IF NOT EXISTS customers(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT,
                phone TEXT, address TEXT, gstin TEXT, photoPath TEXT, createdAt INTEGER)""")
            db.execSQL("""CREATE TABLE IF NOT EXISTS returns(id INTEGER PRIMARY KEY AUTOINCREMENT,
                invoiceId INTEGER, invoiceNumber TEXT, itemId INTEGER, descr TEXT, serial TEXT, qty REAL,
                reason TEXT, brand TEXT, claimStatus TEXT, note TEXT, ts INTEGER, createdBy TEXT)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_cust_phone ON customers(phone)")
        }
        if (old < 16) {
            db.execSQL("CREATE TABLE IF NOT EXISTS challans(id INTEGER PRIMARY KEY AUTOINCREMENT, number TEXT, ts INTEGER, consigneeName TEXT, consigneeGstin TEXT, consigneeAddress TEXT, reason TEXT, transporter TEXT, vehicle TEXT, ewayBill TEXT, declaredValue REAL, notes TEXT, status TEXT, createdBy TEXT)")
            db.execSQL("CREATE TABLE IF NOT EXISTS challan_items(id INTEGER PRIMARY KEY AUTOINCREMENT, challanId INTEGER, itemId INTEGER, descr TEXT, hsn TEXT, qty REAL, unit TEXT, serial TEXT, value REAL)")
            try { db.execSQL("ALTER TABLE shop ADD COLUMN invoiceCumChallan INTEGER") } catch (e: Exception) { }
        }
        if (old < 15) {
            db.execSQL("CREATE TABLE IF NOT EXISTS incentives(id INTEGER PRIMARY KEY AUTOINCREMENT, company TEXT, itemId INTEGER, modelName TEXT, name TEXT, startTs INTEGER, endTs INTEGER, perUnit REAL, slabFrom INTEGER, slabTo INTEGER, notes TEXT)")
        }
        if (old < 14) {
            try { db.execSQL("ALTER TABLE schemes ADD COLUMN needsCode INTEGER") } catch (e: Exception) { }
            for (c in listOf("schemeCompany TEXT", "upgradeCode TEXT")) {
                try { db.execSQL("ALTER TABLE invoices ADD COLUMN " + c) } catch (e: Exception) { }
            }
            db.execSQL("CREATE TABLE IF NOT EXISTS claims(id INTEGER PRIMARY KEY AUTOINCREMENT, invoiceId INTEGER, company TEXT, modelName TEXT, ts INTEGER, amount REAL, code TEXT, status TEXT, noteId INTEGER)")
            db.execSQL("CREATE TABLE IF NOT EXISTS credit_notes(id INTEGER PRIMARY KEY AUTOINCREMENT, company TEXT, noteNo TEXT, ts INTEGER, amount REAL, note TEXT)")
        }
        if (old < 13) {
            for (c in listOf("mop REAL", "landing REAL")) {
                try { db.execSQL("ALTER TABLE items ADD COLUMN " + c) } catch (e: Exception) { }
            }
            for (c in listOf("schemeName TEXT", "brandDiscount REAL", "dealerDiscount REAL")) {
                try { db.execSQL("ALTER TABLE invoices ADD COLUMN " + c) } catch (e: Exception) { }
            }
            db.execSQL("CREATE TABLE IF NOT EXISTS schemes(id INTEGER PRIMARY KEY AUTOINCREMENT, company TEXT, itemId INTEGER, modelName TEXT, name TEXT, startTs INTEGER, endTs INTEGER, cashBrand REAL, cashDealer REAL, finBrand REAL, finDealer REAL, notes TEXT)")
        }
        if (old < 12) {
            db.execSQL("CREATE TABLE IF NOT EXISTS khata_payments(id INTEGER PRIMARY KEY AUTOINCREMENT, customerKey TEXT, customerName TEXT, ts INTEGER, amount REAL, mode TEXT, note TEXT, byUser TEXT)")
            db.execSQL("CREATE TABLE IF NOT EXISTS audit(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, user TEXT, action TEXT, detail TEXT)")
        }
        if (old < 11) {
            try { db.execSQL("ALTER TABLE items ADD COLUMN itemType TEXT") } catch (e: Exception) { }
        }
        if (old < 10) {
            db.execSQL("CREATE TABLE IF NOT EXISTS suppliers(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, gstin TEXT, phone TEXT, address TEXT)")
        }
        if (old < 9) {
            for (c in listOf("supplierGstin TEXT", "invoiceDate INTEGER", "taxable REAL", "cgst REAL",
                             "sgst REAL", "igst REAL", "itc INTEGER")) {
                try { db.execSQL("ALTER TABLE purchases ADD COLUMN " + c) } catch (e: Exception) { }
            }
        }
        if (old < 8) {
            db.execSQL("ALTER TABLE shop ADD COLUMN gstRegime TEXT")
            db.execSQL("ALTER TABLE invoices ADD COLUMN saleHead TEXT")
            db.execSQL("ALTER TABLE invoices ADD COLUMN gstRegime TEXT")
        }
        if (old < 7) {
            db.execSQL("ALTER TABLE shop ADD COLUMN useFinance INTEGER")
            db.execSQL("ALTER TABLE shop ADD COLUMN useKycPhoto INTEGER")
        }
        if (old < 6) {
            db.execSQL("ALTER TABLE shop ADD COLUMN theme TEXT")
            db.execSQL("ALTER TABLE shop ADD COLUMN night INTEGER")
        }
        if (old < 5) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS payments(id INTEGER PRIMARY KEY AUTOINCREMENT,
                invoiceId INTEGER, mode TEXT, amount REAL, ref TEXT)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_pay_inv ON payments(invoiceId)")
        }
        if (old < 31) migrateMoneyToPaise(db)
        if (old < 32) try { backfillLedger(db) } catch (e: Exception) { }
        repairSchema(db)
    }

    // ---------------- profile ----------------

    fun profile(): ShopProfile {
        readableDatabase.rawQuery("SELECT * FROM shop WHERE id=1", null).use { c ->
            if (!c.moveToFirst()) return ShopProfile()
            return ShopProfile(
                name = s(c, "name"), addr1 = s(c, "addr1"), addr2 = s(c, "addr2"),
                city = s(c, "city"), state = s(c, "state"), pincode = s(c, "pincode"),
                phone = s(c, "phone"), email = s(c, "email"), gstin = s(c, "gstin"),
                logoPath = s(c, "logoPath"), businessType = s(c, "businessType"),
                taxMode = s(c, "taxMode").ifBlank { "GST" }, jurisdiction = s(c, "jurisdiction"),
                declaration = s(c, "declaration"), footerNote = s(c, "footerNote"),
                invoicePrefix = s(c, "invoicePrefix"),
                invoiceTemplate = s(c, "invoiceTemplate").ifBlank { "{PREFIX}/{YYYY}/{SEQ}" },
                nextNumber = c.getLong(c.getColumnIndexOrThrow("nextNumber")).let { if (it < 1) 1 else it },
                noteDefault = s(c, "noteDefault"), termsDefault = s(c, "termsDefault"),
                stateCode = s(c, "stateCode"),
                rateIncludesTax = c.getInt(c.getColumnIndexOrThrow("rateIncludesTax")) == 1,
                showLogo = c.getInt(c.getColumnIndexOrThrow("showLogo")) == 1,
                showHsn = c.getInt(c.getColumnIndexOrThrow("showHsn")) == 1,
                upiId = s(c, "upiId"),
                preventScreenshots = c.getInt(c.getColumnIndexOrThrow("preventScreenshots")) == 1,
                enabledUnits = s(c, "enabledUnits"),
                deviceRole = s(c, "deviceRole").ifBlank { "OWNER" },
                deviceName = s(c, "deviceName"),
                deviceId = s(c, "deviceId"),
                syncPin = s(c, "syncPin"),
                demoMode = c.getColumnIndex("demoMode").let { if (it < 0) false else c.getInt(it) == 1 },
                theme = s(c, "theme").ifBlank { "Green" },
                night = c.getColumnIndex("night").let { if (it < 0) false else c.getInt(it) == 1 },
                useFinance = c.getColumnIndex("useFinance").let { if (it < 0) true else c.getInt(it) == 1 },
                useKycPhoto = c.getColumnIndex("useKycPhoto").let { if (it < 0) true else c.getInt(it) == 1 },
                gstRegime = s(c, "gstRegime").ifBlank { "REGULAR" },
                invoiceCumChallan = c.getColumnIndex("invoiceCumChallan").let { if (it < 0) false else c.getInt(it) == 1 },
                syncUrl = s(c, "syncUrl"), syncToken = s(c, "syncToken"), lastSyncAt = cl(c, "lastSyncAt")
            )
        }
    }

    fun saveProfile(p: ShopProfile) {
        val cv = ContentValues().apply {
            put("id", 1)
            put("name", p.name); put("addr1", p.addr1); put("addr2", p.addr2)
            put("city", p.city); put("state", p.state); put("pincode", p.pincode)
            put("phone", p.phone); put("email", p.email); put("gstin", p.gstin)
            put("logoPath", p.logoPath); put("businessType", p.businessType)
            put("taxMode", p.taxMode); put("jurisdiction", p.jurisdiction)
            put("declaration", p.declaration); put("footerNote", p.footerNote)
            put("invoicePrefix", p.invoicePrefix); put("invoiceTemplate", p.invoiceTemplate)
            put("nextNumber", p.nextNumber); put("noteDefault", p.noteDefault)
            put("termsDefault", p.termsDefault); put("stateCode", p.stateCode)
            put("rateIncludesTax", if (p.rateIncludesTax) 1 else 0)
            put("showLogo", if (p.showLogo) 1 else 0)
            put("showHsn", if (p.showHsn) 1 else 0)
            put("upiId", p.upiId)
            put("preventScreenshots", if (p.preventScreenshots) 1 else 0)
            put("enabledUnits", p.enabledUnits)
            put("deviceRole", p.deviceRole)
            put("deviceName", p.deviceName)
            put("deviceId", p.deviceId)
            put("syncPin", p.syncPin)
            put("demoMode", if (p.demoMode) 1 else 0)
            put("theme", p.theme)
            put("night", if (p.night) 1 else 0)
            put("useFinance", if (p.useFinance) 1 else 0)
            put("useKycPhoto", if (p.useKycPhoto) 1 else 0)
            put("gstRegime", p.gstRegime)
            put("invoiceCumChallan", if (p.invoiceCumChallan) 1 else 0)
            put("syncUrl", p.syncUrl); put("syncToken", p.syncToken); put("lastSyncAt", p.lastSyncAt)
        }
        writableDatabase.insertWithOnConflict("shop", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun nextInvoiceNumber(): String {
        val p = profile()
        val cal = Calendar.getInstance()
        val yyyy = SimpleDateFormat("yyyy", Locale.US).format(cal.time)
        val yy = SimpleDateFormat("yy", Locale.US).format(cal.time)
        val mm = SimpleDateFormat("MM", Locale.US).format(cal.time)
        val fyStart = if (cal.get(Calendar.MONTH) >= Calendar.APRIL) cal.get(Calendar.YEAR) else cal.get(Calendar.YEAR) - 1
        val fy = (fyStart % 100).toString().padStart(2, '0') + "-" + ((fyStart + 1) % 100).toString().padStart(2, '0')
        var t = p.invoiceTemplate.ifBlank { "{PREFIX}/{YYYY}/{SEQ}" }
        t = t.replace("{PREFIX}", p.invoicePrefix.ifBlank { "INV" })
            .replace("{YYYY}", yyyy).replace("{YY}", yy).replace("{MM}", mm)
            .replace("{FY}", fy).replace("{SEQ}", p.nextNumber.toString().padStart(3, '0'))
        return t
    }

    /** The outlet whose stock and prices are loaded right now. */
    fun currentOutlet(): Outlet? {
        val list = outlets()
        if (list.isEmpty()) return null
        val id = com.shopbill.erp.ui.Session.outletId
        return list.firstOrNull { it.id == id } ?: list.first()
    }

    fun nextOutletInvoiceNumber(): String {
        val o = currentOutlet() ?: return nextInvoiceNumber()
        val p = profile()
        var seq = 1
        readableDatabase.rawQuery("SELECT IFNULL(nextNumber,1) FROM outlets WHERE id=?", arrayOf(o.id.toString())).use { c ->
            if (c.moveToNext()) seq = c.getInt(0).let { if (it < 1) 1 else it }
        }
        val cal = Calendar.getInstance()
        val fyStart = if (cal.get(Calendar.MONTH) >= Calendar.APRIL) cal.get(Calendar.YEAR) else cal.get(Calendar.YEAR) - 1
        val fy = (fyStart % 100).toString().padStart(2, '0') + (fyStart + 1) % 100
        val prefix = o.code.ifBlank { p.invoicePrefix.ifBlank { "INV" } }
        return prefix + "/" + fy + "/" + seq.toString().padStart(4, '0')
    }

    fun bumpOutletInvoiceNumber() {
        val o = currentOutlet() ?: return
        writableDatabase.execSQL("UPDATE outlets SET nextNumber = IFNULL(nextNumber,1) + 1 WHERE id=?", arrayOf<Any>(o.id))
    }

    fun bumpInvoiceNumber() {
        writableDatabase.execSQL("UPDATE shop SET nextNumber = nextNumber + 1 WHERE id=1")
    }

    // ---------------- users ----------------

    fun users(): List<User> {
        val out = ArrayList<User>()
        readableDatabase.rawQuery("SELECT * FROM users WHERE active=1 ORDER BY id", null).use { c ->
            while (c.moveToNext()) out.add(User(c.getLong(c.getColumnIndexOrThrow("id")), s(c, "name"), s(c, "role"), s(c, "pinHash"), s(c, "salt"), true))
        }
        return out
    }

    /** The distributor who supplies a brand, so purchase entry can fill him in. */
    fun supplierForBrand(brand: String): Supplier? {
        if (brand.isBlank()) return null
        return suppliers().firstOrNull { it.brand.equals(brand, true) }
    }

    // ---------------- temporary outlet permission ----------------

    /** The loan this person is on right now, if any. */
    fun activeLoan(userName: String): Array<String>? {
        val now = System.currentTimeMillis()
        readableDatabase.rawQuery(
            "SELECT id, fromOutletId, fromOutletName, toOutletId, toOutletName, validUntil FROM outlet_loans " +
                "WHERE userName=? AND revokedAt IS NULL AND validUntil>? ORDER BY validUntil DESC LIMIT 1",
            arrayOf(userName, now.toString())).use { c ->
            if (c.moveToNext()) return arrayOf(c.getString(0), c.getString(1), c.getString(2),
                c.getString(3), c.getString(4), c.getString(5))
        }
        return null
    }

    fun grantLoan(userName: String, fromId: Long, fromName: String, toId: Long, toName: String,
                  grantedBy: String, validUntil: Long): Long {
        val id = writableDatabase.insert("outlet_loans", null, ContentValues().apply {
            put("userId", 0); put("userName", userName)
            put("fromOutletId", fromId); put("fromOutletName", fromName)
            put("toOutletId", toId); put("toOutletName", toName)
            put("grantedBy", grantedBy); put("grantedAt", System.currentTimeMillis())
            put("validUntil", validUntil)
        })
        audit("Billing permission granted", userName + " may bill at " + toName + " until " +
            android.text.format.DateFormat.format("dd-MMM HH:mm", validUntil) + " (by " + grantedBy + ")")
        return id
    }

    fun revokeLoans(userName: String) {
        writableDatabase.execSQL("UPDATE outlet_loans SET revokedAt=? WHERE userName=? AND revokedAt IS NULL",
            arrayOf<Any>(System.currentTimeMillis(), userName))
        audit("Billing permission revoked", userName)
    }

    /** Two outlets may share staff only when they sit under the same GST registration. */
    fun sameRegistration(a: Long, b: Long): Boolean {
        val ga = outlets().firstOrNull { it.id == a }?.gstinId ?: return false
        val gb = outlets().firstOrNull { it.id == b }?.gstinId ?: return false
        return ga == gb && ga > 0
    }

    /** The opening stock check for this outlet, and whether it is overdue. */
    fun lastStockCheck(outletId: Long): Long {
        readableDatabase.rawQuery("SELECT IFNULL(MAX(ts),0) FROM stock_checks WHERE outletId=?",
            arrayOf(outletId.toString())).use { c -> if (c.moveToNext()) return c.getLong(0) }
        return 0
    }

    /** Has this person ever counted at this outlet? Their first count is a baseline. */
    fun firstCheckHere(outletId: Long, user: String): Boolean {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM stock_checks WHERE outletId=? AND byUser=?",
            arrayOf(outletId.toString(), user)).use { c -> if (c.moveToNext()) return c.getInt(0) == 0 }
        return true
    }

    fun recordStockCheck(outletId: Long, note: String, brand: String, complete: Boolean,
                         baseline: Boolean, approvedBy: String, shortQty: Int) {
        writableDatabase.execSQL(
            "INSERT INTO stock_checks(outletId, ts, byUser, note, brand, complete, baseline, approvedBy, shortQty) VALUES(?,?,?,?,?,?,?,?,?)",
            arrayOf<Any>(outletId, System.currentTimeMillis(), com.shopbill.erp.ui.Session.user, note, brand,
                if (complete) 1 else 0, if (baseline) 1 else 0, approvedBy, shortQty))
        audit(if (baseline) "Baseline stock count" else "Opening stock verified",
            "outlet " + outletId + " brand " + brand.ifBlank { "all" } + " " + note +
                (if (approvedBy.isNotBlank()) " approved by " + approvedBy else ""))
    }

    /** Is this person's brand cleared to bill at this outlet today? */
    fun brandAuditOk(outletId: Long, brand: String): Boolean {
        val since = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM stock_checks WHERE outletId=? AND ts>=? AND IFNULL(complete,0)=1 " +
                "AND (IFNULL(brand,'')='' OR IFNULL(brand,'')=? OR ?='')",
            arrayOf(outletId.toString(), since.toString(), brand, brand)).use { c ->
            if (c.moveToNext()) return c.getInt(0) > 0
        }
        return false
    }

    /** IMEIs recorded for an item that are still in stock. */
    fun serialsInStock(itemId: Long): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery("SELECT serial FROM serials WHERE itemId=? AND status<>'SOLD'",
            arrayOf(itemId.toString())).use { c -> while (c.moveToNext()) out.add(c.getString(0) ?: "") }
        return out
    }

    fun addSerial(itemId: Long, serial: String) {
        if (serial.isBlank()) return
        readableDatabase.rawQuery("SELECT COUNT(*) FROM serials WHERE itemId=? AND serial=?",
            arrayOf(itemId.toString(), serial)).use { c ->
            if (c.moveToNext() && c.getInt(0) > 0) return
        }
        writableDatabase.insert("serials", null, ContentValues().apply {
            put("itemId", itemId); put("serial", serial); put("status", "STOCK"); put("invoiceId", 0)
        })
    }

    fun saveUser(u: User) {
        val cv = ContentValues().apply {
            put("name", u.name); put("role", u.role); put("pinHash", u.pinHash)
            put("salt", u.salt); put("active", if (u.active) 1 else 0)
            try { put("brand", u.brand) } catch (e: Exception) { }
            try { put("perms", u.perms) } catch (e: Exception) { }
        }
        if (u.id > 0) writableDatabase.update("users", cv, "id=?", arrayOf(u.id.toString()))
        else writableDatabase.insert("users", null, cv)
    }

    fun deleteUser(id: Long) { writableDatabase.delete("users", "id=?", arrayOf(id.toString())) }

    // ---------------- categories ----------------

    fun categories(): List<Category> {
        val out = ArrayList<Category>()
        readableDatabase.rawQuery("SELECT id,name FROM categories ORDER BY name", null).use { c ->
            while (c.moveToNext()) out.add(Category(c.getLong(0), c.getString(1)))
        }
        return out
    }

    fun addCategory(name: String): Long {
        val cv = ContentValues().apply { put("name", name) }
        return writableDatabase.insert("categories", null, cv)
    }

    fun deleteCategory(id: Long) {
        writableDatabase.execSQL("UPDATE items SET categoryId=0 WHERE categoryId=?", arrayOf<Any>(id))
        writableDatabase.delete("categories", "id=?", arrayOf(id.toString()))
    }

    fun renameCategory(id: Long, name: String) {
        writableDatabase.execSQL("UPDATE categories SET name=? WHERE id=?", arrayOf<Any>(name, id))
    }

    fun favourites(limit: Int = 6): List<Item> =
        items(limit = 5000).filter { it.favourite }.take(limit)

    fun recentItems(limit: Int = 8): List<Item> {
        val ids = ArrayList<Long>()
        readableDatabase.rawQuery(
            """SELECT ii.itemId, MAX(i.ts) AS lastTs FROM invoice_items ii
               JOIN invoices i ON i.id = ii.invoiceId
               WHERE ii.itemId > 0 GROUP BY ii.itemId ORDER BY lastTs DESC LIMIT ?""",
            arrayOf(limit.toString())).use { c ->
            while (c.moveToNext()) ids.add(c.getLong(0))
        }
        val out = ArrayList<Item>()
        for (id in ids) item(id)?.let { if (it.active) out.add(it) }
        return out
    }

    // ---------------- items ----------------

    private fun itemFrom(c: Cursor) = Item(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        name = s(c, "name"), brand = s(c, "brand"), variant = s(c, "variant"),
        categoryId = c.getLong(c.getColumnIndexOrThrow("categoryId")),
        hsn = s(c, "hsn"), barcode = s(c, "barcode"), unit = s(c, "unit"),
        rate = c.getLong(c.getColumnIndexOrThrow("rate")),
        mrp = c.getLong(c.getColumnIndexOrThrow("mrp")),
        cost = c.getLong(c.getColumnIndexOrThrow("cost")),
        taxRate = c.getDouble(c.getColumnIndexOrThrow("taxRate")),
        stock = c.getDouble(c.getColumnIndexOrThrow("stock")),
        lowStock = c.getDouble(c.getColumnIndexOrThrow("lowStock")),
        trackSerial = c.getInt(c.getColumnIndexOrThrow("trackSerial")) == 1,
        active = c.getInt(c.getColumnIndexOrThrow("active")) == 1,
        favourite = c.getColumnIndex("favourite").let { if (it < 0) false else c.getInt(it) == 1 },
        defective = c.getColumnIndex("defective").let { if (it < 0) 0.0 else c.getDouble(it) },
        itemType = s(c, "itemType").ifBlank { "RESALE" },
        mop = cp(c, "mop"), landing = cp(c, "landing")
    )

    fun items(query: String = "", categoryId: Long = 0, lowOnly: Boolean = false, limit: Int = 500): List<Item> {
        val out = ArrayList<Item>()
        val sb = StringBuilder("SELECT * FROM items WHERE active=1")
        val args = ArrayList<String>()
        if (query.isNotBlank()) {
            sb.append(" AND (name LIKE ? OR brand LIKE ? OR variant LIKE ? OR barcode LIKE ?)")
            val q = "%" + query.trim() + "%"
            args.add(q); args.add(q); args.add(q); args.add(q)
        }
        if (categoryId > 0) { sb.append(" AND categoryId=?"); args.add(categoryId.toString()) }
        if (lowOnly) sb.append(" AND stock <= lowStock")
        sb.append(" ORDER BY name LIMIT ").append(limit)
        readableDatabase.rawQuery(sb.toString(), args.toTypedArray()).use { c ->
            while (c.moveToNext()) out.add(itemFrom(c))
        }
        return out
    }

    fun item(id: Long): Item? {
        readableDatabase.rawQuery("SELECT * FROM items WHERE id=?", arrayOf(id.toString())).use { c ->
            return if (c.moveToFirst()) itemFrom(c) else null
        }
    }

    fun itemByBarcode(code: String): Item? {
        if (code.isBlank()) return null
        readableDatabase.rawQuery("SELECT * FROM items WHERE barcode=? AND active=1", arrayOf(code)).use { c ->
            return if (c.moveToFirst()) itemFrom(c) else null
        }
    }

    fun saveItem(it: Item): Long {
        val saved = saveItemRow(it)
        if (it.serials.isNotEmpty()) {
            writableDatabase.delete("serials", "itemId=? AND status<>'SOLD'", arrayOf(it.id.toString()))
            for (sn in it.serials) addSerial(saved, sn)
            writableDatabase.execSQL("UPDATE items SET stock = ? WHERE id=?",
                arrayOf<Any>(it.serials.size.toDouble(), saved))
        }
        return saved
    }

    private fun saveItemRow(it: Item): Long {
        val cv = ContentValues().apply {
            put("name", it.name); put("brand", it.brand); put("variant", it.variant)
            put("itemType", it.itemType)
            put("mop", it.mop); put("landing", it.landing)
            put("categoryId", it.categoryId); put("hsn", it.hsn); put("barcode", it.barcode)
            put("unit", it.unit); put("rate", it.rate); put("mrp", it.mrp); put("cost", it.cost)
            put("taxRate", it.taxRate); put("stock", it.stock); put("lowStock", it.lowStock)
            put("trackSerial", if (it.trackSerial) 1 else 0); put("active", if (it.active) 1 else 0)
            put("favourite", if (it.favourite) 1 else 0)
            put("defective", it.defective)
        }
        return if (it.id > 0) {
            writableDatabase.update("items", cv, "id=?", arrayOf(it.id.toString())); it.id
        } else writableDatabase.insert("items", null, cv)
    }

    fun deleteItem(id: Long) {
        audit("Item deleted", "id " + id)
        writableDatabase.execSQL("UPDATE items SET active=0 WHERE id=?", arrayOf<Any>(id))
    }

    fun adjustStock(itemId: Long, delta: Double, type: String, ref: String, note: String = "") {
        val db = writableDatabase
        db.execSQL("UPDATE items SET stock = stock + ? WHERE id=?", arrayOf<Any>(delta, itemId))
        val cv = ContentValues().apply {
            put("itemId", itemId); put("ts", System.currentTimeMillis()); put("qty", delta)
            put("type", type); put("ref", ref); put("note", note)
        }
        db.insert("stock_moves", null, cv)
    }

    fun recentMoves(limit: Int = 30): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT it.name, sm.qty, it.unit, sm.type, sm.ref, sm.ts, sm.note FROM stock_moves sm
               LEFT JOIN items it ON it.id = sm.itemId ORDER BY sm.ts DESC LIMIT $limit""", null).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(c.getString(0) ?: "-", Money.qty(c.getDouble(1)), c.getString(2) ?: "",
                    c.getString(3) ?: "", c.getString(4) ?: "", tsDateTime(c.getLong(5)), c.getString(6) ?: ""))
            }
        }
        return out
    }

    fun stockValue(): Long {
        readableDatabase.rawQuery("SELECT SUM(stock*cost) FROM items WHERE active=1", null).use { c ->
            return if (c.moveToFirst()) Math.round(c.getDouble(0)) else 0L
        }
    }

    // ---------------- invoices ----------------

    fun saveInvoice(inv: Invoice, lines: List<InvoiceLine>): Long {
        // a filed month is filed: no new document is written into it, backdated or not
        if (isLockedMonth(monthOf(inv.ts))) return -1L
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("number", inv.number); put("ts", inv.ts); put("customerName", inv.customerName)
                put("customerPhone", inv.customerPhone); put("customerGstin", inv.customerGstin)
                put("paymentMode", inv.paymentMode); put("subtotal", inv.subtotal)
                put("discount", inv.discount); put("taxable", inv.taxable); put("cgst", inv.cgst)
                put("sgst", inv.sgst); put("igst", inv.igst); put("roundOff", inv.roundOff)
                put("grandTotal", inv.grandTotal); put("notes", inv.notes)
                put("createdBy", inv.createdBy); put("status", inv.status)
                put("uuid", inv.uuid.ifBlank { java.util.UUID.randomUUID().toString() })
                put("deviceId", inv.deviceId)
                put("customerId", inv.customerId); put("customerAddress", inv.customerAddress)
                put("customerPhoto", inv.customerPhoto); put("upiRef", inv.upiRef)
                put("financeCompany", inv.financeCompany); put("financeRef", inv.financeRef)
                put("downPayment", inv.downPayment); put("downPaymentMode", inv.downPaymentMode)
                put("financeAmount", inv.financeAmount); put("emiAmount", inv.emiAmount)
                put("emiMonths", inv.emiMonths); put("emiStart", inv.emiStart)
                put("voidReason", inv.voidReason); put("voidNote", inv.voidNote)
                put("voidAt", inv.voidAt); put("voidBy", inv.voidBy)
                put("saleHead", inv.saleHead); put("gstRegime", inv.gstRegime)
                put("schemeName", inv.schemeName); put("brandDiscount", inv.brandDiscount)
                put("dealerDiscount", inv.dealerDiscount)
                put("schemeCompany", inv.schemeCompany); put("upgradeCode", inv.upgradeCode)
                put("outletId", if (inv.outletId > 0) inv.outletId else com.shopbill.erp.ui.Session.outletId)
                put("incomplete", if (inv.incomplete) 1 else 0)
                put("completedBy", inv.completedBy)
                put("cashDeposit", inv.cashDeposit)
                try { put("dutyFrom", inv.dutyFrom) } catch (e: Exception) { }
            }
            val id = db.insert("invoices", null, cv)
            for (l in lines) {
                val lc = ContentValues().apply {
                    put("invoiceId", id); put("itemId", l.itemId); put("descr", l.descr)
                    put("hsn", l.hsn); put("qty", l.qty); put("unit", l.unit); put("rate", l.rate)
                    put("amount", l.amount); put("taxRate", l.taxRate); put("taxAmount", l.taxAmount)
                    put("serial", l.serial); put("overriddenBy", l.overriddenBy)
                }
                db.insert("invoice_items", null, lc)
                consumeBatches(db, l.itemId, l.qty)
                if (l.itemId > 0) {
                    var made = false
                    readableDatabase.rawQuery("SELECT IFNULL(itemType,'RESALE') FROM items WHERE id=?",
                        arrayOf(l.itemId.toString())).use { q -> if (q.moveToFirst()) made = q.getString(0) == "MADE" }
                    if (!made) {
                        db.execSQL("UPDATE items SET stock = stock - ? WHERE id=?", arrayOf<Any>(l.qty, l.itemId))
                        val sm = ContentValues().apply {
                            put("itemId", l.itemId); put("ts", inv.ts); put("qty", -l.qty)
                            put("type", "SALE"); put("ref", inv.number); put("note", "")
                        }
                        db.insert("stock_moves", null, sm)
                    }
                    if (l.serial.isNotBlank()) {
                        val sc = ContentValues().apply {
                            put("itemId", l.itemId); put("serial", l.serial); put("status", "SOLD"); put("invoiceId", id)
                        }
                        db.insert("serials", null, sc)
                    }
                }
            }
            for (pm in inv.payments) {
                if (pm.amount <= 0L) continue
                val pcv = ContentValues().apply {
                    put("invoiceId", id); put("mode", pm.mode); put("amount", pm.amount); put("ref", pm.ref)
                }
                db.insert("payments", null, pcv)
            }
            postBill(db, inv, id)
            db.execSQL("UPDATE shop SET nextNumber = nextNumber + 1 WHERE id=1")
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    fun invoices(from: Long, to: Long, limit: Int = 500): List<Invoice> {
        val out = ArrayList<Invoice>()
        readableDatabase.rawQuery("SELECT * FROM invoices WHERE ts BETWEEN ? AND ? ORDER BY ts DESC LIMIT $limit",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) out.add(invFrom(c))
        }
        return out
    }

    /** The lines of one bill, for reprinting it on paper. */
    fun invoiceLines(id: Long): List<InvoiceLine> {
        val out = ArrayList<InvoiceLine>()
        readableDatabase.rawQuery("SELECT * FROM invoice_items WHERE invoiceId=? ORDER BY id",
            arrayOf(id.toString())).use { c ->
            while (c.moveToNext()) {
                out.add(InvoiceLine(descr = s(c, "descr"), hsn = s(c, "hsn"),
                    qty = c.getDouble(c.getColumnIndexOrThrow("qty")), unit = s(c, "unit"),
                    rate = c.getLong(c.getColumnIndexOrThrow("rate")),
                    amount = c.getLong(c.getColumnIndexOrThrow("amount")),
                    taxRate = c.getDouble(c.getColumnIndexOrThrow("taxRate")),
                    taxAmount = c.getLong(c.getColumnIndexOrThrow("taxAmount")),
                    itemId = c.getLong(c.getColumnIndexOrThrow("itemId"))))
            }
        }
        return out
    }

    fun invoice(id: Long): Invoice? {
        readableDatabase.rawQuery("SELECT * FROM invoices WHERE id=?", arrayOf(id.toString())).use { c ->
            if (!c.moveToFirst()) return null
            val inv = invFrom(c)
            val lines = ArrayList<InvoiceLine>()
            readableDatabase.rawQuery("SELECT * FROM invoice_items WHERE invoiceId=? ORDER BY id", arrayOf(id.toString())).use { lc ->
                while (lc.moveToNext()) lines.add(
                    InvoiceLine(
                        descr = s(lc, "descr"), hsn = s(lc, "hsn"),
                        qty = lc.getDouble(lc.getColumnIndexOrThrow("qty")),
                        unit = s(lc, "unit"),
                        rate = lc.getLong(lc.getColumnIndexOrThrow("rate")),
                        amount = lc.getLong(lc.getColumnIndexOrThrow("amount")),
                        taxRate = lc.getDouble(lc.getColumnIndexOrThrow("taxRate")),
                        taxAmount = lc.getLong(lc.getColumnIndexOrThrow("taxAmount")),
                        serial = s(lc, "serial"), itemId = lc.getLong(lc.getColumnIndexOrThrow("itemId")),
                        overriddenBy = s(lc, "overriddenBy")
                    )
                )
            }
            inv.lines = lines
            val pays = ArrayList<Payment>()
            readableDatabase.rawQuery("SELECT mode, amount, ref FROM payments WHERE invoiceId=? ORDER BY id",
                arrayOf(id.toString())).use { pc ->
                while (pc.moveToNext()) pays.add(Payment(pc.getString(0) ?: "", pc.getLong(1), pc.getString(2) ?: ""))
            }
            inv.payments = pays
            return inv
        }
    }

    private fun invFrom(c: Cursor) = Invoice(
        id = c.getLong(c.getColumnIndexOrThrow("id")), number = s(c, "number"),
        ts = c.getLong(c.getColumnIndexOrThrow("ts")), customerName = s(c, "customerName"),
        customerPhone = s(c, "customerPhone"), customerGstin = s(c, "customerGstin"),
        paymentMode = s(c, "paymentMode"),
        subtotal = c.getLong(c.getColumnIndexOrThrow("subtotal")),
        discount = c.getLong(c.getColumnIndexOrThrow("discount")),
        taxable = c.getLong(c.getColumnIndexOrThrow("taxable")),
        cgst = c.getLong(c.getColumnIndexOrThrow("cgst")),
        sgst = c.getLong(c.getColumnIndexOrThrow("sgst")),
        igst = c.getLong(c.getColumnIndexOrThrow("igst")),
        roundOff = c.getLong(c.getColumnIndexOrThrow("roundOff")),
        grandTotal = c.getLong(c.getColumnIndexOrThrow("grandTotal")),
        notes = s(c, "notes"), createdBy = s(c, "createdBy"), status = s(c, "status"),
        uuid = s(c, "uuid"), deviceId = s(c, "deviceId"),
        customerId = cl(c, "customerId"), customerAddress = s(c, "customerAddress"),
        customerPhoto = s(c, "customerPhoto"), upiRef = s(c, "upiRef"),
        financeCompany = s(c, "financeCompany"), financeRef = s(c, "financeRef"),
        downPayment = cp(c, "downPayment"), downPaymentMode = s(c, "downPaymentMode"),
        financeAmount = cp(c, "financeAmount"), emiAmount = cp(c, "emiAmount"),
        emiMonths = cl(c, "emiMonths").toInt(), emiStart = cl(c, "emiStart"),
        voidReason = s(c, "voidReason"), voidNote = s(c, "voidNote"),
        voidAt = cl(c, "voidAt"), voidBy = s(c, "voidBy"),
        saleHead = s(c, "saleHead").ifBlank { "GOODS" }, gstRegime = s(c, "gstRegime"),
        schemeName = s(c, "schemeName"), brandDiscount = cp(c, "brandDiscount"), dealerDiscount = cp(c, "dealerDiscount"),
        schemeCompany = s(c, "schemeCompany"), upgradeCode = s(c, "upgradeCode"),
        outletId = cl(c, "outletId"),
        incomplete = c.getColumnIndex("incomplete").let { if (it < 0) false else c.getInt(it) == 1 },
        completedBy = s(c, "completedBy"),
        cashDeposit = s(c, "cashDeposit"),
        dutyFrom = s(c, "dutyFrom")
    )

    fun voidInvoice(id: Long, reason: String = "", note: String = "", by: String = ""): String? {
        // a filed month is a filed month: its bills do not get cancelled later
        var invTs = System.currentTimeMillis()
        readableDatabase.rawQuery("SELECT ts FROM invoices WHERE id=?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) invTs = c.getLong(0)
        }
        if (isLockedMonth(monthOf(invTs))) return monthOf(invTs) + " is locked \u2014 unlock the month before cancelling a bill in it"
        val db = writableDatabase
        db.beginTransaction()
        try {
            var number = ""
            readableDatabase.rawQuery("SELECT number FROM invoices WHERE id=?", arrayOf(id.toString())).use { c ->
                if (c.moveToFirst()) number = c.getString(0) ?: ""
            }
            db.execSQL("UPDATE invoices SET status='VOID', voidReason=?, voidNote=?, voidAt=?, voidBy=? WHERE id=?",
                arrayOf<Any>(reason, note, System.currentTimeMillis(), by, id))
            // a cancelled bill must not stand in the books
            clearPostings(db, "BILL", id.toString())
            audit("Bill cancelled", number + " \u2014 " + reason + (if (note.isNotBlank()) " (" + note + ")" else ""))
            readableDatabase.rawQuery("SELECT itemId, qty FROM invoice_items WHERE invoiceId=?", arrayOf(id.toString())).use { c ->
                while (c.moveToNext()) {
                    val iid = c.getLong(0); val q = c.getDouble(1)
                    if (iid <= 0) continue
                    db.execSQL("UPDATE items SET stock = stock + ? WHERE id=?", arrayOf<Any>(q, iid))
                    val sm = ContentValues().apply {
                        put("itemId", iid); put("ts", System.currentTimeMillis()); put("qty", q)
                        put("type", "VOID"); put("ref", number); put("note", "bill cancelled")
                    }
                    db.insert("stock_moves", null, sm)
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return null
    }


    // ---------------- ledger (P1S21) ----------------

    /**
     * Double-entry postings, in paise, so the day close has something to save against.
     *
     * Every entry is built so that its debits equal its credits before it is written:
     * the last line of each entry is whatever is left over, posted to Round off. A bill
     * can therefore never put a wrong number in the books — if the bill itself is odd
     * (an old row, a part payment, an overpayment), the oddness shows up as round off
     * instead of as an entry that does not balance.
     */
    private fun dayKey(ts: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ts))

    private fun postRaw(db: SQLiteDatabase, ts: Long, account: String,
                        debit: Long, credit: Long, refType: String, refId: String, note: String) {
        if (debit == 0L && credit == 0L) return
        val cv = ContentValues()
        cv.put("ts", ts); cv.put("day", dayKey(ts)); cv.put("accountCode", account)
        cv.put("debit", debit); cv.put("credit", credit)
        cv.put("refType", refType); cv.put("refId", refId); cv.put("note", note)
        cv.put("outletId", com.shopbill.erp.ui.Session.outletId)
        db.insert("ledger_postings", null, cv)
    }

    /** Posting the same bill twice replaces the entry rather than doubling it. */
    private fun clearPostings(db: SQLiteDatabase, refType: String, refId: String) {
        db.delete("ledger_postings", "refType=? AND refId=?", arrayOf(refType, refId))
    }

    private fun cashAccountFor(mode: String): String = when (mode) {
        "Cash" -> "CASH"
        "UPI" -> "UPI"
        "Card" -> "CARD"
        "Credit" -> "RECEIVABLE"
        "Finance" -> "FINANCE"
        else -> "CASH"
    }

    /** Posts one bill. Called inside saveInvoice's transaction, so a failed bill posts nothing. */
    private fun postBill(db: SQLiteDatabase, inv: Invoice, id: Long) {
        val ref = id.toString()
        clearPostings(db, "BILL", ref)
        var debitTotal = 0L
        for (pm in inv.payments) {
            if (pm.amount <= 0L) continue
            postRaw(db, inv.ts, cashAccountFor(pm.mode), pm.amount, 0L, "BILL", ref,
                inv.number + " " + pm.mode)
            debitTotal += pm.amount
        }
        val owed = inv.grandTotal - debitTotal
        if (owed > 0L) {
            postRaw(db, inv.ts, "RECEIVABLE", owed, 0L, "BILL", ref, inv.number + " unpaid")
            debitTotal += owed
        }
        val gst = inv.cgst + inv.sgst + inv.igst
        postRaw(db, inv.ts, "SALES", 0L, inv.taxable, "BILL", ref, inv.number)
        postRaw(db, inv.ts, "GST_OUT", 0L, gst, "BILL", ref, inv.number + " GST")
        // whatever the bill leaves over is round off, so the entry always balances
        val diff = debitTotal - inv.taxable - gst
        if (diff > 0L) postRaw(db, inv.ts, "ROUNDOFF", 0L, diff, "BILL", ref, inv.number + " round off")
        else if (diff < 0L) postRaw(db, inv.ts, "ROUNDOFF", -diff, 0L, "BILL", ref, inv.number + " round off")
    }

    private fun postPurchase(db: SQLiteDatabase, id: Long, ts: Long, total: Long,
                             taxable: Long, cgst: Long, sgst: Long, igst: Long, note: String) {
        val ref = id.toString()
        clearPostings(db, "PURCHASE", ref)
        val tax = cgst + sgst + igst
        postRaw(db, ts, "STOCK", taxable, 0L, "PURCHASE", ref, note)
        postRaw(db, ts, "GST_IN", tax, 0L, "PURCHASE", ref, note + " GST")
        postRaw(db, ts, "PAYABLE", 0L, total, "PURCHASE", ref, note)
        val diff = taxable + tax - total
        if (diff > 0L) postRaw(db, ts, "ROUNDOFF", 0L, diff, "PURCHASE", ref, note + " round off")
        else if (diff < 0L) postRaw(db, ts, "ROUNDOFF", -diff, 0L, "PURCHASE", ref, note + " round off")
    }

    private fun postKhata(db: SQLiteDatabase, id: Long, ts: Long, amount: Long, name: String) {
        val ref = id.toString()
        clearPostings(db, "KHATA", ref)
        postRaw(db, ts, "CASH", amount, 0L, "KHATA", ref, "Khata payment " + name)
        postRaw(db, ts, "RECEIVABLE", 0L, amount, "KHATA", ref, "Khata payment " + name)
    }

    /**
     * P1S21 upgrade: post everything already on file once, so a shop that has been
     * billing for a year does not open a ledger that starts at zero. Guarded by an
     * empty posting table, so it can only ever run once.
     */
    private fun backfillLedger(db: SQLiteDatabase) {
        val existing = db.rawQuery("SELECT COUNT(*) FROM ledger_postings", null).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
        if (existing > 0L) return
        var n = 0
        db.rawQuery("SELECT id FROM invoices WHERE IFNULL(status,'')<>'VOID' ORDER BY ts", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val inv = invoice(id) ?: continue
                postBill(db, inv, id)
                n++
            }
        }
        db.rawQuery("SELECT id, ts, amount, IFNULL(NULLIF(customerName,''),'Walk-in') FROM khata_payments ORDER BY ts", null).use { c ->
            while (c.moveToNext()) {
                postKhata(db, c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3) ?: "Walk-in")
                n++
            }
        }
        db.rawQuery("SELECT id, ts, total, IFNULL(taxable,0), IFNULL(cgst,0), IFNULL(sgst,0), IFNULL(igst,0), IFNULL(billNo,'') FROM purchases ORDER BY ts", null).use { c ->
            while (c.moveToNext()) {
                postPurchase(db, c.getLong(0), c.getLong(1), c.getLong(2), c.getLong(3),
                    c.getLong(4), c.getLong(5), c.getLong(6), "Purchase " + (c.getString(7) ?: ""))
                n++
            }
        }
        lastLedgerBackfill = "ledger backfill: $n document(s) posted"
        audit("Ledger opened", "$n document(s) posted from the bills already on file")
    }

    /**
     * Trial balance: code, name, kind, debit, credit, balance. Totals must cancel.
     *
     * The balance is shown in the account's own direction — a sale is money coming in,
     * so Sales reads as a positive figure rather than minus what it earned. Assets and
     * expenses are debit-natural; liabilities, income and equity are credit-natural.
     */
    fun ledgerTrial(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT a.code, a.name, a.kind,
                      IFNULL(SUM(p.debit),0), IFNULL(SUM(p.credit),0)
               FROM ledger_accounts a LEFT JOIN ledger_postings p ON p.accountCode = a.code
               GROUP BY a.code
               ORDER BY CASE a.kind WHEN 'ASSET' THEN 1 WHEN 'LIABILITY' THEN 2
                                    WHEN 'INCOME' THEN 3 ELSE 4 END, a.code""", null).use { c ->
            while (c.moveToNext()) {
                val d = c.getLong(3); val cr = c.getLong(4)
                val kind = c.getString(2) ?: ""
                val natural = if (kind == "LIABILITY" || kind == "INCOME" || kind == "EQUITY") cr - d else d - cr
                out.add(arrayOf(c.getString(0) ?: "", c.getString(1) ?: "", kind,
                    Money.fmt(d), Money.fmt(cr), Money.fmt(natural)))
            }
        }
        return out
    }

    /** Total debits and total credits across the whole ledger. Equal means the books balance. */
    fun ledgerTotals(): Array<Long> {
        readableDatabase.rawQuery(
            "SELECT IFNULL(SUM(debit),0), IFNULL(SUM(credit),0) FROM ledger_postings", null).use { c ->
            if (c.moveToFirst()) return arrayOf(c.getLong(0), c.getLong(1))
        }
        return arrayOf(0L, 0L)
    }

    /** The postings of one day, newest last: time, account, debit, credit, note. */
    fun ledgerDay(day: String): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            "SELECT ts, accountCode, debit, credit, IFNULL(note,'') FROM ledger_postings " +
                "WHERE day=? ORDER BY ts, id", arrayOf(day)).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(tsTime(c.getLong(0)), c.getString(1) ?: "",
                    if (c.getLong(2) > 0L) Money.fmt(c.getLong(2)) else "",
                    if (c.getLong(3) > 0L) Money.fmt(c.getLong(3)) else "",
                    c.getString(4) ?: ""))
            }
        }
        return out
    }

    /** Cash the drawer should hold from one day's postings. */
    fun cashForDay(day: String): Long {
        readableDatabase.rawQuery(
            "SELECT IFNULL(SUM(debit),0) - IFNULL(SUM(credit),0) FROM ledger_postings " +
                "WHERE accountCode='CASH' AND day=?", arrayOf(day)).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return 0L
    }


    /** Every posting between two timestamps: day, time, account, debit, credit, note. */
    fun ledgerRange(from: Long, to: Long, account: String = "", limit: Int = 2000): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        val args = ArrayList<String>()
        var sql = "SELECT ts, day, accountCode, debit, credit, IFNULL(note,'') FROM ledger_postings WHERE ts >= ? AND ts <= ?"
        args.add(from.toString()); args.add(to.toString())
        if (account.isNotBlank()) { sql += " AND accountCode=?"; args.add(account) }
        sql += " ORDER BY ts, id LIMIT $limit"
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(c.getString(1) ?: "", tsTime(c.getLong(0)), c.getString(2) ?: "",
                    Money.fmt(c.getLong(3)), Money.fmt(c.getLong(4)), c.getString(5) ?: "",
                    c.getLong(3).toString(), c.getLong(4).toString()))
            }
        }
        return out
    }

    /** Debits and credits for a period, so a day book can be proved to balance. */
    fun ledgerRangeTotals(from: Long, to: Long, account: String = ""): Array<Long> {
        val args = ArrayList<String>()
        var sql = "SELECT IFNULL(SUM(debit),0), IFNULL(SUM(credit),0) FROM ledger_postings WHERE ts >= ? AND ts <= ?"
        args.add(from.toString()); args.add(to.toString())
        if (account.isNotBlank()) { sql += " AND accountCode=?"; args.add(account) }
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            if (c.moveToFirst()) return arrayOf(c.getLong(0), c.getLong(1))
        }
        return arrayOf(0L, 0L)
    }

    /**
     * The cash book: what the drawer did, movement by movement, with a balance after
     * each one. Opening is everything before the period, so a shop that opens the book
     * mid-month still sees the right balance on the first line.
     */
    fun cashBook(from: Long, to: Long, limit: Int = 2000): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        var running = readableDatabase.rawQuery(
            "SELECT IFNULL(SUM(debit),0) - IFNULL(SUM(credit),0) FROM ledger_postings " +
                "WHERE accountCode='CASH' AND ts < ?", arrayOf(from.toString())).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
        out.add(arrayOf("", "", "Opening balance", "", "", Money.fmt(running), "0", "0"))
        readableDatabase.rawQuery(
            "SELECT ts, day, debit, credit, IFNULL(note,'') FROM ledger_postings " +
                "WHERE accountCode='CASH' AND ts >= ? AND ts <= ? ORDER BY ts, id LIMIT $limit",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                val d = c.getLong(2); val cr = c.getLong(3)
                running += d - cr
                out.add(arrayOf(c.getString(1) ?: "", tsTime(c.getLong(0)),
                    if (d > 0L) "Received" else "Paid out",
                    if (d > 0L) Money.fmt(d) else "", if (cr > 0L) Money.fmt(cr) else "",
                    Money.fmt(running), d.toString(), cr.toString()))
            }
        }
        out.add(arrayOf("", "", "Closing balance", "", "", Money.fmt(running), "0", "0"))
        return out
    }

    /** The workbook an accountant asks for: trial balance, day book and cash book. */
    fun ledgerWorkbook(from: Long, to: Long, label: String): List<com.shopbill.erp.util.Xlsx.Sheet> {
        val trial = ArrayList<List<Any?>>()
        for (a in ledgerTrial()) {
            trial.add(listOf(a[1], a[2], Money.p(a[3]), Money.p(a[4]), Money.p(a[5])))
        }
        val totals = ledgerTotals()
        trial.add(listOf("", "", "", "", ""))
        trial.add(listOf("Total debits", "", totals[0], totals[1], totals[0] - totals[1]))
        val tb = com.shopbill.erp.util.Xlsx.Sheet("Trial balance",
            listOf("Account", "Kind", "Debit", "Credit", "Balance"), trial, listOf(30, 12, 14, 14, 14))

        val day = ArrayList<List<Any?>>()
        // the workbook is the file of record: no silent cap on how much of the period it carries
        for (r in ledgerRange(from, to, "", 50000)) {
            day.add(listOf(r[0], r[1], r[2],
                if (r[6] != "0") r[6].toLong() else null,
                if (r[7] != "0") r[7].toLong() else null,
                r[5]))
        }
        val rt = ledgerRangeTotals(from, to)
        day.add(listOf("", "", "Total", rt[0], rt[1], if (rt[0] == rt[1]) "balanced" else "OUT OF BALANCE"))
        val db = com.shopbill.erp.util.Xlsx.Sheet("Day book",
            listOf("Day", "Time", "Account", "Debit", "Credit", "Note"), day, listOf(12, 8, 14, 14, 14, 40))

        val cash = ArrayList<List<Any?>>()
        for (r in cashBook(from, to, 50000)) {
            cash.add(listOf(r[0], r[1], r[2],
                if (r[6] != "0") r[6].toLong() else null,
                if (r[7] != "0") r[7].toLong() else null,
                if (r[5].isNotBlank()) Money.p(r[5]) else null))
        }
        val cb = com.shopbill.erp.util.Xlsx.Sheet("Cash book",
            listOf("Day", "Time", "What", "In", "Out", "Balance"), cash, listOf(12, 8, 20, 14, 14, 14))

        val head = ArrayList<List<Any?>>()
        head.add(listOf("Period", label))
        head.add(listOf("Total debits", totals[0]))
        head.add(listOf("Total credits", totals[1]))
        head.add(listOf("Balanced", if (totals[0] == totals[1]) "Yes" else "NO - out by " + Money.fmt(Math.abs(totals[0] - totals[1]))))
        head.add(listOf("Money is stored in paise; every figure here is rupees", ""))
        val sum = com.shopbill.erp.util.Xlsx.Sheet("Summary",
            listOf("Item", "Value"), head, listOf(24, 28))
        return listOf(sum, tb, db, cb)
    }

    /** The saved close for a day, or null: day, expected, counted, variance, bills, by, time. */
    fun dayClose(day: String): Array<String>? {
        readableDatabase.rawQuery(
            "SELECT day, expectedCash, countedCash, variance, bills, sales, IFNULL(byUser,''), ts, IFNULL(note,'') " +
                "FROM day_closes WHERE day=?", arrayOf(day)).use { c ->
            if (c.moveToNext()) return arrayOf(c.getString(0) ?: "", Money.fmt(c.getLong(1)),
                Money.fmt(c.getLong(2)), Money.fmt(c.getLong(3)), c.getInt(4).toString(),
                Money.fmt(c.getLong(5)), c.getString(6) ?: "", tsDateTime(c.getLong(7)), c.getString(8) ?: "")
        }
        return null
    }

    /**
     * Saves the close of a day and trues the drawer up in the ledger: the difference
     * between what should be there and what is there becomes cash over or short.
     * Closing the same day twice replaces the earlier close instead of adding to it.
     */
    fun saveDayClose(day: String, counted: Long, by: String, note: String = ""): Long {
        if (isLockedMonth(monthOf(day))) {
            throw IllegalStateException(monthOf(day) + " is locked \u2014 unlock it before closing a day in it")
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            // drop the previous close first: its variance posting must not be read back
            // as if the drawer already held it, or closing twice drifts by the old gap
            clearPostings(db, "CLOSE", day)
            val expected = cashForDay(day)
            val variance = counted - expected
            // the day's bills, by timestamp range: no SQL date function, no timezone guess
            val start = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(day)?.time ?: 0L
            val end = start + 24L * 3600 * 1000
            val bills = db.rawQuery("SELECT COUNT(*) FROM invoices WHERE status<>'VOID' AND ts >= ? AND ts < ?",
                arrayOf(start.toString(), end.toString())).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
            val sales = db.rawQuery("SELECT IFNULL(SUM(grandTotal),0) FROM invoices WHERE status<>'VOID' AND ts >= ? AND ts < ?",
                arrayOf(start.toString(), end.toString())).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
            if (variance != 0L) {
                if (variance > 0L) {
                    postRaw(db, System.currentTimeMillis(), "CASH", variance, 0L, "CLOSE", day, "Day close over")
                    postRaw(db, System.currentTimeMillis(), "CASH_VAR", 0L, variance, "CLOSE", day, "Day close over")
                } else {
                    postRaw(db, System.currentTimeMillis(), "CASH_VAR", -variance, 0L, "CLOSE", day, "Day close short")
                    postRaw(db, System.currentTimeMillis(), "CASH", 0L, -variance, "CLOSE", day, "Day close short")
                }
            }
            val cv = ContentValues()
            cv.put("day", day); cv.put("ts", System.currentTimeMillis())
            cv.put("expectedCash", expected); cv.put("countedCash", counted); cv.put("variance", variance)
            cv.put("bills", bills); cv.put("sales", sales); cv.put("byUser", by); cv.put("note", note)
            db.insertWithOnConflict("day_closes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
            return variance
        } finally { db.endTransaction() }
    }


    // ---------------- repack (P2S1) ----------------

    /**
     * Turns a quantity of one item into a quantity of another, carrying the cost across.
     *
     * A 50 kg bag at 2,000 becomes fifty 1 kg packets at 40 each, and the shop's stock
     * value does not move by a paisa. Nothing posts to the ledger on purpose: the ledger
     * tracks value, and a repack changes the shape of the stock, not its worth.
     *
     * Returns null when it worked, or a sentence for the shopkeeper when it did not.
     */
    fun repack(fromId: Long, fromQty: Double, toId: Long, toQty: Double,
               note: String = "", by: String = ""): String? {
        if (fromId <= 0L || toId <= 0L) return "Pick both items first"
        if (fromId == toId) return "The item cannot be repacked into itself"
        if (fromQty <= 0.0) return "How much are you taking out?"
        if (toQty <= 0.0) return "How much does that make?"
        val db = writableDatabase
        db.beginTransaction()
        try {
            val from = item(fromId) ?: return "That item is no longer in the list"
            val to = item(toId) ?: return "That item is no longer in the list"
            if (from.stock + 0.0001 < fromQty) {
                return "Only " + Money.qty(from.stock) + " " + from.unit + " of " + from.name + " in stock"
            }
            // the money that is being moved: what those units cost, to the paisa
            val value = Money.mul(from.cost, fromQty)
            val newCost = Math.round(value.toDouble() / toQty)
            // if the target already holds stock, the cost is a weighted average of the two
            val blended = if (to.stock > 0.0) {
                val held = Money.mul(to.cost, to.stock)
                Math.round((held + value).toDouble() / (to.stock + toQty))
            } else newCost
            db.execSQL("UPDATE items SET stock = stock - ? WHERE id=?", arrayOf<Any>(fromQty, fromId))
            db.execSQL("UPDATE items SET stock = stock + ?, cost = ?, landing = ? WHERE id=?",
                arrayOf<Any>(toQty, blended, blended, toId))
            val now = System.currentTimeMillis()
            for (mv in listOf(Triple(fromId, -fromQty, "REPACK OUT"), Triple(toId, toQty, "REPACK IN"))) {
                val cv = ContentValues()
                cv.put("itemId", mv.first); cv.put("ts", now); cv.put("qty", mv.second)
                cv.put("type", mv.third)
                cv.put("ref", from.name + " \u2192 " + to.name)
                cv.put("note", note)
                db.insert("stock_moves", null, cv)
            }
            val cv = ContentValues()
            cv.put("ts", now); cv.put("fromItemId", fromId); cv.put("fromName", from.fullName())
            cv.put("fromQty", fromQty); cv.put("toItemId", toId); cv.put("toName", to.fullName())
            cv.put("toQty", toQty); cv.put("unitCost", blended); cv.put("value", value)
            cv.put("wastage", 0.0); cv.put("byUser", by.ifBlank { com.shopbill.erp.ui.Session.user })
            cv.put("note", note)
            db.insert("repacks", null, cv)
            db.setTransactionSuccessful()
            audit("Repack", Money.qty(fromQty) + " " + from.unit + " " + from.fullName() + " \u2192 " +
                Money.qty(toQty) + " " + to.unit + " " + to.fullName() + " at \u20B9" + Money.fmt(blended) + " each")
            return null
        } catch (e: Exception) {
            return "Could not repack: " + (e.message ?: "")
        } finally { db.endTransaction() }
    }

    /** What a repack would cost per unit, shown before anything is written. */
    fun repackPreview(fromId: Long, fromQty: Double, toId: Long, toQty: Double): Array<Long> {
        val from = item(fromId) ?: return arrayOf(0L, 0L)
        val to = item(toId) ?: return arrayOf(0L, 0L)
        if (fromQty <= 0.0 || toQty <= 0.0) return arrayOf(0L, 0L)
        val value = Money.mul(from.cost, fromQty)
        val blended = if (to.stock > 0.0) {
            val held = Money.mul(to.cost, to.stock)
            Math.round((held + value).toDouble() / (to.stock + toQty))
        } else Math.round(value.toDouble() / toQty)
        return arrayOf(value, blended)
    }

    /** The last few repacks: what, when, by whom. */
    fun repacks(limit: Int = 20): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            "SELECT ts, IFNULL(fromName,''), fromQty, IFNULL(toName,''), toQty, unitCost, IFNULL(byUser,''), IFNULL(note,'') " +
                "FROM repacks ORDER BY ts DESC LIMIT $limit", null).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(tsDateTime(c.getLong(0)), c.getString(1) ?: "", Money.qty(c.getDouble(2)),
                    c.getString(3) ?: "", Money.qty(c.getDouble(4)), Money.fmt(c.getLong(5)),
                    c.getString(6) ?: "", c.getString(7) ?: ""))
            }
        }
        return out
    }


    // ---------------- locked periods and opening balances (P2S2) ----------------

    /** yyyy-MM of a posting day, so a lock can name a month. */
    private fun monthOf(day: String): String = if (day.length >= 7) day.substring(0, 7) else day

    /** The month a timestamp falls in, in the same local calendar the ledger uses. */
    fun monthOf(ts: Long): String = monthOf(dayKey(ts))

    /** Is this month locked? A locked month is a filed month: it cannot be rewritten. */
    fun isLockedMonth(month: String): Boolean {
        readableDatabase.rawQuery("SELECT 1 FROM period_locks WHERE month=?", arrayOf(month)).use { c ->
            return c.moveToFirst()
        }
    }

    /** month, locked at, by whom, note. */
    fun lockedMonths(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            "SELECT month, IFNULL(lockedAt,0), IFNULL(byUser,''), IFNULL(note,'') FROM period_locks ORDER BY month DESC",
            null).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(c.getString(0) ?: "", tsDateTime(c.getLong(1)), c.getString(2) ?: "", c.getString(3) ?: ""))
            }
        }
        return out
    }

    /**
     * Locks a month that has ended. The current month and anything later are refused:
     * a shop that locks the month it is still billing in would stop its own counter.
     */
    fun lockMonth(month: String, by: String, note: String = ""): String? {
        if (month.isBlank()) return "Which month?"
        if (month >= monthOf(System.currentTimeMillis())) {
            return "Only a month that has ended can be locked \u2014 " + month + " is still running"
        }
        val cv = ContentValues()
        cv.put("month", month); cv.put("lockedAt", System.currentTimeMillis())
        cv.put("byUser", by); cv.put("note", note)
        writableDatabase.insertWithOnConflict("period_locks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        audit("Period locked", month + (if (note.isNotBlank()) " \u2014 " + note else ""))
        return null
    }

    fun unlockMonth(month: String, by: String): String? {
        val n = writableDatabase.delete("period_locks", "month=?", arrayOf(month))
        if (n <= 0) return "That month is not locked"
        audit("Period unlocked", month + " by " + by)
        return null
    }

    /** What the shop already had when it started using the app: cash, bank, stock, dues. */
    fun openingBalances(): Array<Long> {
        readableDatabase.rawQuery(
            "SELECT IFNULL(cash,0), IFNULL(bank,0), IFNULL(stock,0), IFNULL(receivable,0), IFNULL(payable,0), " +
                "IFNULL(ts,0), IFNULL(byUser,'') FROM opening_balances WHERE id=1", null).use { c ->
            if (c.moveToNext()) return arrayOf(c.getLong(0), c.getLong(1), c.getLong(2),
                c.getLong(3), c.getLong(4), c.getLong(5))
        }
        return arrayOf(0L, 0L, 0L, 0L, 0L, 0L)
    }

    /** The first day of the financial year the opening entry is dated to (1 April in India). */
    fun financialYearStart(now: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.set(Calendar.MONTH, Calendar.APRIL)
        c.set(Calendar.DAY_OF_MONTH, 1)
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        if (c.timeInMillis > now) c.add(Calendar.YEAR, -1)
        return c.timeInMillis
    }

    /**
     * Writes the opening entry once, as one balanced posting: what the shop held on one
     * side, and an equity line for the difference on the other. Re-saving replaces it,
     * unless the month it belongs to has been locked.
     */
    fun saveOpeningBalances(cash: Long, bank: Long, stock: Long, receivable: Long,
                            payable: Long, by: String): String? {
        if (cash < 0 || bank < 0 || stock < 0 || receivable < 0 || payable < 0) return "Amounts cannot be negative"
        val ts = financialYearStart()
        val day = dayKey(ts)
        if (isLockedMonth(monthOf(day))) return day.substring(0, 7) + " is locked \u2014 unlock it before changing the opening balances"
        val db = writableDatabase
        db.beginTransaction()
        try {
            clearPostings(db, "OPENING", "1")
            val debits = cash + bank + stock + receivable
            val credits = payable
            postRaw(db, ts, "CASH", cash, 0L, "OPENING", "1", "Opening cash")
            postRaw(db, ts, "UPI", bank, 0L, "OPENING", "1", "Opening bank")
            postRaw(db, ts, "STOCK", stock, 0L, "OPENING", "1", "Opening stock")
            postRaw(db, ts, "RECEIVABLE", receivable, 0L, "OPENING", "1", "Opening customer dues")
            postRaw(db, ts, "PAYABLE", 0L, payable, "OPENING", "1", "Opening supplier dues")
            // the difference is what the shop was already worth, so the entry balances
            val equity = debits - credits
            if (equity > 0L) postRaw(db, ts, "OPENING", 0L, equity, "OPENING", "1", "Opening capital")
            else if (equity < 0L) postRaw(db, ts, "OPENING", -equity, 0L, "OPENING", "1", "Opening capital")
            val cv = ContentValues()
            cv.put("id", 1); cv.put("ts", ts); cv.put("cash", cash); cv.put("bank", bank)
            cv.put("stock", stock); cv.put("receivable", receivable); cv.put("payable", payable)
            cv.put("byUser", by)
            db.insertWithOnConflict("opening_balances", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
            audit("Opening balances", "cash " + Money.fmt(cash) + ", bank " + Money.fmt(bank) +
                ", stock " + Money.fmt(stock) + ", dues in " + Money.fmt(receivable) +
                ", dues out " + Money.fmt(payable))
            return null
        } catch (e: Exception) {
            return "Could not save: " + (e.message ?: "")
        } finally { db.endTransaction() }
    }



    // ---------------- supplier payments (P2S4) ----------------

    private fun postSupplierPayment(db: SQLiteDatabase, id: Long, ts: Long, amount: Long, name: String, mode: String) {
        val ref = id.toString()
        clearPostings(db, "SUPPLIER", ref)
        postRaw(db, ts, "PAYABLE", amount, 0L, "SUPPLIER", ref, "Paid " + name)
        postRaw(db, ts, cashAccountFor(mode), 0L, amount, "SUPPLIER", ref, "Paid " + name + " by " + mode)
    }

    /** Records money paid to a distributor. Refuses a locked month, like every other posting. */
    fun paySupplier(name: String, amount: Long, mode: String = "Cash", note: String = "",
                    by: String = ""): String? {
        val key = name.trim()
        if (key.isBlank()) return "Which supplier?"
        if (amount <= 0L) return "How much was paid?"
        val now = System.currentTimeMillis()
        if (isLockedMonth(monthOf(now))) return monthOf(now) + " is locked"
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues()
            cv.put("ts", now); cv.put("supplierKey", key); cv.put("supplierName", key)
            cv.put("amount", amount); cv.put("mode", mode); cv.put("note", note)
            cv.put("byUser", by.ifBlank { com.shopbill.erp.ui.Session.user })
            val id = db.insert("supplier_payments", null, cv)
            postSupplierPayment(db, id, now, amount, key, mode)
            db.setTransactionSuccessful()
            audit("Supplier payment", key + " \u20B9" + Money.fmt(amount) + " by " + mode)
            return null
        } catch (e: Exception) {
            return "Could not save the payment: " + (e.message ?: "")
        } finally { db.endTransaction() }
    }

    /** What each distributor is still owed: name, billed, paid, balance. */
    fun supplierBalances(): List<Array<String>> {
        val billed = LinkedHashMap<String, Long>()
        readableDatabase.rawQuery(
            "SELECT IFNULL(NULLIF(supplier,''),'Unnamed'), SUM(total) FROM purchases GROUP BY 1", null).use { c ->
            while (c.moveToNext()) billed[c.getString(0) ?: "Unnamed"] = c.getLong(1)
        }
        val paid = HashMap<String, Long>()
        readableDatabase.rawQuery(
            "SELECT supplierKey, SUM(amount) FROM supplier_payments GROUP BY 1", null).use { c ->
            while (c.moveToNext()) paid[c.getString(0)] = c.getLong(1)
        }
        val out = ArrayList<Array<String>>()
        for ((k, b) in billed) {
            val p = paid[k] ?: 0L
            out.add(arrayOf(k, Money.fmt(b), Money.fmt(p), Money.fmt(b - p)))
        }
        out.sortByDescending { Money.p(it[3]) }
        return out
    }

    /** One distributor's statement: purchases in, payments out, balance after each line. */
    fun supplierStatement(key: String): List<Array<String>> {
        val rows = ArrayList<Triple<Long, String, Long>>()
        readableDatabase.rawQuery(
            "SELECT ts, IFNULL(billNo,''), total FROM purchases WHERE IFNULL(NULLIF(supplier,''),'Unnamed')=?",
            arrayOf(key)).use { c ->
            while (c.moveToNext()) rows.add(Triple(c.getLong(0), "Bill " + (c.getString(1) ?: ""), c.getLong(2)))
        }
        readableDatabase.rawQuery(
            "SELECT ts, amount, IFNULL(mode,'') FROM supplier_payments WHERE supplierKey=?", arrayOf(key)).use { c ->
            while (c.moveToNext()) rows.add(Triple(c.getLong(0), "Paid by " + (c.getString(2) ?: "Cash"), -c.getLong(1)))
        }
        rows.sortBy { it.first }
        val out = ArrayList<Array<String>>()
        var bal = 0L
        for (r in rows) {
            bal += r.third
            out.add(arrayOf(tsDate(r.first), r.second,
                if (r.third > 0L) Money.fmt(r.third) else "", if (r.third < 0L) Money.fmt(-r.third) else "",
                Money.fmt(bal)))
        }
        return out
    }



    // ---------------- batches and FEFO (P3S1) ----------------

    /**
     * Takes a quantity out of an item's batches, earliest expiry first.
     *
     * Only runs for an item that actually has batches: an item nobody gave an expiry to
     * is sold from stock as before, untouched. When the batches cannot cover the sale the
     * shortfall is left alone rather than invented — the shelf figure is already the
     * authority on whether the shop had the goods.
     */
    private fun consumeBatches(db: SQLiteDatabase, itemId: Long, qty: Double) {
        if (itemId <= 0L || qty <= 0.0) return
        val rows = ArrayList<Pair<Long, Double>>()   // batch id, remaining qty
        db.rawQuery("SELECT id, qty FROM item_batches WHERE itemId=? AND qty > 0 " +
            "ORDER BY CASE WHEN IFNULL(expiry,'')='' THEN 1 ELSE 0 END, expiry, id",
            arrayOf(itemId.toString())).use { c ->
            while (c.moveToNext()) rows.add(c.getLong(0) to c.getDouble(1))
        }
        if (rows.isEmpty()) return
        var left = qty
        for ((id, have) in rows) {
            if (left <= 0.0) break
            val used = Math.min(left, have)
            db.execSQL("UPDATE item_batches SET qty = qty - ? WHERE id=?", arrayOf<Any>(used, id))
            left -= used
        }
    }

    /** Batches that are close to their date, soonest first: batch, item, expiry, qty, value. */
    fun expiringSoon(days: Int = 30): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        val until = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, days) }
        val untilText = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(until.time)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        readableDatabase.rawQuery(
            """SELECT b.batchNo, it.name, it.unit, b.expiry, b.qty, b.cost, it.id, b.id
               FROM item_batches b JOIN items it ON it.id = b.itemId
               WHERE b.qty > 0 AND IFNULL(b.expiry,'') <> '' AND b.expiry <= ?
               ORDER BY b.expiry, it.name""", arrayOf(untilText)).use { c ->
            while (c.moveToNext()) {
                val expiry = c.getString(3) ?: ""
                val qty = c.getDouble(4)
                val cost = c.getLong(5)
                out.add(arrayOf(c.getString(0) ?: "", c.getString(1) ?: "", c.getString(2) ?: "",
                    expiry, Money.qty(qty), Money.fmt(Money.mul(cost, qty)),
                    if (expiry < today) "EXPIRED" else "soon",
                    c.getLong(6).toString(), c.getLong(7).toString()))
            }
        }
        return out
    }

    /**
     * The lines a label sheet is built from: one per batch of an item, or one for the item
     * itself when it has no batches. name, batch, expiry, rate, mrp, barcode, qty.
     */
    fun labelSpecs(itemId: Long): List<Array<String>> {
        val it = item(itemId) ?: return emptyList()
        val out = ArrayList<Array<String>>()
        val batches = try { batches(itemId) } catch (e: Exception) { emptyList<Batch>() }
        val live = batches.filter { it.qty > 0 }
        if (live.isEmpty()) {
            out.add(arrayOf(it.fullName(), "", "", Money.fmt(it.rate), Money.fmt(it.mrp),
                it.barcode, Money.qty(it.stock)))
        } else {
            for (b in live.sortedBy { it.expiry }) {
                out.add(arrayOf(it.fullName(), b.batchNo, b.expiry, Money.fmt(it.rate),
                    Money.fmt(it.mrp), it.barcode, Money.qty(b.qty)))
            }
        }
        return out
    }

    /** Records one batch against an item, from a purchase line that carried a date. */
    fun addBatchFromPurchase(itemId: Long, batchNo: String, expiry: String, qty: Double, cost: Long): Long {
        if (itemId <= 0L || qty <= 0.0) return 0L
        return addBatch(Batch(outletId = com.shopbill.erp.ui.Session.outletId, itemId = itemId,
            batchNo = batchNo.ifBlank { "B" + System.currentTimeMillis().toString().takeLast(6) },
            expiry = expiry, qty = qty, cost = cost))
    }





    /**
     * P6S1: the whole shop in one set of numbers.
     *
     * Every figure here is read from the function that owns it, not recalculated, so the
     * dashboard cannot disagree with the screen it summarises. Returns today's sales,
     * today's bills, cash expected in the drawer, stock at cost, customers owing,
     * suppliers owed, the month's net GST, ledger debits, ledger credits and calls open.
     */
    fun ownerSnapshot(): Array<Long> {
        val now = System.currentTimeMillis()
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val dayStart = c.timeInMillis
        val day = dayKey(dayStart)
        val month = monthOf(day)
        val sales = salesBetween(dayStart, now)
        val bills = billCountBetween(dayStart, now).toLong()
        val cash = cashForDay(day)
        val stock = stockValue()
        var owing = 0L
        for (r in customerBalances()) owing += Money.p(r[4])
        var owed = 0L
        for (r in supplierBalances()) owed += Money.p(r[3])
        val tax = taxReconciliation(month)
        val totals = ledgerTotals()
        val route = routeSummary(day)
        return arrayOf(sales, bills, cash, stock, owing, owed, tax[0] - tax[2], totals[0], totals[1],
            route[0] - route[1])
    }

    /**
     * P6S2: what this app does not do, in the app's own words.
     *
     * Kept as data rather than as a screen of prose so it can be checked: a limit that has
     * since been built is removed from here, and the test fails if a resolved one is still
     * being advertised. A shopkeeper should learn a gap from this list, not from a customer
     * standing at the counter.
     */
    fun knownLimits(): List<Array<String>> = listOf(
        arrayOf("Printing", "No Bluetooth ESC/POS printing. Receipts are PDFs you share or print from the phone.",
            "Use the share or print button after saving a bill."),
        arrayOf("Printing", "Labels print on A4 sheets, three across and eight down, not on a roll printer.",
            "Use an A4 sticker sheet; a roll printer needs its own driver."),
        arrayOf("GST", "No e-invoice or IRN generation, and no GSTR-2B import from the portal.",
            "File on the GST portal; this app gives you the working sheet, not the filing."),
        arrayOf("GST", "The input credit figure is what you recorded, not what the portal says the supplier filed.",
            "Reconcile against GSTR-2B before claiming, as the Reconcile screen says."),
        arrayOf("Money", "No credit limit per customer: a khata balance can grow without a stop.",
            "Watch the Ageing screen; a limit is a policy the app does not enforce."),
        arrayOf("Money", "Ageing buckets are fixed at 30, 60 and 90 days.",
            "If your trade needs different buckets, that is a change to ask for."),
        arrayOf("Money", "Payments to distributors are entered by hand; there is no bank feed or cheque clearing.",
            "Record each payment on the Reconcile screen when you make it."),
        arrayOf("Data", "One device is the truth. Two phones on the same shop sync over the LAN, not through a server.",
            "Keep one phone as the owner's and sync deliberately; a mixed-version pair is not safe."),
        arrayOf("Data", "No cloud backup. The backup file goes wherever you save it.",
            "Back up to a drive you own, and keep the file off the phone."),
        arrayOf("Data", "A month that has been locked cannot be rewritten without unlocking it first.",
            "Unlock from Books setup; the unlock is recorded against your name."),
        arrayOf("Stock", "Repack and production carry cost across; they do not re-value stock to a market price.",
            "A revaluation is an accountant's entry, not a shop-floor one.")
    )

    /**
     * P6S4: the shop's own integrity check, in one list.
     *
     * Every line is something that would be wrong in a way a bill could not reveal: books
     * that do not balance, money stored as a decimal, stock worth more than the items add
     * up to, batches claiming more than the shelf holds, a ledger entry without its
     * document. Run before a year end or a hand-over; a failing line is a defect to
     * report, not a rounding difference.
     */
    fun verifyAll(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        fun add(name: String, ok: Boolean, detail: String) {
            out.add(arrayOf(name, if (ok) "ok" else "FAILED", detail))
        }

        val t = ledgerTotals()
        add("Books balance", t[0] == t[1], "Dr " + Money.fmt(t[0]) + " = Cr " + Money.fmt(t[1]))

        var badRefs = 0
        readableDatabase.rawQuery(
            """SELECT refType, refId, SUM(debit), SUM(credit) FROM ledger_postings
               GROUP BY refType, refId HAVING SUM(debit) <> SUM(credit)""", null).use { c ->
            while (c.moveToNext()) badRefs++
        }
        add("Every entry balances on its own", badRefs == 0, badRefs.toString() + " unbalanced")

        var decimals = 0
        readableDatabase.rawQuery(
            """SELECT COUNT(*) FROM ledger_postings WHERE typeof(debit) <> 'integer' OR typeof(credit) <> 'integer'""",
            null).use { c -> if (c.moveToFirst()) decimals = c.getInt(0) }
        add("Money is stored as whole paise", decimals == 0, decimals.toString() + " values not integer")

        var shelf = 0L
        readableDatabase.rawQuery("SELECT IFNULL(SUM(CAST(ROUND(stock * cost) AS INTEGER)),0) FROM items WHERE active=1",
            null).use { c -> if (c.moveToFirst()) shelf = c.getLong(0) }
        val stock = stockValue()
        val gap = if (shelf > stock) shelf - stock else stock - shelf
        add("Stock value adds up", gap <= 1L, "report " + Money.fmt(stock) + ", shelf " + Money.fmt(shelf))

        var negative = 0
        readableDatabase.rawQuery("SELECT COUNT(*) FROM items WHERE stock < -0.0001", null).use { c ->
            if (c.moveToFirst()) negative = c.getInt(0)
        }
        add("No item is below zero", negative == 0, negative.toString() + " items negative")

        var overBatch = 0
        var worst = ""
        readableDatabase.rawQuery(
            """SELECT COUNT(*) FROM item_batches b JOIN items it ON it.id=b.itemId
               WHERE b.qty > it.stock + 0.0001""", null).use { c ->
            if (c.moveToFirst()) overBatch = c.getInt(0)
        }
        if (overBatch > 0) {
            // name the offender: a count tells you something is wrong, a name tells you where
            readableDatabase.rawQuery(
                """SELECT it.name, IFNULL(b.batchNo,''), b.qty, it.stock FROM item_batches b
                   JOIN items it ON it.id=b.itemId WHERE b.qty > it.stock + 0.0001 LIMIT 1""", null).use { c ->
                if (c.moveToFirst()) worst = ": " + (c.getString(0) ?: "") +
                    (if ((c.getString(1) ?: "").isNotBlank()) " batch " + c.getString(1) else "") +
                    " holds " + Money.qty(c.getDouble(2)) + ", shelf says " + Money.qty(c.getDouble(3))
            }
        }
        add("Batches do not exceed the shelf", overBatch == 0, overBatch.toString() + " batches over" + worst)

        var orphans = 0
        readableDatabase.rawQuery(
            """SELECT COUNT(*) FROM ledger_postings p WHERE p.refType='BILL'
               AND NOT EXISTS (SELECT 1 FROM invoices i WHERE CAST(i.id AS TEXT) = p.refId)""", null).use { c ->
            if (c.moveToFirst()) orphans = c.getInt(0)
        }
        add("Every bill entry has its bill", orphans == 0, orphans.toString() + " orphans")
        return out
    }

    // ---------------- routes and beats (P5S2) ----------------

    /** The route for a day, made fresh each time: stops in the order they were added. */
    fun saveRoute(day: String, name: String, stops: List<Triple<String, String, String>>, by: String = ""): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("route_stops", "routeId IN (SELECT id FROM routes WHERE day=? AND name=?)", arrayOf(day, name))
            db.delete("routes", "day=? AND name=?", arrayOf(day, name))
            val cv = ContentValues()
            cv.put("day", day); cv.put("name", name); cv.put("createdAt", System.currentTimeMillis())
            cv.put("byUser", by.ifBlank { com.shopbill.erp.ui.Session.user })
            val id = db.insert("routes", null, cv)
            stops.forEachIndexed { i, st ->
                val sc = ContentValues()
                sc.put("routeId", id); sc.put("seq", i + 1); sc.put("partyKey", st.first)
                sc.put("partyName", st.second); sc.put("address", st.third); sc.put("done", 0)
                db.insert("route_stops", null, sc)
            }
            db.setTransactionSuccessful()
            return id
        } finally { db.endTransaction() }
    }

    /** Routes on file for a day: id, name, stops, done. */
    fun routes(day: String): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT r.id, r.name, COUNT(s.id), IFNULL(SUM(CASE WHEN s.done=1 THEN 1 ELSE 0 END),0)
               FROM routes r LEFT JOIN route_stops s ON s.routeId = r.id
               WHERE r.day=? GROUP BY r.id ORDER BY r.id""", arrayOf(day)).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(c.getLong(0).toString(), c.getString(1) ?: "", c.getInt(2).toString(),
                    c.getInt(3).toString()))
            }
        }
        return out
    }

    /** The calls on a route, in order: seq, party, name, address, done. */
    fun routeStops(routeId: Long): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            "SELECT seq, partyKey, partyName, IFNULL(address,''), IFNULL(done,0), id FROM route_stops " +
                "WHERE routeId=? ORDER BY seq", arrayOf(routeId.toString())).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(c.getInt(0).toString(), c.getString(1) ?: "", c.getString(2) ?: "",
                    c.getString(3) ?: "", if (c.getInt(4) == 1) "done" else "open",
                    c.getLong(5).toString()))
            }
        }
        return out
    }

    fun markStopDone(stopId: Long, done: Boolean) {
        writableDatabase.execSQL("UPDATE route_stops SET done=? WHERE id=?",
            arrayOf<Any>(if (done) 1 else 0, stopId))
    }


    /** Stops, stops done and money collected from the route's parties today. */
    fun routeSummary(day: String): Array<Long> {
        var stops = 0L; var done = 0L
        readableDatabase.rawQuery(
            """SELECT COUNT(s.id), IFNULL(SUM(CASE WHEN s.done=1 THEN 1 ELSE 0 END),0)
               FROM route_stops s JOIN routes r ON r.id = s.routeId WHERE r.day=?""", arrayOf(day)).use { c ->
            if (c.moveToFirst()) { stops = c.getLong(0); done = c.getLong(1) }
        }
        var collected = 0L
        val start = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(day)?.time ?: 0L
        val end = start + 24L * 3600 * 1000
        readableDatabase.rawQuery(
            """SELECT IFNULL(SUM(p.amount),0) FROM khata_payments p
               WHERE p.ts >= ? AND p.ts < ? AND p.customerKey IN
                 (SELECT s.partyKey FROM route_stops s JOIN routes r ON r.id = s.routeId WHERE r.day=?)""",
            arrayOf(start.toString(), end.toString(), day)).use { c ->
            if (c.moveToFirst()) collected = c.getLong(0)
        }
        return arrayOf(stops, done, collected)
    }

    /** The route workbook: every call, in order, with what it was worth and whether it happened. */
    fun routeWorkbook(day: String): List<com.shopbill.erp.util.Xlsx.Sheet> {
        val rows = ArrayList<List<Any?>>()
        val sum = routeSummary(day)
        for (r in routes(day)) {
            for (s in routeStops(r[0].toLong())) {
                rows.add(listOf(r[1], s[0], s[2], s[3], s[4],
                    routeStopDue(s[1]), if (s[4] == "done") "yes" else "no"))
            }
        }
        rows.add(listOf("", "", "Total", "", "", "", sum[1].toString() + " of " + sum[0] + " done, collected " + Money.fmt(sum[2])))
        return listOf(com.shopbill.erp.util.Xlsx.Sheet("Route $day",
            listOf("Route", "#", "Party", "Address", "Status", "Owes", "Called"), rows,
            listOf(14, 6, 26, 30, 10, 14, 12)))
    }

    /** What each stop on a route still owes, so the call has a reason. */
    fun routeStopDue(partyKey: String): Long {
        val row = customerBalances().firstOrNull { it[0] == partyKey } ?: return 0L
        return Money.p(row[4])
    }

    // ---------------- party price slabs (P5S1) ----------------

    /** The tiers a party has for one item: minimum quantity, rate. Cheapest tier first. */
    fun partySlabs(partyKey: String, itemId: Long): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            "SELECT minQty, rate FROM party_slabs WHERE partyKey=? AND itemId=? ORDER BY minQty DESC",
            arrayOf(partyKey, itemId.toString())).use { c ->
            while (c.moveToNext()) out.add(arrayOf(Money.qty(c.getDouble(0)), Money.fmt(c.getLong(1))))
        }
        return out
    }

    /** Every slab on file for a party, item by item: item, min qty, rate. */
    fun partySlabs(partyKey: String): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT s.itemId, IFNULL(it.name,'?'), s.minQty, s.rate FROM party_slabs s
               LEFT JOIN items it ON it.id = s.itemId WHERE s.partyKey=? ORDER BY it.name, s.minQty DESC""",
            arrayOf(partyKey)).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(c.getLong(0).toString(), c.getString(1) ?: "?",
                    Money.qty(c.getDouble(2)), Money.fmt(c.getLong(3))))
            }
        }
        return out
    }

    /** Adds or replaces one tier. A rate above MRP is refused: that is an offence. */
    fun savePartySlab(partyKey: String, itemId: Long, minQty: Double, rate: Long): String? {
        if (partyKey.isBlank()) return "Which party?"
        if (itemId <= 0L) return "Which item?"
        if (minQty <= 0.0) return "From how many?"
        if (rate <= 0L) return "What rate?"
        val it = item(itemId) ?: return "That item is no longer in the list"
        if (it.mrp > 0L && rate > it.mrp) return "Above MRP \u20B9" + Money.fmt(it.mrp) + " is not allowed"
        val cv = ContentValues()
        cv.put("partyKey", partyKey); cv.put("itemId", itemId)
        cv.put("minQty", minQty); cv.put("rate", rate); cv.put("updatedAt", System.currentTimeMillis())
        // one tier per quantity: saving the same threshold twice replaces it
        writableDatabase.delete("party_slabs", "partyKey=? AND itemId=? AND minQty=?",
            arrayOf(partyKey, itemId.toString(), minQty.toString()))
        writableDatabase.insert("party_slabs", null, cv)
        return null
    }

    fun deletePartySlabs(partyKey: String, itemId: Long) {
        writableDatabase.delete("party_slabs", "partyKey=? AND itemId=?", arrayOf(partyKey, itemId.toString()))
    }

    /**
     * The rate this party should be billed at for this quantity.
     *
     * The best tier the quantity reaches wins, and it can never exceed the item's own rate
     * — a slab is a discount for volume, not a surcharge. With no party, or no tier that
     * fits, the shop's own rate stands.
     */
    fun rateForParty(partyKey: String, itemId: Long, qty: Double, baseRate: Long): Long {
        if (partyKey.isBlank() || itemId <= 0L || qty <= 0.0) return baseRate
        var best = baseRate
        readableDatabase.rawQuery(
            "SELECT rate FROM party_slabs WHERE partyKey=? AND itemId=? AND minQty <= ?",
            arrayOf(partyKey, itemId.toString(), qty.toString())).use { c ->
            while (c.moveToNext()) {
                val r = c.getLong(0)
                if (r in 1 until best) best = r
            }
        }
        return best
    }

    // ---------------- recipes and production (P4S1) ----------------

    /** What one unit of a made item consumes: component, quantity. */
    fun recipe(itemId: Long): List<Pair<Item, Double>> {
        val out = ArrayList<Pair<Item, Double>>()
        readableDatabase.rawQuery(
            "SELECT componentId, qty FROM recipe_lines WHERE itemId=? ORDER BY id", arrayOf(itemId.toString())).use { c ->
            while (c.moveToNext()) {
                val comp = item(c.getLong(0)) ?: continue
                out.add(comp to c.getDouble(1))
            }
        }
        return out
    }

    /** Replaces the recipe for one item. An empty list removes it. */
    fun saveRecipe(itemId: Long, lines: List<Pair<Long, Double>>): String? {
        if (itemId <= 0L) return "Which item is being made?"
        for ((cid, q) in lines) {
            if (cid == itemId) return "An item cannot be made out of itself"
            if (q <= 0.0) return "Every component needs a quantity"
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("recipe_lines", "itemId=?", arrayOf(itemId.toString()))
            for ((cid, q) in lines) {
                val cv = ContentValues()
                cv.put("itemId", itemId); cv.put("componentId", cid); cv.put("qty", q)
                db.insert("recipe_lines", null, cv)
            }
            db.setTransactionSuccessful()
            return null
        } finally { db.endTransaction() }
    }

    /** What one unit costs to make, from what its components cost today. */
    fun recipeCost(itemId: Long): Long {
        var total = 0L
        for ((comp, qty) in recipe(itemId)) total += Money.mul(comp.cost, qty)
        return total
    }

    /** What is short before a run: component name, needed, in stock. Empty means it can run. */
    fun recipeShortfall(itemId: Long, batches: Double): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        if (batches <= 0.0) return out
        for ((comp, qty) in recipe(itemId)) {
            val need = qty * batches
            if (comp.stock + 0.0001 < need) {
                out.add(arrayOf(comp.fullName(), Money.qty(need), Money.qty(comp.stock), comp.unit))
            }
        }
        return out
    }

    /**
     * Makes a number of units: components leave the shelf, the finished item arrives, and
     * the cost comes across with them.
     *
     * Nothing posts to the ledger on purpose — both sides are stock, so the shop is worth
     * the same before and after. What changes is the shape of the stock and the cost of
     * the finished unit, which is what the recipe is for.
     */
    fun makeItem(itemId: Long, batches: Double, note: String = "", by: String = "",
                 spoiled: Double = 0.0): String? {
        if (itemId <= 0L) return "Which item is being made?"
        if (batches <= 0.0) return "How many are being made?"
        if (spoiled < 0.0) return "Spoiled cannot be negative"
        if (spoiled >= batches) return "If everything spoiled there is nothing to sell \u2014 write the raw material off instead"
        val made = item(itemId) ?: return "That item is no longer in the list"
        val lines = recipe(itemId)
        if (lines.isEmpty()) return made.name + " has no recipe yet \u2014 add what it is made of first"
        val short = recipeShortfall(itemId, batches)
        if (short.isNotEmpty()) {
            return "Not enough " + short[0][0] + ": needs " + short[0][1] + " " + short[0][3] +
                ", has " + short[0][2]
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            val unitCost = recipeCost(itemId)
            val value = Math.round(unitCost.toDouble() * batches)
            for ((comp, qty) in lines) {
                val used = qty * batches
                db.execSQL("UPDATE items SET stock = stock - ? WHERE id=?", arrayOf<Any>(used, comp.id))
                val mv = ContentValues()
                mv.put("itemId", comp.id); mv.put("ts", System.currentTimeMillis()); mv.put("qty", -used)
                mv.put("type", "MADE"); mv.put("ref", made.fullName()); mv.put("note", note)
                db.insert("stock_moves", null, mv)
            }
            // the finished item's cost is a weighted average of what was there and what arrived
            val blended = if (made.stock > 0.0) {
                val held = Money.mul(made.cost, made.stock)
                Math.round((held + value).toDouble() / (made.stock + batches))
            } else unitCost
            db.execSQL("UPDATE items SET stock = stock + ?, cost = ?, landing = ? WHERE id=?",
                arrayOf<Any>(batches, blended, blended, itemId))
            val mv = ContentValues()
            mv.put("itemId", itemId); mv.put("ts", System.currentTimeMillis()); mv.put("qty", batches)
            mv.put("type", "PRODUCED"); mv.put("ref", "recipe"); mv.put("note", note)
            db.insert("stock_moves", null, mv)
            val cv = ContentValues()
            cv.put("ts", System.currentTimeMillis()); cv.put("itemId", itemId)
            cv.put("itemName", made.fullName()); cv.put("batches", batches)
            cv.put("unitCost", blended); cv.put("value", value)
            cv.put("byUser", by.ifBlank { com.shopbill.erp.ui.Session.user }); cv.put("note", note)
            db.insert("production_runs", null, cv)
            // what came out spoiled never reaches the shelf: it leaves as wastage at the
            // cost the run just gave it, so the loss is visible instead of missing
            if (spoiled > 0.0) {
                val lost = Math.round(blended.toDouble() * spoiled)
                db.execSQL("UPDATE items SET stock = stock - ? WHERE id=?", arrayOf<Any>(spoiled, itemId))
                val wc = ContentValues()
                wc.put("ts", System.currentTimeMillis()); wc.put("itemId", itemId)
                wc.put("itemName", made.fullName()); wc.put("batchId", 0L); wc.put("batchNo", "")
                wc.put("qty", spoiled); wc.put("value", lost)
                wc.put("reason", "Spoiled in production"); wc.put("note", note)
                wc.put("byUser", by.ifBlank { com.shopbill.erp.ui.Session.user })
                val wid = db.insert("wastage", null, wc)
                clearPostings(db, "WASTAGE", wid.toString())
                postRaw(db, System.currentTimeMillis(), "WASTAGE", lost, 0L, "WASTAGE", wid.toString(),
                    "Spoiled " + made.fullName())
                postRaw(db, System.currentTimeMillis(), "STOCK", 0L, lost, "WASTAGE", wid.toString(),
                    "Spoiled " + made.fullName())
                val wm = ContentValues()
                wm.put("itemId", itemId); wm.put("ts", System.currentTimeMillis()); wm.put("qty", -spoiled)
                wm.put("type", "WASTAGE"); wm.put("ref", "Spoiled in production"); wm.put("note", note)
                db.insert("stock_moves", null, wm)
            }
            db.setTransactionSuccessful()
            audit("Made", Money.qty(batches) + " " + made.unit + " of " + made.fullName() +
                " at \u20B9" + Money.fmt(blended) + " each")
            return null
        } catch (e: Exception) {
            return "Could not record the run: " + (e.message ?: "")
        } finally { db.endTransaction() }
    }

    /** Units made, units spoiled and what the runs cost, for a period. */
    fun productionSummary(from: Long, to: Long): Array<Long> {
        var units = 0L
        var cost = 0L
        readableDatabase.rawQuery(
            "SELECT IFNULL(SUM(batches),0), IFNULL(SUM(value),0) FROM production_runs WHERE ts >= ? AND ts <= ?",
            arrayOf(from.toString(), to.toString())).use { c ->
            if (c.moveToFirst()) { units = c.getLong(0); cost = c.getLong(1) }
        }
        var spoiled = 0L
        readableDatabase.rawQuery(
            "SELECT IFNULL(SUM(qty),0) FROM wastage WHERE reason='Spoiled in production' AND ts >= ? AND ts <= ?",
            arrayOf(from.toString(), to.toString())).use { c ->
            if (c.moveToFirst()) spoiled = c.getLong(0)
        }
        return arrayOf(units, spoiled, cost)
    }

    /**
     * What the kitchen used against what the recipe says it should have used.
     *
     * The two figures come from different places on purpose: the recipe is what the shop
     * believes, the stock moves are what happened. A gap is either a recipe that no longer
     * matches how the food is made, or raw material leaving the store without a sale.
     */
    fun rawUsage(from: Long, to: Long): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT it.name, it.unit, SUM(-sm.qty) FROM stock_moves sm JOIN items it ON it.id = sm.itemId
               WHERE sm.type='MADE' AND sm.ts >= ? AND sm.ts <= ? GROUP BY it.id ORDER BY it.name""",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(c.getString(0) ?: "", c.getString(1) ?: "", Money.qty(c.getDouble(2)), ""))
            }
        }
        // what the recipes called for, from the units actually made
        val expected = HashMap<String, Double>()
        readableDatabase.rawQuery(
            "SELECT itemId, SUM(batches) FROM production_runs WHERE ts >= ? AND ts <= ? GROUP BY itemId",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                val madeId = c.getLong(0); val units = c.getDouble(1)
                for ((comp, qty) in recipe(madeId)) {
                    expected[comp.name] = (expected[comp.name] ?: 0.0) + qty * units
                }
            }
        }
        for (r in out) {
            val exp = expected[r[0]]
            if (exp != null) r[3] = Money.qty(exp)
        }
        return out
    }

    /** The production workbook: what was made, and what the kitchen actually used. */
    fun productionWorkbook(from: Long, to: Long, label: String): List<com.shopbill.erp.util.Xlsx.Sheet> {
        val made = ArrayList<List<Any?>>()
        for (r in productionRuns(500)) made.add(listOf(r[0], r[1], r[2], Money.p(r[3]), Money.p(r[4]), r[5]))
        val sum = productionSummary(from, to)
        made.add(listOf("", "Total", sum[0], "", sum[2], ""))
        made.add(listOf("", "Spoiled", sum[1], "", "", ""))
        val runs = com.shopbill.erp.util.Xlsx.Sheet("Made",
            listOf("When", "Item", "Units", "Cost each", "Value", "By"), made, listOf(18, 30, 10, 14, 14, 16))

        val used = ArrayList<List<Any?>>()
        for (r in rawUsage(from, to)) used.add(listOf(r[0], r[1], r[2], r[3]))
        val raw = com.shopbill.erp.util.Xlsx.Sheet("Raw material used ($label)",
            listOf("Component", "Unit", "Used", "Recipe says"), used, listOf(30, 10, 12, 14))
        return listOf(runs, raw)
    }

    /** Recent production: when, what, how many, what each cost, by whom. */
    fun productionRuns(limit: Int = 20): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            "SELECT ts, IFNULL(itemName,''), batches, unitCost, value, IFNULL(byUser,'') " +
                "FROM production_runs ORDER BY ts DESC LIMIT $limit", null).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(tsDateTime(c.getLong(0)), c.getString(1) ?: "", Money.qty(c.getDouble(2)),
                    Money.fmt(c.getLong(3)), Money.fmt(c.getLong(4)), c.getString(5) ?: ""))
            }
        }
        return out
    }

    // ---------------- wastage and batch stock (P3S3) ----------------

    /**
     * Writes stock off, from a named batch, with the value going out of the books.
     *
     * A write-off is not a quiet stock edit: it takes the quantity off the batch and the
     * item, posts Dr Wastage / Cr Stock for what those units cost, and leaves a document
     * with a reason. Expired goods are a cost the shop has already paid; hiding them in a
     * stock adjustment is how that cost goes missing.
     */
    fun writeOffWastage(itemId: Long, batchId: Long, qty: Double, reason: String,
                        note: String = "", by: String = ""): String? {
        if (itemId <= 0L) return "Pick the item"
        if (qty <= 0.0) return "How much is being thrown away?"
        val it = item(itemId) ?: return "That item is no longer in the list"
        val db = writableDatabase
        db.beginTransaction()
        try {
            var batchNo = ""
            var have = it.stock
            if (batchId > 0L) {
                db.rawQuery("SELECT IFNULL(batchNo,''), qty FROM item_batches WHERE id=?",
                    arrayOf(batchId.toString())).use { c ->
                    if (c.moveToNext()) { batchNo = c.getString(0) ?: ""; have = c.getDouble(1) }
                }
                if (have + 0.0001 < qty) {
                    return "That batch holds only " + Money.qty(have) + " " + it.unit
                }
                db.execSQL("UPDATE item_batches SET qty = qty - ? WHERE id=?", arrayOf<Any>(qty, batchId))
            }
            val value = Money.mul(it.cost, qty)
            db.execSQL("UPDATE items SET stock = stock - ? WHERE id=?", arrayOf<Any>(qty, itemId))
            val now = System.currentTimeMillis()
            val cv = ContentValues()
            cv.put("ts", now); cv.put("itemId", itemId); cv.put("itemName", it.fullName())
            cv.put("batchId", batchId); cv.put("batchNo", batchNo)
            cv.put("qty", qty); cv.put("value", value); cv.put("reason", reason)
            cv.put("byUser", by.ifBlank { com.shopbill.erp.ui.Session.user }); cv.put("note", note)
            val id = db.insert("wastage", null, cv)
            val ref = id.toString()
            clearPostings(db, "WASTAGE", ref)
            postRaw(db, now, "WASTAGE", value, 0L, "WASTAGE", ref,
                "Wastage " + it.fullName() + " " + reason)
            postRaw(db, now, "STOCK", 0L, value, "WASTAGE", ref, "Wastage " + it.fullName())
            val sm = ContentValues()
            sm.put("itemId", itemId); sm.put("ts", now); sm.put("qty", -qty)
            sm.put("type", "WASTAGE"); sm.put("ref", reason)
            sm.put("note", if (batchNo.isNotBlank()) "batch " + batchNo else "")
            db.insert("stock_moves", null, sm)
            db.setTransactionSuccessful()
            audit("Wastage", it.fullName() + " " + Money.qty(qty) + " " + it.unit +
                " \u2014 " + reason + ", \u20B9" + Money.fmt(value))
            return null
        } catch (e: Exception) {
            return "Could not write it off: " + (e.message ?: "")
        } finally { db.endTransaction() }
    }

    /** Recent write-offs: when, item, batch, qty, value, reason, by whom. */
    fun wastage(limit: Int = 20): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            "SELECT ts, IFNULL(itemName,''), IFNULL(batchNo,''), qty, value, IFNULL(reason,''), IFNULL(byUser,'') " +
                "FROM wastage ORDER BY ts DESC LIMIT $limit", null).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(tsDateTime(c.getLong(0)), c.getString(1) ?: "", c.getString(2) ?: "",
                    Money.qty(c.getDouble(3)), Money.fmt(c.getLong(4)), c.getString(5) ?: "", c.getString(6) ?: ""))
            }
        }
        return out
    }

    /** The batch workbook: stock by batch, what is expiring, what was written off. */
    fun stockWorkbook(days: Int = 30): List<com.shopbill.erp.util.Xlsx.Sheet> {
        val stock = ArrayList<List<Any?>>()
        for (r in stockByBatch()) {
            stock.add(listOf(r[0], r[1], r[2], r[3], r[4], Money.p(r[5])))
        }
        val byBatch = com.shopbill.erp.util.Xlsx.Sheet("Stock by batch",
            listOf("Item", "Unit", "Batch", "Expiry", "Qty", "Value"), stock,
            listOf(30, 8, 16, 12, 10, 14))

        val exp = ArrayList<List<Any?>>()
        for (r in expiringSoon(days)) {
            exp.add(listOf(r[1], r[0], r[3], r[4], Money.p(r[5]), r[6]))
        }
        val expiring = com.shopbill.erp.util.Xlsx.Sheet("Expiring in $days days",
            listOf("Item", "Batch", "Expiry", "Qty", "Value", "Status"), exp,
            listOf(30, 16, 12, 10, 14, 12))

        val wast = ArrayList<List<Any?>>()
        for (r in wastage(500)) {
            wast.add(listOf(r[0], r[1], r[2], r[3], Money.p(r[4]), r[5], r[6]))
        }
        val written = com.shopbill.erp.util.Xlsx.Sheet("Written off",
            listOf("When", "Item", "Batch", "Qty", "Value", "Reason", "By"), wast,
            listOf(18, 30, 14, 10, 14, 20, 16))
        return listOf(byBatch, expiring, written)
    }

    /** Stock as the shelf actually holds it: item, batch, expiry, qty, value — batches first. */
    fun stockByBatch(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT it.name, it.unit, IFNULL(b.batchNo,''), IFNULL(b.expiry,''), b.qty, b.cost
               FROM item_batches b JOIN items it ON it.id = b.itemId
               WHERE b.qty > 0 ORDER BY it.name, b.expiry""", null).use { c ->
            while (c.moveToNext()) {
                val qty = c.getDouble(4); val cost = c.getLong(5)
                out.add(arrayOf(c.getString(0) ?: "", c.getString(1) ?: "", c.getString(2) ?: "",
                    c.getString(3) ?: "", Money.qty(qty), Money.fmt(Money.mul(cost, qty))))
            }
        }
        return out
    }

    // ---------------- ageing (P2S5) ----------------

    /**
     * Splits what a party owes into how long it has been owed.
     *
     * Money received is applied to the oldest bill first, which is what a shop means by
     * "settled the old one". What is left of each bill lands in the bucket for its age,
     * so a 100-day-old bill cannot hide behind a fresh one. Returns four buckets:
     * 0-30, 31-60, 61-90, over 90 days.
     */
    private fun ageBuckets(bills: List<Triple<Long, String, Long>>, paidTotal: Long,
                           now: Long): LongArray {
        val out = LongArray(4)
        var left = paidTotal
        for (b in bills.sortedBy { it.first }) {
            var amt = b.third
            if (left > 0L) {
                val used = Math.min(left, amt)
                amt -= used
                left -= used
            }
            if (amt <= 0L) continue
            val days = ((now - b.first) / (24L * 3600 * 1000)).toInt()
            when {
                days <= 30 -> out[0] += amt
                days <= 60 -> out[1] += amt
                days <= 90 -> out[2] += amt
                else -> out[3] += amt
            }
        }
        return out
    }

    /** key, name, 0-30, 31-60, 61-90, over 90, total — one row per customer who owes. */
    fun customerAgeing(now: Long = System.currentTimeMillis()): List<Array<String>> {
        val bills = LinkedHashMap<String, ArrayList<Triple<Long, String, Long>>>()
        val names = HashMap<String, String>()
        readableDatabase.rawQuery(
            """SELECT IFNULL(NULLIF(customerPhone,''), IFNULL(NULLIF(customerName,''), 'Walk-in')) k,
                      IFNULL(NULLIF(customerName,''), 'Walk-in') n, ts, grandTotal
               FROM invoices WHERE status='CREDIT' ORDER BY ts""", null).use { c ->
            while (c.moveToNext()) {
                val k = c.getString(0) ?: "Walk-in"
                names[k] = c.getString(1) ?: "Walk-in"
                bills.getOrPut(k) { ArrayList() }.add(Triple(c.getLong(2), "", c.getLong(3)))
            }
        }
        val paid = HashMap<String, Long>()
        readableDatabase.rawQuery("SELECT customerKey, SUM(amount) FROM khata_payments GROUP BY 1", null).use { c ->
            while (c.moveToNext()) paid[c.getString(0)] = c.getLong(1)
        }
        val out = ArrayList<Array<String>>()
        for ((k, list) in bills) {
            val b = ageBuckets(list, paid[k] ?: 0L, now)
            val total = b.sum()
            if (total <= 0L) continue
            out.add(arrayOf(k, names[k] ?: k, Money.fmt(b[0]), Money.fmt(b[1]),
                Money.fmt(b[2]), Money.fmt(b[3]), Money.fmt(total)))
        }
        out.sortByDescending { Money.p(it[6]) }
        return out
    }

    /** key, name, 0-30, 31-60, 61-90, over 90, total — one row per distributor still owed. */
    fun supplierAgeing(now: Long = System.currentTimeMillis()): List<Array<String>> {
        val bills = LinkedHashMap<String, ArrayList<Triple<Long, String, Long>>>()
        readableDatabase.rawQuery(
            "SELECT IFNULL(NULLIF(supplier,''),'Unnamed'), ts, total FROM purchases ORDER BY ts", null).use { c ->
            while (c.moveToNext()) {
                val k = c.getString(0) ?: "Unnamed"
                bills.getOrPut(k) { ArrayList() }.add(Triple(c.getLong(1), "", c.getLong(2)))
            }
        }
        val paid = HashMap<String, Long>()
        readableDatabase.rawQuery("SELECT supplierKey, SUM(amount) FROM supplier_payments GROUP BY 1", null).use { c ->
            while (c.moveToNext()) paid[c.getString(0)] = c.getLong(1)
        }
        val out = ArrayList<Array<String>>()
        for ((k, list) in bills) {
            val b = ageBuckets(list, paid[k] ?: 0L, now)
            val total = b.sum()
            if (total <= 0L) continue
            out.add(arrayOf(k, k, Money.fmt(b[0]), Money.fmt(b[1]), Money.fmt(b[2]),
                Money.fmt(b[3]), Money.fmt(total)))
        }
        out.sortByDescending { Money.p(it[6]) }
        return out
    }

    // ---------------- reconciliation (P2S3) ----------------

    /**
     * Do the books agree with the bills?
     *
     * For one month it puts two figures side by side for each tax: what the documents say
     * (invoices issued, purchase bills recorded) and what the ledger holds (GST_OUT and
     * GST_IN postings). They are built by different code from different rows, so a gap
     * between them is a real problem rather than a rounding difference. Returns
     * [outputBills, outputLedger, inputBills, inputLedger].
     */
    fun taxReconciliation(month: String): Array<Long> {
        val start = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(month + "-01")?.time ?: 0L
        val end = (Calendar.getInstance().apply { timeInMillis = start; add(Calendar.MONTH, 1) }).timeInMillis
        var outBills = 0L
        readableDatabase.rawQuery(
            "SELECT IFNULL(SUM(IFNULL(cgst,0)+IFNULL(sgst,0)+IFNULL(igst,0)),0) FROM invoices " +
                "WHERE status<>'VOID' AND ts >= ? AND ts < ?", arrayOf(start.toString(), end.toString())).use { c ->
            if (c.moveToFirst()) outBills = c.getLong(0)
        }
        var inBills = 0L
        readableDatabase.rawQuery(
            "SELECT IFNULL(SUM(IFNULL(cgst,0)+IFNULL(sgst,0)+IFNULL(igst,0)),0) FROM purchases " +
                "WHERE ts >= ? AND ts < ?", arrayOf(start.toString(), end.toString())).use { c ->
            if (c.moveToFirst()) inBills = c.getLong(0)
        }
        // each tax account is read in its own direction: GST payable is a credit,
        // GST credit on purchases is a debit, so the two must not share a sign
        val outLedger = accountForMonth("GST_OUT", start, end, creditNatural = true)
        val inLedger = accountForMonth("GST_IN", start, end, creditNatural = false)
        return arrayOf(outBills, outLedger, inBills, inLedger)
    }

    /**
     * An account's movement for a period, in the direction it naturally carries: a
     * liability grows on the credit side, an asset on the debit side. Reading both the
     * same way turned input credit into a negative number and made a matching month look
     * like a 62.86 difference.
     */
    private fun accountForMonth(account: String, start: Long, end: Long, creditNatural: Boolean): Long {
        val expr = if (creditNatural) "IFNULL(SUM(credit),0) - IFNULL(SUM(debit),0)"
                   else "IFNULL(SUM(debit),0) - IFNULL(SUM(credit),0)"
        readableDatabase.rawQuery(
            "SELECT $expr FROM ledger_postings WHERE accountCode=? AND ts >= ? AND ts < ?",
            arrayOf(account, start.toString(), end.toString())).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return 0L
    }

    /** What every customer with a balance still owes: key, name, owed, paid, balance. */
    fun customerBalances(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        val owed = LinkedHashMap<String, Array<Any>>()
        readableDatabase.rawQuery(
            """SELECT IFNULL(NULLIF(customerPhone,''), IFNULL(NULLIF(customerName,''), 'Walk-in')) k,
                      IFNULL(NULLIF(customerName,''), 'Walk-in') n, SUM(grandTotal), COUNT(*)
               FROM invoices WHERE status='CREDIT' GROUP BY k""", null).use { c ->
            while (c.moveToNext()) owed[c.getString(0)] = arrayOf(c.getString(1) ?: "", c.getLong(2), c.getInt(3))
        }
        val paid = HashMap<String, Long>()
        readableDatabase.rawQuery("SELECT customerKey, SUM(amount) FROM khata_payments GROUP BY customerKey", null).use { c ->
            while (c.moveToNext()) paid[c.getString(0)] = c.getLong(1)
        }
        for ((k, v) in owed) {
            val bal = (v[1] as Long) - (paid[k] ?: 0L)
            if (bal <= 0L) continue
            out.add(arrayOf(k, v[0] as String, Money.fmt(v[1] as Long), Money.fmt(paid[k] ?: 0L), Money.fmt(bal)))
        }
        out.sortByDescending { Money.p(it[4]) }
        return out
    }

    /** One customer's statement, oldest first, with a balance after each line. */
    fun customerStatement(key: String): List<Array<String>> {
        val rows = ArrayList<Triple<Long, String, Long>>()   // ts, what, signed amount (+ is a debit)
        readableDatabase.rawQuery(
            "SELECT number, ts, grandTotal FROM invoices WHERE IFNULL(NULLIF(customerPhone,''), IFNULL(NULLIF(customerName,''), 'Walk-in'))=? AND status='CREDIT'",
            arrayOf(key)).use { c ->
            while (c.moveToNext()) rows.add(Triple(c.getLong(1), "Bill " + (c.getString(0) ?: ""), c.getLong(2)))
        }
        readableDatabase.rawQuery(
            "SELECT ts, amount, IFNULL(mode,'') FROM khata_payments WHERE customerKey=?", arrayOf(key)).use { c ->
            while (c.moveToNext()) rows.add(Triple(c.getLong(0), "Paid by " + (c.getString(2) ?: "Cash"), -c.getLong(1)))
        }
        rows.sortBy { it.first }
        val out = ArrayList<Array<String>>()
        var bal = 0L
        for (r in rows) {
            bal += r.third
            out.add(arrayOf(tsDate(r.first), r.second,
                if (r.third > 0L) Money.fmt(r.third) else "", if (r.third < 0L) Money.fmt(-r.third) else "",
                Money.fmt(bal)))
        }
        return out
    }

    /** The reconciliation workbook the accountant gets: taxes, then who owes what. */
    fun reconcileWorkbook(month: String): List<com.shopbill.erp.util.Xlsx.Sheet> {
        val r = taxReconciliation(month)
        val rows = ArrayList<List<Any?>>()
        rows.add(listOf("Output tax on bills issued", r[0]))
        rows.add(listOf("Output tax in the ledger", r[1]))
        rows.add(listOf("Difference", r[0] - r[1]))
        rows.add(listOf("Input tax on purchase bills", r[2]))
        rows.add(listOf("Input tax in the ledger", r[3]))
        rows.add(listOf("Difference", r[2] - r[3]))
        rows.add(listOf("Net payable for the month", r[0] - r[2]))
        rows.add(listOf("Agrees", if (r[0] == r[1] && r[2] == r[3]) "Yes" else "NO"))
        val tax = com.shopbill.erp.util.Xlsx.Sheet("Tax $month", listOf("Item", "Amount"), rows, listOf(34, 16))

        val parties = ArrayList<List<Any?>>()
        for (p in customerBalances()) {
            parties.add(listOf(p[1], p[0], Money.p(p[2]), Money.p(p[3]), Money.p(p[4])))
        }
        val who = com.shopbill.erp.util.Xlsx.Sheet("Customers owe",
            listOf("Customer", "Phone", "Billed", "Paid", "Balance"), parties, listOf(26, 16, 14, 14, 14))

        val owed = ArrayList<List<Any?>>()
        for (s in supplierBalances()) {
            owed.add(listOf(s[0], Money.p(s[1]), Money.p(s[2]), Money.p(s[3])))
        }
        val sup = com.shopbill.erp.util.Xlsx.Sheet("Suppliers owed",
            listOf("Supplier", "Billed", "Paid", "Balance"), owed, listOf(30, 14, 14, 14))
        return listOf(tax, who, sup)
    }

    // ---------------- company structure ----------------

    fun gstins(): List<Gstin> {
        val out = ArrayList<Gstin>()
        readableDatabase.rawQuery("SELECT * FROM gstins ORDER BY id", null).use { c ->
            while (c.moveToNext()) out.add(Gstin(
                id = c.getLong(c.getColumnIndexOrThrow("id")), label = s(c, "label"),
                number = s(c, "number"), state = s(c, "state"), address = s(c, "address"),
                active = c.getInt(c.getColumnIndex("active")).let { it == 1 }))
        }
        return out
    }

    fun saveGstin(g: Gstin): Long {
        val cv = ContentValues().apply {
            put("label", g.label); put("number", g.number.trim().uppercase())
            put("state", g.state); put("address", g.address)
            put("active", if (g.active) 1 else 0)
        }
        val db = writableDatabase
        return if (g.id > 0) { db.update("gstins", cv, "id=?", arrayOf(g.id.toString())); g.id }
        else db.insert("gstins", null, cv)
    }

    fun deleteGstin(id: Long) {
        writableDatabase.delete("outlets", "gstinId=?", arrayOf(id.toString()))
        writableDatabase.delete("gstins", "id=?", arrayOf(id.toString()))
    }

    fun outlets(gstinId: Long = 0): List<Outlet> {
        val out = ArrayList<Outlet>()
        val where = if (gstinId > 0) " WHERE gstinId=$gstinId" else ""
        readableDatabase.rawQuery("SELECT * FROM outlets$where ORDER BY id", null).use { c ->
            while (c.moveToNext()) out.add(Outlet(
                id = c.getLong(c.getColumnIndexOrThrow("id")), gstinId = cl(c, "gstinId"),
                name = s(c, "name"), code = s(c, "code"), dmsCode = s(c, "dmsCode"),
                dmsParent = s(c, "dmsParent"), brand = s(c, "brand"), address = s(c, "address"),
                active = c.getInt(c.getColumnIndex("active")).let { it == 1 }))
        }
        return out
    }

    fun saveOutlet(o: Outlet): Long {
        val cv = ContentValues().apply {
            put("gstinId", o.gstinId); put("name", o.name); put("code", o.code.trim().uppercase())
            put("dmsCode", o.dmsCode.trim().uppercase()); put("dmsParent", o.dmsParent.trim().uppercase())
            put("brand", o.brand); put("address", o.address)
            put("active", if (o.active) 1 else 0)
        }
        val db = writableDatabase
        return if (o.id > 0) { db.update("outlets", cv, "id=?", arrayOf(o.id.toString())); o.id }
        else db.insert("outlets", null, cv)
    }

    fun deleteOutlet(id: Long) { writableDatabase.delete("outlets", "id=?", arrayOf(id.toString())) }

    /** Copies the loaded stock and prices into the outlet tables. */
    fun stashOutlet() {
        val o = currentOutlet() ?: return
        val db = writableDatabase
        db.beginTransaction()
        try {
            readableDatabase.rawQuery("SELECT id, stock, rate FROM items", null).use { c ->
                while (c.moveToNext()) {
                    val itemId = c.getLong(0); val qty = c.getDouble(1); val rate = c.getLong(2)
                    db.execSQL("DELETE FROM outlet_stock WHERE outletId=? AND itemId=?", arrayOf<Any>(o.id, itemId))
                    db.insert("outlet_stock", null, ContentValues().apply {
                        put("outletId", o.id); put("itemId", itemId); put("qty", qty)
                    })
                    db.execSQL("DELETE FROM outlet_price WHERE outletId=? AND itemId=?", arrayOf<Any>(o.id, itemId))
                    db.insert("outlet_price", null, ContentValues().apply {
                        put("outletId", o.id); put("itemId", itemId); put("rate", rate)
                    })
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** Brings another outlet's stock and prices into the item rows. */
    fun loadOutlet(outletId: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("UPDATE items SET stock = IFNULL((SELECT qty FROM outlet_stock WHERE outletId=? AND itemId=items.id), 0)",
                arrayOf<Any>(outletId))
            db.execSQL("UPDATE items SET rate = (SELECT rate FROM outlet_price WHERE outletId=? AND itemId=items.id) " +
                "WHERE EXISTS (SELECT 1 FROM outlet_price WHERE outletId=? AND itemId=items.id)",
                arrayOf<Any>(outletId, outletId))
            com.shopbill.erp.ui.Session.outletId = outletId
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** Existing shops get one registration and one outlet built from the shop profile. */
    fun seedCompanyStructure() {
        if (gstins().isNotEmpty()) return
        val p = profile()
        val gid = saveGstin(Gstin(label = "Main", number = p.gstin,
            state = p.state, address = (p.addr1 + " " + p.city).trim()))
        val oid = saveOutlet(Outlet(gstinId = gid, name = p.name, code = "O1",
            dmsCode = "", dmsParent = "", brand = p.businessType,
            address = (p.addr1 + " " + p.city).trim()))
        try { writableDatabase.execSQL("UPDATE invoices SET outletId = ? WHERE IFNULL(outletId,0) = 0", arrayOf<Any>(oid)) } catch (e: Exception) { }
    }

    /** how many local changes are waiting to reach the server */
    fun pendingChanges(): Int {
        var n = 0
        val since = profile().lastSyncAt
        for (t in listOf("invoices", "stock_moves", "transfers")) {
            try {
                readableDatabase.rawQuery("SELECT COUNT(*) FROM $t WHERE ts > ?", arrayOf(since.toString())).use { c ->
                    if (c.moveToNext()) n += c.getInt(0)
                }
            } catch (e: Exception) { }
        }
        return n
    }

    fun setUserOutlet(userId: Long, outletId: Long) {
        writableDatabase.execSQL("UPDATE users SET outletId=? WHERE id=?", arrayOf<Any>(outletId, userId))
        audit("User outlet changed", "user " + userId + " \u2192 outlet " + outletId)
    }

    fun deactivateUser(userId: Long) {
        writableDatabase.execSQL("UPDATE users SET active=0 WHERE id=?", arrayOf<Any>(userId))
        audit("User deactivated", "user " + userId)
    }

    // ---------------- exceptions ----------------

    /** title, detail, screen key, severity (1 high, 2 medium) */
    fun exceptions(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        val now = System.currentTimeMillis()
        // audits overdue
        for (o in outlets()) {
            val last = lastStockCheck(o.id)
            val days = if (last == 0L) -1 else ((now - last) / (24 * 3600 * 1000)).toInt()
            if (days < 0 || days > 7) {
                out.add(arrayOf("Stock audit due \u2014 " + o.name,
                    if (days < 0) "never audited" else days.toString() + " days since the last count", "audit", "1"))
            }
        }
        // express bills going stale
        var staleCount = 0; var staleAmt = 0L; var oldest = 0L
        readableDatabase.rawQuery(
            "SELECT COUNT(*), IFNULL(SUM(grandTotal),0), IFNULL(MIN(ts),0) FROM invoices " +
                "WHERE IFNULL(incomplete,0)=1 AND status<>'VOID'", null).use { c ->
            if (c.moveToNext()) { staleCount = c.getInt(0); staleAmt = c.getLong(1); oldest = c.getLong(2) }
        }
        if (staleCount > 0) {
            val hrs = if (oldest > 0) ((now - oldest) / 3600000).toInt() else 0
            out.add(arrayOf(staleCount.toString() + " unfinished bill(s)",
                "\u20B9" + Money.fmt(staleAmt) + " \u00B7 oldest " + hrs + " hour(s) ago", "unfinished",
                if (hrs > 24) "1" else "2"))
        }
        // shortages recorded recently
        readableDatabase.rawQuery(
            "SELECT IFNULL(SUM(shortQty),0), COUNT(*) FROM stock_checks WHERE shortQty>0 AND ts>?",
            arrayOf((now - 7L * 24 * 3600 * 1000).toString())).use { c ->
            if (c.moveToNext() && c.getInt(0) > 0) {
                out.add(arrayOf(c.getInt(0).toString() + " handset(s) short this week",
                    c.getInt(1).toString() + " audit(s) flagged a shortage \u2014 check the CCTV for those dates", "audit", "1"))
            }
        }
        // discounts paid by the shop
        val monthStart = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        readableDatabase.rawQuery(
            "SELECT IFNULL(SUM(dealerDiscount),0), COUNT(*) FROM invoices WHERE ts>=? AND status<>'VOID' AND IFNULL(dealerDiscount,0)>0",
            arrayOf(monthStart.toString())).use { c ->
            if (c.moveToNext() && c.getLong(0) > 0L) {
                out.add(arrayOf("Your money given as discount",
                    "\u20B9" + Money.fmt(c.getLong(0)) + " across " + c.getInt(1) + " bill(s) this month", "margin", "2"))
            }
        }
        // sync age
        val p = profile()
        if (p.syncUrl.isNotBlank()) {
            val hrs = if (p.lastSyncAt > 0) ((now - p.lastSyncAt) / 3600000).toInt() else 999
            if (hrs >= 24) out.add(arrayOf("Not synced for " + (if (hrs == 999) "days" else hrs / 24).toString() + " day(s)",
                pendingChanges().toString() + " change(s) waiting", "sync", "1"))
        }
        // schemes ending
        for (e in schemesEndingSoon(7)) {
            val days = ((e[2].toLong() - now) / (24 * 3600 * 1000)).toInt()
            out.add(arrayOf("Scheme ending \u2014 " + e[0],
                (if (e[1].isNotBlank()) e[1] + " \u00B7 " else "") + (if (days <= 0) "today" else "in " + days + " day(s)"), "schemes", "2"))
        }
        out.sortBy { it[3] }
        return out
    }

    // ---------------- incomplete bills ----------------

    /** staff, bills, amount, oldest ts, ids \u2014 who still owes paperwork */
    fun incompleteByStaff(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT IFNULL(NULLIF(createdBy,''),'Owner') u, COUNT(*), IFNULL(SUM(grandTotal),0), MIN(ts)
               FROM invoices WHERE status<>'VOID' AND IFNULL(incomplete,0)=1 GROUP BY u ORDER BY 2 DESC""",
            null).use { c ->
            while (c.moveToNext()) out.add(arrayOf(c.getString(0) ?: "Owner", c.getInt(1).toString(),
                Money.fmt(c.getLong(2)), c.getLong(3).toString()))
        }
        return out
    }

    fun incompleteBills(): List<Invoice> {
        val out = ArrayList<Invoice>()
        readableDatabase.rawQuery("SELECT * FROM invoices WHERE status<>'VOID' AND IFNULL(incomplete,0)=1 ORDER BY ts",
            null).use { c -> while (c.moveToNext()) out.add(invFrom(c)) }
        return out
    }

    /** Anyone with authority finishes the paperwork; both names stay on the record. */
    fun completeInvoice(id: Long, address: String, gstin: String, note: String, by: String, closeAsIs: Boolean = false) {
        val cv = ContentValues().apply {
            put("incomplete", 0); put("completedBy", by)
            if (address.isNotBlank()) put("customerAddress", address)
            if (gstin.isNotBlank()) put("customerGstin", gstin.uppercase())
            if (note.isNotBlank()) put("notes", note)
        }
        writableDatabase.update("invoices", cv, "id=?", arrayOf(id.toString()))
        audit(if (closeAsIs) "Bill closed as-is" else "Bill completed", "id " + id + " by " + by)
    }

    // ---------------- unfinished bill ----------------

    fun saveDraft(json: String) {
        try {
            writableDatabase.execSQL("INSERT OR REPLACE INTO draft(id, json, updatedAt) VALUES(1,?,?)",
                arrayOf<Any>(json, System.currentTimeMillis()))
        } catch (e: Exception) { }
    }

    fun loadDraft(): String? {
        readableDatabase.rawQuery("SELECT json FROM draft WHERE id=1", null).use { c ->
            if (c.moveToNext()) return c.getString(0)
        }
        return null
    }

    fun clearDraft() {
        try { writableDatabase.execSQL("DELETE FROM draft WHERE id=1") } catch (e: Exception) { }
    }

    // ---------------- sync ----------------

    /** Stamps a stable identity on rows that have not been synced yet. */
    private fun stampKeys(db: SQLiteDatabase) {
        val dev = profile().deviceId
        for (t in listOf("stock_moves", "transfers", "invoices", "challans")) {
            try {
                db.execSQL("UPDATE $t SET syncKey = ? || ':' || id WHERE syncKey IS NULL", arrayOf<Any>(dev))
            } catch (e: Exception) { }
        }
    }

    /** Everything that has changed locally since the last push. */
    fun outgoing(sinceTs: Long): String {
        stampKeys(writableDatabase)
        val root = JSONObject()
        root.put("deviceId", profile().deviceId)
        root.put("since", sinceTs)
        root.put("_moneyUnit", "paise")
        for (t in listOf("invoices", "stock_moves", "transfers")) {
            val arr = JSONArray()
            readableDatabase.rawQuery("SELECT * FROM $t WHERE ts > ? ORDER BY ts LIMIT 2000",
                arrayOf(sinceTs.toString())).use { c ->
                while (c.moveToNext()) {
                    val o = JSONObject()
                    for (i in 0 until c.columnCount) {
                        val name = c.getColumnName(i)
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_INTEGER -> o.put(name, c.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT -> o.put(name, c.getDouble(i))
                            Cursor.FIELD_TYPE_NULL -> o.put(name, JSONObject.NULL)
                            else -> o.put(name, c.getString(i))
                        }
                    }
                    arr.put(o)
                }
            }
            root.put(t, arr)
        }
        val outlet = currentOutlet()
        if (outlet != null) {
            val pool = JSONArray()
            readableDatabase.rawQuery("SELECT id, stock FROM items WHERE active=1", null).use { c ->
                while (c.moveToNext()) {
                    pool.put(JSONObject()
                        .put("outletId", outlet.id)
                        .put("itemId", c.getLong(0))
                        .put("qty", c.getDouble(1))
                        .put("updatedAt", System.currentTimeMillis()))
                }
            }
            root.put("pool", pool)
        }
        val oarr = JSONArray()
        for (o in outlets()) {
            oarr.put(JSONObject().put("id", o.id).put("name", o.name).put("code", o.code))
        }
        root.put("outlets", oarr)
        return root.toString()
    }

    /** Other outlets' stock as last reported to the server. */
    fun applyPool(json: String) {
        try {
            val arr = JSONObject(json).optJSONArray("pool") ?: return
            val db = writableDatabase
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                db.execSQL("INSERT OR REPLACE INTO pool(outletId, itemId, qty, updatedAt) VALUES(?,?,?,?)",
                    arrayOf<Any>(o.optLong("outletId"), o.optLong("itemId"),
                        o.optDouble("qty", 0.0), o.optLong("updatedAt")))
            }
        } catch (e: Exception) { }
    }

    /** outletId, name, qty, updatedAt for one item. */
    fun poolFor(itemId: Long): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        val names = HashMap<Long, String>()
        for (o in outlets()) names[o.id] = o.name + (if (o.code.isNotBlank()) " (" + o.code + ")" else "")
        readableDatabase.rawQuery("SELECT outletId, qty, updatedAt FROM pool WHERE itemId=? ORDER BY qty DESC",
            arrayOf(itemId.toString())).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                out.add(arrayOf(names[id] ?: ("Outlet " + id), Money.qty(c.getDouble(1)), c.getLong(2).toString()))
            }
        }
        return out
    }

    /** Applies rows another device sent. Duplicates are ignored by syncKey. */
    fun incoming(json: String): Int {
        var applied = 0
        try {
            val root = JSONObject(json)
            val inPaise = fileInPaise(root)
            for (t in listOf("invoices", "stock_moves", "transfers")) {
                val arr = root.optJSONArray(t) ?: continue
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    if (!inPaise) rupeesRowToPaise(o)
                    val cv = ContentValues()
                    val keys = o.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k == "id") continue
                        val v = o.get(k)
                        when (v) {
                            is Int -> cv.put(k, v)
                            is Long -> cv.put(k, v)
                            is Double -> cv.put(k, v)
                            is Boolean -> cv.put(k, if (v) 1 else 0)
                            JSONObject.NULL -> cv.putNull(k)
                            else -> cv.put(k, v.toString())
                        }
                    }
                    try {
                        writableDatabase.insertWithOnConflict(t, null, cv, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE)
                        applied++
                    } catch (e: Exception) { }
                }
            }
        } catch (e: Exception) { }
        return applied
    }

    fun lastSync(): Long = profile().lastSyncAt

    fun setLastSync(ts: Long) {
        writableDatabase.execSQL("UPDATE shop SET lastSyncAt = ? WHERE id = 1", arrayOf<Any>(ts))
    }

    // ---------------- outlet transfers ----------------

    fun nextTransferSeq(): Int {
        var n = 1
        readableDatabase.rawQuery("SELECT COUNT(*) FROM transfers", null).use { c -> if (c.moveToNext()) n = c.getInt(0) + 1 }
        return n
    }

    fun saveTransfer(t: Transfer): Long {
        val cv = ContentValues().apply {
            put("seq", t.seq); put("fromOutletId", t.fromOutletId); put("toOutletId", t.toOutletId)
            put("itemId", t.itemId); put("itemName", t.itemName); put("qty", t.qty)
            put("serial", t.serial); put("carriedBy", t.carriedBy); put("note", t.note)
            put("code", t.code); put("bucket", t.bucket); put("ts", System.currentTimeMillis())
            put("status", "OUT"); put("issuedBy", com.shopbill.erp.ui.Session.user); put("acceptedBy", "")
        }
        val id = writableDatabase.insert("transfers", null, cv)
        if (t.itemId > 0) {
            writableDatabase.execSQL("UPDATE items SET stock = stock - ? WHERE id=?", arrayOf<Any>(t.qty, t.itemId))
            writableDatabase.insert("stock_moves", null, ContentValues().apply {
                put("itemId", t.itemId); put("ts", System.currentTimeMillis()); put("qty", -t.qty)
                put("type", "TRANSFER OUT"); put("ref", "T-" + t.seq); put("note", "to outlet " + t.toOutletId)
            })
        }
        audit("Transfer out", "T-" + t.seq + " " + t.itemName + " x" + Money.qty(t.qty))
        return id
    }

    fun transfers(): List<Transfer> {
        val out = ArrayList<Transfer>()
        readableDatabase.rawQuery("SELECT * FROM transfers ORDER BY ts DESC", null).use { c ->
            while (c.moveToNext()) out.add(Transfer(
                id = c.getLong(c.getColumnIndexOrThrow("id")), seq = c.getInt(c.getColumnIndexOrThrow("seq")),
                fromOutletId = cl(c, "fromOutletId"), toOutletId = cl(c, "toOutletId"),
                itemId = cl(c, "itemId"), itemName = s(c, "itemName"),
                qty = cd(c, "qty"), serial = s(c, "serial"), carriedBy = s(c, "carriedBy"),
                note = s(c, "note"), code = s(c, "code"), bucket = cl(c, "bucket"),
                ts = cl(c, "ts"), status = s(c, "status"), issuedBy = s(c, "issuedBy"),
                acceptedBy = s(c, "acceptedBy")))
        }
        return out
    }

    /** Puts the goods on this outlet's shelf when a valid code is presented. */
    fun receiveTransfer(t: Transfer, acceptedBy: String): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("seq", t.seq); put("fromOutletId", t.fromOutletId); put("toOutletId", t.toOutletId)
                put("itemId", t.itemId); put("itemName", t.itemName); put("qty", t.qty)
                put("serial", t.serial); put("carriedBy", t.carriedBy); put("note", t.note)
                put("code", t.code); put("bucket", t.bucket); put("ts", System.currentTimeMillis())
                put("status", "IN"); put("issuedBy", ""); put("acceptedBy", acceptedBy)
            }
            val id = db.insert("transfers", null, cv)
            if (t.itemId > 0) {
                db.execSQL("UPDATE items SET stock = stock + ? WHERE id=?", arrayOf<Any>(t.qty, t.itemId))
                db.insert("stock_moves", null, ContentValues().apply {
                    put("itemId", t.itemId); put("ts", System.currentTimeMillis()); put("qty", t.qty)
                    put("type", "TRANSFER IN"); put("ref", "T-" + t.seq); put("note", "from outlet " + t.fromOutletId)
                })
            }
            audit("Transfer in", "T-" + t.seq + " " + t.itemName + " x" + Money.qty(t.qty))
            db.setTransactionSuccessful()
            return id
        } finally { db.endTransaction() }
    }

    /** This device's transfers as a small text pack two outlets can exchange. */
    fun transferPack(): String {
        val arr = org.json.JSONArray()
        for (t in transfers()) {
            val o = org.json.JSONObject()
            o.put("seq", t.seq); o.put("from", t.fromOutletId); o.put("to", t.toOutletId)
            o.put("itemId", t.itemId); o.put("item", t.itemName); o.put("qty", t.qty)
            o.put("code", t.code); o.put("bucket", t.bucket); o.put("status", t.status); o.put("ts", t.ts)
            arr.put(o)
        }
        return arr.toString()
    }

    /** Matches the two halves of a transfer so the ledger shows one movement, not two. */
    fun mergeTransferPack(json: String): String {
        val db = writableDatabase
        var matched = 0; var added = 0; var orphans = 0
        try {
            val arr = org.json.JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val seq = o.optInt("seq"); val from = o.optLong("from"); val to = o.optLong("to")
                val code = o.optString("code"); val status = o.optString("status")
                var localId = 0L; var localStatus = ""
                readableDatabase.rawQuery(
                    "SELECT id, status FROM transfers WHERE seq=? AND fromOutletId=? AND toOutletId=?",
                    arrayOf(seq.toString(), from.toString(), to.toString())).use { c ->
                    if (c.moveToNext()) { localId = c.getLong(0); localStatus = c.getString(1) ?: "" }
                }
                if (localId == 0L) {
                    val cv = ContentValues().apply {
                        put("seq", seq); put("fromOutletId", from); put("toOutletId", to)
                        put("itemId", o.optLong("itemId")); put("itemName", o.optString("item"))
                        put("qty", o.optDouble("qty", 0.0)); put("code", code)
                        put("bucket", o.optLong("bucket")); put("ts", o.optLong("ts"))
                        put("status", if (status == "OUT") "ORPHAN-OUT" else "ORPHAN-IN")
                        put("issuedBy", ""); put("acceptedBy", "")
                    }
                    db.insert("transfers", null, cv)
                    added++; orphans++
                } else if (localStatus != status && localStatus != "MATCHED" && status != "ORPHAN-OUT" && status != "ORPHAN-IN") {
                    db.execSQL("UPDATE transfers SET status='MATCHED' WHERE id=?", arrayOf<Any>(localId))
                    matched++
                }
            }
            audit("Transfers reconciled", matched.toString() + " matched, " + added + " new")
        } catch (e: Exception) {
            return "Could not read that pack: " + (e.message ?: "")
        }
        return matched.toString() + " matched, " + added + " new, " + orphans + " to check"
    }

    fun groupKeyBlob(gstinId: Long): String? {
        readableDatabase.rawQuery("SELECT blob FROM group_keys WHERE gstinId=?", arrayOf(gstinId.toString())).use { c ->
            if (c.moveToNext()) return c.getString(0)
        }
        return null
    }

    fun saveGroupKey(gstinId: Long, blob: String) {
        writableDatabase.execSQL("INSERT OR REPLACE INTO group_keys(gstinId, blob, createdAt) VALUES(?,?,?)",
            arrayOf<Any>(gstinId, blob, System.currentTimeMillis()))
    }

    fun groupKeyFingerprint(gstinId: Long): String? {
        val blob = groupKeyBlob(gstinId) ?: return null
        val secret = com.shopbill.erp.util.TransferKeys.open(blob) ?: return null
        return com.shopbill.erp.util.TransferKeys.fingerprint(secret)
    }

    /** bills, sales, discount paid by the shop \u2014 one row per outlet */
    fun outletSales(from: Long, to: Long): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        val names = HashMap<Long, String>()
        for (o in outlets()) names[o.id] = o.name + (if (o.code.isNotBlank()) " (" + o.code + ")" else "")
        readableDatabase.rawQuery(
            """SELECT IFNULL(outletId,0) o, COUNT(*), IFNULL(SUM(grandTotal),0), IFNULL(SUM(dealerDiscount),0)
               FROM invoices WHERE ts BETWEEN ? AND ? AND status<>'VOID' GROUP BY o ORDER BY 3 DESC""",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                out.add(arrayOf(names[id] ?: "Unassigned", c.getInt(1).toString(),
                    Money.fmt(c.getLong(2)), Money.fmt(c.getLong(3)), id.toString()))
            }
        }
        return out
    }

    // ---------------- delivery challans ----------------

    fun nextChallanNumber(): String {
        var n = 1
        readableDatabase.rawQuery("SELECT COUNT(*) FROM challans", null).use { c -> if (c.moveToNext()) n = c.getInt(0) + 1 }
        val year = java.text.SimpleDateFormat("yyyy", java.util.Locale.US).format(java.util.Date())
        return "DC/" + year + "/" + n.toString().padStart(3, '0')
    }

    fun saveChallan(ch: Challan): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val number = ch.number.ifBlank { nextChallanNumber() }
            val cv = ContentValues().apply {
                put("number", number); put("ts", if (ch.ts > 0) ch.ts else System.currentTimeMillis())
                put("consigneeName", ch.consigneeName); put("consigneeGstin", ch.consigneeGstin)
                put("consigneeAddress", ch.consigneeAddress); put("reason", ch.reason)
                put("transporter", ch.transporter); put("vehicle", ch.vehicle)
                put("ewayBill", ch.ewayBill); put("declaredValue", ch.declaredValue)
                put("notes", ch.notes); put("status", "OPEN")
                put("createdBy", com.shopbill.erp.ui.Session.user)
            }
            val id = db.insert("challans", null, cv)
            for (l in ch.lines) {
                val lc = ContentValues().apply {
                    put("challanId", id); put("itemId", l.itemId); put("descr", l.descr)
                    put("hsn", l.hsn); put("qty", l.qty); put("unit", l.unit)
                    put("serial", l.serial); put("value", l.value)
                }
                db.insert("challan_items", null, lc)
                if (l.itemId > 0) {
                    db.execSQL("UPDATE items SET stock = stock - ? WHERE id=?", arrayOf<Any>(l.qty, l.itemId))
                    val sm = ContentValues().apply {
                        put("itemId", l.itemId); put("ts", System.currentTimeMillis())
                        put("qty", -l.qty); put("type", "CHALLAN"); put("ref", number)
                        put("note", ch.consigneeName)
                    }
                    db.insert("stock_moves", null, sm)
                }
            }
            audit("Challan issued", number + " to " + ch.consigneeName)
            db.setTransactionSuccessful()
            return id
        } finally { db.endTransaction() }
    }

    fun challans(): List<Challan> {
        val out = ArrayList<Challan>()
        readableDatabase.rawQuery("SELECT * FROM challans ORDER BY ts DESC", null).use { c ->
            while (c.moveToNext()) out.add(challanFrom(c))
        }
        return out
    }

    fun challan(id: Long): Challan? {
        readableDatabase.rawQuery("SELECT * FROM challans WHERE id=?", arrayOf(id.toString())).use { c ->
            if (c.moveToNext()) {
                val ch = challanFrom(c)
                val lines = ArrayList<ChallanLine>()
                readableDatabase.rawQuery("SELECT * FROM challan_items WHERE challanId=?", arrayOf(id.toString())).use { lc ->
                    while (lc.moveToNext()) lines.add(ChallanLine(
                        itemId = lc.getLong(lc.getColumnIndexOrThrow("itemId")),
                        descr = lc.getString(lc.getColumnIndexOrThrow("descr")) ?: "",
                        hsn = lc.getString(lc.getColumnIndexOrThrow("hsn")) ?: "",
                        qty = lc.getDouble(lc.getColumnIndexOrThrow("qty")),
                        unit = lc.getString(lc.getColumnIndexOrThrow("unit")) ?: "pcs",
                        serial = lc.getString(lc.getColumnIndexOrThrow("serial")) ?: "",
                        value = lc.getLong(lc.getColumnIndexOrThrow("value"))))
                }
                ch.lines = lines
                return ch
            }
        }
        return null
    }

    private fun challanFrom(c: Cursor) = Challan(
        id = c.getLong(c.getColumnIndexOrThrow("id")), number = s(c, "number"),
        ts = cl(c, "ts"), consigneeName = s(c, "consigneeName"), consigneeGstin = s(c, "consigneeGstin"),
        consigneeAddress = s(c, "consigneeAddress"), reason = s(c, "reason"),
        transporter = s(c, "transporter"), vehicle = s(c, "vehicle"), ewayBill = s(c, "ewayBill"),
        declaredValue = cp(c, "declaredValue"), notes = s(c, "notes"), status = s(c, "status"),
        createdBy = s(c, "createdBy")
    )

    /** Goods came back: put them on the shelf again and close the challan. */
    fun returnChallan(id: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            var number = ""
            readableDatabase.rawQuery("SELECT number FROM challans WHERE id=?", arrayOf(id.toString())).use { c ->
                if (c.moveToFirst()) number = c.getString(0) ?: ""
            }
            db.execSQL("UPDATE challans SET status='RETURNED' WHERE id=?", arrayOf<Any>(id))
            readableDatabase.rawQuery("SELECT itemId, qty FROM challan_items WHERE challanId=?", arrayOf(id.toString())).use { c ->
                while (c.moveToNext()) {
                    val iid = c.getLong(0); val q = c.getDouble(1)
                    if (iid <= 0) continue
                    db.execSQL("UPDATE items SET stock = stock + ? WHERE id=?", arrayOf<Any>(q, iid))
                    val sm = ContentValues().apply {
                        put("itemId", iid); put("ts", System.currentTimeMillis()); put("qty", q)
                        put("type", "CHALLAN RETURN"); put("ref", number); put("note", "came back")
                    }
                    db.insert("stock_moves", null, sm)
                }
            }
            audit("Challan returned", number)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    // ---------------- margin ----------------

    /** staff, bills, sales, brand discount, dealer discount, margin over landing price */
    fun marginByStaff(from: Long, to: Long): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT IFNULL(NULLIF(i.createdBy,''),'Owner') u,
                      COUNT(DISTINCT i.id), SUM(i.grandTotal),
                      IFNULL(SUM(i.brandDiscount),0), IFNULL(SUM(i.dealerDiscount),0)
               FROM invoices i WHERE i.ts BETWEEN ? AND ? AND i.status<>'VOID'
               GROUP BY u ORDER BY 5 DESC""", arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                val u = c.getString(0) ?: "Owner"
                val margin = marginFor(from, to, u)
                out.add(arrayOf(u, c.getInt(1).toString(), Money.fmt(c.getLong(2)),
                    Money.fmt(c.getLong(3)), Money.fmt(c.getLong(4)), Money.fmt(margin)))
            }
        }
        return out
    }

    private fun marginFor(from: Long, to: Long, staff: String): Long {
        var m = 0L
        readableDatabase.rawQuery(
            """SELECT IFNULL(SUM((ii.rate * ii.qty) - (IFNULL(it.landing,0) * ii.qty)),0)
               FROM invoice_items ii JOIN invoices i ON i.id = ii.invoiceId
               LEFT JOIN items it ON it.id = ii.itemId
               WHERE i.ts BETWEEN ? AND ? AND i.status<>'VOID' AND IFNULL(NULLIF(i.createdBy,''),'Owner')=?""",
            arrayOf(from.toString(), to.toString(), staff)).use { c -> if (c.moveToNext()) m = Math.round(c.getDouble(0)) }
        return m
    }

    /** sales, brand discount, dealer discount, margin, for the whole period */
    fun marginTotals(from: Long, to: Long): Array<String> {
        var sales = 0L; var brand = 0L; var dealer = 0L
        readableDatabase.rawQuery(
            """SELECT IFNULL(SUM(grandTotal),0), IFNULL(SUM(brandDiscount),0), IFNULL(SUM(dealerDiscount),0)
               FROM invoices WHERE ts BETWEEN ? AND ? AND status<>'VOID'""",
            arrayOf(from.toString(), to.toString())).use { c ->
            if (c.moveToNext()) { sales = c.getLong(0); brand = c.getLong(1); dealer = c.getLong(2) }
        }
        var margin = 0L
        readableDatabase.rawQuery(
            """SELECT IFNULL(SUM((ii.rate * ii.qty) - (IFNULL(it.landing,0) * ii.qty)),0)
               FROM invoice_items ii JOIN invoices i ON i.id = ii.invoiceId
               LEFT JOIN items it ON it.id = ii.itemId
               WHERE i.ts BETWEEN ? AND ? AND i.status<>'VOID'""",
            arrayOf(from.toString(), to.toString())).use { c -> if (c.moveToNext()) margin = Math.round(c.getDouble(0)) }
        return arrayOf(Money.fmt(sales), Money.fmt(brand), Money.fmt(dealer), Money.fmt(margin))
    }

    /** schemes ending within the next N days */
    fun schemesEndingSoon(days: Int): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        val now = System.currentTimeMillis()
        val until = now + days * 24L * 3600 * 1000
        readableDatabase.rawQuery(
            "SELECT modelName, name, endTs FROM schemes WHERE endTs >= ? AND endTs <= ? ORDER BY endTs",
            arrayOf(now.toString(), until.toString())).use { c ->
            while (c.moveToNext()) out.add(arrayOf(c.getString(0) ?: "", c.getString(1) ?: "", c.getLong(2).toString()))
        }
        return out
    }

    // ---------------- back-end incentives ----------------

    fun incentives(): List<Incentive> {
        val out = ArrayList<Incentive>()
        readableDatabase.rawQuery("SELECT * FROM incentives ORDER BY startTs DESC", null).use { c ->
            while (c.moveToNext()) out.add(Incentive(
                id = c.getLong(c.getColumnIndexOrThrow("id")), company = s(c, "company"),
                itemId = cl(c, "itemId"), modelName = s(c, "modelName"), name = s(c, "name"),
                startTs = cl(c, "startTs"), endTs = cl(c, "endTs"),
                perUnit = cp(c, "perUnit"), slabFrom = cl(c, "slabFrom").toInt(),
                slabTo = cl(c, "slabTo").toInt(), notes = s(c, "notes")))
        }
        return out
    }

    fun saveIncentive(x: Incentive): Long {
        val cv = ContentValues().apply {
            put("company", x.company); put("itemId", x.itemId); put("modelName", x.modelName)
            put("name", x.name); put("startTs", x.startTs); put("endTs", x.endTs)
            put("perUnit", x.perUnit); put("slabFrom", x.slabFrom); put("slabTo", x.slabTo)
            put("notes", x.notes)
        }
        val db = writableDatabase
        return if (x.id > 0) { db.update("incentives", cv, "id=?", arrayOf(x.id.toString())); x.id }
        else db.insert("incentives", null, cv)
    }

    fun deleteIncentive(id: Long) { writableDatabase.delete("incentives", "id=?", arrayOf(id.toString())) }

    /** Units of this item sold between two dates, ignoring cancelled bills. */
    fun unitsSold(itemId: Long, from: Long, to: Long): Int {
        readableDatabase.rawQuery(
            """SELECT IFNULL(SUM(ii.qty),0) FROM invoice_items ii JOIN invoices i ON i.id = ii.invoiceId
               WHERE ii.itemId=? AND i.status<>'VOID' AND i.ts BETWEEN ? AND ?""",
            arrayOf(itemId.toString(), from.toString(), to.toString())).use { c ->
            if (c.moveToNext()) return c.getDouble(0).toInt()
        }
        return 0
    }

    /** company, model, units, target slab, amount earned */
    fun incentiveProgress(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        for (x in incentives()) {
            val units = unitsSold(x.itemId, x.startTs, x.endTs)
            val hit = units >= x.slabFrom && (x.slabTo <= 0 || units <= x.slabTo)
            val amount = if (hit) units.toLong() * x.perUnit else 0L
            out.add(arrayOf(x.company, x.modelName + (if (x.name.isNotBlank()) " \u00B7 " + x.name else ""),
                units.toString(), x.slabFrom.toString() + "\u2013" + (if (x.slabTo > 0) x.slabTo.toString() else "any"),
                Money.fmt(amount), if (hit) "EARNED" else "NOT YET"))
        }
        return out
    }

    // ---------------- claims and credit notes ----------------

    /** company, open amount, count */
    fun outstandingClaims(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            "SELECT IFNULL(NULLIF(company,''),'Unassigned'), SUM(amount), COUNT(*) FROM claims WHERE status='OPEN' GROUP BY 1 ORDER BY 2 DESC",
            null).use { c ->
            while (c.moveToNext()) out.add(arrayOf(c.getString(0), Money.fmt(c.getLong(1)), c.getInt(2).toString()))
        }
        return out
    }

    fun claimsFor(company: String): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            "SELECT ts, modelName, amount, code, status FROM claims WHERE IFNULL(NULLIF(company,''),'Unassigned')=? ORDER BY ts DESC",
            arrayOf(company)).use { c ->
            while (c.moveToNext()) out.add(arrayOf(c.getString(0), c.getString(1) ?: "", Money.fmt(c.getLong(2)),
                c.getString(3) ?: "", c.getString(4) ?: ""))
        }
        return out
    }

    /** Records a credit note from a company and settles its oldest open claims. */
    fun recordCreditNote(company: String, noteNo: String, amount: Long, note: String) {
        if (amount <= 0L) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("company", company); put("noteNo", noteNo); put("ts", System.currentTimeMillis())
                put("amount", amount); put("note", note)
            }
            val noteId = db.insert("credit_notes", null, cv)
            var left = amount
            readableDatabase.rawQuery(
                "SELECT id, amount FROM claims WHERE IFNULL(NULLIF(company,''),'Unassigned')=? AND status='OPEN' ORDER BY ts",
                arrayOf(company)).use { c ->
                val rows = ArrayList<Pair<Long, Long>>()
                while (c.moveToNext()) rows.add(c.getLong(0) to c.getLong(1))
                for ((id, amt) in rows) {
                    if (left < amt) break
                    db.execSQL("UPDATE claims SET status='CREDITED', noteId=? WHERE id=?", arrayOf<Any>(noteId, id))
                    left -= amt
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun creditNotes(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery("SELECT ts, company, noteNo, amount FROM credit_notes ORDER BY ts DESC", null).use { c ->
            while (c.moveToNext()) out.add(arrayOf(c.getString(0), c.getString(1) ?: "", c.getString(2) ?: "", Money.fmt(c.getLong(3))))
        }
        return out
    }

    // ---------------- schemes ----------------

    fun schemes(): List<Scheme> {
        val out = ArrayList<Scheme>()
        readableDatabase.rawQuery("SELECT * FROM schemes ORDER BY startTs DESC", null).use { c ->
            while (c.moveToNext()) out.add(schemeFrom(c))
        }
        return out
    }

    private fun schemeFrom(c: Cursor) = Scheme(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        company = s(c, "company"), itemId = cl(c, "itemId"), modelName = s(c, "modelName"),
        name = s(c, "name"), startTs = cl(c, "startTs"), endTs = cl(c, "endTs"),
        cashBrand = cp(c, "cashBrand"), cashDealer = cp(c, "cashDealer"),
        finBrand = cp(c, "finBrand"), finDealer = cp(c, "finDealer"), notes = s(c, "notes"),
        needsCode = c.getColumnIndex("needsCode").let { if (it < 0) false else c.getInt(it) == 1 },
        outletId = c.getColumnIndex("outletId").let { if (it < 0) 0L else c.getLong(it) }
    )

    fun saveScheme(x: Scheme): Long {
        val cv = ContentValues().apply {
            put("company", x.company); put("itemId", x.itemId); put("modelName", x.modelName)
            put("name", x.name); put("startTs", x.startTs); put("endTs", x.endTs)
            put("cashBrand", x.cashBrand); put("cashDealer", x.cashDealer)
            put("finBrand", x.finBrand); put("finDealer", x.finDealer); put("notes", x.notes)
            put("needsCode", if (x.needsCode) 1 else 0)
            put("outletId", x.outletId)
        }
        val db = writableDatabase
        return if (x.id > 0) { db.update("schemes", cv, "id=?", arrayOf(x.id.toString())); x.id }
        else db.insert("schemes", null, cv)
    }

    fun deleteScheme(id: Long) { writableDatabase.delete("schemes", "id=?", arrayOf(id.toString())) }

    /** The scheme running today for this item, if any. */
    fun activeScheme(itemId: Long, at: Long = System.currentTimeMillis(), outletId: Long = 0L): Scheme? {
        val here = if (outletId > 0) outletId else com.shopbill.erp.ui.Session.outletId
        // an outlet-specific scheme beats a company-wide one
        readableDatabase.rawQuery(
            "SELECT * FROM schemes WHERE itemId=? AND startTs<=? AND endTs>=? AND IFNULL(outletId,0) IN (0, ?) " +
                "ORDER BY IFNULL(outletId,0) DESC, startTs DESC LIMIT 1",
            arrayOf(itemId.toString(), at.toString(), at.toString(), here.toString())).use { c ->
            if (c.moveToNext()) return schemeFrom(c)
        }
        return null
    }

    // ---------------- khata (customer credit) ----------------

    /** One row per customer who owes money: key, name, owed, paid, balance, oldest bill. */
    fun khata(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        val owed = LinkedHashMap<String, Array<Any>>()
        readableDatabase.rawQuery(
            """SELECT IFNULL(NULLIF(customerPhone,''), IFNULL(NULLIF(customerName,''), 'Walk-in')) k,
                      IFNULL(NULLIF(customerName,''), 'Walk-in') n,
                      SUM(grandTotal), COUNT(*), MIN(ts)
               FROM invoices WHERE status='CREDIT' GROUP BY k""", null).use { c ->
            while (c.moveToNext()) owed[c.getString(0)] = arrayOf(c.getString(1) ?: "", c.getLong(2), c.getInt(3), c.getLong(4))
        }
        val paid = HashMap<String, Long>()
        readableDatabase.rawQuery("SELECT customerKey, SUM(amount) FROM khata_payments GROUP BY customerKey", null).use { c ->
            while (c.moveToNext()) paid[c.getString(0)] = c.getLong(1)
        }
        for ((k, v) in owed) {
            val bal = (v[1] as Long) - (paid[k] ?: 0L)
            if (bal <= 0L) continue
            out.add(arrayOf(k, v[0] as String, Money.fmt(v[1] as Long), Money.fmt(paid[k] ?: 0L),
                Money.fmt(bal), (v[3] as Long).toString(), (v[2] as Int).toString()))
        }
        return out
    }

    fun khataDetail(key: String): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            "SELECT number, ts, grandTotal, status FROM invoices WHERE IFNULL(NULLIF(customerPhone,''), IFNULL(NULLIF(customerName,''), 'Walk-in'))=? ORDER BY ts",
            arrayOf(key)).use { c ->
            while (c.moveToNext()) out.add(arrayOf("BILL", c.getString(0) ?: "", c.getString(1), Money.fmt(c.getLong(2)), c.getString(3) ?: ""))
        }
        readableDatabase.rawQuery("SELECT ts, amount, mode, note FROM khata_payments WHERE customerKey=? ORDER BY ts", arrayOf(key)).use { c ->
            while (c.moveToNext()) out.add(arrayOf("PAID", "", c.getString(0), Money.fmt(c.getLong(1)), (c.getString(2) ?: "") + (if ((c.getString(3) ?: "").isNotBlank()) " · " + c.getString(3) else "")))
        }
        out.sortBy { it[2].toLongOrNull() ?: 0L }
        return out
    }

    /** Records money received against a khata and settles the oldest bills first. */
    fun payKhata(key: String, name: String, amount: Long, mode: String, note: String) {
        if (amount <= 0L) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("customerKey", key); put("customerName", name); put("ts", System.currentTimeMillis())
                put("amount", amount); put("mode", mode); put("note", note)
                put("byUser", com.shopbill.erp.ui.Session.user)
            }
            val payId = db.insert("khata_payments", null, cv)
            postKhata(db, payId, System.currentTimeMillis(), amount, name)
            var left = amount
            readableDatabase.rawQuery(
                "SELECT id, grandTotal FROM invoices WHERE IFNULL(NULLIF(customerPhone,''), IFNULL(NULLIF(customerName,''), 'Walk-in'))=? AND status='CREDIT' ORDER BY ts",
                arrayOf(key)).use { c ->
                val ids = ArrayList<Pair<Long, Long>>()
                while (c.moveToNext()) ids.add(c.getLong(0) to c.getLong(1))
                for ((id, total) in ids) {
                    if (left < total) break
                    db.execSQL("UPDATE invoices SET status='PAID' WHERE id=?", arrayOf<Any>(id))
                    left -= total
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    // ---------------- audit ----------------

    fun audit(action: String, detail: String) {
        try {
            val cv = ContentValues().apply {
                put("ts", System.currentTimeMillis())
                put("user", com.shopbill.erp.ui.Session.user)
                put("action", action); put("detail", detail)
            }
            writableDatabase.insert("audit", null, cv)
        } catch (e: Exception) { }
    }

    fun auditLog(limit: Int = 300): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery("SELECT ts, user, action, detail FROM audit ORDER BY ts DESC LIMIT ?",
            arrayOf(limit.toString())).use { c ->
            while (c.moveToNext()) out.add(arrayOf(c.getString(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: ""))
        }
        return out
    }

    // ---------------- raw material ----------------

    fun itemsOfType(type: String): List<Item> {
        val out = ArrayList<Item>()
        readableDatabase.rawQuery("SELECT * FROM items WHERE active=1 AND IFNULL(itemType,'RESALE')=? ORDER BY name COLLATE NOCASE",
            arrayOf(type)).use { c -> while (c.moveToNext()) out.add(itemFrom(c)) }
        return out
    }

    /** Records that raw material was used up in the kitchen. */
    fun postConsumption(item: Item, used: Double, note: String) {
        if (used <= 0.0) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("UPDATE items SET stock = MAX(0, stock - ?) WHERE id=?", arrayOf<Any>(used, item.id))
            val cv = ContentValues().apply {
                put("itemId", item.id); put("ts", System.currentTimeMillis())
                put("qty", -used); put("type", "CONSUMPTION"); put("ref", "")
                put("note", note)
            }
            db.insert("stock_moves", null, cv)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun consumptionBetween(from: Long, to: Long): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT it.name, it.unit, SUM(-sm.qty), IFNULL(it.cost,0) FROM stock_moves sm
               JOIN items it ON it.id = sm.itemId
               WHERE sm.type='CONSUMPTION' AND sm.ts BETWEEN ? AND ? GROUP BY it.id ORDER BY it.name""",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                val qty = c.getDouble(2); val cost = c.getLong(3)
                out.add(arrayOf(c.getString(0), c.getString(1) ?: "", Money.qty(qty), Money.fmt(Money.mul(cost, qty))))
            }
        }
        return out
    }

    // ---------------- suppliers ----------------

    // ---------------------------------------------------------------- packs, variants, batches
    fun packs(itemId: Long): List<Pack> {
        val out = ArrayList<Pack>()
        readableDatabase.rawQuery(
            "SELECT id, itemId, name, unit, factor, rate, mrp, barcode FROM item_packs WHERE itemId=? ORDER BY factor",
            arrayOf(itemId.toString())).use { c ->
            while (c.moveToNext()) out.add(Pack(c.getLong(0), c.getLong(1), c.getString(2) ?: "",
                c.getString(3) ?: "", c.getDouble(4), c.getLong(5), c.getLong(6), c.getString(7) ?: ""))
        }
        return out
    }

    fun addPack(p: Pack): Long {
        val cv = android.content.ContentValues()
        cv.put("itemId", p.itemId); cv.put("name", p.name); cv.put("unit", p.unit)
        cv.put("factor", p.factor); cv.put("rate", p.rate); cv.put("mrp", p.mrp); cv.put("barcode", p.barcode)
        return writableDatabase.insert("item_packs", null, cv)
    }

    fun variants(itemId: Long): List<Variant> {
        val out = ArrayList<Variant>()
        readableDatabase.rawQuery(
            "SELECT id, itemId, size, colour, barcode, rate, mrp, stock FROM item_variants WHERE itemId=? ORDER BY size, colour",
            arrayOf(itemId.toString())).use { c ->
            while (c.moveToNext()) out.add(Variant(c.getLong(0), c.getLong(1), c.getString(2) ?: "",
                c.getString(3) ?: "", c.getString(4) ?: "", c.getLong(5), c.getLong(6), c.getDouble(7)))
        }
        return out
    }

    fun addVariant(v: Variant): Long {
        val cv = android.content.ContentValues()
        cv.put("itemId", v.itemId); cv.put("size", v.size); cv.put("colour", v.colour)
        cv.put("barcode", v.barcode); cv.put("rate", v.rate); cv.put("mrp", v.mrp); cv.put("stock", v.stock)
        return writableDatabase.insert("item_variants", null, cv)
    }

    fun batches(itemId: Long): List<Batch> {
        val out = ArrayList<Batch>()
        readableDatabase.rawQuery(
            "SELECT id, outletId, itemId, batchNo, expiry, qty, cost FROM item_batches WHERE itemId=? ORDER BY expiry",
            arrayOf(itemId.toString())).use { c ->
            while (c.moveToNext()) out.add(Batch(c.getLong(0), c.getLong(1), c.getLong(2),
                c.getString(3) ?: "", c.getString(4) ?: "", c.getDouble(5), c.getLong(6)))
        }
        return out
    }

    fun addBatch(b: Batch): Long {
        val cv = android.content.ContentValues()
        cv.put("outletId", b.outletId); cv.put("itemId", b.itemId); cv.put("batchNo", b.batchNo)
        cv.put("expiry", b.expiry); cv.put("qty", b.qty); cv.put("cost", b.cost)
        return writableDatabase.insert("item_batches", null, cv)
    }

    /** Every rate row, newest law first. Read-only: a rate change is a row, not an edit. */
    fun taxRates(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            "SELECT hsn, gstBps, thresholdPaise, aboveBps, effectiveFrom, note FROM tax_rates ORDER BY effectiveFrom DESC, gstBps",
            null).use { c ->
            while (c.moveToNext()) out.add(arrayOf(
                c.getString(0) ?: "", c.getInt(1).toString(), c.getInt(2).toString(),
                c.getInt(3).toString(), c.getString(4) ?: "", c.getString(5) ?: ""))
        }
        return out
    }

    /**
     * The rate that applies to a line: the dated row for this HSN, and where a row
     * carries a threshold, the higher rate once the billed value per piece passes it.
     * Money is not changed by this call; it answers a question.
     */
    fun rateFor(hsn: String, valuePaise: Long): Int {
        val key = hsn.trim()
        readableDatabase.rawQuery(
            "SELECT gstBps, thresholdPaise, aboveBps FROM tax_rates WHERE hsn=? AND hsn<>'' ORDER BY effectiveFrom DESC LIMIT 1",
            arrayOf(key)).use { c ->
            if (c.moveToFirst()) {
                val base = c.getInt(0)
                val threshold = c.getLong(1)
                val above = c.getInt(2)
                return if (threshold > 0 && valuePaise > threshold) above else base
            }
        }
        return 1800
    }

    fun suppliers(): List<Supplier> {
        val out = ArrayList<Supplier>()
        readableDatabase.rawQuery("SELECT id, name, gstin, phone, address FROM suppliers ORDER BY name COLLATE NOCASE", null).use { c ->
            while (c.moveToNext()) out.add(Supplier(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "",
                c.getString(3) ?: "", c.getString(4) ?: ""))
        }
        return out
    }

    fun supplierByName(name: String): Supplier? {
        val n = name.trim()
        if (n.isEmpty()) return null
        readableDatabase.rawQuery("SELECT id, name, gstin, phone, address FROM suppliers WHERE name = ? COLLATE NOCASE LIMIT 1",
            arrayOf(n)).use { c ->
            if (c.moveToNext()) return Supplier(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "",
                c.getString(3) ?: "", c.getString(4) ?: "")
        }
        return null
    }

    /** Adds a supplier, or updates the GSTIN/phone of one already saved under that name. */
    fun saveSupplier(sup: Supplier): Long {
        val db = writableDatabase
        val existing = supplierByName(sup.name)
        val cv = ContentValues().apply {
            put("name", sup.name.trim())
            if (sup.gstin.isNotBlank() || existing == null) put("gstin", sup.gstin.trim().uppercase())
            if (sup.phone.isNotBlank() || existing == null) put("phone", sup.phone.trim())
            if (sup.address.isNotBlank() || existing == null) put("address", sup.address.trim())
            if (sup.brand.isNotBlank() || existing == null) put("brand", sup.brand.trim().uppercase())
        }
        return if (existing == null) db.insert("suppliers", null, cv)
        else { db.update("suppliers", cv, "id=?", arrayOf(existing.id.toString())); existing.id }
    }

    fun deleteSupplier(id: Long) {
        writableDatabase.delete("suppliers", "id=?", arrayOf(id.toString()))
    }

    // ---------------- purchases ----------------

    fun savePurchase(supplier: String, billNo: String, lines: List<Pair<Item, Pair<Double, Long>>>,
                     supplierGstin: String = "", invoiceDate: Long = 0L, declaredTotal: Long = 0L): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            var total = 0L
            for ((_, qc) in lines) total += Money.mul(qc.second, qc.first)
            // split the GST out of what the supplier charged, using each item's own rate
            val prof = profile()
            val incl = prof.rateIncludesTax
            var taxable = 0L; var tax = 0L
            if (prof.taxMode == "GST") {
                for ((it, qc) in lines) {
                    val amt = Money.mul(qc.second, qc.first)
                    if (it.taxRate > 0) {
                        // the supplier's rate already includes GST: split it back out
                        val t = if (incl) Money.pct(amt, it.taxRate * 100.0 / (100.0 + it.taxRate))
                                else Money.pct(amt, it.taxRate)
                        taxable += amt - (if (incl) t else 0L)
                        tax += t
                    } else taxable += amt
                }
            } else { taxable = total }
            val cgst = Money.half(tax)
            val cv = ContentValues().apply {
                put("ts", System.currentTimeMillis()); put("supplier", supplier)
                put("billNo", billNo); put("total", total); put("createdBy", "OWNER")
                put("supplierGstin", supplierGstin)
                put("invoiceDate", if (invoiceDate > 0) invoiceDate else System.currentTimeMillis())
                put("taxable", taxable); put("cgst", cgst)
                put("sgst", tax - cgst); put("igst", 0L)
                put("itc", if (prof.taxMode == "GST" && prof.gstRegime == "REGULAR") 1 else 0)
                try { put("invoiceTotal", declaredTotal) } catch (e: Exception) { }
            }
            val pid = db.insert("purchases", null, cv)
            for ((it, qc) in lines) {
                val qty = qc.first; val cost = qc.second
                val pcv = ContentValues().apply {
                    put("purchaseId", pid); put("itemId", it.id); put("qty", qty)
                    put("cost", cost); put("amount", Money.mul(cost, qty))
                }
                db.insert("purchase_items", null, pcv)
                db.execSQL("UPDATE items SET stock = stock + ?, cost = ? WHERE id=?", arrayOf<Any>(qty, cost, it.id))
                val sm = ContentValues().apply {
                    put("itemId", it.id); put("ts", System.currentTimeMillis()); put("qty", qty)
                    put("type", "PURCHASE"); put("ref", billNo); put("note", supplier)
                }
                db.insert("stock_moves", null, sm)
            }
            postPurchase(db, pid, System.currentTimeMillis(), total, taxable, cgst, tax - cgst, 0L,
                "Purchase " + billNo)
            db.setTransactionSuccessful()
            return pid
        } finally { db.endTransaction() }
    }

    /** Purchases for the input credit register. */
    fun purchasesBetween(from: Long, to: Long): List<Array<Any>> {
        val out = ArrayList<Array<Any>>()
        val c = readableDatabase.rawQuery(
            "SELECT ts, supplier, supplierGstin, billNo, taxable, cgst, sgst, igst, itc FROM purchases " +
                "WHERE ts >= ? AND ts <= ? ORDER BY ts DESC", arrayOf(from.toString(), to.toString()))
        c.use {
            while (it.moveToNext()) {
                out.add(arrayOf(it.getLong(0), it.getString(1) ?: "", it.getString(2) ?: "", it.getString(3) ?: "",
                    it.getLong(4), it.getLong(5), it.getLong(6), it.getLong(7), it.getInt(8)))
            }
        }
        return out
    }

    // ---------------- reports ----------------

    fun salesBetween(from: Long, to: Long): Long {
        readableDatabase.rawQuery("SELECT SUM(grandTotal) FROM invoices WHERE ts BETWEEN ? AND ? AND status<>'VOID'",
            arrayOf(from.toString(), to.toString())).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    fun billCountBetween(from: Long, to: Long): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM invoices WHERE ts BETWEEN ? AND ? AND status<>'VOID'",
            arrayOf(from.toString(), to.toString())).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun gstSummary(from: Long, to: Long): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT ii.taxRate, SUM(ii.amount), SUM(ii.taxAmount) FROM invoice_items ii
               JOIN invoices i ON i.id = ii.invoiceId
               WHERE i.ts BETWEEN ? AND ? AND i.status<>'VOID' GROUP BY ii.taxRate ORDER BY ii.taxRate""",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                val rate = c.getDouble(0); val taxable = c.getLong(1); val tax = c.getLong(2)
                val half = Money.half(tax)
                out.add(arrayOf(rate.toString(), Money.fmt(taxable), Money.fmt(half), Money.fmt(tax - half), Money.fmt(tax)))
            }
        }
        return out
    }

    fun profitBetween(from: Long, to: Long): Long {
        readableDatabase.rawQuery(
            """SELECT SUM((ii.rate - IFNULL(it.cost,0)) * ii.qty) FROM invoice_items ii
               JOIN invoices i ON i.id = ii.invoiceId LEFT JOIN items it ON it.id = ii.itemId
               WHERE i.ts BETWEEN ? AND ? AND i.status<>'VOID'""",
            arrayOf(from.toString(), to.toString())).use { c ->
            return if (c.moveToFirst()) Math.round(c.getDouble(0)) else 0L
        }
    }

    fun itemWiseSales(from: Long, to: Long, limit: Int = 100): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT ii.descr, ii.unit, SUM(ii.qty), SUM(ii.amount) FROM invoice_items ii
               JOIN invoices i ON i.id = ii.invoiceId WHERE i.ts BETWEEN ? AND ? AND i.status<>'VOID'
               GROUP BY ii.descr, ii.unit ORDER BY SUM(ii.amount) DESC LIMIT $limit""",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(c.getString(0), Money.qty(c.getDouble(2)) + " " + c.getString(1), Money.fmt(c.getLong(3))))
            }
        }
        return out
    }

    fun paymentSplit(from: Long, to: Long): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            "SELECT paymentMode, COUNT(*), SUM(grandTotal) FROM invoices WHERE ts BETWEEN ? AND ? AND status<>'VOID' GROUP BY paymentMode",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) out.add(arrayOf(c.getString(0), c.getInt(1).toString(), Money.fmt(c.getLong(2))))
        }
        return out
    }

    /** Money actually collected, by tender: split bills from the payments table, others from their mode. */
    fun tenderSplit(from: Long, to: Long): List<Array<String>> {
        val modes = LinkedHashMap<String, LongArray>()
        fun add(mode: String, n: Int, amt: Long) {
            val cur = modes[mode]
            if (cur == null) {
                modes[mode] = longArrayOf(n.toLong(), amt)
            } else {
                cur[0] = cur[0] + n
                cur[1] = cur[1] + amt
            }
        }
        readableDatabase.rawQuery(
            """SELECT p.mode, COUNT(DISTINCT p.invoiceId), SUM(p.amount) FROM payments p
               JOIN invoices i ON i.id = p.invoiceId
               WHERE i.ts BETWEEN ? AND ? AND i.status<>'VOID' GROUP BY p.mode""",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) add(c.getString(0) ?: "Other", c.getInt(1), c.getLong(2))
        }
        readableDatabase.rawQuery(
            """SELECT i.paymentMode, COUNT(*), SUM(i.grandTotal) FROM invoices i
               WHERE i.ts BETWEEN ? AND ? AND i.status<>'VOID'
                 AND i.id NOT IN (SELECT invoiceId FROM payments) GROUP BY i.paymentMode""",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                val mode = c.getString(0) ?: "Other"
                val amt = c.getLong(2)
                val n = c.getInt(1)
                if (mode == "Finance") {
                    // only the down payment is money in hand; the rest is receivable
                    add("Finance (down payment)", n, amt)
                } else add(mode, n, amt)
            }
        }
        val out = ArrayList<Array<String>>()
        for ((k, v) in modes) out.add(arrayOf(k, v[0].toInt().toString(), Money.fmt(v[1])))
        return out
    }

    fun creditOutstanding(): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT IFNULL(NULLIF(customerName,''),'Walk-in (credit)') n, COUNT(*), SUM(grandTotal)
               FROM invoices WHERE status='CREDIT' GROUP BY n ORDER BY SUM(grandTotal) DESC""", null).use { c ->
            while (c.moveToNext()) out.add(arrayOf(c.getString(0), c.getInt(1).toString(), Money.fmt(c.getLong(2))))
        }
        return out
    }

    fun markPaid(id: Long) {
        writableDatabase.execSQL("UPDATE invoices SET status='PAID' WHERE id=?", arrayOf<Any>(id))
    }

    // ---------------- backup ----------------

    /**
     * A file written before P1S20 (a backup, a bill export, a peer device) holds money
     * in rupees. Each money value in the row becomes paise; everything else is left
     * alone. Without this an old backup restored into a paise shop reads a 199.00
     * bill as 1.99.
     */
    private fun rupeesRowToPaise(o: JSONObject) {
        val keys = ArrayList<String>()
        val it = o.keys()
        while (it.hasNext()) keys.add(it.next())
        for (k in keys) {
            if (k !in MONEY_NAMES) continue
            val v = o.opt(k)
            if (v == null || v === JSONObject.NULL) continue
            if (v is Number) o.put(k, Money.p(v.toDouble()))
        }
    }

    /** One money value out of a bill file: paise already, or rupees from an older build. */
    private fun moneyOf(o: JSONObject, key: String, inPaise: Boolean): Long =
        if (inPaise) o.optLong(key, 0L) else Money.p(o.optDouble(key, 0.0))

    /** True when the file already counts in paise. */
    private fun fileInPaise(root: JSONObject): Boolean = root.optString("_moneyUnit", "") == "paise"

    fun exportJson(): String {
        val root = JSONObject()
        val db = readableDatabase
        val tables = listOf("shop", "users", "categories", "items", "invoices", "invoice_items", "purchases", "purchase_items", "stock_moves", "serials", "suppliers", "khata_payments", "audit", "schemes", "claims", "credit_notes", "incentives", "challans", "challan_items", "gstins", "outlets", "outlet_stock", "outlet_price", "group_keys", "transfers")
        for (t in tables) {
            val arr = JSONArray()
            db.rawQuery("SELECT * FROM $t", null).use { c ->
                while (c.moveToNext()) {
                    val o = JSONObject()
                    for (i in 0 until c.columnCount) {
                        val name = c.getColumnName(i)
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_INTEGER -> o.put(name, c.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT -> o.put(name, c.getDouble(i))
                            Cursor.FIELD_TYPE_NULL -> o.put(name, JSONObject.NULL)
                            else -> o.put(name, c.getString(i))
                        }
                    }
                    arr.put(o)
                }
            }
            root.put(t, arr)
        }
        root.put("_exportedAt", System.currentTimeMillis())
        root.put("_moneyUnit", "paise")
        return root.toString()
    }

    fun importJson(json: String) {
        val root = JSONObject(json)
        val inPaise = fileInPaise(root)
        val db = writableDatabase
        db.beginTransaction()
        try {
            val tables = listOf("invoice_items", "invoices", "purchase_items", "purchases", "stock_moves", "serials", "items", "categories", "users", "shop", "suppliers", "khata_payments", "audit", "schemes", "claims", "credit_notes", "incentives", "challans", "challan_items", "gstins", "outlets", "outlet_stock", "outlet_price", "group_keys", "transfers")
            for (t in tables) db.execSQL("DELETE FROM $t")
            db.execSQL("DELETE FROM ledger_postings"); db.execSQL("DELETE FROM day_closes")
            for (t in listOf("shop", "users", "categories", "items", "invoices", "invoice_items", "purchases", "purchase_items", "stock_moves", "serials", "suppliers", "khata_payments", "audit", "schemes", "claims", "credit_notes", "incentives", "challans", "challan_items", "gstins", "outlets", "outlet_stock", "outlet_price", "group_keys", "transfers")) {
                val arr = root.optJSONArray(t) ?: continue
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    if (!inPaise) rupeesRowToPaise(o)
                    val cv = ContentValues()
                    val keys = o.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = o.get(k)
                        when (v) {
                            is Int -> cv.put(k, v)
                            is Long -> cv.put(k, v)
                            is Double -> cv.put(k, v)
                            is Boolean -> cv.put(k, if (v) 1 else 0)
                            JSONObject.NULL -> cv.putNull(k)
                            else -> cv.put(k, v.toString())
                        }
                    }
                    db.insert(t, null, cv)
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        // the rows came in directly, not through saveInvoice: post them from what landed
        try { backfillLedger(writableDatabase) } catch (e: Exception) { }
    }

    fun wipeAll() {
        val db = writableDatabase
        for (t in listOf("invoice_items", "invoices", "purchase_items", "purchases", "stock_moves", "serials", "returns", "customers", "items", "categories", "users", "shop", "suppliers", "khata_payments", "audit", "schemes", "claims", "credit_notes", "incentives", "challans", "challan_items", "gstins", "outlets", "outlet_stock", "outlet_price", "group_keys", "transfers",
                "ledger_postings", "day_closes"))
            db.execSQL("DELETE FROM $t")
    }

    // ---------------- device identity & sync ----------------

    fun ensureDevice(): ShopProfile {
        val p = profile()
        var changed = false
        if (p.deviceId.isBlank()) { p.deviceId = java.util.UUID.randomUUID().toString(); changed = true }
        if (p.deviceName.isBlank()) { p.deviceName = (android.os.Build.MODEL ?: "phone").trim(); changed = true }
        if (p.syncPin.isBlank()) { p.syncPin = (1000 + (Math.random() * 9000).toInt()).toString(); changed = true }
        if (p.deviceRole.isBlank()) { p.deviceRole = "OWNER"; changed = true }
        if (changed) saveProfile(p)
        return p
    }

    fun exportCatalogue(): String {
        val root = JSONObject()
        val p = profile()
        val shop = JSONObject().apply {
            put("name", p.name); put("gstin", p.gstin); put("taxMode", p.taxMode)
            put("jurisdiction", p.jurisdiction); put("declaration", p.declaration)
            put("footerNote", p.footerNote); put("rateIncludesTax", p.rateIncludesTax)
            put("invoicePrefix", p.invoicePrefix); put("invoiceTemplate", p.invoiceTemplate)
            put("noteDefault", p.noteDefault); put("termsDefault", p.termsDefault)
            put("enabledUnits", p.enabledUnits)
        }
        root.put("shop", shop)
        val cats = JSONArray()
        for (c in categories()) cats.put(JSONObject().apply { put("name", c.name) })
        root.put("categories", cats)
        val its = JSONArray()
        for (i in items(limit = 5000)) {
            its.put(JSONObject().apply {
                put("name", i.name); put("brand", i.brand); put("variant", i.variant)
                put("categoryName", categories().firstOrNull { it.id == i.categoryId }?.name ?: "")
                put("hsn", i.hsn); put("barcode", i.barcode); put("unit", i.unit)
                put("rate", i.rate); put("mrp", i.mrp); put("cost", i.cost)
                put("taxRate", i.taxRate); put("stock", i.stock); put("lowStock", i.lowStock)
                put("trackSerial", i.trackSerial)
            })
        }
        root.put("items", its)
        root.put("_moneyUnit", "paise")
        return root.toString()
    }

    fun importCatalogue(json: String): Int {
        val root = JSONObject(json)
        val inPaise = fileInPaise(root)
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM categories")
            db.execSQL("DELETE FROM items")
            val catMap = HashMap<String, Long>()
            val cats = root.optJSONArray("categories")
            if (cats != null) for (i in 0 until cats.length()) {
                val n = cats.getJSONObject(i).optString("name")
                if (n.isNotBlank() && !catMap.containsKey(n)) {
                    val cv = ContentValues().apply { put("name", n) }
                    catMap[n] = db.insert("categories", null, cv)
                }
            }
            val its = root.optJSONArray("items")
            var count = 0
            if (its != null) for (i in 0 until its.length()) {
                val o = its.getJSONObject(i)
                val cv = ContentValues().apply {
                    put("name", o.optString("name")); put("brand", o.optString("brand"))
                    put("variant", o.optString("variant"))
                    put("categoryId", catMap[o.optString("categoryName")] ?: 0L)
                    put("hsn", o.optString("hsn")); put("barcode", o.optString("barcode"))
                    put("unit", o.optString("unit", "pcs")); put("rate", moneyOf(o, "rate", inPaise))
                    put("mrp", moneyOf(o, "mrp", inPaise)); put("cost", moneyOf(o, "cost", inPaise))
                    put("taxRate", o.optDouble("taxRate", 0.0)); put("stock", o.optDouble("stock", 0.0))
                    put("lowStock", o.optDouble("lowStock", 0.0))
                    put("trackSerial", if (o.optBoolean("trackSerial")) 1 else 0)
                    put("active", 1)
                }
                db.insert("items", null, cv); count++
            }
            db.setTransactionSuccessful()
            return count
        } finally { db.endTransaction() }
    }

    fun exportBills(sinceTs: Long = 0L): String {
        val root = JSONObject()
        val p = profile()
        root.put("deviceId", p.deviceId)
        root.put("deviceName", p.deviceName)
        val arr = JSONArray()
        val invs = ArrayList<Invoice>()
        readableDatabase.rawQuery("SELECT id FROM invoices WHERE ts >= ? ORDER BY ts", arrayOf(sinceTs.toString())).use { c ->
            while (c.moveToNext()) invs.add(invoice(c.getLong(0))!!)
        }
        for (inv in invs) arr.put(invoiceToJson(inv))
        root.put("invoices", arr)
        root.put("_moneyUnit", "paise")
        return root.toString()
    }

    private fun invoiceToJson(inv: Invoice): JSONObject {
        val o = JSONObject()
        o.put("uuid", inv.uuid.ifBlank { java.util.UUID.randomUUID().toString() })
        o.put("number", inv.number); o.put("ts", inv.ts)
        o.put("customerName", inv.customerName); o.put("customerPhone", inv.customerPhone)
        o.put("customerGstin", inv.customerGstin); o.put("paymentMode", inv.paymentMode)
        o.put("subtotal", inv.subtotal); o.put("discount", inv.discount)
        o.put("taxable", inv.taxable); o.put("cgst", inv.cgst); o.put("sgst", inv.sgst)
        o.put("igst", inv.igst); o.put("roundOff", inv.roundOff); o.put("grandTotal", inv.grandTotal)
        o.put("notes", inv.notes); o.put("createdBy", inv.createdBy); o.put("status", inv.status)
        o.put("deviceId", inv.deviceId)
        val lines = JSONArray()
        for (l in inv.lines) {
            lines.put(JSONObject().apply {
                put("descr", l.descr); put("hsn", l.hsn); put("qty", l.qty); put("unit", l.unit)
                put("rate", l.rate); put("amount", l.amount); put("taxRate", l.taxRate)
                put("taxAmount", l.taxAmount); put("serial", l.serial); put("overriddenBy", l.overriddenBy)
            })
        }
        o.put("lines", lines)
        return o
    }

    fun mergeIncoming(json: String): Int {
        val root = JSONObject(json)
        val inPaise = fileInPaise(root)
        val arr = root.optJSONArray("invoices") ?: return 0
        val db = writableDatabase
        var added = 0
        db.beginTransaction()
        try {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val uuid = o.optString("uuid")
                if (uuid.isBlank()) continue
                var exists = false
                readableDatabase.rawQuery("SELECT id FROM invoices WHERE uuid=?", arrayOf(uuid)).use { c ->
                    exists = c.moveToFirst()
                }
                if (exists) continue
                val cv = ContentValues().apply {
                    put("number", o.optString("number")); put("ts", o.optLong("ts"))
                    put("customerName", o.optString("customerName")); put("customerPhone", o.optString("customerPhone"))
                    put("customerGstin", o.optString("customerGstin")); put("paymentMode", o.optString("paymentMode"))
                    put("subtotal", moneyOf(o, "subtotal", inPaise)); put("discount", moneyOf(o, "discount", inPaise))
                    put("taxable", moneyOf(o, "taxable", inPaise)); put("cgst", moneyOf(o, "cgst", inPaise))
                    put("sgst", moneyOf(o, "sgst", inPaise)); put("igst", moneyOf(o, "igst", inPaise))
                    put("roundOff", moneyOf(o, "roundOff", inPaise)); put("grandTotal", moneyOf(o, "grandTotal", inPaise))
                    put("notes", o.optString("notes")); put("createdBy", o.optString("createdBy"))
                    put("status", o.optString("status", "PAID")); put("uuid", uuid)
                    put("deviceId", o.optString("deviceId"))
                }
                val id = db.insert("invoices", null, cv)
                // a bill that arrived from another phone belongs in the books too
                if (id > 0L && !isLockedMonth(monthOf(o.optLong("ts")))) {
                    invoice(id)?.let { postBill(db, it, id) }
                }
                val lines = o.optJSONArray("lines")
                if (lines != null) for (k in 0 until lines.length()) {
                    val l = lines.getJSONObject(k)
                    val lc = ContentValues().apply {
                        put("invoiceId", id); put("itemId", 0)
                        put("descr", l.optString("descr")); put("hsn", l.optString("hsn"))
                        put("qty", l.optDouble("qty", 0.0)); put("unit", l.optString("unit"))
                        put("rate", moneyOf(l, "rate", inPaise)); put("amount", moneyOf(l, "amount", inPaise))
                        put("taxRate", l.optDouble("taxRate", 0.0)); put("taxAmount", moneyOf(l, "taxAmount", inPaise))
                        put("serial", l.optString("serial")); put("overriddenBy", l.optString("overriddenBy"))
                    }
                    db.insert("invoice_items", null, lc)
                    val it = itemByBarcodeOrName("", l.optString("descr"))
                    if (it != null) {
                        db.execSQL("UPDATE items SET stock = stock - ? WHERE id=?",
                            arrayOf<Any>(l.optDouble("qty", 0.0), it.id))
                        val sm = ContentValues().apply {
                            put("itemId", it.id); put("ts", o.optLong("ts"))
                            put("qty", -l.optDouble("qty", 0.0)); put("type", "SALE_SYNC")
                            put("ref", o.optString("number")); put("note", o.optString("createdBy"))
                        }
                        db.insert("stock_moves", null, sm)
                    }
                }
                added++
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return added
    }

    fun itemByBarcodeOrName(barcode: String, name: String): Item? {
        if (barcode.isNotBlank()) itemByBarcode(barcode)?.let { return it }
        if (name.isBlank()) return null
        readableDatabase.rawQuery("SELECT * FROM items WHERE active=1", null).use { c ->
            while (c.moveToNext()) {
                val it = itemFrom(c)
                if (it.fullName().equals(name, true)) return it
            }
        }
        return null
    }

    fun salesByUser(from: Long, to: Long): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT IFNULL(NULLIF(createdBy,''),'Owner'), COUNT(*), SUM(grandTotal)
               FROM invoices WHERE ts BETWEEN ? AND ? AND status<>'VOID'
               GROUP BY 1 ORDER BY SUM(grandTotal) DESC""",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) out.add(arrayOf(c.getString(0), c.getInt(1).toString(), Money.fmt(c.getLong(2))))
        }
        return out
    }

    fun priceOverrides(from: Long, to: Long, limit: Int = 50): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT ii.descr, ii.rate, ii.overriddenBy, i.number, i.createdBy
               FROM invoice_items ii JOIN invoices i ON i.id = ii.invoiceId
               WHERE i.ts BETWEEN ? AND ? AND ii.overriddenBy <> '' ORDER BY i.ts DESC LIMIT $limit""",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(c.getString(0), Money.fmt(c.getLong(1)), c.getString(2) ?: "", c.getString(3) ?: "", c.getString(4) ?: ""))
            }
        }
        return out
    }

    // ---------------- GST filing ----------------

    data class GstLine(
        val number: String, val ts: Long, val gstin: String, val custName: String,
        val custAddr: String, val status: String, val descr: String, val hsn: String,
        val unit: String, val qty: Double, val amount: Long, val taxRate: Double,
        val taxAmount: Long, val grandTotal: Long, val paymentMode: String
    )

    fun gstLinesFor(outletIds: List<Long>, from: Long, to: Long): List<GstLine> =
        gstLines(from, to, outletIds)

    fun gstLines(from: Long, to: Long, outletIds: List<Long> = emptyList()): List<GstLine> {
        val out = ArrayList<GstLine>()
        readableDatabase.rawQuery(
            """SELECT i.number, i.ts, i.customerGstin, i.customerName, i.customerAddress, i.status,
                      ii.descr, ii.hsn, ii.unit, ii.qty, ii.amount, ii.taxRate, ii.taxAmount,
                      i.grandTotal, i.paymentMode
               FROM invoice_items ii JOIN invoices i ON i.id = ii.invoiceId
               WHERE i.ts BETWEEN ? AND ?""" +
                (if (outletIds.isNotEmpty()) " AND IFNULL(i.outletId,0) IN (" + outletIds.joinToString(",") + ")" else "") +
                " ORDER BY i.ts",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                out.add(GstLine(
                    number = c.getString(0) ?: "", ts = c.getLong(1),
                    gstin = c.getString(2) ?: "", custName = c.getString(3) ?: "",
                    custAddr = c.getString(4) ?: "", status = c.getString(5) ?: "",
                    descr = c.getString(6) ?: "", hsn = c.getString(7) ?: "",
                    unit = c.getString(8) ?: "", qty = c.getDouble(9), amount = c.getLong(10),
                    taxRate = c.getDouble(11), taxAmount = c.getLong(12),
                    grandTotal = c.getLong(13), paymentMode = c.getString(14) ?: ""
                ))
            }
        }
        return out
    }

    // ---------------- customers ----------------

    private fun custFrom(c: Cursor) = Customer(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        name = s(c, "name"), phone = s(c, "phone"), address = s(c, "address"),
        gstin = s(c, "gstin"), photoPath = s(c, "photoPath"),
        createdAt = cl(c, "createdAt")
    )

    fun customers(query: String = ""): List<Customer> {
        val out = ArrayList<Customer>()
        val args = ArrayList<String>()
        var sql = "SELECT * FROM customers"
        if (query.isNotBlank()) {
            sql += " WHERE name LIKE ? OR phone LIKE ?"
            val q = "%" + query.trim() + "%"
            args.add(q); args.add(q)
        }
        sql += " ORDER BY name LIMIT 500"
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) out.add(custFrom(c))
        }
        return out
    }

    fun customerByPhone(phone: String): Customer? {
        if (phone.isBlank()) return null
        readableDatabase.rawQuery("SELECT * FROM customers WHERE phone=?", arrayOf(phone.trim())).use { c ->
            return if (c.moveToFirst()) custFrom(c) else null
        }
    }

    fun saveCustomer(cust: Customer): Long {
        val cv = ContentValues().apply {
            put("name", cust.name); put("phone", cust.phone); put("address", cust.address)
            put("gstin", cust.gstin); put("photoPath", cust.photoPath)
            put("createdAt", if (cust.createdAt > 0) cust.createdAt else System.currentTimeMillis())
        }
        return if (cust.id > 0) {
            writableDatabase.update("customers", cv, "id=?", arrayOf(cust.id.toString())); cust.id
        } else {
            val existing = customerByPhone(cust.phone)
            if (existing != null) {
                writableDatabase.update("customers", cv, "id=?", arrayOf(existing.id.toString())); existing.id
            } else writableDatabase.insert("customers", null, cv)
        }
    }

    // ---------------- returns / DOA ----------------

    private fun retFrom(c: Cursor) = ReturnRec(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        invoiceId = cl(c, "invoiceId"), invoiceNumber = s(c, "invoiceNumber"),
        itemId = cl(c, "itemId"), descr = s(c, "descr"), serial = s(c, "serial"),
        qty = cd(c, "qty"), reason = s(c, "reason"), brand = s(c, "brand"),
        claimStatus = s(c, "claimStatus").ifBlank { "PENDING" }, note = s(c, "note"),
        ts = cl(c, "ts"), createdBy = s(c, "createdBy")
    )

    fun returns(): List<ReturnRec> {
        val out = ArrayList<ReturnRec>()
        readableDatabase.rawQuery("SELECT * FROM returns ORDER BY ts DESC LIMIT 300", null).use { c ->
            while (c.moveToNext()) out.add(retFrom(c))
        }
        return out
    }

    /** Records a returned unit. The unit goes to the defective pile, not back to sellable stock. */
    fun addReturn(inv: Invoice, line: InvoiceLine, reason: String, note: String, by: String): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val item = if (line.itemId > 0) item(line.itemId) else null
            val cv = ContentValues().apply {
                put("invoiceId", inv.id); put("invoiceNumber", inv.number)
                put("itemId", line.itemId); put("descr", line.descr); put("serial", line.serial)
                put("qty", line.qty); put("reason", reason)
                put("brand", item?.brand ?: ""); put("claimStatus", "PENDING")
                put("note", note); put("ts", System.currentTimeMillis()); put("createdBy", by)
            }
            val id = db.insert("returns", null, cv)
            if (line.itemId > 0) {
                db.execSQL("UPDATE items SET defective = IFNULL(defective,0) + ? WHERE id=?",
                    arrayOf<Any>(line.qty, line.itemId))
                val sm = ContentValues().apply {
                    put("itemId", line.itemId); put("ts", System.currentTimeMillis()); put("qty", 0.0)
                    put("type", "DOA"); put("ref", inv.number); put("note", reason)
                }
                db.insert("stock_moves", null, sm)
            }
            if (inv.brandDiscount > 50L) {
                val cl = ContentValues().apply {
                    put("invoiceId", id); put("company", inv.schemeCompany); put("modelName", inv.schemeName)
                    put("ts", inv.ts); put("amount", inv.brandDiscount); put("code", inv.upgradeCode)
                    put("status", "OPEN"); put("noteId", 0)
                }
                db.insert("claims", null, cl)
            }
            db.setTransactionSuccessful()
            return id
        } finally { db.endTransaction() }
    }

    fun setReturnStatus(id: Long, status: String) {
        writableDatabase.execSQL("UPDATE returns SET claimStatus=? WHERE id=?", arrayOf<Any>(status, id))
    }

    // ---------------- finance ----------------

    fun financeByCompany(from: Long, to: Long): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        readableDatabase.rawQuery(
            """SELECT IFNULL(NULLIF(financeCompany,''),'Unnamed'),
                      COUNT(*), SUM(grandTotal), SUM(downPayment), SUM(financeAmount)
               FROM invoices WHERE ts BETWEEN ? AND ? AND status<>'VOID' AND paymentMode='Finance'
               GROUP BY 1 ORDER BY SUM(financeAmount) DESC""",
            arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                out.add(arrayOf(c.getString(0), c.getInt(1).toString(), Money.fmt(c.getLong(2)),
                    Money.fmt(c.getLong(3)), Money.fmt(c.getLong(4))))
            }
        }
        return out
    }

    // ---------------- demo ----------------


    /** Sample catalogues for the other shop types. Small, but real enough to bill from. */
    private fun seedSample(type: String) {
        data class S(val name: String, val cat: String, val hsn: String, val unit: String,
                     val rate: Double, val cost: Double, val tax: Double, val stock: Double,
                     val kind: String = "RESALE")

        val cats: List<String>
        val rows: List<S>
        val units: String
        when (type) {
            "chaat" -> {
                cats = listOf("Chaat", "Beverages", "Raw material")
                units = "plate,pc,cup,kg,g"
                rows = listOf(
                    S("Samosa", "Chaat", "2106", "pc", 20.0, 6.0, 5.0, 0.0, "MADE"),
                    S("Kachori", "Chaat", "2106", "pc", 20.0, 6.0, 5.0, 0.0, "MADE"),
                    S("Aloo Chaat", "Chaat", "2106", "plate", 60.0, 18.0, 5.0, 0.0, "MADE"),
                    S("Dahi Bhalla", "Chaat", "2106", "plate", 70.0, 22.0, 5.0, 0.0, "MADE"),
                    S("Masala Chai", "Beverages", "0902", "cup", 15.0, 4.0, 5.0, 0.0, "MADE"),
                    S("Maida", "Raw material", "1101", "kg", 45.0, 42.0, 5.0, 25.0, "RAW"),
                    S("Besan", "Raw material", "1106", "kg", 95.0, 90.0, 5.0, 10.0, "RAW"),
                    S("Refined Oil", "Raw material", "1507", "litre", 145.0, 140.0, 5.0, 15.0, "RAW"))
            }
            "sweet" -> {
                cats = listOf("Mithai", "Namkeen", "Raw material")
                units = "kg,g,pc,box"
                rows = listOf(
                    S("Kaju Katli", "Mithai", "2106", "kg", 1000.0, 720.0, 5.0, 8.0),
                    S("Gulab Jamun", "Mithai", "2106", "kg", 420.0, 300.0, 5.0, 6.0),
                    S("Rasgulla", "Mithai", "2106", "kg", 380.0, 270.0, 5.0, 6.0),
                    S("Soan Papdi", "Mithai", "2106", "kg", 360.0, 250.0, 5.0, 10.0),
                    S("Bhujia", "Namkeen", "2106", "kg", 320.0, 240.0, 5.0, 7.0),
                    S("Sugar", "Raw material", "1701", "kg", 48.0, 45.0, 5.0, 50.0, "RAW"),
                    S("Ghee", "Raw material", "0405", "kg", 620.0, 600.0, 5.0, 12.0, "RAW"),
                    S("Milk", "Raw material", "0401", "litre", 60.0, 56.0, 0.0, 20.0, "RAW"))
            }
            "grocery" -> {
                cats = listOf("Staples", "Packaged", "Household")
                units = "kg,g,pc,packet,litre"
                rows = listOf(
                    S("Aashirvaad Atta 5kg", "Staples", "1101", "packet", 275.0, 245.0, 5.0, 20.0),
                    S("Sona Masuri Rice", "Staples", "1006", "kg", 62.0, 54.0, 5.0, 50.0),
                    S("Toor Dal", "Staples", "0713", "kg", 165.0, 148.0, 5.0, 30.0),
                    S("Sunflower Oil 1L", "Staples", "1512", "litre", 155.0, 140.0, 5.0, 25.0),
                    S("Tata Salt 1kg", "Packaged", "2501", "packet", 28.0, 23.0, 5.0, 40.0),
                    S("Amul Butter 500g", "Packaged", "0405", "packet", 285.0, 262.0, 5.0, 12.0),
                    S("Parle-G 800g", "Packaged", "1905", "packet", 90.0, 78.0, 5.0, 18.0),
                    S("Surf Excel 1kg", "Household", "3402", "packet", 230.0, 205.0, 18.0, 15.0))
            }
            "variety" -> {
                cats = listOf("Stationery", "Household", "Novelty")
                units = "pc,packet,set"
                rows = listOf(
                    S("Reynolds Pen", "Stationery", "9608", "pc", 10.0, 7.0, 18.0, 100.0),
                    S("Classmate Notebook 200pg", "Stationery", "4820", "pc", 60.0, 45.0, 18.0, 40.0),
                    S("A4 Paper Ream", "Stationery", "4802", "packet", 320.0, 275.0, 18.0, 10.0),
                    S("Steel Water Bottle 1L", "Household", "9617", "pc", 450.0, 330.0, 18.0, 12.0),
                    S("Umbrella", "Household", "6601", "pc", 350.0, 240.0, 18.0, 8.0),
                    S("LED Bulb 9W", "Household", "8539", "pc", 120.0, 85.0, 18.0, 30.0),
                    S("Gift Wrap Sheet", "Novelty", "4821", "pc", 30.0, 18.0, 18.0, 60.0),
                    S("Greeting Card", "Novelty", "4909", "pc", 45.0, 25.0, 18.0, 35.0))
            }
            "gift" -> {
                cats = listOf("Toys", "Bags", "Gifts")
                units = "pc,set,packet"
                rows = listOf(
                    S("Remote Control Car", "Toys", "9503", "pc", 899.0, 620.0, 18.0, 6.0),
                    S("Building Blocks Set", "Toys", "9503", "set", 649.0, 430.0, 18.0, 8.0),
                    S("Soft Teddy 12in", "Toys", "9503", "pc", 399.0, 240.0, 18.0, 10.0),
                    S("School Backpack", "Bags", "4202", "pc", 749.0, 480.0, 18.0, 12.0),
                    S("Ladies Handbag", "Bags", "4202", "pc", 1199.0, 760.0, 18.0, 7.0),
                    S("Gift Hamper Box", "Gifts", "4819", "pc", 250.0, 150.0, 18.0, 20.0),
                    S("Scented Candle Set", "Gifts", "3406", "set", 499.0, 300.0, 18.0, 9.0),
                    S("Photo Frame", "Gifts", "8306", "pc", 349.0, 200.0, 18.0, 14.0))
            }
            "computers" -> {
                cats = listOf("Monitors", "Peripherals", "Storage & memory", "Printing", "Networking")
                units = "pcs,set,box"
                rows = listOf(
                    S("Dell 24in Monitor", "Monitors", "8528", "pcs", 12500.0, 10200.0, 18.0, 8.0),
                    S("LG 22in Monitor", "Monitors", "8528", "pcs", 8900.0, 7300.0, 18.0, 6.0),
                    S("Logitech Keyboard K120", "Peripherals", "8471", "pcs", 650.0, 470.0, 18.0, 25.0),
                    S("HP Optical Mouse", "Peripherals", "8471", "pcs", 420.0, 290.0, 18.0, 40.0),
                    S("Mechanical Keyboard", "Peripherals", "8471", "pcs", 3200.0, 2450.0, 18.0, 8.0),
                    S("Webcam 1080p", "Peripherals", "8525", "pcs", 2100.0, 1550.0, 18.0, 10.0),
                    S("Headset with mic", "Peripherals", "8518", "pcs", 1450.0, 1050.0, 18.0, 12.0),
                    S("SSD 512GB NVMe", "Storage & memory", "8523", "pcs", 4200.0, 3450.0, 18.0, 15.0),
                    S("RAM 8GB DDR4", "Storage & memory", "8473", "pcs", 2100.0, 1680.0, 18.0, 20.0),
                    S("Pen Drive 64GB", "Storage & memory", "8523", "pcs", 620.0, 430.0, 18.0, 30.0),
                    S("External HDD 1TB", "Storage & memory", "8471", "pcs", 4100.0, 3350.0, 18.0, 9.0),
                    S("HP LaserJet 108w", "Printing", "8443", "pcs", 15400.0, 12900.0, 18.0, 4.0),
                    S("Epson Ink Bottle", "Printing", "3215", "box", 480.0, 360.0, 18.0, 20.0),
                    S("A4 Paper Ream", "Printing", "4802", "box", 320.0, 265.0, 18.0, 25.0),
                    S("TP-Link Router N300", "Networking", "8517", "pcs", 1650.0, 1220.0, 18.0, 12.0),
                    S("Cat6 Cable 5m", "Networking", "8544", "pcs", 220.0, 140.0, 18.0, 35.0))
            }
            "hardware" -> {
                cats = listOf("Building material", "Paint", "Plumbing", "Electrical", "Fasteners", "Tools", "Sanitaryware")
                units = "bag,kg,mtr,pc,box,bundle,litre,sqft"
                rows = listOf(
                    S("UltraTech Cement 50kg", "Building material", "2523", "bag", 430.0, 385.0, 18.0, 40.0),
                    S("Red Bricks", "Building material", "6904", "pc", 9.0, 7.0, 5.0, 2000.0),
                    S("River Sand", "Building material", "2505", "sqft", 55.0, 45.0, 5.0, 500.0),
                    S("TMT Steel Bar 12mm", "Building material", "7214", "kg", 68.0, 61.0, 18.0, 800.0),
                    S("Tractor Emulsion 20L", "Paint", "3209", "litre", 3400.0, 2950.0, 18.0, 6.0),
                    S("Wall Putty 40kg", "Paint", "3214", "bag", 1050.0, 890.0, 18.0, 10.0),
                    S("Paint Brush 4in", "Paint", "9603", "pc", 120.0, 78.0, 18.0, 25.0),
                    S("CPVC Pipe 1in", "Plumbing", "3917", "mtr", 145.0, 112.0, 18.0, 60.0),
                    S("PVC Elbow 1in", "Plumbing", "3917", "pc", 28.0, 18.0, 18.0, 120.0),
                    S("Brass Tap", "Plumbing", "8481", "pc", 650.0, 480.0, 18.0, 15.0),
                    S("Water Tank 1000L", "Plumbing", "3925", "pc", 7200.0, 6100.0, 18.0, 4.0),
                    S("Finolex Wire 1.5sqmm", "Electrical", "8544", "mtr", 32.0, 25.0, 18.0, 300.0),
                    S("Modular Switch 6A", "Electrical", "8536", "pc", 85.0, 58.0, 18.0, 80.0),
                    S("MCB 16A", "Electrical", "8536", "pc", 320.0, 235.0, 18.0, 30.0),
                    S("LED Bulb 9W", "Electrical", "8539", "pc", 110.0, 72.0, 18.0, 50.0),
                    S("Wood Screws 2in", "Fasteners", "7318", "box", 240.0, 175.0, 18.0, 20.0),
                    S("Door Hinge 4in", "Fasteners", "8302", "pc", 95.0, 62.0, 18.0, 60.0),
                    S("Mortise Lock Set", "Fasteners", "8301", "pc", 1450.0, 1080.0, 18.0, 8.0),
                    S("Claw Hammer 500g", "Tools", "8205", "pc", 380.0, 265.0, 18.0, 12.0),
                    S("Measuring Tape 5m", "Tools", "9017", "pc", 210.0, 140.0, 18.0, 18.0),
                    S("Wash Basin", "Sanitaryware", "6910", "pc", 2200.0, 1750.0, 18.0, 6.0),
                    S("Fevicol 1kg", "Fasteners", "3506", "pc", 320.0, 265.0, 18.0, 15.0))
            }
            "electronics" -> { // televisions and appliances
                cats = listOf("Televisions", "Appliances", "Accessories")
                units = "pcs,set"
                rows = listOf(
                    S("Samsung 43in Smart TV", "Televisions", "8528", "pcs", 32990.0, 27500.0, 18.0, 4.0),
                    S("LG 1.5 Ton Split AC", "Appliances", "8415", "pcs", 38990.0, 32500.0, 18.0, 3.0),
                    S("Whirlpool 265L Fridge", "Appliances", "8418", "pcs", 28990.0, 24000.0, 18.0, 4.0),
                    S("IFB 7kg Washing Machine", "Appliances", "8450", "pcs", 26490.0, 21800.0, 18.0, 3.0),
                    S("Voltas 1.5 Ton Window AC", "Appliances", "8415", "pcs", 27990.0, 23000.0, 18.0, 2.0),
                    S("Stabiliser 5KVA", "Accessories", "8504", "pcs", 3499.0, 2450.0, 18.0, 8.0),
                    S("HDMI Cable 2m", "Accessories", "8544", "pcs", 499.0, 210.0, 18.0, 20.0),
                    S("Wall Mount Bracket", "Accessories", "8302", "set", 899.0, 480.0, 18.0, 12.0))
            }
            else -> {
                cats = listOf("General")
                units = "pcs,kg,mtr,box"
                rows = listOf(
                    S("Sample item A", "General", "9999", "pcs", 100.0, 75.0, 18.0, 20.0),
                    S("Sample item B", "General", "9999", "pcs", 250.0, 180.0, 18.0, 12.0),
                    S("Sample item C", "General", "9999", "pcs", 60.0, 40.0, 18.0, 40.0))
            }
        }
        val p = profile().copy(enabledUnits = units)
        saveProfile(p)
        val catIds = HashMap<String, Long>()
        for (c in cats) catIds[c] = addCategory(c)
        for (r in rows) {
            saveItem(Item(name = r.name, categoryId = catIds[r.cat] ?: 0L, hsn = r.hsn,
                barcode = "", unit = r.unit, rate = Money.p(r.rate), mrp = Money.p(r.rate), cost = Money.p(r.cost),
                taxRate = r.tax, stock = r.stock, lowStock = 2.0, itemType = r.kind, active = true))
        }
    }


    /** Suppliers, a purchase bill and the company schemes for a demo trade. */
    private fun seedTradeExtras(type: String) {
        data class Sup(val name: String, val gstin: String, val phone: String, val addr: String, val brand: String = "")
        val sups: List<Sup> = when (type) {
            "mobile" -> listOf(
                Sup("Sai Communication \u2014 Samsung Distributor", "21DEMO1001A1Z5", "9800000101", "Unit 4, Saheed Nagar, Bhubaneswar", "SAMSUNG"),
                Sup("Tirupati Mobiles \u2014 Oppo & Vivo", "21DEMO1002B1Z4", "9800000102", "Janpath, Bhubaneswar", "REALME"),
                Sup("Sunrise Mobile Spares", "21DEMO1003C1Z3", "9800000103", "Ashok Nagar, Bhubaneswar"))
            "electronics" -> listOf(
                Sup("Utkal Appliances Distributors", "21DEMO2001A1Z5", "9800000201", "Industrial Estate, Bhubaneswar"),
                Sup("East Coast Television Supply", "21DEMO2002B1Z4", "9800000202", "Cuttack Road, Bhubaneswar"),
                Sup("Metro Accessories Wholesale", "21DEMO2003C1Z3", "9800000203", "Unit 9, Bhubaneswar"))
            "chaat" -> listOf(
                Sup("Bharat Provision Store", "21DEMO3001A1Z5", "9800000301", "Unit 2 Market, Bhubaneswar"),
                Sup("Kakatpur Vegetables", "21DEMO3002B1Z4", "9800000302", "Kakatpur, Puri"),
                Sup("Indane Gas Agency", "21DEMO3003C1Z3", "9800000303", "Patia, Bhubaneswar"))
            "sweet" -> listOf(
                Sup("Bikaner Dry Fruits & Sugar", "21DEMO4001A1Z5", "9800000401", "Unit 1, Bhubaneswar"),
                Sup("Milky Way Dairy", "21DEMO4002B1Z4", "9800000402", "Chandrasekharpur, Bhubaneswar"),
                Sup("Shree Packing House", "21DEMO4003C1Z3", "9800000403", "Old Town, Bhubaneswar"))
            "grocery" -> listOf(
                Sup("Utkal FMCG Distributors", "21DEMO5001A1Z5", "9800000501", "Industrial Estate, Bhubaneswar"),
                Sup("Coastal Staples Wholesale", "21DEMO5002B1Z4", "9800000502", "Paradip, Jagatsinghpur"),
                Sup("Milky Way Dairy", "21DEMO5003C1Z3", "9800000503", "Chandrasekharpur, Bhubaneswar"))
            "variety" -> listOf(
                Sup("Vidya Stationery Wholesale", "21DEMO6001A1Z5", "9800000601", "College Square, Cuttack"),
                Sup("Jyoti Plastic House", "21DEMO6002B1Z4", "9800000602", "Buxi Bazaar, Cuttack"),
                Sup("Colour Craft Gift Wrap", "21DEMO6003C1Z3", "9800000603", "Unit 3, Bhubaneswar"))
            "computers" -> listOf(
                Sup("CompuWorld IT Distributors", "21DEMO1101A1Z5", "9800001101", "Saheed Nagar, Bhubaneswar"),
                Sup("Eastern Peripherals Wholesale", "21DEMO1102B1Z4", "9800001102", "Janpath, Bhubaneswar"),
                Sup("Ink & Paper Traders", "21DEMO1103C1Z3", "9800001103", "Unit 3, Bhubaneswar"))
            "hardware" -> listOf(
                Sup("Utkal Cement & Steel Stockist", "21DEMO8001A1Z5", "9800000801", "Industrial Estate, Bhubaneswar"),
                Sup("Berger Paint Distributor \u2014 Cuttack", "21DEMO8002B1Z4", "9800000802", "Buxi Bazaar, Cuttack"),
                Sup("Jagannath Plumbing & Electricals", "21DEMO8003C1Z3", "9800000803", "Unit 9, Bhubaneswar"))
            "gift" -> listOf(
                Sup("Toy Town Wholesale", "21DEMO7001A1Z5", "9800000701", "Unit 4, Bhubaneswar"),
                Sup("Rathi Bags & Luggage", "21DEMO7002B1Z4", "9800000702", "Janpath, Bhubaneswar"),
                Sup("Giftware Importers", "21DEMO7003C1Z3", "9800000703", "Cuttack Road, Bhubaneswar"))
            else -> listOf(
                Sup("Sample Wholesale Supplier", "21DEMO9001A1Z5", "9800000901", "Bhubaneswar"))
        }
        for (x in sups) saveSupplier(Supplier(name = x.name, gstin = x.gstin, phone = x.phone,
            address = x.addr, brand = x.brand))

        // one purchase bill from the first supplier, in that trade's own goods
        val stockable = items("", 0, false, 200).filter { it.itemType != "MADE" }.take(2)
        if (stockable.isNotEmpty()) {
            val lines = stockable.map { it to (5.0 to it.cost) }
            savePurchase(sups[0].name, "DEMO-P-001", lines, sups[0].gstin)
        }

        // company schemes, only where the trade actually gets them
        if (type == "mobile" || type == "electronics") {
            val first = items("", 0, false, 50).firstOrNull() ?: return
            val now = System.currentTimeMillis()
            val day = 24L * 3600 * 1000
            saveScheme(Scheme(company = if (type == "mobile") "Samsung" else "Voltas",
                itemId = first.id, modelName = first.fullName(),
                name = "Demo scheme 3", startTs = now - 3 * day, endTs = now + 12 * day,
                cashBrand = rupees(1000.0), cashDealer = rupees(700.0),
                finBrand = rupees(800.0), finDealer = rupees(500.0)))
            val second = items("", 0, false, 50).getOrNull(1)
            if (second != null) {
                saveIncentive(Incentive(company = if (type == "mobile") "Samsung" else "Voltas",
                    itemId = second.id, modelName = second.fullName(), name = "Volume scheme",
                    startTs = now - 3 * day, endTs = now + 12 * day, perUnit = rupees(200.0), slabFrom = 0, slabTo = 5))
            }
        }
    }

    fun seedDemo(type: String = "mobile") {
        seedStep?.invoke("Clearing the old sample shop")
        wipeAll()
        // each trade gets its own name, units and capabilities \u2014 no demo is a renamed mobile shop
        val name = when (type) {
            "electronics" -> "Demo Electronics & Appliances"
            "grocery" -> "Demo Kirana Store"
            "chaat" -> "Demo Chaat Corner"
            "sweet" -> "Demo Sweet Shop"
            "variety" -> "Demo Variety Store"
            "gift" -> "Demo Gift Shop"
            "hardware" -> "Demo Hardware Store"
            "computers" -> "Demo Computer Peripherals"
            else -> "Demo Mobile Shop"
        }
        val units = when (type) {
            "grocery" -> "pcs,kg,g,litre,ml,packet,dozen,bag"
            "chaat" -> "plate,pc,cup,kg,g"
            "sweet" -> "kg,g,pc,box"
            "variety" -> "pc,packet,set,dozen"
            "gift" -> "pc,set,packet"
            "hardware" -> "pcs,kg,mtr,soft,box,bundle,bag"
            "computers" -> "pcs,set,box"
            else -> "pcs,set,box,service"
        }
        val brandTrade = type == "mobile" || type == "electronics" || type == "computers"
        val p = ShopProfile(
            name = name,
            addr1 = "12, MG Road", addr2 = "Near Bus Stand",
            city = "Bhubaneswar", state = "Odisha", pincode = "751001",
            phone = "9000000000", email = "demo@example.com",
            gstin = "21DEMO1234A1Z5",
            businessType = when (type) {
                "electronics" -> "Electronics & Appliances"
                "grocery" -> "Grocery / Kirana"
                "chaat" -> "Chaat / Food Counter"
                "sweet" -> "Bakery & Sweets"
                "variety" -> "General / Variety"
                "gift" -> "Gift & Fancy Shop"
                "hardware" -> "Hardware"
                "computers" -> "Computer Peripherals"
                else -> "Mobile & Electronics"
            },
            taxMode = "GST", jurisdiction = "BHUBANESWAR",
            invoicePrefix = "DEMO", invoiceTemplate = "{PREFIX}/{YYYY}/{SEQ}",
            nextNumber = 1, enabledUnits = units,
            rateIncludesTax = true, demoMode = true,
            useFinance = brandTrade, useKycPhoto = brandTrade
        )
        seedStep?.invoke("Creating the shop and its GST registration")
        saveProfile(p)
        seedCompanyStructure()
        seedStep?.invoke("Adding the outlets")
        seedExtraOutlets()
        if (type != "mobile") {
            seedStep?.invoke("Stocking the shelves")
            seedSample(type)
            seedStep?.invoke("Adding suppliers and a purchase bill")
            seedTradeExtras(type)
            finishDemoSeed(type)
            return
        }
        val mob = addCategory("Mobiles")
        val acc = addCategory("Accessories")
        val spares = addCategory("Spares")

        val items = listOf(
            Item(name = "Galaxy A25 5G", brand = "SAMSUNG", variant = "8/128", categoryId = mob,
                hsn = "8517", barcode = "8901001", unit = "pcs", rate = rupees(24999.0), mrp = rupees(24999.0),
                cost = rupees(20100.0), taxRate = 18.0, stock = 4.0, lowStock = 1.0, trackSerial = true),
            Item(name = "Narzo 60x 5G", brand = "REALME", variant = "6/128", categoryId = mob,
                hsn = "8517", barcode = "8901002", unit = "pcs", rate = rupees(15999.0), mrp = rupees(15999.0),
                cost = rupees(12650.0), taxRate = 18.0, stock = 3.0, lowStock = 1.0, trackSerial = true),
            Item(name = "45W Fast Charger", brand = "SAMSUNG", variant = "", categoryId = acc,
                hsn = "8504", barcode = "8901003", unit = "pcs", rate = rupees(1799.0), mrp = rupees(1799.0),
                cost = rupees(900.0), taxRate = 18.0, stock = 8.0, lowStock = 3.0),
            Item(name = "Tempered Glass", brand = "Generic", variant = "", categoryId = acc,
                hsn = "7007", barcode = "8901004", unit = "pcs", rate = rupees(199.0), mrp = rupees(399.0),
                cost = rupees(60.0), taxRate = 18.0, stock = 25.0, lowStock = 5.0),
            Item(name = "Back Cover", brand = "Generic", variant = "", categoryId = acc,
                hsn = "3926", barcode = "8901005", unit = "pcs", rate = rupees(299.0), mrp = rupees(499.0),
                cost = rupees(110.0), taxRate = 18.0, stock = 12.0, lowStock = 4.0, favourite = true),
            Item(name = "Display Replacement", brand = "Service", variant = "", categoryId = spares,
                hsn = "8517", barcode = "", unit = "service", rate = rupees(2500.0), mrp = 0L,
                cost = rupees(1800.0), taxRate = 18.0, stock = 0.0, lowStock = 0.0)
        )
        val ids = ArrayList<Long>()
        for (i in items) ids.add(saveItem(i))

        val c1 = Customer(name = "Rakesh Mishra", phone = "9876500011",
            address = "Plot 45, Saheed Nagar, Bhubaneswar 751007", gstin = "")
        c1.id = saveCustomer(c1)
        val c2 = Customer(name = "Sunita Das", phone = "9876500022",
            address = "Flat 3B, Patia, Bhubaneswar 751024", gstin = "")
        c2.id = saveCustomer(c2)

        fun sell(number: String, mode: String, cust: Customer?, lines: List<InvoiceLine>,
                 upi: String = "", company: String = "", down: Long = 0L, downMode: String = "",
                 emi: Long = 0L, months: Int = 0) {
            var taxable = 0L
            var tax = 0L
            for (l in lines) {
                // the line rate already includes GST: split it back out, once, to the paisa
                val t = if (l.taxRate > 0) Money.pct(l.amount, l.taxRate * 100.0 / (100.0 + l.taxRate)) else 0L
                taxable += l.amount - t
                tax += t
            }
            val exact = taxable + tax
            val rounded = Money.roundRupee(exact)
            val half = Money.half(tax)
            val inv = Invoice(
                number = number, ts = System.currentTimeMillis() - (3 - DB_SEQ) * 3600000L,
                customerName = cust?.name ?: "", customerPhone = cust?.phone ?: "",
                customerAddress = cust?.address ?: "", customerId = cust?.id ?: 0,
                paymentMode = mode, subtotal = taxable + tax, discount = 0L,
                taxable = taxable, cgst = half, sgst = tax - half,
                igst = 0L, roundOff = rounded - exact, grandTotal = rounded,
                status = "PAID", createdBy = "Demo Owner", upiRef = upi,
                financeCompany = company, downPayment = down, downPaymentMode = downMode,
                financeAmount = if (company.isNotBlank()) rounded - down else 0L,
                emiAmount = emi, emiMonths = months,
                emiStart = if (months > 0) System.currentTimeMillis() + 30L * 86400000L else 0L
            )
            saveInvoice(inv, lines)
            DB_SEQ++
        }
        DB_SEQ = 1
        sell("DEMO/2026/001", "Cash", null, listOf(InvoiceLine(descr = "Tempered Glass", hsn = "7007",
            qty = 2.0, unit = "pcs", rate = rupees(199.0), amount = rupees(398.0), taxRate = 18.0,
            taxAmount = rupees(71.64), itemId = ids[3])))
        DB_SEQ = 2
        sell("DEMO/2026/002", "UPI", c2, listOf(
            InvoiceLine(descr = "SAMSUNG Back Cover", hsn = "3926", qty = 1.0, unit = "pcs",
                rate = rupees(299.0), amount = rupees(299.0), taxRate = 18.0, taxAmount = rupees(53.82), itemId = ids[4]),
            InvoiceLine(descr = "SAMSUNG 45W Fast Charger", hsn = "8504", qty = 1.0, unit = "pcs",
                rate = rupees(1299.0), amount = rupees(1299.0), taxRate = 18.0, taxAmount = rupees(233.82), itemId = ids[2])
        ), upi = "412345678901")
        DB_SEQ = 3
        sell("DEMO/2026/003", "Finance", c1, listOf(InvoiceLine(
            descr = "SAMSUNG Galaxy A25 5G 8/128", hsn = "8517", qty = 1.0, unit = "pcs",
            rate = rupees(24999.0), amount = rupees(24999.0), taxRate = 18.0, taxAmount = rupees(3813.36),
            serial = "352135551600001", itemId = ids[0])),
            company = "Bajaj Finserv", down = rupees(4000.0), downMode = "Cash",
            emi = rupees(2015.0), months = 10)
        DB_SEQ = 4
        seedTradeExtras("mobile")
        finishDemoSeed("mobile")
    }

    /** The demo team: one of each role, all on the PIN 0000. */
    private fun seedDemoUsers() {
        val team = listOf(
            Triple("Owner", "OWNER", ""),
            Triple("Area Manager", "AREA", ""),
            Triple("Outlet Manager", "MANAGER", ""),
            Triple("Sales User", "CASHIER", "SAMSUNG"),
            Triple("Duty Manager", "DUTY", ""),
            Triple("Stock Manager", "STOCK", ""))
        for ((name, role, brand) in team) {
            val salt = java.util.UUID.randomUUID().toString().replace("-", "")
            saveUser(User(name = name, role = role, salt = salt,
                pinHash = com.shopbill.erp.util.Sec.hash("0000", salt), brand = brand,
                perms = com.shopbill.erp.util.Perms.join(com.shopbill.erp.util.Perms.preset(role))))
        }
        // an accessories person, so the "no brand" tick has someone to belong to
        val salt2 = java.util.UUID.randomUUID().toString().replace("-", "")
        saveUser(User(name = "Accessories Desk", role = "CASHIER", salt = salt2,
            pinHash = com.shopbill.erp.util.Sec.hash("0000", salt2), brand = "",
            perms = com.shopbill.erp.util.Perms.join(setOf("bill", "express", "unbranded", "stockView"))))
    }

    /** Loads the first outlet and copies its stock into the outlet tables, so nothing reads as zero. */
    private fun finishDemoSeed(type: String = "") {
        val o = currentOutlet() ?: run { lastSeedError = "no outlet"; return }
        try {
            recordStockCheck(o.id, "demo opening count", "", true, true, "Owner", 0)
        } catch (e: Exception) { lastSeedError = "stock check: " + (e.message ?: e.toString()) }
        seedStep?.invoke("Creating the demo team")
        try { seedDemoUsers() } catch (e: Exception) { lastSeedError = "users: " + (e.message ?: "") }
        com.shopbill.erp.ui.Session.outletId = o.id
        com.shopbill.erp.ui.Session.outletName = o.name
        try { stashOutlet() } catch (e: Exception) { lastSeedError = "stash: " + (e.message ?: e.toString()) }
        try {
            seedDemoHistory(type)
        } catch (e: Exception) { lastSeedError = "history: " + (e.message ?: e.toString()) }
    }

    /** Counts for the demo health card, and the last thing that went wrong while seeding. */
    fun demoHealth(): List<Pair<String, String>> {
        fun count(sql: String): Int {
            readableDatabase.rawQuery(sql, null).use { c -> return if (c.moveToNext()) c.getInt(0) else 0 }
        }
        return listOf(
            "Items" to count("SELECT COUNT(*) FROM items").toString(),
            "Bills" to count("SELECT COUNT(*) FROM invoices").toString(),
            "Customers" to count("SELECT COUNT(*) FROM customers").toString(),
            "Suppliers" to count("SELECT COUNT(*) FROM suppliers").toString(),
            "Challans" to count("SELECT COUNT(*) FROM challans").toString(),
            "Schemes" to count("SELECT COUNT(*) FROM schemes").toString(),
            "Outlets" to count("SELECT COUNT(*) FROM outlets").toString(),
            "Khata rows" to count("SELECT COUNT(*) FROM khata_payments").toString(),
            "Last seed error" to (lastSeedError.ifBlank { "none" }))
    }


    /** A year of history: invoices across the months, khata, challans and schemes. */
    private fun seedDemoHistory(type: String) {
        val outlet = currentOutlet() ?: return
        val stock = items("", 0, false, 300).filter { it.itemType != "MADE" && it.stock > 2 }
        if (stock.isEmpty()) return
        val now = System.currentTimeMillis()
        val day = 24L * 3600 * 1000

        val cust = Customer(name = "Rakesh Sahoo", phone = "9812345670", address = "Patia, Bhubaneswar")
        cust.id = saveCustomer(cust)
        val cust2 = Customer(name = "Sunita Das", phone = "9812345671", address = "Saheed Nagar")
        cust2.id = saveCustomer(cust2)

        seedStep?.invoke("Writing a year of bills")
        // eight bills across the year, so GST reports show real months
        val plan = listOf(
            Triple(325, "Cash", 1), Triple(268, "UPI", 1), Triple(214, "Card", 1),
            Triple(160, "UPI", 2), Triple(96, "Cash", 1), Triple(61, "Split", 1),
            Triple(28, "UPI", 1), Triple(4, "Cash", 1))
        var n = 0
        for (row in plan) {
            val it = stock[n % stock.size]
            safeSell(it, row.third.toDouble(), now - row.first * day, row.second, cust, outlet.id, false, n)
            n++
        }

        // bills from today, so the counter does not open on zero
        val todayModes = listOf("Cash", "UPI", "Card")
        for (k in todayModes.indices) {
            safeSell(stock[(n + k) % stock.size], 1.0, now - (k + 1) * 47L * 60 * 1000, todayModes[k], cust, outlet.id, false, 60 + k)
        }

        // one bill on credit, so khata has something in it
        try {
            val creditItem = stock[n % stock.size]
            safeSell(creditItem, 1.0, now - 12 * day, "Credit", cust2, outlet.id, false, n)
            payKhata(cust2.phone, cust2.name, minOf(creditItem.rate, rupees(2000.0)), "Cash", "part payment")
        } catch (e: Exception) { android.util.Log.e("demoSeed", "khata: " + e) }

        // an express bill still waiting for its details
        safeSell(stock[0], 1.0, now - 5 * 3600 * 1000, "Cash", cust, outlet.id, true, 90)

        seedStep?.invoke("Adding challans and khata")
        // two challans
        try {
            val other = outlets().firstOrNull { it.id != outlet.id }
            if (other != null) {
                saveChallan(Challan(ts = now - 6 * day, consigneeName = other.name, reason = "BRANCH",
                    consigneeAddress = other.address, declaredValue = stock[0].rate * 2,
                    lines = listOf(ChallanLine(itemId = stock[0].id, descr = stock[0].fullName(),
                        hsn = stock[0].hsn, qty = 2.0, unit = stock[0].unit, value = stock[0].rate * 2))))
            }
            val two = stock.getOrNull(1)
            if (two != null) {
                saveChallan(Challan(ts = now - 2 * day, consigneeName = "Brand Service Centre", reason = "REPAIR",
                    consigneeAddress = "Cuttack", declaredValue = two.rate,
                    lines = listOf(ChallanLine(itemId = two.id, descr = two.fullName(), hsn = two.hsn,
                        qty = 1.0, unit = two.unit, value = two.rate))))
            }
        } catch (e: Exception) { android.util.Log.e("demoSeed", "challans: " + e) }

        seedStep?.invoke("Adding company schemes")
        // a company scheme and an incentive that suit the trade
        try {
            val brand = when (type) {
                "mobile" -> "Samsung"
                "electronics" -> "Voltas"
                "computers" -> "HP"
                "hardware" -> "Asian Paints"
                "grocery" -> "Hindustan Unilever"
                "sweet", "chaat" -> "Amul"
                "variety" -> "Camlin"
                "gift" -> "Funskool"
                else -> "Brand"
            }
            val s1 = stock.first()
            saveScheme(Scheme(company = brand, itemId = s1.id, modelName = s1.fullName(),
                name = "Festive support", startTs = now - 10 * day, endTs = now + 20 * day,
                cashBrand = maxOf(rupees(50.0), Money.pct(s1.rate, 6.0)),
                cashDealer = maxOf(rupees(20.0), Money.pct(s1.rate, 3.0)),
                finBrand = maxOf(rupees(40.0), Money.pct(s1.rate, 4.0)),
                finDealer = maxOf(rupees(15.0), Money.pct(s1.rate, 2.0))))
            val s2 = stock.getOrNull(1) ?: s1
            saveIncentive(Incentive(company = brand, itemId = s2.id, modelName = s2.fullName(),
                name = "Volume scheme", startTs = now - 10 * day, endTs = now + 20 * day,
                perUnit = maxOf(rupees(25.0), Money.pct(s2.rate, 2.0)), slabFrom = 0, slabTo = 10))
        } catch (e: Exception) { android.util.Log.e("demoSeed", "schemes: " + e) }

        seedStep?.invoke("Finishing up")
        android.util.Log.i("demoSeed", "history done, bills now " + invoices(0, now + day, 999).size)
    }

    private fun safeSell(item: Item, qty: Double, ts: Long, mode: String, cust: Customer,
                         outletId: Long, incomplete: Boolean, seed: Int) {
        try { demoSell(item, qty, ts, mode, cust, outletId, incomplete, seed) }
        catch (e: Exception) { android.util.Log.e("demoSeed", "bill " + seed + ": " + e) }
    }

    /** One bill, with the tax split out of the price exactly as the counter does. */
    private fun demoSell(item: Item, qty: Double, ts: Long, mode: String, cust: Customer,
                         outletId: Long, incomplete: Boolean, seed: Int) {
        val amount = Money.mul(item.rate, qty)
        val r = item.taxRate
        val tax = Money.pct(amount, r * 100.0 / (100.0 + r))
        val taxable = amount - tax
        val half = Money.half(tax)
        val credit = if (mode == "Credit") amount else 0L
        val pays = when (mode) {
            "Split" -> listOf(Payment("Cash", Money.half(amount), ""), Payment("UPI", amount - Money.half(amount), "4123456789"))
            "Credit" -> listOf(Payment("Credit", amount, ""))
            "UPI" -> listOf(Payment("UPI", amount, "4123456789"))
            "Card" -> listOf(Payment("Card", amount, ""))
            else -> listOf(Payment("Cash", amount, ""))
        }
        val inv = Invoice(
            number = "DEMO/" + (2026) + "/" + (100 + seed),
            ts = ts, customerName = cust.name, customerPhone = cust.phone,
            customerId = cust.id, customerAddress = cust.address,
            paymentMode = mode, saleHead = "GOODS", gstRegime = profile().gstRegime,
            incomplete = incomplete, cashDeposit = "Cash box",
            subtotal = amount, taxable = taxable,
            cgst = half, sgst = tax - half, igst = 0L,
            grandTotal = amount, payments = pays,
            status = if (credit > 0) "CREDIT" else "PAID",
            createdBy = "Sales User", uuid = java.util.UUID.randomUUID().toString(),
            deviceId = profile().deviceId, outletId = outletId
        )
        val lines = listOf(InvoiceLine(descr = item.fullName(), hsn = item.hsn, qty = qty,
            unit = item.unit, rate = item.rate, amount = amount, taxRate = r, taxAmount = tax,
            itemId = item.id))
        saveInvoice(inv, lines)
    }

    /** Is the demo shop missing its history? */
    fun demoNeedsHistory(): Boolean {
        val p = profile()
        if (!p.demoMode) return false
        return invoices(0, System.currentTimeMillis() + 86400000L, 5).isEmpty()
    }

    /** Rebuilds the demo from its own business type, used if a seed was interrupted. */
    fun repairDemo() {
        val type = when (profile().businessType) {
            "Electronics & Appliances" -> "electronics"
            "Grocery / Kirana" -> "grocery"
            "Chaat / Food Counter" -> "chaat"
            "Bakery & Sweets" -> "sweet"
            "General / Variety" -> "variety"
            "Gift & Fancy Shop" -> "gift"
            "Hardware" -> "hardware"
            "Computer Peripherals" -> "computers"
            else -> "mobile"
        }
        seedDemo(type)
    }

    /** Two extra outlets for the demo, so multi-outlet screens are not empty. */
    private fun seedExtraOutlets() {
        if (gstins().isEmpty()) seedCompanyStructure()
        val regs = gstins()
        val first = regs.firstOrNull() ?: return
        val p = profile()
        saveOutlet(Outlet(gstinId = first.id, name = p.name + " \u2014 Station Road", code = "O2",
            dmsCode = "S6C2", dmsParent = "S6", brand = p.businessType, address = "Station Road"))
        saveOutlet(Outlet(gstinId = first.id, name = p.name + " \u2014 Patia", code = "O3",
            dmsCode = "S6C3", dmsParent = "S6", brand = p.businessType, address = "Patia"))
        saveOutlet(Outlet(gstinId = first.id, name = p.name + " \u2014 Nayapalli", code = "O4",
            dmsCode = "S6C4", dmsParent = "S6", brand = p.businessType, address = "Nayapalli"))
        val g2 = saveGstin(Gstin(label = "Exclusive", number = "21DEMO9999E1Z2", state = p.state,
            address = "Esplanade"))
        saveOutlet(Outlet(gstinId = g2, name = p.name + " \u2014 Exclusive Store", code = "EX1",
            dmsCode = "SX1", dmsParent = "", brand = "Samsung Exclusive", address = "Esplanade"))
    }

    fun clearDemo() {
        wipeAll()
    }

    /** A rupee amount written in the demo data: the one place demo rupees become paise. */
    private fun rupees(v: Double): Long = Money.p(v)

    /** A money column, read as whole paise. */
    private fun cp(c: Cursor, col: String): Long {
        val i = c.getColumnIndex(col)
        return if (i < 0) 0L else c.getLong(i)
    }

    /** A quantity column. Quantities are not money and stay decimal. */
    private fun cd(c: Cursor, col: String): Double {
        val i = c.getColumnIndex(col)
        return if (i < 0) 0.0 else c.getDouble(i)
    }

    private fun cl(c: Cursor, col: String): Long {
        val i = c.getColumnIndex(col)
        return if (i < 0) 0L else c.getLong(i)
    }

    private fun s(c: Cursor, col: String): String {
        val i = c.getColumnIndex(col)
        return if (i < 0) "" else (c.getString(i) ?: "")
    }

    fun tsDate(ts: Long): String = SimpleDateFormat("dd-MMM-yyyy", Locale.US).format(Date(ts))
    fun tsTime(ts: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(ts))
    fun tsDateTime(ts: Long): String = SimpleDateFormat("dd-MMM-yyyy HH:mm", Locale.US).format(Date(ts))
}
