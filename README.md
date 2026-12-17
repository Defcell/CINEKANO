<img width="1920" height="1080" alt="CINEKANO-Intro" src="https://github.com/user-attachments/assets/cfcbdab2-89fc-426c-8a87-7eaf456a22e2" />

<h1 align="center">CINEKANO</h1>
<p align="center"><strong>Anime, Filme und Serien für Android, Android TV und Fire TV.</strong><br>
Native App mit getrennten Katalogen, Sammlungen und einem Media3-Player.</p>



<p align="center">
  <a href="https://github.com/Defcell/CINEKANO/releases"><img alt="Downloads insgesamt" src="https://img.shields.io/github/downloads/Defcell/CINEKANO/total?style=flat-square&label=Downloads&color=2673B8"></a>
  <a href="https://github.com/Defcell/CINEKANO/releases"><img alt="Letzter veröffentlichter Release" src="https://img.shields.io/github/v/release/Defcell/CINEKANO?style=flat-square&label=Release"></a>
  <img alt="CINEKANO-Quellstand 2.0.2" src="https://img.shields.io/badge/Quellstand-2.0.2-384959?style=flat-square">
  <a href="LICENSE"><img alt="GPLv3" src="https://img.shields.io/badge/Lizenz-GPLv3-2673B8?style=flat-square"></a>
  <a href="https://github.com/Defcell/CINEKANO/issues"><img alt="Issues" src="https://img.shields.io/github/issues/Defcell/CINEKANO?style=flat-square"></a>
  <a href="https://github.com/Defcell/CINEKANO/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/Defcell/CINEKANO?style=flat-square"></a>
</p>

<p align="center">
  <a href="https://defcell.github.io/CINEKANO/">Website</a> ·
  <a href="#downloads">Downloads</a> ·
  <a href="#funktionen">Funktionen</a> ·
  <a href="#quellcode">Quellcode</a> ·
  <a href="https://github.com/Defcell/CINEKANO/issues">Probleme melden</a>
</p>

<p align="center"><strong>Diese App ist aktuell nur auf Deutsch und Englisch verfügbar.<br>
This app is currently designed for German and English users only.</strong></p>
<p align="center">
⚡Keine externen Extensions, Add-ons oder zusätzlichen Plugins nötig – installieren und direkt loslegen.⚡<br>
⚡No extra extensions, add-ons, or plugins required — everything works out of the box.⚡
</p>

## Preview

### 📱 Android-Smartphone

| Startseite | Titeldetails | Suche & Genres |
| :---: | :---: | :---: |
| <img src="https://github.com/user-attachments/assets/7348bbae-6232-4321-a479-47ca6a80e92e" width="210" /> | <img src="https://github.com/user-attachments/assets/b154a8f1-8460-49a8-b231-c4ff88faefbb" width="210" /> | <img src="https://github.com/user-attachments/assets/e3de7a6a-97e9-41d4-92aa-ec6e9ac7109f" width="210" /> |

### 📺 Android TV & Fire TV

| Startseite | **Titeldetails** |
| :---: | :---: |
| <img src="https://github.com/user-attachments/assets/6e4b4ce6-1920-4270-a943-8099b3666484" width="430" /> | <img src="https://github.com/user-attachments/assets/70310c1a-2b99-462c-a846-eeb67e68b353" width="430" /> |
| **Vollbild-Player** | **Suche & Genres** |
| <img src="https://github.com/user-attachments/assets/96d76397-1cc1-4cb9-b204-bbc28b12c1ec" width="430" /> | <img src="https://github.com/user-attachments/assets/4bf607f9-d21f-4d76-a1e0-4c2e70e14167" width="430" /> |

