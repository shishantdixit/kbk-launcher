# KBK Launcher — project context for Claude Code

KBK Launcher is an Android Home screen (launcher) with a lock built in. Apps the user chooses (Facebook, Instagram and
YouTube to start) stay locked: tapping one goes straight to 30 seconds of breathing (leaving the screen restarts the
30 seconds), then the user unlocks that app or all locked apps for 15 min, 1 hour or 1 day. Emergency unlocks skip
the breathing, a set number a day. Two styles: **List** (calm, names only, alphabet strip) and **Grid** (icons, apps
sorted into category folders like Chat, Social, Videos, Money, a dock). Five colour themes. Own design, never a copy
of another launcher (Samsung's or anyone's). Native Kotlin, Android 8.0+, first target Samsung Galaxy S23 Ultra.

It grew out of KBK Detox (`shishantdixit/kbk-detox`), which has the same lock plus an Accessibility service that also
catches apps opened from notifications. This app has **no Accessibility service and no internet permission**, so it
installs without Play Protect or "restricted settings" trouble; the lock covers taps in the launcher only.

## Stack

- Kotlin 2.2, Jetpack Compose (Material 3), Room (KSP), DataStore; AGP 8.13, Gradle 8.14, compile/target SDK 36, min 26
- No DI framework: `AppContainer` (in `LauncherApplication.kt`), reach it with `context.container`
- Tests: JUnit 5 for `core:rules`, JUnit 4 + Robolectric for `app` (lock repository, launcher screens, screenshots)

## Layout

```
core/rules/   pure Kotlin: Challenge (lock, unlock lengths, emergency, unlock all), BlockDecider, LauncherRules
              (sorting, sections, search, alphabet strip, favourites, status), AppCategories (folders), usage time
app/
  data/       Settings (DataStore), LockDatabase (unlocks table), LockRepository, AppCatalog (LauncherApps), UsageReader
  lock/       UnlockFlow, BreathingStep, rememberUnlockContext
  home/       LauncherActivity (HOME), LauncherModel, ListScreens, GridScreens, SettingsScreen, SetupScreen, SystemActions
  ui/         Theme (LauncherThemes, LauncherColors), Components (AppIcon, AppPickerDialog), Format
docs/screenshots/  written by LauncherTest (Robolectric); review them after UI changes (icons are blank there)
```

## Rules

1. Every decision lives in `core:rules` and has a unit test: what is locked, unlock targets, emergency counts, folder
   of an app (`AppCategories.categorize`: user's choice > known apps > package words > the app's own category >
   system apps → Tools > Other), search ranking, favourites.
2. A locked app never opens before the 30 seconds (or an emergency unlock). A tap re-checks the rules first
   (`LauncherModel.fresh`). Clones in other profiles (work, Dual Messenger, Secure Folder) are locked too.
3. The 30 seconds run only while the screen is at least STARTED, so leaving restarts them. Turning the lock off also
   needs the 30 seconds. A locked installed app comes off the lock only after it was unlocked.
4. Emergency unlocks: `Settings.emergencyUnlocksPerDay` (0 = off, default 2); one use per unlock even when it opens
   several apps (distinct `atMs` of emergency rows).
5. Privacy: no INTERNET, no Accessibility, nothing backed up. Show only real numbers.
6. Colours only through `LauncherColors` (from `LocalLauncherPalette`); light themes get dark system bar icons.
7. Back never closes Home; Home button returns to Home; loads run one at a time on IO.
8. Smoothness: give phones the **release** APK (R8, ~1.5 MB, baseline profiles via `profileinstaller`), never the
   debug one, which runs Compose much slower. Icons are cached as bitmaps (`AppCatalog.iconBitmap`, warmed in
   `LauncherModel.load`) so scrolling never reloads them. Grid Home never scrolls, so a swipe up always opens All
   apps; Home also has a Search bar and an All apps button above the dock (L-17).

## Conventions

- Warnings are errors in Kotlin; lint must pass. Commit messages reference requirement IDs (L-xx, C-xx).
- Room schema changes need a version bump and an `AutoMigration` (schemas in `app/schemas`).
- Before pushing: `./gradlew :core:rules:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`
  (release is signed with the debug key for hand installs; a Play Store build needs its own key)
  (`ANDROID_HOME` or `local.properties` `sdk.dir`).
- No emulator in the cloud sandbox (no KVM): real-phone behaviour is checked by hand.
