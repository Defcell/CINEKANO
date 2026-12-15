# AniWorld App

![AniWorld App für TV und Android](assets/images/banner.png?v=3)

[![Version](https://img.shields.io/github/v/release/Defcell/AniWorld-app?include_prereleases&label=Version)](https://github.com/Defcell/AniWorld-app/releases)
[![GitHub Release-Downloads](https://img.shields.io/github/downloads/Defcell/AniWorld-app/total?label=Downloads&color=2ea44f)](https://github.com/Defcell/AniWorld-app/releases)
![Plattformen](https://img.shields.io/badge/Plattformen-TV%20%26%20Android-1f6feb)
[![Issues](https://img.shields.io/github/issues/Defcell/AniWorld-app)](https://github.com/Defcell/AniWorld-app/issues)
[![Stars](https://img.shields.io/github/stars/Defcell/AniWorld-app)](https://github.com/Defcell/AniWorld-app/stargazers)
[![Telegram](https://img.shields.io/badge/Telegram-DefceLL-26A5E4?logo=telegram&logoColor=white)](https://t.me/aniworld_app)

AniWorld ist eine Anime-Streaming-Plattform. Anime sind dort je nach Titel und Anbieter auf Deutsch oder Englisch verfügbar – mit Synchronisation oder Untertiteln.

Die inoffizielle **AniWorld-App** bringt die Webseite auf **Fire TV, Android TV und Android-Smartphones**. Mit Bedienung per Fernbedienung oder Touch, Vollbildunterstützung und Werbefilter.

[Webseite](https://defcell.github.io/AniWorld-app/) · [Downloads](#downloads) · [Einblicke](#einblicke) · [Installation](#installation) · [Funktionen](#funktionen) · [FAQ](assets/help/faq.md) · [Quellcode](sources) · [Hilfe](#hilfe)

## Einblicke

Beispielansichten der AniWorld-Website im Browser, im TV- und Smartphone-Format.

<table>
  <tr><th>TV</th><th>Smartphone</th></tr>
  <tr>
    <td align="center" valign="middle"><a href="assets/images/app-tv.png"><img src="assets/images/app-tv.png" width="520" alt="Beispielansicht der AniWorld-Website im TV-Format"></a></td>
    <td align="center" valign="middle"><a href="assets/images/app-android.png"><img src="assets/images/app-android.png" width="200" alt="Beispielansicht der AniWorld-Website im Smartphone-Format"></a></td>
  </tr>
</table>

## Installation

1. Wähle unter [GitHub Releases](https://github.com/Defcell/AniWorld-app/releases) die passende APK für dein Gerät.
2. Erlaube die Installation aus der verwendeten Quelle und installiere die APK.
3. Öffne **AniWorld**.

Auf Fire TV und Android TV kannst du die APK auch über ADB installieren. Die [Installationsanleitung](assets/help/installation.md) erklärt die Schritte und die Auswahl der passenden Architektur.

## Funktionen

- **TV:** Fernbedienungssteuerung mit dauerhaft aktivem Mauszeiger und drei Geschwindigkeiten.
- **Smartphone:** Touch-Bedienung im Hoch- und Querformat, Zurück und Start.
- **Werbefilter:** umfassender Schutz in den GeckoView-Ausgaben, EasyList-Filter in der WebView-Ausgabe.
- **Vollbild:** Unterstützung für die Videoplayer der Website.

## Welche Ausgabe passt zu mir?

- **Firefox / GeckoView:** auf flüssige Bedienung ausgelegt, mit eigener Browser-Engine und einem umfassenderen integrierten Werbefilter.
- **WebView:** die kompakte, einfachere TV-Ausgabe. Sie nutzt den Systembrowser und einen Werbefilter mit geringerem Funktionsumfang.

Die tatsächliche Leistung hängt vom Gerät, dem Videoanbieter und der Verbindung ab.

## Downloads

**Version 1.0.4** · [Alle Release-Dateien](https://github.com/Defcell/AniWorld-app/releases)

| APK herunterladen | Für welches Gerät? |
| --- | --- |
| [AniWorld-WebView.apk](https://github.com/Defcell/AniWorld-app/releases/download/v1.0.4/AniWorld-WebView.apk) | Eine APK für unterstützte Fire-TV- und Android-TV-Geräte mit beiden ARM-Architekturen. Besonders kleiner Download. Fire OS 6+ oder Android TV 6+. |
| [AniWorld-FireTV-armeabi-v7a.apk](https://github.com/Defcell/AniWorld-app/releases/download/v1.0.4/AniWorld-FireTV-armeabi-v7a.apk) | Für Fire-TV-Sticks und TV-Boxen mit armeabi-v7a. Kleinerer Firefox-Download. Fire OS 7+ oder Android TV 8+. |
| [AniWorld-FireTV-arm64-v8a.apk](https://github.com/Defcell/AniWorld-app/releases/download/v1.0.4/AniWorld-FireTV-arm64-v8a.apk) | Für TV-Geräte mit arm64-v8a-Betriebssystem. Fire OS 7+ oder Android TV 8+. |
| [AniWorld-Android-armeabi-v7a.apk](https://github.com/Defcell/AniWorld-app/releases/download/v1.0.4/AniWorld-Android-armeabi-v7a.apk) | Für Android-Smartphones mit armeabi-v7a-Unterstützung. Kleinerer Download. Android 15 und neuer. |
| [AniWorld-Android-arm64-v8a.apk](https://github.com/Defcell/AniWorld-app/releases/download/v1.0.4/AniWorld-Android-arm64-v8a.apk) | Für aktuelle Android-Smartphones mit arm64-v8a. Android 15 und neuer. |

**Fire TV mit Downloader:** Verwende den direkten Downloadlink der gewünschten TV-APK in der Downloader-App.

**Fire OS 6:** Verwende die WebView-Ausgabe. Beide Firefox-TV-Ausgaben benötigen Fire OS 7 oder neuer; eine andere ARM-Architektur ändert diese Mindestanforderung nicht. Deine Fire-OS-Version findest du unter **Einstellungen → Mein Fire TV → Info**.

Entscheidend ist außerdem die vom Betriebssystem unterstützte ABI. Fire-TV-Geräte mit Vega OS unterstützen diese Android-APKs nicht.

### TV-Ausgaben

| armeabi-v7a | arm64-v8a | WebView |
| --- | --- | --- |
| [![TV · armeabi-v7a](assets/images/tv-armeabi-v7a.png?v=3)](assets/help/apps/tv-armeabi-v7a.md) | [![TV · arm64-v8a](assets/images/tv-arm64-v8a.png?v=3)](assets/help/apps/tv-arm64-v8a.md) | [![TV · WebView](assets/images/tv-webview.png?v=3)](assets/help/apps/tv-webview.md) |

### Smartphone-Ausgaben

| armeabi-v7a | arm64-v8a |
| --- | --- |
| [![Android · armeabi-v7a](assets/images/android-armeabi-v7a.png?v=3)](assets/help/apps/android-armeabi-v7a.md) | [![Android · arm64-v8a](assets/images/android-arm64-v8a.png?v=3)](assets/help/apps/android-arm64-v8a.md) |

## Hilfe

Bei Problemen bitte ein [Issue erstellen](https://github.com/Defcell/AniWorld-app/issues/new/choose) und Gerätemodell, Systemversion sowie die verwendete App-Ausgabe angeben.

[FAQ](assets/help/faq.md) · [Installation](assets/help/installation.md) · [Drittanbieter und Lizenzen](assets/help/drittanbieter.md)

Die App ist ein inoffizieller Client für die Live-Website. Internetverbindung erforderlich. Die Verfügbarkeit von Seiten und Videos hängt von externen Anbietern und dem Gerät ab.

## Lizenz

Der eigene App-Code steht unter der [MIT-Lizenz](LICENSE). Für eingebundene Komponenten und fremde Grafiken gelten die jeweiligen [Drittanbieterhinweise](assets/help/drittanbieter.md).
