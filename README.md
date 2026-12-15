# Aether

A monochrome icon pack and widget suite for Android. Aether pairs white app logos on pure black tiles with **17 native widgets** you can configure independently. Built with Kotlin and Jetpack Compose, with Smart Launcher 6 as the primary launcher.

[Download the latest APK](https://github.com/bjoernhar10/aether-icons/releases/latest) · [Screenshots](#screenshots) · [Build from source](#build-from-source)

![Aether overview with a black and white icon collection and the apply button](docs/images/overview.png)

## What you can do

- Browse **59 icons**, search by app or package name, and tap an icon for a larger preview. Export missing launcher mappings as XML from **Anfragen**.
- Search widgets, preview changes, and adjust size, transparency, typeface, spacing, and borders. Aether stores each placed widget's settings separately.
- Keep notes and tasks on your device. Use the same list name across widgets to share their entries.
- Choose a city or coordinates for [Open-Meteo](https://open-meteo.com/) forecasts. Follow a GitHub repository's stars, open issues, and pull requests.

## Screenshots

Screenshots from an Android 16 tablet. The app interface is in German. Calendar labels can follow the system language or use German or English.

| Icon gallery | Widget browser |
| --- | --- |
| ![Searchable icon gallery](docs/images/icons.png) | ![Widget categories and live previews](docs/images/widgets.png) |

![Digital clock editor with a live preview and controls for date, week number, type, and spacing](docs/images/editor.png)

## Widgets

| Category | Widgets |
| --- | --- |
| Time and date | Digital clock, monthly calendar, compact date, daily agenda, weekly calendar |
| Productivity | Quick Notes, to-do list, Pomodoro timer, countdown, quick actions, app launcher |
| Weather | Current weather, daily high and low, optional next-day forecast |
| Media | Music player with album art and playback controls |
| System | Battery, system monitor |
| Network | Network monitor, GitHub repository |

## Install and use

1. Download the signed APK from [Releases](https://github.com/bjoernhar10/aether-icons/releases) and install it on Android 8.0 or later.
2. Open **Aether → Übersicht → Als Icon-Pack anwenden** to apply the pack in Smart Launcher 6.
3. Open **Widgets**, select a widget, and choose **Zum Homescreen hinzufügen**. You can also use your launcher's widget picker.
4. To change one copy, open **Widgets → Platziert** and select it. Your launcher controls the final grid size and placement.

The widgets use Android RemoteViews and work without KWGT. Icon packs require a compatible launcher. Android may defer background updates and timer transitions to save power.

## Privacy and permissions

Aether contains no advertising or analytics. Notes and tasks use Room. Widget preferences use DataStore.

- **Calendar** access is optional and read-only. Enable it to show events.
- **Media controls** require notification access to discover active Android media sessions. Playback controls and artwork depend on the media app.
- **Network access** supports weather and GitHub requests. The weather widget uses a manually entered location. Signal strength and VPN visibility depend on Android.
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
