# Update-Datei und Prüfsummen

Führe `python3 scripts/prepare-update.py --help` im Projektverzeichnis aus, um alle Optionen anzuzeigen.

Das Skript liest die fertige Smartphone-APK. Mit `--include-tv` verarbeitet es auch die TV-APK. Verwende für `--repository` das im Build konfigurierte Repository und für `--tag` den zugehörigen Release-Tag.

Unter `artifacts/` entstehen die APK-Kopien, `cinekano-update.json` und `SHA256SUMS.txt`. Das Skript arbeitet lokal.
