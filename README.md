# ShopBill ERP

An offline-first Android billing and light-ERP app for Indian retail shops — mobile & electronics,
grocery/kirana, vegetables, chaat counters, hardware, pharmacy, apparel and general stores.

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
| Users | Owner and cashier profiles, PBKDF2-hashed PINs, owner-only destructive actions |
| Data | Fully offline SQLite, JSON backup and restore to a file of your choice |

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
the included workflow (`.github/workflows/build-apk.yml`) builds the APK on GitHub's servers
and leaves it under Actions → Artifacts.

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

- ESC/POS raw printing over Bluetooth for 2-inch printers
- Multi-shop profiles on one device
- Party/supplier ledger with payment tracking
- Optional encrypted database (SQLCipher)
