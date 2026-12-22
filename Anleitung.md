# SchleimOS 6.2.0 für Fire OS 7

SchleimOS ist eine eigene Oberfläche auf deinem Fire TV Stick. Zurück bleibt innerhalb von SchleimOS. Den tanzenden Schleim beim Start überspringst du mit einer Taste.

## Home-Taste und Einstellungen

Auf dem getesteten Entwicklungsstick ist die automatische Rückkehr eingeschaltet. Fire OS öffnet mit Home zunächst den Amazon-Launcher. Sobald dessen Startfenster erscheint, holt SchleimOS die eigene Oberfläche wieder nach vorn. Amazon kann kurz sichtbar sein. **Einstellungen → Mein Fire TV → Home-Taste** pausiert die Funktion oder schaltet sie wieder ein. Über **Einstellungen → SchleimOS → Amazon-Startseite** kannst du die Amazon-Oberfläche bei Bedarf bewusst öffnen. Dieser Aufruf pausiert die Rückkehr für bis zu 30 Sekunden.

Die optionale Bedienungshilfe benötigt eine separate Systemfreigabe. Sie erhält ausschließlich Fensterwechsel des Amazon-Launchers und prüft auf dessen Startfenster. Sie liest weder Bildschirminhalte noch Tasteneingaben aus und sendet nichts. Es gibt keine periodische Abfrage anderer Apps. Die Freigabe ist an diesen Stick gebunden und nicht Teil einer Sicherung. Der Schalter erscheint nur bei verbundenem Dienst. **Aus** pausiert die Rückkehr und lässt die Freigabe bestehen.

Alle 15 Kategorien öffnen zuerst SchleimOS. Für 12 davon gibt es zusammen 20 neue Ansichten. **Fire OS ↗** markiert Funktionen, die nur das System selbst ausführen kann. Einige Geräte öffnen dort die zugehörige Kategorie. IP, DNS, Anzeige, Speicher und Eingabegeräte kommen lokal vom Stick. Die Abfragen nutzen den Netzwerkstatus und für den Adapterstatus auf Fire OS 7 die Bluetooth-Berechtigung. Sie fragen weder WLAN-Namen noch Geräteadressen von Bluetooth-Geräten ab.

[Mein Fire TV](Einstellungen-Home.png) · [Geräteinformationen](Geraeteinfo.png) · [Bildschirm](Einstellungen-Anzeige.png) · [Ton](Einstellungen-Ton.png) · [Eingabe](Einstellungen-Eingabe.png)

[Startseite](Startseite.png) · [Einstellungen](Einstellungen.png) · [Seitenmenü](Seitenmenue.png) · [Filmdetails](FilmDetails.png) · [Datenverbrauch](Datenschutz.png) · [Alle fünf Weltraumszenen in Bewegung](Weltraum/Alle.mp4)

## Fernseher und Stick einschalten

