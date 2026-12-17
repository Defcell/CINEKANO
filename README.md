<img width="1200" height="400" alt="CINEKANO-README" src="https://github.com/user-attachments/assets/cab7a7d6-a9b3-457d-8764-1cbef1dbb400" />

<h1 align="center">CINEKANO</h1>
<p align="center"><strong>Medien-App für Android, Android TV und Fire TV.</strong><br>
Kataloge durchsuchen, Listen verwalten und Videos abspielen.</p>
<p align="center">
  <a href="https://github.com/Defcell/CINEKANO/releases"><img alt="Downloads insgesamt" src="https://img.shields.io/github/downloads/Defcell/CINEKANO/total?style=flat-square&label=Downloads&color=2673B8"></a>
  <a href="https://github.com/Defcell/CINEKANO/releases"><img alt="Letzter veröffentlichter Release" src="https://img.shields.io/github/v/release/Defcell/CINEKANO?style=flat-square&label=Release"></a>
  <img alt="CINEKANO-Quellstand 2.1.0" src="https://img.shields.io/badge/Quellstand-2.1.0-384959?style=flat-square">
  <a href="LICENSE"><img alt="GPLv3" src="https://img.shields.io/badge/Lizenz-GPLv3-2673B8?style=flat-square"></a>
  <a href="https://github.com/Defcell/CINEKANO/issues"><img alt="Issues" src="https://img.shields.io/github/issues/Defcell/CINEKANO?style=flat-square"></a>
  <a href="https://github.com/Defcell/CINEKANO/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/Defcell/CINEKANO?style=flat-square"></a>
</p>

<p align="center">
  <a href="#downloads">Downloads</a> ·
  <a href="#funktionen">Funktionen</a> ·
  <a href="#quellcode">Quellcode</a> ·
  <a href="https://github.com/Defcell/CINEKANO/issues">Probleme melden</a>
</p>

<p align="center">App-Sprachen · Deutsch und Englisch<br>App languages · German and English</p>

## Vorschau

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

Mit **CINEKANO 2.1.0** kannst du Termine nach Tag filtern und die bevorzugte Sprache und Auflösung für die Wiedergabe festlegen. Die Smartphone-Ausgabe unterstützt jetzt Android 13. [Änderungen in 2.1.0](https://github.com/Defcell/CINEKANO/releases/tag/v2.1.0)

| Ausgabe | Voraussetzung | Paketkennung |
| --- | --- | --- |
| [Android-Smartphone](https://github.com/Defcell/CINEKANO/releases/latest/download/CINEKANO-Android.apk) | Android 13 oder neuer (API 33) | `app.cinekano` |
| [Android TV und Fire TV](https://github.com/Defcell/CINEKANO/releases/latest/download/CINEKANO-TV.apk) | Android 7.1 bzw. Fire OS 6 (API 25) | `app.cinekano.tv` |

## Funktionen

- **Suche** – Durchsuche einzelne Kataloge nach Titel oder Genre.
- **Kalender** – Filtere Folgen nach Tag und prüfe Uhrzeit und Verfügbarkeit.
- **Listen** – Speichere Titel, Abos und Wiedergabefortschritt lokal. Nach der Anmeldung kannst du zusätzlich auf deine Kontolisten zugreifen.
- **Sammlungen** – Wähle in den Einstellungen aus, welche favorisierten Sammlungen auf der Startseite erscheinen.
- **Wiedergabe** – Setze Videos an der letzten Position fort und wechsle auch über Staffelgrenzen hinweg zur nächsten Folge. Auf unterstützten Smartphones ist Bild-in-Bild verfügbar.
- **Bedienung** – Nutze den Touchscreen am Smartphone oder die Fernbedienung am Fernseher.

Die App benötigt Internetzugang. Kataloge und Medien stammen von externen Anbietern. Für deren Inhalte gelten die jeweiligen Nutzungsbedingungen und Rechte.

## Installation und Updates

1. Lade die passende APK aus der [Downloadtabelle](#downloads) auf dein Gerät.
2. Öffne die Datei und erlaube der verwendeten App bei Bedarf die Installation.
3. Bestätige die Installation auf dem Gerät. Auf dem Fernseher kannst du alternativ `adb install -r CINEKANO-TV.apk` verwenden.

CINEKANO sucht automatisch nach Updates und lädt sie herunter. Du bestätigst die Installation auf dem Gerät. Bei einem Update mit gleicher Paketkennung und Signatur bleiben lokale Daten erhalten. Ausgaben mit unterschiedlichen Paketkennungen verwaltet Android getrennt.

## Quellcode

| Ordner | Aufgabe |
| --- | --- |
| [android/app/](android/app/) | Kotlin und Compose für Smartphone und TV, Media3, Konten und lokale Daten |
| [android/core/](android/core/) | Katalogzugriff, Datenverarbeitung, Metadaten und Folgennavigation |
| [android/](android/) | Android-Projekt mit Build-Konfiguration und Gradle-Wrapper |
| [services/metadata/](services/metadata/) | Optionaler Dienst zur Bildzuordnung |
| [scripts/](scripts/) | Update-Datei und Prüfsummen für die APKs erstellen |
| [docs/](docs/) | Entwicklung, Versionshinweise und Lizenzen |

## Lizenz und Hilfe

CINEKANO einschließlich der übernommenen JellyCine-Oberfläche steht unter [GPLv3](LICENSE). Die [ursprünglichen MIT-Hinweise](docs/CINEKANO-original-MIT.txt) und [Drittanbieterhinweise](docs/drittanbieter.md) bleiben erhalten. CINEKANO ist ein unabhängiges Projekt. [JellyCine-Integration](docs/jellycine-ui.md)

Bitte gib bei Fehlermeldungen Gerät, Betriebssystem, App-Ausgabe und Buildnummer an. [GitHub Issues](https://github.com/Defcell/CINEKANO/issues)
