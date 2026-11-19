# MR Shop — Installation & Configuration Guide

## Prerequisites
- Android Studio Ladybug / Meerkat or newer (JDK 17+)
- Android device or emulator running **Android 8.0 (API 26)** or higher
- Play Services / Google Account on device for Firebase Google Sign-In and Google Drive OAuth backup

## Project Directory
The complete Android application project is located in `/app/applet`.

## Steps to Build & Test
1. Open the root directory (`/app/applet`) in Android Studio or inspect from CLI.
2. Build debug & release artifacts:
   ```bash
   gradle assembleDebug
   gradle assembleRelease
   ```
3. Run local JVM, Robolectric, Migration & Security tests:
   ```bash
   gradle :app:testDebugUnitTest
   ```
4. Verify Firestore security rules against the local emulator:
   ```bash
   FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
   ```

## First Launch & Security Setup
- **Default Administrator Username:** `admin`
- **Default Administrator Password:** `ChangeMe123!`
- On first login, MR Shop enforces a mandatory password change before unlocking the dashboard.
- Once changed, you may optionally opt into **Fingerprint / Biometric Sign-In** and configure a 4–8 digit **Login PIN** under **Profile -> Security & Biometrics**.

## Cloud Backup & Recovery Setup
1. **Firebase Sync**: Open **Profile -> Google Drive Auto Backup -> Open Backup & Recovery Dashboard** and tap **Connect Firebase with Google**.
2. **Google Drive Backup**: Tap **Connect Google Drive** to initialize the `MR Shop Backup` folder and enable automatic Daily/Weekly/Monthly AES-256-GCM backups.
3. **Cross-Device Recovery Key**: Open **Cross-Device Recovery Key** inside the Backup Dashboard to set a recovery passphrase (saved to your encrypted Firebase Key Vault or exported as `mr_shop_recovery_key.json`) so backups can be decrypted after uninstalling or switching phones.
4. **Google Sheets**: See `GOOGLE_SHEETS_SETUP_GUIDE.md` for Apps Script setup.
