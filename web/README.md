# MR Shop Web (PWA)

Offline-first Web version of **MR Shop — Electronics Retail & Wholesale Shop Management**, sharing the same Firebase Auth, Cloud Firestore schema (`ai-studio-android-mrshop-d5cff2ab-0bd3-49a3-adee-f2436d326cbc`), Google Sheets Apps Script API, and `MRSHOP_ENC_V2` backup decryption with the MR Shop Android app.

## Features
- **Offline-First Persistence:** IndexedDB (`mr_shop_web_db`) + PWA Service Worker (`public/sw.js`)
- **Bilingual UI:** বাংলা & English (`src/i18n/strings.ts`)
- **POS & Billing:** Retail/Wholesale price toggle, USB/Bluetooth & Camera barcode scanning, Due calculation, printable Thermal/A4 invoices
- **Inventory & Stock:** Full product CRUD, low-stock alerts, stock adjustments & movement history, CSV exports
- **Accounts & Reports:** Customers & due collection, Suppliers & payments, Cash Book, Expenses, Date-ranged P&L reports
- **Cloud Sync & Recovery:** Firebase Google Sign-In two-way Firestore sync, Google Sheets Apps Script sync, JSON backup/restore, and Android `MRSHOP_ENC_V2` encrypted backup decryption
- **PIN Lock:** Local 4–8 digit cashier/session lock

## Run Locally
```bash
cd web
npm install
npm run dev
```

## Production Build
```bash
cd web
npm run build
```
The production static bundle is emitted to `web/dist/`.
