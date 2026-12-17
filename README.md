<img width="1200" height="400" alt="CINEKANO banner" src="https://github.com/user-attachments/assets/cab7a7d6-a9b3-457d-8764-1cbef1dbb400" />

<h1 align="center">CINEKANO</h1>
<p align="center"><strong>Media app for Android phones, Android TV and Fire TV.</strong><br>
Browse catalogs, manage lists and play videos.</p>
<p align="center">
  <a href="https://github.com/Defcell/CINEKANO/releases"><img alt="Total downloads" src="https://img.shields.io/github/downloads/Defcell/CINEKANO/total?style=flat-square&label=Downloads&color=2673B8"></a>
  <a href="https://github.com/Defcell/CINEKANO/releases"><img alt="Latest release" src="https://img.shields.io/github/v/release/Defcell/CINEKANO?style=flat-square&label=Release"></a>
  <img alt="CINEKANO source version 2.2.1" src="https://img.shields.io/badge/Source-2.2.1-384959?style=flat-square">
  <a href="LICENSE"><img alt="GPLv3" src="https://img.shields.io/badge/License-GPLv3-2673B8?style=flat-square"></a>
  <a href="https://github.com/Defcell/CINEKANO/issues"><img alt="Issues" src="https://img.shields.io/github/issues/Defcell/CINEKANO?style=flat-square"></a>
  <a href="https://github.com/Defcell/CINEKANO/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/Defcell/CINEKANO?style=flat-square"></a>
</p>

<p align="center">
  <a href="#downloads">Downloads</a> ·
  <a href="#features">Features</a> ·
  <a href="#source-code">Source code</a> ·
  <a href="https://github.com/Defcell/CINEKANO/issues">Report an issue</a>
</p>

<p align="center">Available in German and English</p>

## Screenshots

### 📱 Android phones

| Home | Title details | Search and genres |
| :---: | :---: | :---: |
| <img alt="Phone home screen" src="https://github.com/user-attachments/assets/7348bbae-6232-4321-a479-47ca6a80e92e" width="210" /> | <img alt="Title details on a phone" src="https://github.com/user-attachments/assets/b154a8f1-8460-49a8-b231-c4ff88faefbb" width="210" /> | <img alt="Search and genre filters on a phone" src="https://github.com/user-attachments/assets/e3de7a6a-97e9-41d4-92aa-ec6e9ac7109f" width="210" /> |

### 📺 Android TV & Fire TV

| Home | **Title details** |
| :---: | :---: |
| <img alt="TV home screen" src="https://github.com/user-attachments/assets/6e4b4ce6-1920-4270-a943-8099b3666484" width="430" /> | <img alt="Title details on TV" src="https://github.com/user-attachments/assets/70310c1a-2b99-462c-a846-eeb67e68b353" width="430" /> |
| **Full-screen player** | **Search and genres** |
| <img alt="Full-screen playback controls on TV" src="https://github.com/user-attachments/assets/96d76397-1cc1-4cb9-b204-bbc28b12c1ec" width="430" /> | <img alt="Search and genre filters on TV" src="https://github.com/user-attachments/assets/4bf607f9-d21f-4d76-a1e0-4c2e70e14167" width="430" /> |

## Downloads

**CINEKANO 2.1.0** lets you filter the calendar by day and set your preferred audio language and video resolution. The phone app now supports Android 13. [Read the 2.1.0 release notes](https://github.com/Defcell/CINEKANO/releases/tag/v2.1.0)

| Download | Minimum requirements | Package ID |
| --- | --- | --- |
| [Android phones](https://github.com/Defcell/CINEKANO/releases/latest/download/CINEKANO-Android.apk) | Android 13 (API 33) | `app.cinekano` |
| [Android TV and Fire TV](https://github.com/Defcell/CINEKANO/releases/latest/download/CINEKANO-TV.apk) | Android 7.1 or Fire OS 6 (API 25) | `app.cinekano.tv` |

## Features

- **Search** – Search each catalog by title or filter by genre.
- **Calendar** – Filter episodes by day and check release times and availability.
- **Lists** – Save titles, subscriptions and playback progress on your device. Sign in to access your account lists as well.
- **Collections** – Choose which of your favorite collections appear on the home screen in Settings.
- **Playback** – Resume where you left off and move to the next episode across seasons. Picture-in-picture is available on supported phones.
- **Controls** – Use the touchscreen on your phone or the remote on your TV.

CINEKANO requires an internet connection. External providers supply the catalogs and media. Their terms of use and applicable content rights apply.

## Installation and updates

1. Download the [APK for your device](#downloads).
2. Open the file. If prompted, allow your browser or file manager to install apps.
3. Confirm installation on your device. On TV, you can also use `adb install -r CINEKANO-TV.apk`.

CINEKANO checks for updates and downloads them automatically. You confirm each installation on your device. Updates preserve local data when the package ID and signing certificate match. Android treats editions with different package IDs as separate apps.

## Source code

| Directory | Purpose |
| --- | --- |
| [android/app/](android/app/) | Phone and TV interfaces built with Kotlin and Jetpack Compose, Media3 playback, accounts and local storage |
| [android/core/](android/core/) | Catalog access, data processing, metadata and episode navigation |
| [android/](android/) | Android project, build configuration and Gradle wrapper |
| [services/metadata/](services/metadata/) | Optional service for matching artwork to titles |
| [scripts/](scripts/) | Tools for generating the update manifest and APK checksums |
| [docs/](docs/) | Development guides, release notes and licenses |

## License and support

CINEKANO is an independent project licensed under [GPLv3](LICENSE), including the [adapted JellyCine interface](docs/jellycine-ui.md). The [original MIT notices](docs/CINEKANO-original-MIT.txt) and [third-party notices](docs/drittanbieter.md) are preserved.

When [reporting an issue](https://github.com/Defcell/CINEKANO/issues), include your device model, operating system version, app edition and build number.