- **Neustart des Sticks** – „Bei Stick-Neustart öffnen“ unter **Einstellungen → SchleimOS** ist anfangs an. Der Stick startet SchleimOS nach der Startmeldung von Fire OS. Der echte Neustart mit dem neuen Empfänger wurde auf dem Fire TV Stick 3. Generation mit Fire OS 7.7.1.8 getestet. Die App muss nach der Installation einmal geöffnet werden. Nach einem erzwungenen Stopp kann das erneut nötig sein.
- **Fernseher einschalten** – Am Netzteil bleibt der Stick beim Ausschalten des Samsung gewöhnlich mit Strom versorgt. Lass SchleimOS auf dem Stick im Vordergrund und schalte den Fernseher auf HDMI 3 aus. Die zuletzt sichtbare App kann beim Aufwachen wieder erscheinen. Andere Apps werden beim Wechsel des Eingangs nicht verdrängt. [Amazon beschreibt, wann der Fernseher ein HDMI-Ereignis meldet](https://developer.amazon.com/docs/fire-tv/handling-hdmi-events).
- **Wenn der Samsung bei Smart Hub beginnt**, kannst du modellabhängig unter **Alle Einstellungen → Allgemein & Datenschutz → Startbildschirmoption → Mit Smart Hub starten** den automatischen Start ausschalten. Dann nutzt der TV beim nächsten Einschalten die letzte Quelle. [Samsung-Anleitung](https://www.samsung.com/de/support/tv-audio-video/smart-tv-smart-hub/)
- **HDMI-CEC** ist am getesteten Stick unter „Töne und Bildschirm“ aktiv. Samsung nennt die Funktion [Anynet+](https://www.samsung.com/au/support/tv-audio-video/what-is-anynet-plus/). Ob der Fernseher auf einen Weckbefehl reagiert, hängt auch von dessen Einstellungen ab. Die Ein-/Aus-Taste einer kompatiblen Fire-TV-Fernbedienung lässt sich über „Gerätesteuerung“ für das TV-Gerät einrichten.

## Mit der Fernbedienung

- **Startseite** – Mit ← → zwischen Details und Merkliste wechseln und mit OK bestätigen. ↑ öffnet die Leiste mit Suche, Merkliste, Apps, Cast und Einstellungen. Auch ohne Katalog erreichst du hier deine Apps.
- **Slime Merge** – Auf der Startseite ↑ drücken, von „Suche“ mit ← zum hüpfenden Slime-Logo wechseln und mit OK starten. Mit ← → zielen und mit OK fallen lassen. Zwei gleiche Schleime verschmelzen zur nächsten Stufe. Schnelle Ketten bringen Bonuspunkte. Zwei Schleime der höchsten Stufe lösen sich auf. Bleibt der Stapel zwei Sekunden über der Linie, endet die Runde. Zurück pausiert, OK setzt fort, zweimal Zurück verlässt das Spiel. Der Rekord bleibt auf dem Gerät.
- **↓ beim Titel** – In „Entdecken“ stöbern. Über die Reiter erreichst du auch Neuheiten, Filme, Serien und „Für dich“. In den Details kannst du bewerten, Trailer suchen und einen Anbieter öffnen. Manche Apps öffnen nur ihre Startseite.
- **Beim Stöbern und in Suchtreffern** öffnet OK die Filmseite. Mit ▶ öffnest du den Titel direkt, wenn genau eine passende App zur Wahl steht. Andernfalls siehst du die Anbieter. Mit ☰ merkst du den Titel oder entfernst ihn. Die Suche zeigt auch Treffer außerhalb der ausgewählten Dienste.
- **In „Entdecken“** bringt dich Zurück zunächst zu den Reitern und beim zweiten Drücken auf die Startseite. In der Suche kommst du aus der obersten Filmreihe mit ↑ wieder zur QWERTZ-Tastatur.
- **OK gedrückt halten** öffnet das Schnellmenü für den aktuellen Titel. „Als gesehen markieren“ setzt einen Haken. Der Titel bleibt sichtbar. Die Merkliste ist davon unabhängig. Auf der Detailseite bringt ↓ dich zu den Anbietern und zu ähnlichen Titeln, sofern der Katalog passende Treffer liefert.
- **Einstellungen → Apps** – OK ändert die Sichtbarkeit. ← → verschiebt eine App. Der letzte Menüpunkt öffnet die App-Verwaltung von Fire TV.
- **Einstellungen → SchleimOS → Meine Dienste** – Deine Anbieter manuell mit OK auswählen. Ohne Auswahl zeigt der Katalog alle Dienste. SchleimOS prüft keine Abos.
- **Einstellungen → SchleimOS → Cinematic Preview** – Mit ← → zwischen Szenen, Standbild und Aus wechseln. In der Detailansicht öffnet „Trailer“ den Trailer oder die Suche in einer externen App. Es startet kein Video automatisch.
- **Einstellungen → SchleimOS → Bildschirmschoner** – Mit ← → Aus, 2, 5, 10 oder 15 Minuten wählen. „Schoner starten“ zeigt die Szene sofort. Eine Taste beendet sie. Der Schoner läuft nur in SchleimOS. Klicktöne, Startklang, Maskottchen und Animationen lassen sich getrennt schalten.
- **Einstellungen → Töne und Bildschirm → Animationsstil** – **Adaptiv** (Standard) kürzt oder vereinfacht Übergänge, wenn der Stick ausgelastet ist. **Flüssig** behält alle Übergänge, **Schnell** kürzt sie, **Aus** wechselt direkt. Sind Animationen in Fire OS abgeschaltet, gilt das auch in SchleimOS.
- **Einstellungen → Töne und Bildschirm → Vorladen** – **Automatisch** (Standard) bereitet Poster nach Richtung und Tempo vor. **Sparsam** hält weniger bereit, **Erweitert** mehr. Bei knappem Speicher und im Datensparmodus lädt SchleimOS unabhängig davon weniger voraus.

## Weitermachen, wo du warst

Kehrst du aus einer anderen App zurück, steht die letzte Ansicht mit Tab, Titel und Fokus wieder da. Beendet Fire OS die App im Hintergrund, stellt SchleimOS diesen Stand bis zu 30 Minuten lang wieder her, solange der Stick nicht neu gestartet wurde. Die Home-Taste führt weiterhin zur Startseite. PINs und Dialoge werden nicht gespeichert. Der Stand liegt nur auf dem Stick und ist nicht Teil einer Sicherung.

## Bluetooth und Eingabe

Unter **Einstellungen → Fernbedienungen und Bluetooth-Geräte** entweder **Andere Bluetooth-Geräte** für Tastatur oder Maus oder **Gamecontroller** öffnen. Das Gerät in den Kopplungsmodus versetzen und auf dem Fernseher auswählen.

| Gerät | Steuerung in SchleimOS |
|---|---|
| Tastatur | Pfeile, Enter, Esc. Direkt lostippen für die Suche, danach ↓ oder Enter für den ersten Treffer. F1 öffnet die Einstellungen, F2 oder Strg+F die Suche, F3 die Mediathek, F4 die Merkliste und F5 den Bildschirmschoner. |
| Maus | Linksklick wählt aus, Mausrad bewegt die Auswahl, Rechtsklick geht zurück. |
| Controller | Stick oder Steuerkreuz zur Navigation. A bestätigt, B geht zurück, X öffnet das Schnellmenü, Y die Suche. Start für Wiedergabe, Select für das Menü. |

## Handy als Fernbedienung

1. Handy und Stick mit demselben privaten WLAN verbinden. In SchleimOS **Einstellungen → SchleimOS → Handy verbinden** öffnen.
2. QR-Code scannen oder die angezeigte Adresse im Browser eingeben. Die sechsstellige PIN gilt 120 Sekunden für höchstens fünf Versuche.
3. Mit dem Handy navigieren oder Suchtext eingeben. Unter **Handy verbinden → Trennen** die Sitzung beenden. Sie hält höchstens zwölf Stunden.

Die Steuerung funktioniert lokal ohne Internet, solange SchleimOS im Vordergrund ist. Sie steuert keine anderen Apps. **HTTP ist unverschlüsselt.** Nur im vertrauenswürdigen Heimnetz verwenden und den Port nicht ins Internet freigeben.

## Bildschirm spiegeln

**Cast** öffnet die auf diesem Stick bereits installierte Gratisversion von [AirScreen](https://www.airscreen.app/). Beide Geräte müssen im selben lokalen Netzwerk sein. Auf dem [iPhone](https://support.apple.com/de-de/102661) im Kontrollzentrum „Bildschirmsynchronisierung“ wählen. Unter Windows in [Chrome](https://support.google.com/chromecast/answer/3228332?hl=de) über ⋮ → Streamen, speichern und teilen → Streamen die Quelle Tab oder Bildschirm angeben. Dann den in AirScreen angezeigten Empfänger auswählen. AirScreen ist eine separate App mit eigenen Datenschutz- und Werberegeln.

## Datenschutz & Backup

- Das Dashboard unter **Einstellungen → Datenschutz & Backup** zeigt lokale Zähler dieser SchleimOS-Sitzung. Es erfasst keinen systemweiten Netzwerkverkehr. Für Bilder stehen je nach freiem Speicher bis zu 64 MiB zur Verfügung, für Kataloglisten bis zu 4 MiB. Die App verwendet Listen 15 Minuten lang wieder, im Datensparmodus bis zu einer Stunde. Danach kann sie bis zu sieben Tage alte Listen sofort anzeigen, während sie nach neuen Titeln sucht. Aktualisierte Listen erscheinen beim nächsten Aufruf der Kategorie. So bleibt deine Auswahl beim Stöbern an Ort und Stelle.
- **Sicherung & Updates** mit verbundenem Handy öffnen. „Sicherung erstellen“ wählen, die verschlüsselte Datei auf dem Handy speichern und den 24-stelligen Code vom Fernseher getrennt aufbewahren. Beim Wiederherstellen wird der Code am TV eingegeben. Erst nach Bestätigung werden Einstellungen und Bibliothek ersetzt.
- Die Update-Prüfung liest eine ausgewählte APK und vergleicht Paket, Signatur und Version mit der installierten App. Sie startet keine Installation. Unter Windows prüft `./Update-bereitstellen.ps1` die lokale APK.

## Datenverbindungen

Beim Start lädt SchleimOS den deutschen Katalog von JustWatch. Die inoffizielle Schnittstelle erhält bei Katalogabfragen die ausgewählten Anbieter und bei der Suche nach kurzer Tipp­pause ab zwei Zeichen den Suchtext. Bilder kommen von images.justwatch.com. Bewertungen, Gesehen-Markierungen und Merkliste werden lokal gespeichert. Die optionale Sicherung enthält auch Einstellungen wie App-Reihenfolge und Sichtbarkeit. „Für dich“ wertet Bewertungen lokal aus. Die Trailerfunktion kann Cinemeta und YouTube anfragen und ein Video oder eine YouTube-Suche öffnen. Externe Dienste benötigen Internet und können ausfallen. Siehe auch [Netzwerkverbrauch und DNS](Netzwerk.md).

## Schneller blättern und lokale Empfehlungen

[Messungen am Fire TV und Einordnung der Hintergrunddienste](Messung.md) · [Platzhalter beim Wechsel](docs/Skeleton33.png) · [Vorschau der Handy-Fernbedienung](docs/Handy33.png)

Die Mediathek holt bis zu 30 Titel pro Katalogabfrage. Auf der Startseite lädt sie die nächste Posterreihe nach einer kurzen Pause vor. In der Mediathek kommen die sichtbaren Poster zuerst, danach je nach Einstellung „Vorladen“ mehrere Reihen, bevorzugt in Scrollrichtung. Der Datensparmodus lässt diese zusätzlichen Anfragen aus. Auch bei einer langen Merkliste verwendet das Raster höchstens 30 Filmkarten gleichzeitig.

Die Auswahl reagiert direkt auf die Pfeiltasten. Beim Blättern in der Mediathek bleibt das letzte Vorschaubild bis zum nächsten verfügbaren Bild stehen. Bei aktivierten Animationen blendet Android das nächste Bild in 260 ms ein.

Der Cache für komprimierte Bilder nutzt je nach Gerät 1 bis 3 MiB Arbeitsspeicher. Bei Speicherdruck gibt SchleimOS zwischengespeicherte Bilder frei. Der Dateicache bleibt über App-Neustarts hinweg erhalten, bis du ihn löschst oder Fire OS Platz benötigt. Die App legt keinen Suchverlauf im Katalogcache an.

Die Suche zeigt nach einer kurzen Eingabepause bis zu fünf Vorschläge aus den geladenen Kategorien und deiner Merkliste. Die Online-Suche läuft zusätzlich. Ab 64 lokalen Titeln und vier Zeichen kann das Rust-Modul die Titelsuche übernehmen. Es berücksichtigt auch Schreibweisen wie „Muenchen“ für „München“.

Bei mindestens acht Titeln, acht Bewertungen und 1.024 Vergleichen bewertet das Rust-Modul außerdem die Übereinstimmung von Genres, Erscheinungsjahr und Art des Titels. Es ist als WebAssembly in der App enthalten. Der Selbsttest läuft ohne persönliche Daten. Unter **Einstellungen → Datenschutz & Backup → Datenschutz-Dashboard** kannst du prüfen, ob „Rust und JavaScript“ verfügbar sind. JavaScript übernimmt kleinere oder nicht unterstützte Fälle. Bewertung und Merkliste werden nicht an einen Empfehlungsdienst geschickt.

## Installation und Updates

1. PC und Stick ins gleiche private Netz bringen. Unter Einstellungen → Mein Fire TV → Info den Gerätenamen markieren und siebenmal OK drücken. Zurückgehen und unter Entwickleroptionen ADB-Debugging einschalten.
2. Die Adresse unter Info → Netzwerk prüfen. Optional kannst du die IP in der lokalen Datei `.firetv-ip` hinterlegen und dann `-Adresse` weglassen. Im Projektordner in PowerShell `./Installieren.ps1 -Adresse <Stick-IP>` mit der aktuellen IP ausführen. Die Anfrage des eigenen PCs am Fernseher bestätigen.
3. Auf diesem Entwicklungsstick bleibt ADB-Debugging aktiv. Nach Tests nur die PC-Verbindung mit `./.tools/platform-tools/adb.exe disconnect <Stick-IP>:5555` trennen. Nur im vertrauenswürdigen Heimnetz verwenden, keine Portfreigabe am Router einrichten und nur Anfragen eigener Rechner bestätigen. Die Handy-Fernbedienung braucht kein ADB. [Amazon-Anleitung](https://developer.amazon.com/docs/fire-tv/connecting-adb-to-device)

## Lokale Entwicklung unter Windows

- Mit Node.js, npm und Edge zuerst `npm ci`, dann `npm test` für die Offline-Oberfläche sowie `node flows.cjs`, `node tests-v3.cjs` und `node tests/settings.cjs` für simulierte Katalog-, App- und Menüabläufe ausführen. In `assets/index.html` dienen Pfeile, Enter, M und Escape als Fernbedienung.
- Mit `rustup target add wasm32-unknown-unknown` einmalig die Rust-Zielplattform einrichten. `./build-ranking.ps1` kompiliert das lokale Modul. `node rust/ranking.test.cjs` vergleicht Rangfolge und Laufzeit mit der JavaScript-Variante. `./build.ps1` führt den Rust-Build ebenfalls aus und verkleinert die drei Icon-Sätze beim Verpacken. Mit `node tests/packaged.cjs` danach die gebündelte Oberfläche und die Handyansicht mit Testdaten prüfen.
- Ressourcen nur bei Bedarf erneuern. `python resources.py` erzeugt Startklang, Icon und Banner mit Pillow, NumPy und Arial. `python clicks.py` erzeugt die Klicktöne. `node render-sky.cjs` rendert die Hauptszene und `node render-scenes.cjs` die vier weiteren Hintergründe.
- `./build.ps1` baut, signiert und prüft die APK mit der vorbereiteten Umgebung in `.tools` (Corretto 17, Android Build Tools 34 und Plattform 34). Für Updates die Signaturdateien `.tools/local.jks` und `.tools/local.pass` privat sichern.

Die sortierbare App-Übersicht ist unter anderem von [LtvLauncher](https://github.com/leanbitlab-org/LtvLauncher) inspiriert und eigenständig umgesetzt.

Für die Glasflächen und die Hervorhebung per Fernbedienung dienten Apples [tvOS-Beispiele](https://www.apple.com/newsroom/2025/06/apple-tv-brings-a-beautiful-redesign-and-enhanced-home-entertainment-experience/) und [Meet Liquid Glass](https://developer.apple.com/videos/play/wwdc2025/219/) als Orientierung. Seit Version 6 zeichnet Android die TV-Oberfläche direkt.
