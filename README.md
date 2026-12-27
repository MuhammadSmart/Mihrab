# مِحراب — Android Native (development prototype)

Native Android Java Activity and platform widgets, no WebView, HTML, account, tracking, storage of worship activity, or planning. Android 8.0+.

## Build an installable debug APK

**From CI:** every push to `main`, every pull request, and manual dispatch of the **Build Android APK** workflow builds the APK, runs the unit tests and Android lint, and uploads the result as the `mihrab-debug-apk` artifact (test and lint reports go to `mihrab-reports`). Download it from the run's summary page and install it on the device.

**Locally**, with JDK 17, Android SDK 35 and Gradle 8.9:

```sh
gradle :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`. This is a debug build, not a signed release for distribution.

The Gradle wrapper is not committed yet (`gradle/wrapper/gradle-wrapper.jar` is a binary and has to be added from a machine with Gradle installed: `gradle wrapper --gradle-version 8.9`). Until then use an installed Gradle 8.9.

## Installing the APK: use the CI artifact, not a local build

Android only installs an update over an app signed with the same key. The APK built by the **Build Android APK** workflow is signed with the CI runner's debug key, and an APK built on your own machine is signed with yours, so installing one over the other fails with "app not installed". Install the `mihrab-debug-apk` artifact from the workflow run; if you already have a copy signed differently, uninstall it first.

## Status and restrictions

- The debug build is verified: `gradle :app:assembleDebug` completes on JDK 17 with AGP 8.7.3, compileSdk 35 and build-tools 35.0.0, producing `org.mihrab.app` 0.1.0 (minSdk 26, targetSdk 34). **No device or emulator tests have been run**, and the interface has not been reviewed on a physical device.
- 28 previously collected sample ranges across 10 surahs. Source: published ruku data (see links in app). No independent scholarly review for prayer use is documented. Editorial topic titles are provisional.
- 2 passages contain text from the prior prototype; the remaining 26 fetch text from Al Quran Cloud over HTTPS and offer a Quran.com fallback. **The app is therefore not offline yet**: opening most passages needs a network connection. No bundled Quran dataset and no tafsir are included.
- Filter uses number of ayahs rather than actual reading duration; labeled accordingly. No verse boundaries are modified.
- Do not release as a scholarly reviewed application. Verify data provenance/licensing and Quran text, review each passage, complete offline content and test the APK on devices before distribution.
