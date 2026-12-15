<p align="center"><a href="website/CINEKANO/assets/intro.html"><img src="website/CINEKANO/assets/wordmark.svg" width="760" alt="CINEKANO-Logo und Intro"></a></p>
<h1 align="center">CINEKANO</h1>
<p align="center"><strong>Anime, Filme und Serien für Android, Android TV und Fire TV.</strong><br>
Native App mit getrennten Katalogen, Sammlungen und einem Media3-Player.</p>
<p align="center">
  <a href="https://github.com/Defcell/AniWorld-app/releases"><img alt="Downloads insgesamt" src="https://img.shields.io/github/downloads/Defcell/AniWorld-app/total?style=flat-square&label=Downloads&color=2673B8"></a>
  <a href="https://github.com/Defcell/AniWorld-app/releases"><img alt="Letzter veröffentlichter Release" src="https://img.shields.io/github/v/release/Defcell/AniWorld-app?style=flat-square&label=Release"></a>
  <img alt="CINEKANO 2.0.0 in Entwicklung" src="https://img.shields.io/badge/CINEKANO-2.0.0%20in%20Entwicklung-384959?style=flat-square">
  <a href="LICENSE"><img alt="GPLv3" src="https://img.shields.io/badge/Lizenz-GPLv3-2673B8?style=flat-square"></a>
  <a href="https://github.com/Defcell/AniWorld-app/issues"><img alt="Issues" src="https://img.shields.io/github/issues/Defcell/AniWorld-app?style=flat-square"></a>
  <a href="https://github.com/Defcell/AniWorld-app/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/Defcell/AniWorld-app?style=flat-square"></a>
</p>

<p align="center">
  <a href="https://defcell.github.io/CINEKANO/">Website</a> ·
  <a href="#downloads">Downloads</a> ·
  <a href="#funktionen">Funktionen</a> ·
  <a href="#quellcode">Quellcode</a> ·
  <a href="https://github.com/Defcell/AniWorld-app/issues">Probleme melden</a>
</p>

## Entwicklung von Version 2.0.0

Der aktuelle CINEKANO-Quellcode liegt hier öffentlich vor. Version 2.0.0 ist in Entwicklung. Die Änderungen an Farben, Icons, Player und Startseite sind in der [Aufgabenliste für das App-Update](docs/NAECHSTES-APP-UPDATE.md) erfasst.

| Ausgabe | Voraussetzung | Paketkennung |
| --- | --- | --- |
| Android-Smartphone | Android 14 oder neuer (API 34) | `de.defcell.cinekano.smartphone` |
| Android TV und Fire TV | Android 7.1 bzw. Fire OS 6 (API 25) | `de.defcell.cinekano.tv` |

Die TV-Ausgabe enthält ARM32 und ARM64. Start und Fernbedienungsnavigation wurden automatisiert geprüft. Ein Test auf einem echten Fire TV mit Fire OS 6 steht noch aus.

