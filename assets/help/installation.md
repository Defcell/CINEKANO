# Installation


Lade die passende APK aus den GitHub Releases oder dem bereitgestellten Downloadordner herunter.

## Mindestversionen

| Ausgabe | Voraussetzung |
| --- | --- |
| TV · Firefox, beide ARM-Ausgaben | Fire OS 7+ oder Android TV 8+ |
| TV · WebView | Fire OS 6+ oder Android TV 6+ mit funktionierender System-WebView |
| Android-Smartphone | Android 15+ und passende ARM-Architektur |

Deine Fire-OS-Version findest du unter **Einstellungen → Mein Fire TV → Info**. Unter Fire OS 6 ist nur die WebView-Ausgabe unterstützt. Eine andere ARM-Ausgabe der Firefox-Version senkt die Mindestanforderung nicht.

## APK installieren

- Auf dem Smartphone öffnest du die APK und erlaubst dem verwendeten Browser oder Dateimanager bei Bedarf **Unbekannte Apps installieren**.
- Auf Fire TV und Android TV kannst du über ADB installieren. Verbinde Computer und Fernseher mit demselben Netzwerk, aktiviere auf dem Fernseher ADB-Debugging und bestätige die Verbindungsanfrage.

```sh
adb connect GERAETE_IP:5555
adb install -r AniWorld-FireTV-armeabi-v7a.apk
```

Für die anderen Ausgaben verwende den jeweiligen Dateinamen. `adb shell getprop ro.product.cpu.abilist` zeigt die unterstützten ABIs. Wähle die APK mit `armeabi-v7a` oder `arm64-v8a` passend zur Ausgabe des Geräts. Die WebView-Ausgabe ist universell für unterstützte Geräte. Vega-OS-Geräte können Android-APKs nicht installieren.

`Requested internal only, but not enough space` bedeutet, dass interner Speicher für die Installation fehlt. Neben der APK benötigen temporäre Installationsdateien und entpackte Browserbibliotheken Platz. Unter **Einstellungen → Anwendungen → Installierte Apps verwalten** kannst du nicht benötigte Apps entfernen oder deren Cache leeren.

[Amazon-Anleitung zur ADB-Verbindung](https://developer.amazon.com/docs/fire-tv/connecting-adb-to-device)


## App aktualisieren

Ab Version 1.0.2 erscheint ein Hinweis, wenn auf GitHub eine neuere passende Ausgabe verfügbar ist. Wähle **Später** oder **Installieren**. Für die Installation musst du AniWorld gegebenenfalls in den Geräte-Einstellungen die Installation von Apps erlauben und den Android-Installer bestätigen.

Die bisherige Version 1.0.1 hat noch keine Update-Prüfung. Installiere die erste Version mit dieser Funktion einmal manuell über die bestehende App. App-Ausgabe und Signaturschlüssel müssen übereinstimmen, damit Android das Paket als Update akzeptiert.
