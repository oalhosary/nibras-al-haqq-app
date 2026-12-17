# Nibras al-Haqq

A local Islamic companion application for Quran reading, prayer tracking, dhikr, and
Android reminders.

## Downloads

- `Nibras-al-Haqq-v2.0.0.apk` is the signed public-release APK.
- `Nibras-al-Haqq-index-fixed.html` is the standalone HTML version.

## Android project

The source project is in `android/`. Open it in Android Studio or run:

```powershell
cd android
.\gradlew.bat assembleDebug
```

Requirements:
- Android Studio / Android SDK
- JDK 17
- Android API 36

## Features

- Prayer-time reminders from saved location data
- Text reminders for morning and evening dhikr
- Friday reminder to read Surah Al-Kahf
- Boot and package-update rescheduling
- Russian Quran translation with source attribution
- Optional anonymous Google Sheets open counter

## Google Sheets analytics

1. Follow `GOOGLE_SHEETS_SETUP.md`.
2. Deploy `GoogleSheets-AppScript.gs` as a Google Apps Script web app.
3. Configure the Android app before distribution.

The optional counter uses a random install ID and app version only. It does not collect
name, phone number, account, exact location, or page contents.

## Privacy and distribution

The public APK is signed and uses version `2.0.0`.
Keep the signing key and passwords outside the repository.
The repository may be used for direct APK distribution outside Google Play.
- Dhikr audio one hour after each prayer
