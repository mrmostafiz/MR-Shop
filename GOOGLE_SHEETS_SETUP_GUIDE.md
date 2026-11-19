# MR Shop — Google Sheets & Apps Script Setup Guide

## Step-by-Step Deployment

1. **Create a Google Spreadsheet** in Google Drive (e.g., `MR Shop Accounting`).
2. Inside the spreadsheet, click **Extensions -> Apps Script**.
3. Create the following script files in the Apps Script editor and paste the contents from the repository's `google-apps-script/` directory:
   - `Code.gs`
   - `Config.gs`
   - `Database.gs`
   - `SyncApi.gs`
   - `Reports.gs`
4. Click **Deploy -> New deployment**.
5. Select type **Web app**:
   - **Execute as:** `Me`
   - **Who has access:** `Anyone` (required for direct mobile HTTP POST calls without OAuth browser login).
6. Authorize the script when prompted and copy the **`/exec`** Web App URL.
7. Open **MR Shop -> Profile -> Google Sheets Connection**, paste the `/exec` URL (and optionally the Spreadsheet ID from the URL), and tap **Test Connection**.
8. All **15 required tabs** (`Users`, `Products`, `Sales`, `SaleItems`, `Payments`, `Expenses`, `Customers`, `Suppliers`, `Stock`, `StockHistory`, `DueAccounts`, `CashBook`, `Transactions`, `AppSettings`, `AuditLogs`) are created automatically.

## Security Limitations & Best Practices
- Deploying a Google Apps Script Web App with `Anyone` access means anyone possessing the exact `/exec` URL can send requests. Keep your `/exec` URL private (MR Shop encrypts it locally using Android Keystore AES-256-GCM).
- Passwords and password hashes are **never** transmitted to or stored in Google Sheets.
- Keep the Google Spreadsheet sharing permissions restricted to your own Google account.
