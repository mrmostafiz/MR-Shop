/**
 * MR Shop - Google Apps Script Web App Entrypoint
 * Deploy as Web App: Execute as "Me", Who has access "Anyone" (or restrict within Workspace).
 */
function doGet(e) {
  try {
    var action = (e && e.parameter && e.parameter.action) ? e.parameter.action : "status";
    var ss = getTargetSpreadsheet(e && e.parameter ? e.parameter.spreadsheetId : "");
    ensureAllSheetsInitialized(ss);
    if (action === "summary") {
      return jsonResponse({ ok: true, summary: buildSpreadsheetSummary(ss) });
    }
    return jsonResponse({
      ok: true,
      app: MR_SHOP_CONFIG.APP_NAME,
      version: MR_SHOP_CONFIG.API_VERSION,
      spreadsheetName: ss.getName(),
      sheetsInitialized: MR_SHOP_CONFIG.REQUIRED_SHEETS.length
    });
  } catch (err) {
    return jsonResponse({ ok: false, error: err.message });
  }
}

function doPost(e) {
  try {
    if (!e || !e.postData || !e.postData.contents) {
      return jsonResponse({ ok: false, error: "Empty request body" });
    }
    var req = JSON.parse(e.postData.contents);
    var ss = getTargetSpreadsheet(req.spreadsheetId || "");
    if (!ss) {
      return jsonResponse({ ok: false, error: "Spreadsheet not found. Provide valid spreadsheetId or bind script." });
    }

    if (req.action === "ping") {
      ensureAllSheetsInitialized(ss);
      return jsonResponse({
        ok: true,
        message: "Connected & 15 sheets verified",
        spreadsheetName: ss.getName(),
        sheetsInitialized: MR_SHOP_CONFIG.REQUIRED_SHEETS.length
      });
    }

    if (req.action === "syncBatch") {
      var events = req.events || [];
      var result = handleBatchSync(ss, events);
      return jsonResponse(result);
    }

    if (req.action === "summary") {
      return jsonResponse({ ok: true, summary: buildSpreadsheetSummary(ss) });
    }

    return jsonResponse({ ok: false, error: "Unknown action: " + req.action });
  } catch (err) {
    return jsonResponse({ ok: false, error: err.message });
  }
}

function jsonResponse(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
