![SchleimOS · Dein Kino auf dem Fire TV](docs/images/schleimos.svg)

# SchleimOS

[Auf dem Stick installieren](#auf-dem-stick-installieren) · [Bedienung](#bedienung) · [Lokal entwickeln](#lokal-entwickeln) · [Datenschutz](#datenschutz)

SchleimOS bringt Filme und Serien aus deinen Streamingdiensten auf eine gemeinsame Startseite. Such nach einem Titel, sieh nach, wo er läuft, und öffne ihn direkt in der passenden App. Deine Merkliste und Bewertungen bleiben auf dem Stick.

[![Die Startseite mit Filmvorschau, Direktzugriff auf die Merkliste und der ersten Reihe von Entdecken](Startseite.png)](Startseite.png)

## Bedienung

| Taste | Was passiert |
| --- | --- |
| ↑ auf der Startseite | Suche, Merkliste, Apps, Cast und Einstellungen öffnen |
| ↓ auf der Startseite | In Filmen, Serien, Neuheiten und Empfehlungen stöbern |
| OK | Details, Anbieter und ähnliche Titel ansehen |
| OK halten | Einen Titel merken, als gesehen markieren oder den Trailer öffnen |
| ▶ | Bei einem eindeutigen Angebot direkt zur Streaming-App wechseln |
| Zurück | Einen Schritt zurückgehen und auf der Startseite in SchleimOS bleiben |

Wähle unter **Einstellungen → SchleimOS → Meine Dienste** deine Anbieter. Ohne Auswahl zeigt SchleimOS alle an. Bei Diensten ohne passenden Direktlink öffnet sich die App, in der du den Titel suchen kannst. Die Anmeldung und Wiedergabe übernimmt der jeweilige Anbieter.

| Filmdetails | Einstellungen |
| --- | --- |
| [![Filmdetails mit Anbietern und Bewertung](FilmDetails.png)](FilmDetails.png) | [![Einstellungen in SchleimOS](Einstellungen.png)](Einstellungen.png) |

[Handy als Fernbedienung](Anleitung.md#handy-als-fernbedienung) · [Bluetooth und Controller](Anleitung.md#bluetooth-und-eingabe) · [Bildschirm spiegeln](Anleitung.md#bildschirm-spiegeln) · [Weltraumszenen](Weltraum/Alle.mp4)

## Darstellung und Start mit 4.11.0

Apps und Filme haben denselben durchgehenden weißen Auswahlrahmen. Die Einstellungen behalten die dezenten Glasecken. Bei Einzelbewegungen wächst die ausgewählte Karte kurz an. Schnelle Wiederholungen überspringen die Vergrößerung. Bei einem direkten Richtungswechsel setzt die Filmreihe die Bewegung an ihrer aktuellen Position fort.

Die Startseite kann die letzten fünf Titel für die ausgewählten Dienste aus dem lokalen Cache anzeigen. Diese Vorschau läuft nach 72 Stunden ab. Die App prüft die verfügbaren Startziele beim Start über Fire OS und verwendet gespeicherte Beschriftungen, solange App-Version, Startaktivität und Sprache übereinstimmen. **Datenschutz → Cache leeren** löscht die gespeicherten Listen und Bilder.

Android zeichnet die fünf Startposter und die Hintergrundwechsel der Mediathek. Bei freier Kapazität lädt der Launcher nach einer kurzen Pause das nächste Hintergrundbild in Blätterrichtung vor. Er teilt die Startposter mit der Filmansicht, nutzt bis zu zwei wiederverwendbare Bildpuffer und hält höchstens 24 kleine Farbvorlagen für die Glasbeschriftung vor. Das Budget für fertige Karten hängt vom verfügbaren Java-Heap ab und sinkt bei hoher Last auf höchstens 4 MiB.

## Navigation und Glasflächen mit 4.5.3

Die App-Übersicht zeigt im Glascontainer nur die App-Kacheln. Die Auswahl erscheint mit dem Raster. Bei Filmen und Serien umgibt eine durchgehende Kontur das ausgewählte Poster. Die Tastenhinweise bleiben dort sichtbar.

Android zeichnet die Kacheln für Apps, Mediathek, Suchergebnisse und ähnliche Titel. Die WebView übermittelt bei Zeilenwechseln nur neue oder geänderte Kartendaten. Zwei Hintergrundthreads laden zuerst die sichtbaren Bilder. Bei Richtungswechseln bleiben die vorherigen Karten kurz in voller Größe verfügbar. Nach 180 ms ohne Zeilenwechsel kann ein Thread kleinere Vorschauen in Blätterrichtung vorbereiten.

Balanced und Ultra zeigen die milchweißen Glasflächen mit Hintergrundunschärfe. Die Beschriftung der Filmkarten wird einmal aus dem jeweiligen Poster berechnet. Beim seitlichen Blättern aktualisiert Android nur die vergrößerte Karte und den Fokusrahmen. Performance und Eco verwenden transparentes Weiß ohne laufende Unschärfeberechnung. Der hohe Kontrast behält seine dunklen Flächen.

In der Mediathek zeichnet Android die aktive und die darunter sichtbare Filmreihe gemeinsam. Bereits vorbereitete Karten bewegen sich mit der Reihe. Bei verfügbaren Bildern gleitet das Raster im Profil Balanced auch dann kurz weiter, wenn aufwendigere Effekte pausieren. Die Einstellung „Animationen“ hat Vorrang. Performance und Eco verzichten auf das Gleiten und auf spekulative Downloads.

Während du blätterst, folgt der Fokus direkt der Fernbedienung. Die Hintergrundvorschau wartet kurz auf die letzte Auswahl. Balanced übernimmt Änderungen der Grafikstufe nach einer Eingabepause von 350 ms. Temperaturwarnungen können die Grafik sofort reduzieren.

## Leistungsprofile mit 4.5

Unter **Einstellungen → Töne und Bildschirm → Leistungsprofil** stehen vier Profile zur Wahl.

| Profil | Verhalten |
|---|---|
| Balanced (Standard) | Reduziert bei langsamen Frames zuerst Vorladen und Vorschauen. Bei anhaltender Last oder knappem Speicher pausieren auch Animationen. Die Glasflächen bleiben erhalten. |
| Ultra | Verwendet die gewählten Effekte unabhängig von den Framezeiten. |
| Performance | Schaltet Unschärfe, automatische Vorschauen, Vorladen und bewegte Übergänge ab. |
| Eco | Nutzt zusätzlich kleinere Bilder und einen ruhigen Hintergrund. |

Deine Einstellungen für Animationen, Vorschauen und Datensparen bleiben erhalten. Ab Android 10 können Temperaturwarnungen des Systems die Effekte in allen Profilen begrenzen. SchleimOS bewertet die gemeldeten Framezeiten lokal im Vordergrund und speichert nur die Profilwahl.

## Lokale Suche mit 4.4

SchleimOS durchsucht auch die zuletzt geladenen Kategorien der aktuellen Anbieterauswahl. Du kannst Titel und Genre kombinieren, etwa „Tulsa Drama“. Die Merkliste und bereits geladene Titel liefern die ersten Vorschläge. Der lokale Index ergänzt sie auf bis zu fünf Treffer. Danach folgt die Online-Antwort von JustWatch.

Der SQLite-Index liegt im App-Cache und übersteht gewöhnliche Neustarts. Er berücksichtigt Katalogdaten der letzten 72 Stunden und speichert keine Suchbegriffe. Über **Datenschutz → Cache leeren** entfernst du auch diesen Index. Fire OS kann ihn bei Speichermangel verwerfen. Die Wiedergabe in Streaming-Apps kann weiterhin eine Internetverbindung erfordern.

## Filmreihen mit 4.3

Wenn du durch die Mediathek blätterst, zeichnet Android die ausgewählte Reihe mit bis zu fünf Postern. Während die Bilder laden, bleibt die bisherige WebView-Reihe sichtbar. Fehlt ein Poster, übernimmt die WebView weiterhin die ganze Reihe. Die Filmvorschau und der Auswahlrahmen bleiben unabhängig davon.

Im [Vergleich auf dem Fire TV Stick](Messung.md) brauchte Android Views im Median 40,7 ms bis zum fertigen Bild. Bei der WebView waren es 57,9 ms. Einzelne Bilder brauchen weiterhin deutlich länger.

## Navigation mit 4.2

In der App-Übersicht und den Filmreihen der Mediathek berechnet Android die nächste Auswahl und zeichnet den Rahmen. Hältst du eine Richtung gedrückt, erhöht sich das Tempo nach 0,7 und 1,4 Sekunden, sofern die Fernbedienung entsprechend schnell Tastensignale sendet. Einzelne Tastendrücke bleiben ungefiltert. Bei ausgeschalteten Animationen bleibt der Rahmen ruhig.

Die WebView zeichnet weiterhin Menüs und Dialoge. Bei schnellen Bewegungen kann die Bildausgabe hinter der Auswahl zurückbleiben.

## Start und Rückkehr mit 4.1

Du kannst die Startanimation mit der ersten Taste überspringen. Über ↑ und **Apps** kommst du auch bei einem langsamen oder ausgefallenen Filmkatalog zu deinen Apps. Einstellungen, Handykopplung und QR-Code lädt SchleimOS beim ersten Öffnen aus der installierten App.

Wenn Fire OS die laufende App aus dem Speicher entfernt und die Sitzung später wiederherstellt, merkt sich SchleimOS die ausgewählte App oder die Kategorie und den Titel in der Mediathek. Die Home-Taste führt weiterhin zur Startseite. Suchtexte, PINs und Dialoge werden nicht wiederhergestellt.

## Schneller stöbern mit 4.0.1

Auf der Startseite lädt SchleimOS die zweite Posterreihe im Hintergrund. Beim Scrollen haben die sichtbaren Titel Vorrang. Bleibst du stehen, bereitet die Mediathek bis zu zwei Reihen in deiner letzten Bewegungsrichtung vor. Im Datensparmodus entfällt das Vorladen.

Beim Durchblättern wechselt die Auswahl sofort. Der Hintergrund bleibt stehen, bis das neue Bild bereit ist. Dann blendet die nächste Szene über die vorherige. Fehlt ein Szenenbild, springt das Poster ein.

Die Suche zeigt zuerst passende Titel aus der Merkliste und den bereits geladenen Kategorien. Die Online-Ergebnisse folgen, sobald JustWatch antwortet. Wie schnell der Stick beim Scrollen neue Bilder zeichnet, zeigen die [Messungen am Gerät](Messung.md).

## Auf dem Stick installieren

Getestet mit dem **Fire TV Stick der 3. Generation** unter Fire OS 7.7.1.8. SchleimOS ist eine Launcher-App. Fire OS bleibt für Systemfunktionen, Updates und geschützte Dialoge zuständig. Die optionale [automatische Rückkehr mit der Home-Taste](Anleitung.md#home-taste-und-einstellungen) benötigt eine eigene Freigabe.

1. [APK lokal bauen](#lokal-entwickeln). Der private Signaturschlüssel und die Android-Werkzeuge sind nicht im Repository enthalten.
2. Stick und PC mit demselben vertrauenswürdigen Netzwerk verbinden. Auf dem Stick [ADB-Debugging einschalten](https://developer.amazon.com/docs/fire-tv/connecting-adb-to-device) und die IP-Adresse unter **Mein Fire TV → Info → Netzwerk** ablesen.
3. Im Projektordner in PowerShell ausführen und die Anfrage des eigenen PCs am Fernseher bestätigen.

```powershell
$adresse = Read-Host "IP-Adresse des Fire TV"
./Installieren.ps1 -Adresse $adresse
```

Die Installation ändert keine Amazon-Dienste oder DNS-Einstellungen. Die in [Netzwerk.md](Netzwerk.md) dokumentierten Änderungen betreffen den separaten Testaufbau.

## Lokal entwickeln

Für die Vorschau unter Windows brauchst du Node.js, npm und Edge. Öffne [assets/index.html](assets/index.html) lokal und navigiere mit den Pfeiltasten, Enter, M und Escape. Die automatisierten Tests simulieren den Katalog und die Gerätefunktionen.

```powershell
npm ci
npm test
node flows.cjs
node tests-v3.cjs
node tests/settings.cjs
node tests/performance.cjs
node tests/startup.cjs
node tests/grid-focus.cjs
node tests/catalog.cjs
node tests/quality.cjs
```

Für den Android-Build erwartet [build.ps1](build.ps1) diese lokalen Werkzeuge. Lege die entpackten Verzeichnisse unter `.tools/` ab.

| Verzeichnis | Inhalt |
| --- | --- |
| `jdk17/` | JDK 17 mit `bin/java.exe` |
| `android-14/` | Android Build Tools 34 mit `aapt.exe`, D8, zipalign und apksigner |
| `android-34/` | Android-Plattform 34 mit `android.jar` |
| `platform-tools/` | ADB für die Installation |
| `android-ndk-r27c/` | Android NDK r27c für Windows mit Clang und JNI-Headern. Alternativ `ANDROID_NDK_HOME` setzen. |

Installiere Rust mit rustup und führe dann diese Schritte aus.

```powershell
rustup target add wasm32-unknown-unknown armv7-linux-androideabi aarch64-linux-android
./build.ps1
./tests/java.ps1
rustc --test rust/catalog.rs -o out/catalog-test.exe
./out/catalog-test.exe
node rust/ranking.test.cjs
node tests/packaged.cjs
```

Der erste Build erzeugt einen eigenen Schlüssel und eine signierte `SchleimOS.apk`. Sichere `.tools/local.jks` und `.tools/local.pass` privat. Für Updates einer installierten App brauchst du denselben Schlüssel.

## Projektstruktur

- [assets/](assets/) enthält die TV-Oberfläche, die Handysteuerung und die lokalen Medien.
- [src/](src/) verbindet die Oberfläche mit Fire OS, dem Katalog, den Streaming-Apps und dem Cache.
- [rust/](rust/) enthält die gemeinsame Titelsuche für Android und WebAssembly, die JNI-Anbindung und das Ranking für Empfehlungen.
- [tests/](tests/) prüft unter anderem die Navigation, den gepackten Build und die Sicherungslogik.

## Datenschutz

SchleimOS zeigt keine eigenen Werbeflächen. Der deutsche Katalog und die Online-Suche verwenden JustWatch. Suchtexte werden dabei an JustWatch übermittelt. Trailer können weitere Dienste wie YouTube aufrufen. Bewertungen, Merkliste und der Gesehen-Status werden lokal gespeichert. Die optionale Handysteuerung nutzt unverschlüsseltes HTTP und gehört ausschließlich ins private Heimnetz.

[Anleitung](Anleitung.md) · [Datenverbindungen](Anleitung.md#datenverbindungen) · [Sicherung](Anleitung.md#datenschutz--backup) · [Messungen am Stick](Messung.md)
