/**
 * MR Shop - Idempotent Batch Sync API
 * Never stores user passwords; uses Transactions tab for event deduplication
 * and updatedAt timestamps to prevent older offline data from overwriting newer records.
 */
function entityTypeToSheetName(entityType) {
  var map = {
    USERS: "Users",
    PRODUCTS: "Products",
    SALES: "Sales",
    SALE_ITEMS: "SaleItems",
    PAYMENTS: "Payments",
    EXPENSES: "Expenses",
    CUSTOMERS: "Customers",
    SUPPLIERS: "Suppliers",
    STOCK_HISTORY: "StockHistory",
    CASH_BOOK: "CashBook",
    AUDIT_LOGS: "AuditLogs",
    SETTINGS: "AppSettings"
  };
  return map[entityType] || null;
}

function sanitizePayloadToRow(sheetName, payload) {
  var headers = MR_SHOP_CONFIG.HEADERS[sheetName];
  if (!headers) return null;
  var row = [];
  for (var i = 0; i < headers.length; i++) {
    var col = headers[i];
    if (col === "passwordHash" || col === "password") {
      row.push("");
    } else {
      var val = payload && payload[col] !== undefined ? payload[col] : "";
      row.push(val);
    }
  }
  return row;
}

function handleBatchSync(ss, events) {
  ensureAllSheetsInitialized(ss);
  var lock = LockService.getScriptLock();
  lock.waitLock(25000);
  try {
    var processedMap = getProcessedEventMap(ss);
    var acceptedUuids = [];
    var txRowsToAppend = [];
    var appendBuckets = {};

    for (var i = 0; i < events.length; i++) {
      var ev = events[i];
      var eventUuid = String(ev.eventUuid || "");
      if (!eventUuid) continue;

      if (processedMap[eventUuid]) {
        acceptedUuids.push(eventUuid);
        continue;
      }

      var sheetName = entityTypeToSheetName(ev.entityType);
      if (!sheetName) {
        acceptedUuids.push(eventUuid);
        continue;
      }

      var sheet = ss.getSheetByName(sheetName);
      var payload = typeof ev.payload === "string" ? JSON.parse(ev.payload) : (ev.payload || {});
      var uuid = String(ev.entityUuid || payload.uuid || "");

      if (ev.operation === "DELETE") {
        var idxMapDel = getExistingUuidRowIndexMap(sheet);
        if (idxMapDel[uuid]) {
          sheet.deleteRow(idxMapDel[uuid].rowNumber);
        }
      } else {
        var row = sanitizePayloadToRow(sheetName, payload);
        if (row) {
          var existingMap = getExistingUuidRowIndexMap(sheet);
          var existing = existingMap[uuid];
          var incomingUpdatedAt = Number(payload.updatedAt || ev.updatedAt || 0);
          if (existing) {
            // Conflict resolution: do not overwrite newer record with older offline data
            if (incomingUpdatedAt >= existing.updatedAt) {
              sheet.getRange(existing.rowNumber, 1, 1, row.length).setValues([row]);
            }
          } else {
            if (!appendBuckets[sheetName]) appendBuckets[sheetName] = [];
            appendBuckets[sheetName].push(row);
          }

          // Mirror Products into Stock and Customers/Suppliers into DueAccounts
          if (sheetName === "Products") {
            syncStockMirror(ss, payload);
          } else if (sheetName === "Customers" || sheetName === "Suppliers") {
            syncDueMirror(ss, sheetName, payload);
          }
        }
      }

      processedMap[eventUuid] = true;
      acceptedUuids.push(eventUuid);
      txRowsToAppend.push([
        eventUuid,
        ev.entityType || "",
        uuid,
        ev.operation || "UPSERT",
        ev.userId || "",
        ev.createdAt || Date.now(),
        Date.now()
      ]);
    }

    // Batch append per sheet
    for (var targetSheetName in appendBuckets) {
      if (appendBuckets.hasOwnProperty(targetSheetName)) {
        batchAppendRows(ss.getSheetByName(targetSheetName), appendBuckets[targetSheetName]);
      }
    }

    if (txRowsToAppend.length > 0) {
      batchAppendRows(ss.getSheetByName("Transactions"), txRowsToAppend);
    }

    return { ok: true, acceptedUuids: acceptedUuids };
  } finally {
    lock.releaseLock();
  }
}

function syncStockMirror(ss, p) {
  var sheet = ss.getSheetByName("Stock");
  if (!sheet) return;
  var row = sanitizePayloadToRow("Stock", p);
  var map = getExistingUuidRowIndexMap(sheet);
  if (map[p.uuid]) {
    sheet.getRange(map[p.uuid].rowNumber, 1, 1, row.length).setValues([row]);
  } else {
    batchAppendRows(sheet, [row]);
  }
}

function syncDueMirror(ss, partyType, payload) {
  var sheet = ss.getSheetByName("DueAccounts");
  if (!sheet) return;
  var row = [
    payload.uuid || "",
    partyType,
    payload.name || "",
    payload.phone || "",
    Number(payload.totalDue || 0),
    Number(payload.updatedAt || Date.now())
  ];
  var map = getExistingUuidRowIndexMap(sheet);
  if (map[payload.uuid]) {
    sheet.getRange(map[payload.uuid].rowNumber, 1, 1, row.length).setValues([row]);
  } else if (Number(payload.totalDue || 0) > 0) {
    batchAppendRows(sheet, [row]);
  }
}
