/**
 * MR Shop - Spreadsheet Database Helper
 * Handles spreadsheet lookup, automatic 15-tab initialization, idempotency checks,
 * conflict resolution (updatedAt), and batch writes.
 */
function getTargetSpreadsheet(spreadsheetId) {
  if (spreadsheetId && String(spreadsheetId).trim() !== "") {
    return SpreadsheetApp.openById(String(spreadsheetId).trim());
  }
  if (MR_SHOP_CONFIG.SPREADSHEET_ID && MR_SHOP_CONFIG.SPREADSHEET_ID !== "") {
    return SpreadsheetApp.openById(MR_SHOP_CONFIG.SPREADSHEET_ID);
  }
  return SpreadsheetApp.getActiveSpreadsheet();
}

function ensureAllSheetsInitialized(ss) {
  var sheets = MR_SHOP_CONFIG.REQUIRED_SHEETS;
  for (var i = 0; i < sheets.length; i++) {
    var name = sheets[i];
    var sheet = ss.getSheetByName(name);
    if (!sheet) {
      sheet = ss.insertSheet(name);
    }
    var headers = MR_SHOP_CONFIG.HEADERS[name];
    if (headers && sheet.getLastRow() === 0) {
      sheet.getRange(1, 1, 1, headers.length).setValues([headers]);
      sheet.setFrozenRows(1);
      sheet.getRange(1, 1, 1, headers.length)
        .setFontWeight("bold")
        .setBackground("#FFC400")
        .setFontColor("#0D2B5C");
    }
  }
  return ss;
}

function getProcessedEventMap(ss) {
  var txSheet = ss.getSheetByName("Transactions");
  var map = {};
  if (!txSheet || txSheet.getLastRow() < 2) return map;
  var values = txSheet.getRange(2, 1, txSheet.getLastRow() - 1, 1).getValues();
  for (var i = 0; i < values.length; i++) {
    if (values[i][0]) map[String(values[i][0])] = true;
  }
  return map;
}

function getExistingUuidRowIndexMap(sheet) {
  var map = {};
  if (!sheet || sheet.getLastRow() < 2) return map;
  var values = sheet.getRange(2, 1, sheet.getLastRow() - 1, sheet.getLastColumn()).getValues();
  var headers = sheet.getRange(1, 1, 1, sheet.getLastColumn()).getValues()[0];
  var updatedIdx = headers.indexOf("updatedAt");
  for (var i = 0; i < values.length; i++) {
    var uuid = String(values[i][0] || "");
    if (uuid) {
      map[uuid] = {
        rowNumber: i + 2,
        updatedAt: updatedIdx >= 0 ? Number(values[i][updatedIdx] || 0) : 0
      };
    }
  }
  return map;
}

function batchAppendRows(sheet, rows) {
  if (!rows || rows.length === 0) return;
  var startRow = Math.max(sheet.getLastRow() + 1, 2);
  sheet.getRange(startRow, 1, rows.length, rows[0].length).setValues(rows);
}
