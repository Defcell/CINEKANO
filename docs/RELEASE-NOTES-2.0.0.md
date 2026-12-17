# CINEKANO 2.0.0

CINEKANO führt die Smartphone- und TV-Ausgaben in einer nativen Android-App zusammen.

| Ausgabe | Build | Mindestversion | APK |
| --- | --- | --- | --- |
| Android-Smartphone | 15 | Android 14 (API 34) | `CINEKANO-Android.apk` |
| Fire TV und Android TV | 16 | Fire OS 6 bzw. Android 7.1 (API 25) | `CINEKANO-TV.apk` |

Beide Ausgaben sind mit dem bestehenden CINEKANO-Schlüssel signiert und unterstützen ARM32 und ARM64. Die TV-Version verwendet JellyCines Seitenleiste und eine Player-Steuerung für die Fernbedienung. Start unter API 25 und Navigation mit Richtungstasten und OK wurden automatisiert geprüft. Ein Test auf einem echten Fire TV mit Fire OS 6 steht aus.

- Getrennte Kataloge und Genre-Filter, einschließlich Filmindex mit lokalem Cache.
- Öffentliche Sammlungen der Kataloganbieter, lokale Favoriten und eigene Serien-Sammlungen.
- Staffelansicht und Episodenliste, Wiedergabefortschritt und Folgenwechsel über Staffelgrenzen.
- Der öffentliche Build verwendet Katalogbilder. Weitere Metadaten lassen sich beim Bauen über einen eigenen HTTPS-Dienst anbinden.
- Der Update-Check verwendet das veröffentlichte CINEKANO-Manifest.

Weitere Ausgaben stehen im [Versionsverlauf](https://github.com/Defcell/CINEKANO/releases) bereit.
