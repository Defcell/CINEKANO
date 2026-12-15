# CINEKANO 2.0.0

CINEKANO führt das AniWorld-Vorgängerprojekt als native Android-App für Anime, Filme und Serien weiter.

| Ausgabe | Build | Mindestversion | APK |
| --- | --- | --- | --- |
| Android-Smartphone | 15 | Android 14 (API 34) | `CINEKANO-Android.apk` |
| Fire TV und Android TV | 16 | Fire OS 6 bzw. Android 7.1 (API 25) | `CINEKANO-TV.apk` |

Beide Ausgaben sind mit dem bestehenden CINEKANO-Schlüssel signiert und unterstützen ARM32 und ARM64. Die TV-Version verwendet JellyCines Seitenleiste und eine Player-Steuerung für die Fernbedienung. Start unter API 25 und Navigation mit Richtungstasten und OK wurden automatisiert geprüft. Ein Test auf einem echten Fire TV mit Fire OS 6 steht aus.

- Getrennte Kataloge und Genre-Filter, einschließlich Filmindex mit lokalem Cache.
- Öffentliche Sammlungen von AniWorld und SerienStream, lokale Favoriten und eigene Serien-Sammlungen.
- Staffelansicht und Episodenliste, Wiedergabefortschritt und Folgenwechsel über Staffelgrenzen.
- Der öffentliche Build verwendet Katalogbilder. Weitere Metadaten lassen sich beim Bauen über einen eigenen HTTPS-Dienst anbinden.
- Der Update-Check verwendet das CINEKANO-Manifest in `Defcell/AniWorld-app`.

Die frühere AniWorld-App bleibt eine separate Installation. Ihre APKs stehen im [AniWorld-Archiv](https://github.com/Defcell/AniWorld-app/releases/tag/v1.0.4) bereit.
