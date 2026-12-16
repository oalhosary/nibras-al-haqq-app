# Google Sheets setup

1. Create a Google Sheet.
2. Open Extensions > Apps Script.
3. Replace the sample code with `GoogleSheets-AppScript.gs`.
4. Deploy > New deployment > Web app.
5. Execute as: Me.
6. Who has access: Anyone.
7. Copy the deployed Web App URL.
8. Set that URL once in the Android app.

The app sends only:
- A random install ID
- Event name (`open`)
- App version
- UTC/request timestamp on the sheet

It does not send name, phone number, account, location, or page contents.
