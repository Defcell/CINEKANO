# CINEKANO 2.0.0 veröffentlichen

## Repository und Website

Das Android-Projekt einschließlich Gradle-Konfiguration liegt unter [android/](../android/). Das AniWorld-Vorgängerprojekt ist unter [archive/aniworld](../archive/aniworld/) dokumentiert. Vollständige historische Builds sind über die bestehenden Release-Tags zugänglich.

Die neue [CINEKANO GitHub Page](https://defcell.github.io/CINEKANO/) liegt unter [website/CINEKANO](../website/CINEKANO/) und wird im Pages-Repository unter `/CINEKANO/` veröffentlicht. Die bisherige AniWorld-Seite bleibt unter `/AniWorld-app/` verfügbar.

## Signierte Pakete erstellen

Die lokale Konfiguration `~/.config/cinekano/signing.properties` enthält `storeFile`, `storePassword`, `keyAlias` und `keyPassword`. Für Updates den bisherigen CINEKANO-Signierschlüssel verwenden.

```sh
cd android
./gradlew :app:assembleSmartphoneRelease :app:assembleTvRelease \
  -PcinekanoPublicBuild=true -PcinekanoUpdateRepository=Defcell/AniWorld-app
cd ..
python3 scripts/prepare-update.py --repository Defcell/AniWorld-app --tag v2.0.0 --include-tv
```

Mit `cinekanoPublicBuild=true` bleiben die privaten Metadaten-Schlüssel aus den APKs heraus. Titelbilder aus den Katalogen bleiben verfügbar. Zusätzliche Metadaten können über einen eigenen HTTPS-Dienst angebunden werden. Der Update-Check verwendet ausschließlich Release-Dateien mit dem CINEKANO-Manifest.

Lege den GitHub-Release `v2.0.0` auf dem CINEKANO-Quellstand an und füge `CINEKANO-Android.apk`, `CINEKANO-TV.apk`, `cinekano-update.json`, `SHA256SUMS.txt` und `CINEKANO-Quellcode-2.0.0.zip` hinzu. Die Asset-Namen stehen in der Website, der README und dem Update-Manifest. Die Website kann danach mit funktionierenden Downloadlinks veröffentlicht werden.
