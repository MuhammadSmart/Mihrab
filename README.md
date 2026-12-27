# مِحراب — Android Native (development prototype)

Native Android Java Activity and platform widgets, no WebView, HTML, account, tracking, storage of worship activity, or planning. Android 8.0+.

## Build an installable debug APK

Open this folder in Android Studio with JDK 17, Android SDK 35, and Gradle 8.9. Sync the project and use Build > Build APK(s). Or with Gradle 8.9 installed:

```sh
gradle :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

A GitHub Actions workflow is included: push this project into a repository, run **Build Android APK**, then download the `mihrab-debug-apk` artifact. This is a debug build, not a signed release for distribution.

## Status and restrictions

- Android build and device tests were **not performed** because the creation environment lacks the Android SDK/Gradle and cannot access their download hosts.
- 28 previously collected sample ranges across 10 surahs. Source: published ruku data (see links in app). No independent scholarly review for prayer use is documented. Editorial topic titles are provisional.
- 2 passages contain text from the prior prototype; the remaining passages fetch text from Al Quran Cloud over HTTPS and offer a Quran.com fallback. Live API was not tested. No offline full Quran dataset or tafsir is included.
- Filter uses number of ayahs rather than actual reading duration; labeled accordingly. No verse boundaries are modified.
- Do not release as a scholarly reviewed application. Verify data provenance/licensing and Quran text, review each passage, complete offline content and test the APK on devices before distribution.
