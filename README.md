# MR Shop — Complete Electronics Shop Management System

**MR Shop** is an offline-first, ultra-lightweight, bilingual (**বাংলা & English**) Android application built with Kotlin, Jetpack Compose, Material 3, Room Database (v3), WorkManager, CameraX + ML Kit Barcode Scanner, Firebase Auth & Firestore, Google Sheets sync (Google Apps Script), Google Drive AES-256-GCM Backup & Recovery, and Biometric / PIN Security.

## Key Capabilities

- **Offline-First & Dual Cloud Synchronization**: Every product, sale, expense, stock movement, payment, customer/supplier record, and cash book entry is written atomically to local Room SQLite first, queued in a persistent `sync_queue`, and synced automatically via `WorkManager` to **Firebase Firestore** (Google Sign-In via `CredentialManager`) and **Google Sheets** (Google Apps Script Web App across 15 tabs).
- **Google Drive Automatic Encrypted Backup & Two-Step Recovery**:
  - Secure OAuth 2.0 connection (`CredentialManager` + `AuthorizationClient`) to the dedicated `MR Shop Backup` folder.
  - **AES-256-GCM** encryption protected by Android Keystore, plus `MRSHOP_ENC_V2` recovery key wrapping and `MRSHOP_KEY_V1` cross-device key export/import (plus optional Firebase Key Vault sync) for re-install or new-device recovery.
  - Pre-upload and post-upload **SHA-256 & MD5 integrity verification**.
  - **Two-Step Safe Restore**: Verifies AES-GCM authentication tag & SHA-256 checksums, creates a local pre-restore safety snapshot, detects newer local business records, and requires explicit **Administrator Authorization** (password or biometric) before overwriting. Deduplicates sales by both `uuid` and `invoiceNumber`.
  - **Retention & Pinned Protection**: Retains latest 30 daily and 12 monthly backups (plus 12 weekly / 30 manual), allows pinning backups as protected, and never deletes the last valid backup.
- **Backup & Recovery Dashboard**: Displays live Firebase & Drive connection statuses, Last Cloud Sync, Last Successful Backup, Total Backup Files & Size, Pending/Failed Sync counts, Next Scheduled Backup, upload progress, cloud connection self-test, recovery key vault, and backup history.
- **Biometric & PIN Authentication**:
  - Official AndroidX `BiometricPrompt` (`BIOMETRIC_STRONG` + Keystore `setInvalidatedByBiometricEnrollment(true)`, with `BIOMETRIC_WEAK` fallback).
  - Multi-user Fingerprint Login chips, optional 4–8 digit Salted PBKDF2 PIN Login, opt-in enrollment dialog, configurable background **Auto-Lock**, and Admin session/biometric revocation.
  - PBKDF2WithHmacSHA256 salted password & PIN hashes never leave the device (excluded from Google Sheets, Firestore, and Drive backups).
- **POS, Inventory, Accounting & Ultra-Light Performance**:
  - Fast barcode scan-to-cart, retail/wholesale pricing, full/partial/due payments, Bangla PDF invoices (without exposing purchase costs), stock movement ledger, Cash Book, Payment Ledger, and 10 exportable reports.
  - R8 code/resource shrinking enabled on release builds, downsampled/compressed picked product & receipt photos (`ImageCompressionHelper`), and incremental lazy pagination for large (2,000+) catalogs and invoice histories.

## Web Version (PWA — `/web`)

- A responsive React + TypeScript + Vite + Tailwind web companion lives in `/web`, sharing the same Firebase Auth, Cloud Firestore database (`ai-studio-android-mrshop-d5cff2ab-0bd3-49a3-adee-f2436d326cbc`), Google Sheets Apps Script API, and `MRSHOP_ENC_V2` backup decryption.
- Uses IndexedDB (`mr_shop_web_db`) + Service Worker (`/sw.js`) for offline-first desktop/mobile browser usage. See `web/README.md` for local dev and production build commands.
