# MR Shop Desktop (Windows Offline `.exe`)

Standalone Windows desktop application wrapping the offline-first `web/` POS, Inventory, Accounts, Reports, and Cloud Sync app with Electron.

## Features
- **100% Offline Ready:** All application files are bundled inside the `.exe` and served locally over loopback (`http://localhost:45820`) with permanent IndexedDB persistence on your PC.
- **No Browser/Terminal Needed:** Double-click `MR Shop` from Desktop or Start Menu.
- **POS Barcode Scanner & Printing:** Supports webcam QR/Barcode scanning, USB/Bluetooth scanners, and direct thermal/A4 invoice printing.
- **Auto Cloud Sync When Online:** Connects to Firebase Firestore & Google Sheets whenever internet is available.

## Build Windows `.exe` Locally (on Windows)
1. Install [Node.js LTS](https://nodejs.org/).
2. Double-click **`Build-Windows-EXE.bat`** inside `desktop/`, OR run:
   ```bat
   cd desktop
   npm install
   npm run dist:win
   ```
3. Your installers will appear in `desktop/release/`:
   - `MR-Shop-Setup-1.3.0.exe` (Windows Installer with Desktop shortcut)
   - `MR-Shop-Portable-1.3.0.exe` (Run directly from USB/folder without installing)