## Downloads
| Ausgabe | Voraussetzung | Paketkennung | Downloader code |
| --- | --- | --- | --- |
| [Android-Smartphone](https://github.com/Defcell/CINEKANO/releases/latest/download/CINEKANO-Android.apk) | Ab Version 2.1.0: Android 13 oder neuer (API 33) | `app.cinekano` | 3211454 |
| [Android TV und Fire TV](https://github.com/Defcell/CINEKANO/releases/latest/download/CINEKANO-TV.apk) | Android 7.1 bzw. Fire OS 6 (API 25) | `app.cinekano.tv` | 9222663 |

## Funktionen

- **Kataloge und Suche:** Anime, Filme und Serien mit getrennten Such- und Genre-Filtern. Die Filmsuche nutzt den vollständigen Filmindex mit lokalem Cache.
- **Listen:** Lokale Watchlist, Abos und Wiedergabefortschritt. Die AniWorld-Anmeldung bietet Zugriff auf die Anime-Kontolisten. Film- und Seriendaten bleiben lokal.
- **Sammlungen:** Eigene Serien-Sammlungen und lokal gespeicherte Favoriten aus öffentlichen Sammlungen von AniWorld und SerienStream.
- **Player:** Media3 ExoPlayer mit Fortsetzen, Folgenwechsel über Staffelgrenzen, Vollbild und Auswahl verfügbarer Sprach- und Qualitätsoptionen. Auf unterstützten Smartphones ist Bild-in-Bild verfügbar.
- **Oberfläche:** Moderne Ansicht auf Smartphone und TV, OLED-Schwarz, Fernbedienungssteuerung auf TV sowie Deutsch und Englisch.

Die App benötigt Internetzugang. Welche Titel, Streams und Qualitäten verfügbar sind, hängt von den Anbietern und vom Gerät ab.

## Installation und Updates

1. Wähle bei einem veröffentlichten CINEKANO-Release die APK für dein Gerät.
2. Öffne sie auf dem Gerät. Android kann verlangen, dass du der verwendeten App die Installation erlaubst.
3. Am TV kannst du die APK auch mit `adb install -r CINEKANO-TV.apk` installieren. Die CINEKANO-Ausgaben behalten lokale Daten beim Update über dieselbe Paketkennung und Signatur.

CINEKANO verwendet die Paketkennungen `app.cinekano` und `app.cinekano.tv`. Mit diesen Kennungen und dem neuen Signierschlüssel werden beide Ausgaben separat von den früheren Builds installiert. Android übernimmt vorhandene lokale Daten dabei nicht automatisch. Die frühere AniWorld-App bleibt eine separate Installation.

Die TV-Ausgabe ab 2.0.2 zeigt Titelgrafiken in den Highlights von Anime, Filmen und Serien. CINEKANO lädt und prüft verfügbare Updates automatisch. Die Installation wird am Gerät bestätigt.

## Quellcode

| Ordner | Aufgabe |
| --- | --- |
| [android/app/](android/app/) | Kotlin und Compose für Smartphone und TV, Media3, Konten und lokale Daten |
| [android/core/](android/core/) | Kataloge, Parser, Streamauflösung, Metadaten und Folgennavigation |
| [android/](android/) | Android-Projekt mit Build-Konfiguration und Gradle-Wrapper |
| [services/metadata/](services/metadata/) | Optionaler HTTPS-Dienst für Metadaten |
| [scripts/](scripts/) | Lokale Erstellung der Release-Metadaten |
| [website/CINEKANO/](website/CINEKANO/) | Neue CINEKANO-Seite |
| [archive/aniworld/](archive/aniworld/) | AniWorld-Quellcode, Ressourcen, Dokumentation und MIT-Lizenz |
| [docs/](docs/) | Architekturhinweise, Build-Informationen und Lizenzen |

## Lizenz und Hilfe

CINEKANO einschließlich der übernommenen JellyCine-Oberfläche steht unter [GPLv3](LICENSE). Die [ursprünglichen MIT-Hinweise](docs/CINEKANO-original-MIT.txt) und [Drittanbieterhinweise](docs/drittanbieter.md) bleiben erhalten. CINEKANO ist ein unabhängiges Projekt. [JellyCine-Integration](docs/jellycine-ui.md)

Bitte gib bei Fehlermeldungen Gerät, Betriebssystem, App-Ausgabe und Buildnummer an. [GitHub Issues](https://github.com/Defcell/CINEKANO/issues)

## Frühere AniWorld-App

Der [AniWorld-Quellcode](archive/aniworld/src/), die [Bilder und Hilfeseiten](archive/aniworld/) sowie die [Archivübersicht](archive/aniworld/README.md) bleiben in diesem Repository erhalten.

AniWorld war das Vorgängerprojekt. Wenn du weiterhin die reine AniWorld-App nutzen möchtest, findest du hier ihre bisherigen Versionen.

| AniWorld 1.0.4 | APK |
| --- | --- |
| TV WebView, ARM32 und ARM64 | [AniWorld-WebView.apk](https://github.com/Defcell/CINEKANO/releases/download/v1.0.4/AniWorld-WebView.apk) |
| Fire TV / Android TV, ARM32 | [AniWorld-FireTV-armeabi-v7a.apk](https://github.com/Defcell/CINEKANO/releases/download/v1.0.4/AniWorld-FireTV-armeabi-v7a.apk) |
| Fire TV / Android TV, ARM64 | [AniWorld-FireTV-arm64-v8a.apk](https://github.com/Defcell/CINEKANO/releases/download/v1.0.4/AniWorld-FireTV-arm64-v8a.apk) |
| Android-Smartphone, ARM32 | [AniWorld-Android-armeabi-v7a.apk](https://github.com/Defcell/CINEKANO/releases/download/v1.0.4/AniWorld-Android-armeabi-v7a.apk) |
| Android-Smartphone, ARM64 | [AniWorld-Android-arm64-v8a.apk](https://github.com/Defcell/CINEKANO/releases/download/v1.0.4/AniWorld-Android-arm64-v8a.apk) |

[Alle Dateien zu 1.0.4](https://github.com/Defcell/CINEKANO/releases/tag/v1.0.4) · [1.0.3](https://github.com/Defcell/CINEKANO/releases/tag/v1.0.3) · [1.0.2](https://github.com/Defcell/CINEKANO/releases/tag/v1.0.2)
