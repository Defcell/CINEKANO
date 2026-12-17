# Bildzuordnung

Optionaler Dienst für passende Hintergrundbilder und Titellogos. Titel, alternative Namen, Medientyp und Erscheinungsjahr werden verglichen. Der Dienst gleicht eindeutige Treffer mit einer zweiten Datenquelle ab. Bei fehlenden oder mehrdeutigen Treffern bleibt das ursprüngliche Bild erhalten.

Python 3.11 oder neuer; keine zusätzlichen Pakete. Die privaten Umgebungsvariablen `CINEKANO_TMDB_KEY` und `CINEKANO_WATCHMODE_KEY` setzen, anschließend `python server.py` starten. `.env.example` ist nur eine Vorlage und wird nicht automatisch geladen. Schlüssel niemals einchecken. Der Dienst bindet ausschließlich an `127.0.0.1:8090`. Für externe Nutzung wird ein eigener HTTPS-Endpunkt mit vorgeschaltetem Reverse Proxy benötigt. Es wurde kein Hosting veröffentlicht.

Die Android-App wird mit `-PcinekanoMetadataEndpoint=https://DEIN-HOST/v1/artwork` gebaut. Der Dienst hält seine Zugangsdaten auf dem Server. Separat in die App eingebundene Schlüssel lassen sich aus einer APK auslesen. Nutzerkonten, Cookies, Passwörter und Streamadressen werden nicht an diesen Dienst gesendet. An die Metadatenbanken gehen Titel und technische Suchparameter. API-Nutzungsbedingungen, Kontingente und erforderliche Bildnachweise gelten weiterhin.

Der Cache ist auf 512 Einträge, 24 Stunden und vier parallele Abrufe begrenzt. Fehler liefern keine Fremdbilder; Anfragen und Schlüssel werden nicht protokolliert. Der Dienst dient ausschließlich der Bildzuordnung und führt keine Streams aus.