Die bisherigen veröffentlichten APKs stehen in [Releases](https://github.com/Defcell/AniWorld-app/releases). Neue CINEKANO-Downloads werden mit dem Release bereitgestellt.

## Funktionen

- **Kataloge und Suche:** Anime, Filme und Serien mit getrennten Such- und Genre-Filtern. Die Filmsuche nutzt den vollständigen Filmindex mit lokalem Cache.
- **Listen:** Lokale Watchlist, Abos und Wiedergabefortschritt. Die AniWorld-Anmeldung bietet Zugriff auf die Anime-Kontolisten. Film- und Seriendaten bleiben lokal.
- **Sammlungen:** Eigene Serien-Sammlungen und lokal gespeicherte Favoriten aus öffentlichen Sammlungen von AniWorld und SerienStream.
- **Player:** Media3 ExoPlayer mit Fortsetzen, Folgenwechsel über Staffelgrenzen, Vollbild und Auswahl verfügbarer Sprach- und Qualitätsoptionen. Auf unterstützten Smartphones ist Bild-in-Bild verfügbar.
- **Oberfläche:** JellyCine-basierte Ansichten auf Smartphone und TV, OLED-Schwarz, Fernbedienungssteuerung auf TV sowie Deutsch und Englisch.

Die App benötigt Internetzugang. Welche Titel, Streams und Qualitäten verfügbar sind, hängt von den Anbietern und vom Gerät ab.

## Einblicke

| Startseite | Staffelansicht | Sammlungen |
| --- | --- | --- |
| <img src="docs/images/smartphone.png" width="205" alt="CINEKANO-Startseite"> | <img src="docs/images/season.png" width="205" alt="CINEKANO-Staffelansicht"> | <img src="docs/images/collections.png" width="205" alt="CINEKANO-Sammlungen"> |

Die Bilder sind Renderings aus automatisierten Tests mit Beispieldaten.

## Installation und Updates

1. Wähle bei einem veröffentlichten CINEKANO-Release die APK für dein Gerät.
2. Öffne sie auf dem Gerät. Android kann verlangen, dass du der verwendeten App die Installation erlaubst.
3. Am TV kannst du die APK auch mit `adb install -r CINEKANO-TV.apk` installieren. Die CINEKANO-Ausgaben behalten lokale Daten beim Update über dieselbe Paketkennung und Signatur.

CINEKANO verwendet die Paketkennungen `de.defcell.cinekano.smartphone` und `de.defcell.cinekano.tv`. Die frühere AniWorld-App bleibt eine separate App mit eigenen Daten.

## Quellcode

| Ordner | Aufgabe |
| --- | --- |
| [app/](app/) | Kotlin und Compose für Smartphone und TV, Media3, Konten und lokale Daten |
| [core/](core/) | Kataloge, Parser, Streamauflösung, Metadaten und Folgennavigation |
| [gradle/](gradle/) | Gradle-Wrapper |
| [services/metadata/](services/metadata/) | Optionaler HTTPS-Dienst für Metadaten |
| [scripts/](scripts/) | Lokale Erstellung der Release-Metadaten |
| [website/CINEKANO/](website/CINEKANO/) | Neue CINEKANO-Seite mit Branding und Intro |
| [legacy/aniworld/](legacy/aniworld/) | AniWorld-Vorgänger mit eigenem Quellcode, Bildern, Hilfe und MIT-Lizenz |
| [docs/](docs/) | Architekturhinweise, Build-Informationen und Lizenzen |

### Lokal bauen

JDK 21, Android SDK 37.2 und Build Tools 37.0.0 installieren. Unter Windows `gradlew.bat` verwenden.

```sh
./gradlew :core:test :app:testSmartphoneDebugUnitTest
./gradlew :app:assembleSmartphoneDebug :app:assembleTvDebug
```

Der vollständige Ablauf für signierte Releases, Update-Metadaten und die Website steht in der [Release-Anleitung](docs/RELEASE.md).

## Lizenz und Hilfe

CINEKANO einschließlich der übernommenen JellyCine-Oberfläche steht unter [GPLv3](LICENSE). Die [ursprünglichen MIT-Hinweise](docs/CINEKANO-original-MIT.txt) und [Drittanbieterhinweise](docs/drittanbieter.md) bleiben erhalten. CINEKANO ist ein unabhängiges Projekt. [JellyCine-Integration](docs/jellycine-ui.md)

Bitte gib bei Fehlermeldungen Gerät, Betriebssystem, App-Ausgabe und Buildnummer an. [GitHub Issues](https://github.com/Defcell/AniWorld-app/issues)

## Frühere AniWorld-App

Der [AniWorld-Quellcode](legacy/aniworld/sources/), die [Bilder und Hilfeseiten](legacy/aniworld/assets/) sowie die [ursprüngliche Projekt-README](legacy/aniworld/README.md) bleiben in diesem Repository erhalten.

AniWorld war das Vorgängerprojekt. Wenn du weiterhin die reine AniWorld-App nutzen möchtest, findest du hier ihre bisherigen Versionen.

| AniWorld 1.0.4 | APK |
| --- | --- |
| TV WebView, ARM32 und ARM64 | [AniWorld-WebView.apk](https://github.com/Defcell/AniWorld-app/releases/download/v1.0.4/AniWorld-WebView.apk) |
| Fire TV / Android TV, ARM32 | [AniWorld-FireTV-armeabi-v7a.apk](https://github.com/Defcell/AniWorld-app/releases/download/v1.0.4/AniWorld-FireTV-armeabi-v7a.apk) |
| Fire TV / Android TV, ARM64 | [AniWorld-FireTV-arm64-v8a.apk](https://github.com/Defcell/AniWorld-app/releases/download/v1.0.4/AniWorld-FireTV-arm64-v8a.apk) |
| Android-Smartphone, ARM32 | [AniWorld-Android-armeabi-v7a.apk](https://github.com/Defcell/AniWorld-app/releases/download/v1.0.4/AniWorld-Android-armeabi-v7a.apk) |
| Android-Smartphone, ARM64 | [AniWorld-Android-arm64-v8a.apk](https://github.com/Defcell/AniWorld-app/releases/download/v1.0.4/AniWorld-Android-arm64-v8a.apk) |

[Alle Dateien zu 1.0.4](https://github.com/Defcell/AniWorld-app/releases/tag/v1.0.4) · [1.0.3](https://github.com/Defcell/AniWorld-app/releases/tag/v1.0.3) · [1.0.2](https://github.com/Defcell/AniWorld-app/releases/tag/v1.0.2)
