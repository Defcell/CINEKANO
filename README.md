<img width="1200" height="400" alt="CINEKANO banner" src="https://github.com/user-attachments/assets/cab7a7d6-a9b3-457d-8764-1cbef1dbb400" />

<h1 align="center">CINEKANO</h1>
<p align="center"><strong>Media app for Android phones, Android TV and Fire TV.</strong><br>
Browse catalogs, manage lists and play videos.</p>
<p align="center">
  <a href="https://github.com/Defcell/CINEKANO/releases"><img alt="Total downloads" src="https://img.shields.io/github/downloads/Defcell/CINEKANO/total?style=flat-square&label=Downloads&color=2673B8"></a>
  <a href="https://github.com/Defcell/CINEKANO/releases"><img alt="Latest release" src="https://img.shields.io/github/v/release/Defcell/CINEKANO?style=flat-square&label=Release"></a>
  <img alt="CINEKANO source version 2.5.0" src="https://img.shields.io/badge/Source-2.5.0-384959?style=flat-square">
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

<p align="center">Available in German, English, Spanish, French, Italian and Brazilian Portuguese</p>

## Screenshots

### 📱 Android phones

| Home | Title details | Search and genres |
| :---: | :---: | :---: |
| <img alt="Phone home screen" src="docs/screenshots/phone-home.png" width="210" /> | <img alt="Title details on a phone" src="docs/screenshots/phone-details.png" width="210" /> | <img alt="Search and genre filters on a phone" src="docs/screenshots/phone-search.png" width="210" /> |

### 📺 Android TV & Fire TV

| Home | **Title details** |
| :---: | :---: |
| <img alt="TV home screen" src="docs/screenshots/tv-home.png" width="430" /> | <img alt="Title details on TV" src="docs/screenshots/tv-details.png" width="430" /> |
| **Full-screen player** | **Search and genres** |
| <img alt="Full-screen playback controls on TV" src="docs/screenshots/tv-player.png" width="430" /> | <img alt="Search and genre filters on TV" src="docs/screenshots/tv-search.png" width="430" /> |

## Downloads

[Read the latest release notes](https://github.com/Defcell/CINEKANO/releases/latest)

| Download | Minimum requirements | Package ID |
| --- | --- | --- |
| [Android phones](https://github.com/Defcell/CINEKANO/releases/latest/download/CINEKANO-Android.apk) | Android 9 (API 28) | `app.cinekano` |
| [Android TV and Fire TV](https://github.com/Defcell/CINEKANO/releases/latest/download/CINEKANO-TV.apk) | Android 7.1 or Fire OS 6 (API 25) | `app.cinekano.tv` |

Android 9 support starts with the 2.5.0 smartphone APK. The 2.4.0 smartphone APK requires Android 13.

## Release features

- **Profiles** – Each profile reopens its last section on phones and TVs.
- **Search** – Search each catalog by title or filter by genre.
- **Calendar** – Filter episodes by day and check release times and availability.
- **Lists** – Save titles, subscriptions and playback progress on your device.
- **Collections** – Choose which of your favorite collections appear on the home screen in Settings.
- **Playback** – Resume where you left off and move to the next episode across seasons. Picture-in-picture is available on supported phones.
- **Controls** – Use the touchscreen on your phone or the remote on your TV.

CINEKANO requires an internet connection. Use media only with permission from the rights holders.

## Installation and updates

1. Download the [APK for your device](#downloads).
2. Open the file. If prompted, allow your browser or file manager to install apps.
3. Confirm installation on your device. On TV, you can also use `adb install -r CINEKANO-TV.apk`.

CINEKANO checks for updates and downloads them automatically. You confirm each installation on your device. Updates preserve local data when the package ID and signing certificate match. Android treats editions with different package IDs as separate apps.

### Recommended DNS servers (optional)

If you have trouble connecting, try one of the DNS providers below. Use both addresses from the same row in your router or device’s DNS settings.

| Provider | Primary DNS | Secondary DNS |
| --- | --- | --- |
| Google Public DNS | `8.8.8.8` | `8.8.4.4` |
| Cloudflare DNS | `1.1.1.1` | `1.0.0.1` |

CINEKANO does not change your network settings. To see these addresses again in the app, open **System & Info → What’s new? → Continue**.

### VPN protocol

If you use a VPN, select **WireGuard** as the protocol in your VPN app’s settings.

## Source code

The public source includes local profiles, lists, the player interface, metadata, seasonal listings, skip times and update checks. It excludes external media catalogues, account connections and stream discovery. Building this tree alone does not reproduce the playback features of the downloadable APKs.

| Directory | Purpose |
| --- | --- |
| [android/app/](android/app/) | Phone and TV interfaces built with Kotlin and Jetpack Compose, Media3 controls, profiles and local storage |
| [android/core/](android/core/) | Local data models, data processing, metadata and episode navigation |
| [android/](android/) | Android project, build configuration and Gradle wrapper |
| [services/metadata/](services/metadata/) | Optional service for matching artwork to titles |
| [scripts/](scripts/) | Tools for generating the update manifest and APK checksums |
| [docs/](docs/) | Development guides, release notes and licenses |

## License and support

CINEKANO is an independent project licensed under [GPLv3](LICENSE), including the [adapted JellyCine interface](docs/jellycine-ui.md). The [original MIT notices](docs/CINEKANO-original-MIT.txt) and [third-party notices](docs/drittanbieter.md) are preserved.

When [reporting an issue](https://github.com/Defcell/CINEKANO/issues), include your device model, operating system version, app edition and build number.
