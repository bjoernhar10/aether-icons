# Aether

An Android personalization suite with an optional floating dock. Aether pairs white app logos on pure black tiles with **17 native widgets** you can configure independently. Built with Kotlin and Jetpack Compose, with Smart Launcher 6 as the primary launcher.

[Download the latest APK](https://github.com/bjoernhar10/aether-icons/releases/latest) · [Screenshots](#screenshots) · [Build from source](#build-from-source)

![Aether overview with a black and white icon collection and the apply button](docs/images/overview.png)

## What you can do

- Browse **148 icons**, search by app or package name, and tap an icon for a larger preview. Export missing launcher mappings as XML from **⋮ → Anfragen**.
- Search widgets, preview changes, and adjust size, transparency, typeface, spacing, and borders. Aether stores each placed widget's settings separately.
- Keep notes and tasks on your device. Use the same list name across widgets to share their entries.
- Choose a city or coordinates for [Open-Meteo](https://open-meteo.com/) forecasts. Follow a GitHub repository's stars, open issues, and pull requests.

## Screenshots

Screenshots from an Android 16 tablet. The app interface is in German. These screenshots predate the four-tab navigation. Widgets and the dock support German and English.

| Icon gallery | Widget browser |
| --- | --- |
| ![Searchable icon gallery](docs/images/icons.png) | ![Widget categories and live previews](docs/images/widgets.png) |

![Digital clock editor with a live preview and controls for date, week number, type, and spacing](docs/images/editor.png)

## Widgets

| Category | Widgets |
| --- | --- |
| Time and date | Digital clock, monthly calendar, compact date, daily agenda, weekly calendar |
| Productivity | Quick Notes, to-do list, Pomodoro timer, countdown, quick actions, app launcher |
| Weather | Day and night weather symbols, daily high and low, optional next-day forecast |
| Media | Music player with album art and playback controls |
| System | Battery, system monitor |
| Network | Network monitor, GitHub repository |

## Install and use

1. Download the signed APK from [Releases](https://github.com/bjoernhar10/aether-icons/releases) and install it on Android 8.0 or later.
2. Open **Aether → ⋮ → Übersicht → Als Icon-Pack anwenden** to apply the pack in Smart Launcher 6.
3. Open **Widgets**, select a widget, and choose **Zum Homescreen hinzufügen**. You can also use your launcher's widget picker.
4. To change one copy, open **Widgets → Platziert** and select it. Your launcher controls the final grid size and placement.

The widgets use Android RemoteViews and work without KWGT. Icon packs require a compatible launcher. Android may defer background updates and timer transitions to save power.

## Dock and widget languages in 4.0

- **Settings → Standard-Widget-Sprache** selects the default. In the widget editor choose Default, System, Deutsch or English. Existing calendar and clock overrides take precedence. Saved widget content is left intact.
- **Dock** lets you preview, pin, reorder and launch apps. Long press a favorite to drag it. Appearance controls the edge, alignment, size and spacing. Advanced includes the independent dock language and a reset action.
- Enable the dock to request display over other apps. The foreground service provides an ongoing notification with a stop action. The service uses a small edge handle or the visible dock window. Some system screens and other apps may suppress overlays.
- Swipe inward from the handle, use the app shortcut, or add the optional Aether Dock tile. In keyboard mode use arrows, Tab, Enter or Escape. Type to filter the drawer.
- **Dock → Behavior → Always show on home screen only** keeps the dock visible on the default launcher and hides it in other apps until opened by shortcut or key. Home detection, recent apps and per-app exclusions need usage access. The optional accessibility service filters the configured key combination while enabled. It cannot read window contents. System-reserved keys may never reach Aether.
- On the Alexa Tablet Pro Keyboard, enable **Dock → Gestures & keys → Amazon dock key · Left Meta**. With home detection enabled, a press opens the drawer on the home screen and toggles the dock in other apps. Press again to close the drawer.
- The dock starts disabled. Startup after reboot is opt-in. The dock uses the existing icon mapping and falls back to a monochrome initial for unmapped apps.

## Updates

Version 3.5 adds in-app updates. Install it once from [Releases](https://github.com/bjoernhar10/aether-icons/releases/latest). Open **⋮ → Über → App-Updates** to check manually or turn automatic checks on or off.

By default, Aether checks the public GitHub Releases API about every 12 hours. An in-app banner announces new stable versions. Downloads require a tap. Aether verifies the size, SHA-256 digest, Android package, version and signing certificate before handing the APK to Android. You may need to allow installations from Aether, then return to the app and confirm the installation.

For maintainers, publish a stable release tagged `vX.Y` or `vX.Y.Z` with a signed asset named `Aether-X.Y.apk` or `Aether-X.Y.Z.apk`. Match the Android version name to the tag without the leading v, increment the version code and use the same release key. The updater requires a GitHub-provided SHA-256 asset digest.

## Privacy and permissions

Aether contains no advertising or analytics. Notes and tasks use Room. Widget preferences use DataStore.

- **Calendar** access is optional and read-only. Enable it to show events.
- **Media controls** require notification access to discover active Android media sessions. Playback controls and artwork depend on the media app.
- **Network access** supports weather, GitHub widgets and release checks. The weather widget uses a manually entered location. Signal strength and VPN visibility depend on Android.
- **GitHub** works without signing in for public repositories. Optional token controls are inside the GitHub widget editor. A saved token is encrypted using Android Keystore and shared by widgets that opt in.

## Build from source

Use JDK 17, Android SDK Platform 36 and Build Tools 35.0.1. Set `ANDROID_HOME` to your SDK directory or open the project in Android Studio.

```sh
git clone https://github.com/bjoernhar10/aether-icons.git
cd aether-icons
./gradlew assembleDebug
```

The debug APK is written to `build/outputs/apk/debug/`. The project keeps the original package name `de.local.blackiconpack` for updates. A debug build has a different signature and cannot update the official release in place.

## License

See [GNU GPL v3](LICENSE) for the source license. Third-party app names and logos belong to their respective owners.
