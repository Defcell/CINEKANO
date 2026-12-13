# Häufige Fragen

Antworten zu Installation, Bedienung, Sicherheit und Datenschutz.

## Installation & Geräte

### Was ist AniWorld?

AniWorld ist eine Anime-Streaming-Plattform. Anime sind dort je nach Titel und Anbieter auf Deutsch oder Englisch verfügbar – mit Synchronisation oder Untertiteln.

### Ist die AniWorld App kostenlos?

Ja. Alle fünf App-Ausgaben sind kostenlos. Den eigenen App-Code kannst du auf [GitHub](https://github.com/Defcell/AniWorld-app) unter der MIT-Lizenz einsehen und weiterentwickeln.

### Welche Geräte werden unterstützt?

Die Firefox-TV-Ausgaben benötigen Fire OS 7+ oder Android TV 8+. Die WebView-TV-Ausgabe unterstützt Fire OS 6+ oder Android TV 6+ mit funktionierender System-WebView. Die Smartphone-Ausgaben benötigen Android 15 oder neuer. Fire-TV-Geräte mit Vega OS können diese Android-APKs nicht installieren.

### Warum lässt sich die Firefox-Ausgabe auf meinem Fire TV nicht installieren?

Prüfe deine Fire-OS-Version unter **Einstellungen → Mein Fire TV → Info**. Fire OS 6 basiert auf Android 7.1 und erfüllt die Mindestanforderung der Firefox-TV-Ausgaben (Android 8) nicht. Verwende unter Fire OS 6 die WebView-Ausgabe. Beide Firefox-TV-Ausgaben benötigen Fire OS 7 oder neuer; der Wechsel zwischen `armeabi-v7a` und `arm64-v8a` umgeht diese Anforderung nicht. Auch die passende Architektur und ausreichend freier interner Speicher sind für die Installation erforderlich.

### Welche APK brauche ich?

Wähle zuerst TV oder Smartphone und dann die vom Betriebssystem unterstützte Architektur: `armeabi-v7a` oder `arm64-v8a`. Die WebView-TV-Ausgabe verwendet eine APK für beide ARM-Architekturen. Die [Downloadübersicht](https://defcell.github.io/AniWorld-app/#downloads) und die [Installationsanleitung](https://github.com/Defcell/AniWorld-app/blob/main/assets/help/installation.md) helfen bei der Auswahl.

### Wie installiere ich die App auf Fire TV mit Downloader?

Öffne die [Downloadseite](https://defcell.github.io/AniWorld-app/#downloads) in der Downloader-App oder gib dort den direkten Link zur gewünschten TV-APK ein. Lade die APK herunter, erlaube bei Bedarf die Installation aus dieser Quelle und bestätige die Installation.

### Was unterscheidet Firefox und WebView?

Die Firefox-/GeckoView-Ausgaben enthalten ihre eigene Browser-Engine und einen umfassenderen Werbefilter. Deshalb sind ihre APKs größer. Die WebView-Ausgabe ist deutlich kleiner und verwendet den vorhandenen Systembrowser mit einem einfacheren EasyList-Werbefilter.

## Bedienung & Updates

### Wie erhalte ich neue App-Versionen?

Ab Version 1.0.2 prüft die App beim Öffnen die veröffentlichten GitHub-Releases, höchstens einmal innerhalb von zwölf Stunden. Bei einem passenden neueren Update wählst du **Später** oder **Installieren**; Android verlangt anschließend deine Bestätigung. Am TV kannst du über die Menütaste → **Nach Updates suchen** sofort prüfen. Ältere Ausgaben ohne Update-Prüfung aktualisierst du einmal manuell aus den [Releases](https://github.com/Defcell/AniWorld-app/releases/latest).

### Wie nutze ich Bild-in-Bild auf dem Smartphone?

Starte ein Video im Vollbild und tippe auf das dezente Bild-in-Bild-Symbol. Bei laufendem Vollbildvideo kannst du auch die Home-Taste verwenden. Das Gerät muss Bild-in-Bild erlauben; die Unterstützung hängt außerdem vom jeweiligen Videoplayer ab.

### Wo finde ich Sleep-Timer und Cache-Verwaltung am TV?

Drücke die Menütaste der Fernbedienung und wähle **Player**. Dort findest du die Wiedergabesteuerung, den Sleep-Timer und **Cache und Speicher**. Der Cache-Befehl erhält Anmeldungen, gespeicherten Wiedergabefortschritt und Update-Downloads. Das Löschen sämtlicher App-Daten über Android setzt dagegen die lokalen App-Daten zurück.

### Was kann ich bei schwarzem Bild oder Wiedergabeproblemen tun?

Prüfe die Internetverbindung und starte die App neu. Wähle bei Wiedergabeproblemen einen anderen angebotenen Videohoster. Auf dem TV kannst du zusätzlich den Browser-Cache über **Player → Cache und Speicher** leeren. Verfügbarkeit und Wiedergabe hängen auch von der Website, dem Videohoster und dem Gerät ab.

## Sicherheit & Datenschutz

### Ist dies eine offizielle App des AniWorld-Betreibers?

Nein. Dies ist ein unabhängiges, inoffizielles Projekt ohne Verbindung zum Betreiber der AniWorld-Website.

### Wo sollte ich die APKs herunterladen, und warum fragt Android nach einer Freigabe?

Nutze die [Projekt-Website](https://defcell.github.io/AniWorld-app/) und die dort verlinkten [GitHub-Releases](https://github.com/Defcell/AniWorld-app/releases/latest). Android verlangt eine Installationsfreigabe, weil die APK außerhalb eines App-Stores installiert wird. Diese Freigabe ist keine Sicherheitsbewertung der Datei.

### Welche Berechtigungen benötigt die App?

Die App benötigt Internetzugriff und für Updates eine Freigabe zur Installation von Apps. Die Firefox-Ausgaben verwenden zusätzlich Netzwerkstatus, Wachhaltung für die Wiedergabe und Audioeinstellungen. Die veröffentlichten APKs fordern keinen Zugriff auf Kamera, Mikrofon, Standort oder Kontakte an.

### Was passiert mit meinen Daten?

Die App lädt Inhalte von AniWorld und externen Videohostern und fragt für Updates GitHub ab. Diese Anbieter können übliche Verbindungsdaten wie deine IP-Adresse erhalten; es gelten deren Datenschutzregeln. Anmeldesitzungen und gespeicherter Wiedergabefortschritt liegen im App-Browser auf deinem Gerät. Website-Daten können für die jeweilige Website zugänglich sein.

### Wie werden Updates und Downloads überprüft?

Der In-App-Updater prüft vor der Installation unter anderem Dateigröße, SHA-256-Prüfsumme, App-Ausgabe und Signatur. Bei manuellen Downloads kannst du die SHA-256-Prüfsumme deiner APK mit `SHA256SUMS.txt` aus demselben Release vergleichen. Eine übereinstimmende Prüfsumme bestätigt die Übereinstimmung mit der veröffentlichten Datei; sie ist kein Virenscan.

### Schützt der Werbefilter auch vor Schadsoftware?

Werbefilter reduzieren Werbung und blockieren bestimmte Werbeaufrufe. Sie untersuchen heruntergeladene Dateien nicht auf Schadsoftware. In den Firefox-TV-Ausgaben bleibt der Werbefilter dauerhaft aktiv; die WebView-Ausgabe bietet einen einfacheren Filter.

## Hilfe

### Wo melde ich einen Fehler oder finde Neuigkeiten?

Melde Fehler über ein [GitHub-Issue](https://github.com/Defcell/AniWorld-app/issues/new/choose). Nenne Gerät, Systemversion, App-Ausgabe und eine kurze Fehlerbeschreibung. Neuigkeiten findest du im [Telegram-Kanal](https://t.me/aniworld_app).

[Projektübersicht](../../README.md) · [Installation](installation.md)
