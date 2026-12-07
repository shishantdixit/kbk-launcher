# KBK Launcher

A calm Android Home screen with a lock built in.

- **Lock:** chosen apps (Facebook, Instagram, YouTube to start) stay locked. Tap one and you breathe for 30 seconds
  first; leave the screen and the 30 seconds start again. Then unlock just that app or all locked apps for 15 minutes,
  1 hour or 1 day. It locks again on its own.
- **Emergency unlock:** skips the breathing; you choose how many a day (Off, 1, 2, 3 or 5).
- **Two styles:** *Grid* — icons, apps sorted into folders (Chat, Social, Videos, Music, Money, Shopping, Food,
  Travel, Tools and more) on Home and in the app drawer, plus a dock. *List* — calm, names only, with an A to Z strip.
- **Five colour themes:** Forest, Midnight, Black, Sand and Mist.
- **Private:** no internet permission and no Accessibility service. Everything stays on the phone.

| Grid home | Folder | Drawer | Locked tap | List | Settings |
| --- | --- | --- | --- | --- | --- |
| ![](docs/screenshots/01-grid-home.png) | ![](docs/screenshots/02-grid-folder.png) | ![](docs/screenshots/03-grid-drawer.png) | ![](docs/screenshots/05-locked-tap.png) | ![](docs/screenshots/06-list-home.png) | ![](docs/screenshots/07-settings.png) |

(Screenshots come from Robolectric tests, where app icons are blank.)

## Install

1. Install the APK. If Play Protect stops it, pause Play Protect scanning for a moment, install, then turn it back on.
2. Open **KBK Launcher**, pick a style and the apps to lock.
3. Make it your Home screen: Settings > Apps > Choose default apps > Home app > KBK Launcher.

In the Grid style, the **Search apps** bar and the **All apps** button sit above the dock; swiping up also opens All
apps. Long-press an empty spot on Home for launcher settings. Long-press an app for App info, Add to Home, Lock this app,
Move to folder, Hide and Uninstall.

## Build

```
./gradlew :core:rules:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Install `app/build/outputs/apk/release/app-release.apk` on phones (`./gradlew :app:assembleRelease`): it is optimised
and much smoother than the debug APK. It is signed with the debug key, fine for installing by hand; a Play Store
release needs its own signing key.
