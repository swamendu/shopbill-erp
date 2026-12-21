# ShopBill ERP

An offline-first Android billing and light-ERP app for Indian retail shops — grocery/kirana,
sweet and chaat counters, variety and general stores, gift shops and hardware. Six trades are
offered when the app is set up.

The printed **A4 tax invoice is a pixel-level reproduction of the reference layout** the shop already
uses (595×842 pt, border 20/575/820, identity block to y=240, columns at 50/250/300/360/430/480,
totals block of four 20 pt rows). Thermal 58 mm and 80 mm receipts are generated from the same data.

## What it does

| Area | Detail |
|---|---|
| Setup wizard | Business-type preset → shop identity + logo → tax & invoice settings → units & categories → owner PIN |
| Items | Brand/model/variant, category, HSN, barcode, unit of measure, rate, MRP, cost, GST rate, stock, low-stock level, serial/IMEI tracking |
| Billing | Search or **in-app barcode scan** (ZXing, no Play Services), decimal quantities, line discount, IMEI capture, customer details, Cash/UPI/Card/Credit |
| Documents | A4 tax invoice PDF, 58 mm and 80 mm thermal receipt PDF, share to WhatsApp, system print dialog |
| Stock | Purchase entry (updates cost price), adjustments with reason, movement ledger, low-stock alerts, stock value |
| Reports | Sales summary, payment split, GST summary by rate, top items, estimated gross profit, credit outstanding |
| Money | Every amount is stored, calculated and printed in **whole paise** — a bill is exact, never rounded up or down |
| Books | Double-entry ledger, day close that saves and trues the drawer, day book, cash book, trial balance, opening balances, locked months |
| For the accountant | One workbook per month: trial balance, day book, cash book, customer balances, supplier dues, tax reconciliation |
| Batches | Expiry on a purchase line creates a batch; sales leave the **earliest expiry first**; expiry watch list; A4 shelf labels with a Code 128 barcode |
| Repack | A bag becomes packets with the cost carried across; the shop's stock value does not move |
| Made in-house | Recipes, production runs, spoilage written off at cost, monthly production and raw-material usage |
| Parties | Price slabs per buyer, ageing in 30/60/90+ buckets, supplier dues and statements |
| Routes | The day's beat, in order, each call carrying what that party owes |
| Owner | One dashboard reading every other screen's figures, and a stated list of what the app does not do |
| Users | Owner and cashier profiles, PBKDF2-hashed PINs, owner-only destructive actions |
| Data | Fully offline SQLite, JSON backup and restore to a file of your choice |

## How the money works

Every money value is a `Long` count of paise: ₹12.34 is `1234`. Rupees appear at exactly two edges —
an amount a shopkeeper types, and an amount written down by an older build. The two places where
quantity meets money (`rate × qty`, `amount × rate/100`) round once, to the nearest paisa, and nowhere
else. That is why a bill of ₹398.00 posts ₹398.00 to cash, ₹337.29 to sales and ₹60.71 to GST, and why
the totals agree to the paisa instead of to within a rounding.

## How the books work

Every bill, purchase, khata payment, supplier payment, write-off and day close posts to a double-entry
ledger. Each entry is built so its debits equal its credits **before** it is written — the last line is
whatever is left over, posted to Round off — so a part-paid, overpaid or odd legacy bill cannot unbalance
the books. The trial balance is the check: if debits ever differ from credits, something posted badly and
it shows as a difference, not as a wrong total on a bill.

A month that has been filed can be locked. A locked month refuses a cancelled bill, a re-closed day and a
backdated document; unlocking is recorded against the name of whoever did it.

## Security posture

- **No `INTERNET` permission at all** — the app cannot phone home, and no data leaves the device except
  a PDF you explicitly share.
- `android:allowBackup="false"` and backup rules that exclude app data from cloud backup and device transfer.
- PINs stored as PBKDF2-HMAC-SHA1, 120 000 iterations, 256-bit, per-user random salt. Never plaintext.
- Optional screenshot blocking (`FLAG_SECURE`) from Settings.
- No third-party analytics, ads or crash reporters.
- Release build signed with your own keystore (`keystore.properties` is git-ignored).

## Build

No computer needed — see **BUILD-ON-PHONE.md**. In short: push this repository to GitHub and
the included workflow (`.github/workflows/build-apk.yml`) builds the APK on GitHub's servers and
commits it back to `builds/` under a name that carries its own version, for example
`builds/ShopBill-ERP-v6.01-P6S2-code123-real-release.apk`. `builds/ShopBill-ERP-latest.apk` is always
the most recent one. The stage is bumped in three places: `appStage` in `gradle.properties`,
`versionCode`/`versionName` in `app/build.gradle`, and `STAGE` in the workflow.

On a computer:

```bash
# JDK 17, Android SDK platform 34 + build-tools 34.0.0, Gradle 8.7
gradle assembleDebug     # or assembleRelease
```

For a signed release, create `keystore.properties` next to the project:

```properties
storeFile=/absolute/path/to/shopbill-release.jks
storePassword=...
keyAlias=shopbill
```

## Invoice layout map

```
20 ────────────────────────────────────────────── 575
   │  TAX INVOICE (14 pt bold, centred)          │  y 20–40
   │  identity block (logo 26×26 pt + lines)  │ No / Date / Note / Terms │  40–240
   │  (address, email, phone, GSTIN, Buyer)   │  labels 297.5, values 436.2 │
   ├────┬──────────────────┬────┬────┬────┬────┬────┤  240–260 header row
   │ SI │ Desc             │HSN │Qty │Rate│Per │Amt │  columns 50/250/300/360/430/480
   │    │                  │    │    │    │    │    │  260–620
   ├────┴──────────────────┴────┴────┴────┴────┴────┤
   │ Amount in words                    │ Total Value│  620–640
   │                                    │ SGST       │  640–660
   │                                    │ CGST       │  660–680
   ├────────────────────────────────────┼ Grand Total│  680–700
   │ Declaration / jurisdiction         │ For, SHOP  │  700–820
   │                                    │ Authorised │
   └────────────────────────────────────┴────────────┘
```

Multi-page invoices repeat the table header and place the totals block on the last page.

## Roadmap

What the app cannot do is listed in the app itself, under **Setup → What it does not do**, and that list is
held as data so it cannot quietly go stale. The larger items still open:

- ESC/POS raw printing over Bluetooth for 2-inch printers
- Multi-shop profiles on one device
- e-invoice / IRN generation and GSTR-2B import
- Optional encrypted database (SQLCipher)
