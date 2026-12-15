# AniWorld – Android-Quellcode

Vollständiger Quellcode und Build-Dateien für die fünf App-Ausgaben.

Voraussetzungen: JDK 21, Android SDK Platform 37.2 und Build-Tools 37.0.0. Setze `JAVA_HOME` und `ANDROID_HOME` passend zu deinem Computer.

Aus diesem Ordner bauen:

```sh
./gradlew -PcompactApps=true :app:assembleMobile64Compact
./gradlew -PcompactApps=true :app:assembleMobile32Compact
./gradlew -PcompactApps=true :app:assembleFiretv32Compact
./gradlew -PcompactApps=true :app:assembleFiretv64Compact
./gradlew -PcompactApps=true :app:assembleWebviewCompact
```

Unter Windows `gradlew.bat` verwenden. Die APKs liegen in `app/build/outputs/apk/VARIANTE/compact/`.

Für Updates über bestehende Installationen ist derselbe Signaturschlüssel erforderlich. Signaturschlüssel werden nicht im Repository gespeichert. Ein anderer Debug-Schlüssel erzeugt inkompatible Update-Signaturen.

Update-JSON und Prüfsummen aus den fertigen APKs erzeugen:

```sh
python tools/create_update_manifest.py /pfad/zu/apks --tag v1.0.4 --aapt /pfad/zum/sdk/build-tools/37.0.0/aapt
```

Alle fünf APKs müssen denselben internen Versionscode haben. Die sichtbare Version ist derzeit 1.0.4, der interne Versionscode ist 12.
