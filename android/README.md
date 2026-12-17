# Nibras al-Haqq Android

This project wraps the clean HTML application in an Android WebView and adds native reminders.

## Features
- Exact prayer-time alarms sourced from the app's saved location
- Text reminders for morning and evening dhikr
- Weekly Friday reminder to read Surah Al-Kahf
- Boot and package replacement rescheduling
- Optional anonymous Google Sheets open counter

## Privacy and Google Sheets
The app does not enable analytics until an Apps Script web-app URL is configured.
It stores a random install identifier, not a name, account, phone number, or location.

Create a Google Sheet, then Extensions > Apps Script and deploy this code:

```javascript
function doPost(e) {
  var sheet = SpreadsheetApp.getActiveSpreadsheet().getSheetByName("Events") ||
    SpreadsheetApp.getActiveSpreadsheet().insertSheet("Events");
  var p = e.parameter || {};
  var id = String(p.id || "").replace(/[^a-zA-Z0-9-]/g, "").slice(0,36);
  sheet.appendRow([new Date(), id, p.event || "open", p.version || ""]);
  return ContentService.createTextOutput("ok");
}
```

Deploy as Web App: Execute as `Me`, access `Anyone`.
In the app, call `NibrasAndroid.setAnalyticsEndpoint("https://script.google.com/macros/s/.../exec")` once from a trusted settings screen.
- Dhikr audio one hour after Fajr and each remaining prayer
