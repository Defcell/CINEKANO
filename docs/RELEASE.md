# CINEKANO 2.0.0 veröffentlichen

## App und Website übernehmen

`Defcell/AniWorld-app` bleibt die Adresse des App-Repositories. Der CINEKANO-Quellstand verwendet die Gradle-Struktur an der Wurzel. Übertrage ihn als neuen Commit in diesem Repository, damit die Historie der AniWorld-App erhalten bleibt. Die früheren Releases `v1.0.2`, `v1.0.3` und `v1.0.4` bleiben im Archiv verfügbar. Das frühere Verzeichnis `sources/` wird im neuen Projektbaum durch `app/`, `core/` und den Gradle-Wrapper an der Wurzel ersetzt. Entferne die früheren `assets/help/` und `assets/images/` erst, wenn bestehende Links geprüft sind.

Die Website läuft im GitHub-Pages-Repository `Defcell/defcell.github.io`. Das Website-Paket liegt relativ zur Wurzel dieses Repositories vor. Es ersetzt die Hauptseite und führt die bestehenden Pfade `/AniWorld-app/` und `/AniWorld-app/en/` weiter. Die Downloadlinks zu CINEKANO verwenden den festen Release-Tag `v2.0.0`.

## Signierte Pakete erstellen

Die lokale Konfiguration `~/.config/cinekano/signing.properties` enthält `storeFile`, `storePassword`, `keyAlias` und `keyPassword`. Für Updates den bisherigen CINEKANO-Signierschlüssel verwenden.

```sh
./gradlew :app:assembleSmartphoneRelease :app:assembleTvRelease \
  -PcinekanoPublicBuild=true -PcinekanoUpdateRepository=Defcell/AniWorld-app
python3 scripts/prepare-update.py --repository Defcell/AniWorld-app --tag v2.0.0 --include-tv
```

Mit `cinekanoPublicBuild=true` bleiben die privaten Metadaten-Schlüssel aus den APKs heraus. Titelbilder aus den Katalogen bleiben verfügbar. Zusätzliche Metadaten können über einen eigenen HTTPS-Dienst angebunden werden. Der Update-Check verwendet ausschließlich Release-Dateien mit dem CINEKANO-Manifest.

Lege den GitHub-Release `v2.0.0` auf dem CINEKANO-Quellstand an und füge `CINEKANO-Android.apk`, `CINEKANO-TV.apk`, `cinekano-update.json`, `SHA256SUMS.txt` und `CINEKANO-Quellcode-2.0.0.zip` hinzu. Die Asset-Namen stehen in der Website, der README und dem Update-Manifest. Die Website kann danach mit funktionierenden Downloadlinks veröffentlicht werden.
