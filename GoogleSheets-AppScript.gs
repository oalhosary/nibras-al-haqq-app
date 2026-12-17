const SHEET_NAME = "Events";
const DOWNLOADS_SHEET = "Downloads";
const INSTALLS_SHEET = "Installs";
const DEFAULT_OWNER = "omar11-source";
const DEFAULT_REPO = "-";
const DEFAULT_ASSET_NAME = "app-debug.apk";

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
  updateInstallSheet(installId, String(p.event || "open"), String(p.version || ""));

  return jsonResponse({ ok: true });
}

function doGet() {
  const sheet = SpreadsheetApp.getActiveSpreadsheet().getSheetByName(SHEET_NAME);
  if (!sheet) return jsonResponse({ ok: true, uniqueInstalls: 0, installedInstalls: 0, events: 0, downloads: 0 });

  const values = sheet.getDataRange().getValues();
  const ids = new Set();
  let installedInstalls = 0;
  const perInstall = new Map();
  for (let i = 1; i < values.length; i++) {
    const timestamp = values[i][0];
    const installId = String(values[i][1] || "");
    const event = String(values[i][2] || "open");
    if (!installId) continue;
    ids.add(installId);
    if (event === "first_open") installedInstalls++;

    const stats = perInstall.get(installId) || {
      installId: installId,
      opens: 0,
      appOpens: 0,
      firstSeen: timestamp,
      lastSeen: timestamp
    };
    if (event === "app_open" || event === "open" || event === "first_open") {
      stats.opens++;
      if (event === "app_open") stats.appOpens++;
    }
    if (!stats.firstSeen || timestamp < stats.firstSeen) stats.firstSeen = timestamp;
    if (!stats.lastSeen || timestamp > stats.lastSeen) stats.lastSeen = timestamp;
    perInstall.set(installId, stats);
  }
  return jsonResponse({
    ok: true,
    uniqueInstalls: ids.size,
    installedInstalls: installedInstalls,
    events: Math.max(0, values.length - 1),
    downloads: getCurrentDownloadCount(),
    perInstall: Array.from(perInstall.values())
  });
}

function updateInstallSheet(installId, event, version) {
  const sheet = getOrCreateInstallsSheet();
  const values = sheet.getDataRange().getValues();
  let rowNumber = -1;
  for (let i = 1; i < values.length; i++) {
    if (String(values[i][0]) === installId) {
      rowNumber = i + 1;
      break;
    }
  }

  const now = new Date();
  if (rowNumber === -1) {
    sheet.appendRow([installId, 1, event === "first_open" ? 1 : 0, now, now, version]);
    return;
  }

  const opens = Number(sheet.getRange(rowNumber, 2).getValue() || 0) + (event === "app_open" || event === "open" || event === "first_open" ? 1 : 0);
  const installs = Number(sheet.getRange(rowNumber, 3).getValue() || 0) + (event === "first_open" ? 1 : 0);
  sheet.getRange(rowNumber, 2).setValue(opens);
  sheet.getRange(rowNumber, 3).setValue(Math.max(installs, 1));
  sheet.getRange(rowNumber, 5).setValue(now);
  sheet.getRange(rowNumber, 6).setValue(version);
}

function getOrCreateInstallsSheet() {
  const spreadsheet = SpreadsheetApp.getActiveSpreadsheet();
  let sheet = spreadsheet.getSheetByName(INSTALLS_SHEET);
  if (!sheet) sheet = spreadsheet.insertSheet(INSTALLS_SHEET);
  if (sheet.getLastRow() === 0) {
    sheet.appendRow(["Install ID", "Open Count", "Installed", "First Seen", "Last Seen", "App Version"]);
  }
  return sheet;
}

function recordGitHubDownloadSnapshot() {
  const props = PropertiesService.getScriptProperties();
  const owner = props.getProperty("GITHUB_OWNER") || DEFAULT_OWNER;
  const repo = props.getProperty("GITHUB_REPO") || DEFAULT_REPO;
  const assetName = props.getProperty("GITHUB_ASSET_NAME") || DEFAULT_ASSET_NAME;
  const response = UrlFetchApp.fetch(
    "https://api.github.com/repos/" + encodeURIComponent(owner) + "/" + encodeURIComponent(repo) + "/releases?per_page=100",
    { headers: { Accept: "application/vnd.github+json" }, muteHttpExceptions: true }
  );
  const rows = JSON.parse(response.getContentText());
  if (!Array.isArray(rows)) throw new Error("GitHub releases unavailable");

  let downloadCount = 0;
  for (const release of rows) {
    for (const asset of release.assets || []) {
      if (asset.name === assetName) downloadCount += Number(asset.download_count || 0);
    }
  }

  const sheet = getOrCreateDownloadsSheet();
  sheet.appendRow([new Date(), downloadCount, owner + "/" + repo, assetName]);
  return downloadCount;
}

function getCurrentDownloadCount() {
  const sheet = SpreadsheetApp.getActiveSpreadsheet().getSheetByName(DOWNLOADS_SHEET);
  if (!sheet || sheet.getLastRow() < 2) return 0;
  return Number(sheet.getRange(sheet.getLastRow(), 2).getValue() || 0);
}

function setupDashboard() {
  const props = PropertiesService.getScriptProperties();
  props.setProperties({
    GITHUB_OWNER: DEFAULT_OWNER,
    GITHUB_REPO: DEFAULT_REPO,
    GITHUB_ASSET_NAME: DEFAULT_ASSET_NAME
  });
  getOrCreateSheet();
  getOrCreateInstallsSheet();
  getOrCreateDownloadsSheet();
  recordGitHubDownloadSnapshot();
  return "Dashboard setup complete";
}

function createDailyDownloadTrigger() {
  for (const trigger of ScriptApp.getProjectTriggers()) {
    if (trigger.getHandlerFunction() === "recordGitHubDownloadSnapshot") ScriptApp.deleteTrigger(trigger);
  }
  ScriptApp.newTrigger("recordGitHubDownloadSnapshot")
    .timeBased()
    .everyHours(6)
    .create();
}

function getOrCreateDownloadsSheet() {
  const spreadsheet = SpreadsheetApp.getActiveSpreadsheet();
  let sheet = spreadsheet.getSheetByName(DOWNLOADS_SHEET);
  if (!sheet) sheet = spreadsheet.insertSheet(DOWNLOADS_SHEET);
  if (sheet.getLastRow() === 0) {
    sheet.appendRow(["Timestamp", "Download Count", "GitHub Repository", "APK Asset"]);
  }
  return sheet;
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
