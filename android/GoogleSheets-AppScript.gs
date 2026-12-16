const SHEET_NAME = "Events";

function doPost(e) {
  const sheet = getOrCreateSheet();
  const p = e && e.parameter ? e.parameter : {};
  const installId = String(p.id || "")
    .replace(/[^a-zA-Z0-9-]/g, "")
    .slice(0, 36);
  if (!installId) {
    return jsonResponse({ ok: false, error: "Missing install id" });
  }

  sheet.appendRow([
    new Date(),
    installId,
    String(p.event || "open").slice(0, 20),
    String(p.version || "").slice(0, 20)
  ]);

  return jsonResponse({ ok: true });
}

function doGet() {
  const sheet = SpreadsheetApp.getActiveSpreadsheet().getSheetByName(SHEET_NAME);
  if (!sheet) return jsonResponse({ ok: true, uniqueOpens: 0, events: 0 });

  const values = sheet.getDataRange().getValues();
  const ids = new Set();
  for (let i = 1; i < values.length; i++) {
    if (values[i][1]) ids.add(String(values[i][1]));
  }
  return jsonResponse({
    ok: true,
    uniqueInstalls: ids.size,
    events: Math.max(0, values.length - 1)
  });
}

function getOrCreateSheet() {
  const spreadsheet = SpreadsheetApp.getActiveSpreadsheet();
  let sheet = spreadsheet.getSheetByName(SHEET_NAME);
  if (!sheet) sheet = spreadsheet.insertSheet(SHEET_NAME);
  if (sheet.getLastRow() === 0) {
    sheet.appendRow(["Timestamp", "Install ID", "Event", "App Version"]);
  }
  return sheet;
}

function jsonResponse(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
