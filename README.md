# Nibras al-Haqq

A local Islamic companion application for Quran reading, prayer tracking, dhikr, and
Android reminders.

## Downloads

- `Nibras-al-Haqq-v1.0.apk` is a debug APK for testing.
- `Nibras-al-Haqq-ru-v8-with-Russian-translation.html` is the standalone HTML version.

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
- Daily dhikr reminder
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

This APK is a debug build and is intended for testing. A release build requires a
protected signing key and Play Store or distribution-specific signing.
