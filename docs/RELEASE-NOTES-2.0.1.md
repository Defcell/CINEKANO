# CINEKANO 2.0.1 · Build 22

## Deutsch

Die neuen Oberflächenänderungen aus dem AI-Studio-Export sind in das bestehende Kotlin-Projekt unter `android/` integriert.

- Highlight-Bilder und Titel auf den Startseiten von Anime, Filmen und Serien werden weich überblendet. Auf dem Smartphone steuert eine unsichtbare Wischfläche den Übergang, während Bilder und Beschriftungen an ihrer Position bleiben. Der automatische Wechsel erfolgt nach zehn Sekunden. Auf TV wird auch beim Wechsel über „Nächster Titel“ überblendet.
- Die Suche zeigt beim Stöbern, bei Genre-Filtern und bei der Titelsuche ein dreispaltiges Raster. Nachladen und der vollständige Filmindex mit lokalem Cache bleiben erhalten.
- Der Schalter für automatische Downloads entfällt. Verfügbare, zur installierten Ausgabe passende Updates werden automatisch heruntergeladen, geprüft und an den Systeminstaller übergeben. Android bzw. Fire OS verlangt weiterhin eine Installationsfreigabe. Die automatische Prüfung erfolgt beim Start beziehungsweise bei Rückkehr in die App, höchstens alle zwölf Stunden; manuelles Prüfen ist jederzeit möglich.
- Im Player steht der Serien- oder Filmtitel kompakt und fett über dem Video beziehungsweise in der oberen Bedienleiste. Episodentitel stehen bei Anime und Serien kleiner darunter; bei Filmen wird kein zusätzlicher Episodentitel angezeigt.

Die Paketkennungen `app.cinekano` und `app.cinekano.tv`, die vorhandene V2-Signierung und die lokalen Speicherformate bleiben unverändert. Damit kann Build 22 die signierte Version 2.0.0 (Build 21) ersetzen, ohne App-Daten zu löschen. Die Smartphone-Ausgabe erfordert Android 14 (API 34); die TV-Ausgabe weiterhin mindestens API 25. Beide enthalten ARM32 und ARM64.

Die API-25-Installationsfreigabe, die feste Zuordnung des Update-Pakets zum Build-Flavor, die TV-Erkennung und der SerienStream-Fallback bei Zeitüberschreitungen wurden gegenüber dem Export beibehalten. Das AniWorld-Archiv und die vorhandenen Assets bleiben erhalten. Es wurden keine Testquellen aus dem Export in das Repository übernommen.

Signierte Release-Builds und Paket-/Signaturprüfungen ersetzen keinen Gerätetest. Die visuellen Übergänge und die tatsächliche Installation auf einem Smartphone beziehungsweise Fire TV müssen zusätzlich auf Geräten geprüft werden.

## English

The AI Studio UI changes have been integrated into the existing Kotlin project under `android/`.

- Anime, movie and series home highlights crossfade in place instead of sliding artwork sideways. Phone swipes control the blend; automatic transitions run every ten seconds. TV highlights also crossfade when using “Next title”.
- Browsing, genre filters and title search use a three-column grid. Pagination and the full cached movie index remain available.
- The automatic-download setting has been removed. Compatible updates download automatically, are verified, and open the system installer. Android / Fire OS still requires installation approval. Automatic checks run on startup or return to the app, at most once every twelve hours; manual checks remain available.
- The player uses a compact bold series/movie heading, with smaller episode subtitles for anime and series.

Package IDs, the existing V2 signing key and local storage formats remain unchanged. Build 22 can update the signed 2.0.0 / build 21 installation. Phone: Android 14 / API 34 minimum. TV: API 25 minimum. Both APKs support ARM32 and ARM64.

Release compilation and package/signature verification do not constitute physical-device or visual playback testing.
