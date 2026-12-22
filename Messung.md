# SchleimOS auf dem Fire TV Stick der 3. Generation

## Vergleich 6.1.0 und 6.2.0

Gemessen mit `tests/measure.cjs` auf demselben Entwicklungsstick. Die Stichproben sind klein. TV-Ausgabe und Funkübertragung sind nicht enthalten.

| Messung | 6.1.0 | 6.2.0 |
|---|---:|---:|
| Kaltstart, Median (n=4) | 806 ms | 586 ms |
| Warmstart, Median (n=5) | 188 ms | 180 ms |
| Rückkehr aus anderer App, Median (n=6) | 77,5 ms | 76,5 ms |
| Fokus Median / p95 / p99 | 20,3 / 38,2 / 47,6 ms | 14,6 / 23,4 / 33,5 ms |
| Verspätete Frames beim Blättern | 37,2 % | 0 % |
| Unvollständige Raster beim Blättern | 3 von 38 | 0 von 33 |
| CPU beim Blättern | 27,1 % | 22 % |
| PSS nach dem Blättern | 163.540 KiB | 116.854 KiB |

Beim Kaltstart lief der Prozess durch die Bedienungshilfe für die Home-Taste jeweils schon. 6.2.0 bereitet dort Grafik und Schrift vor. Ohne diesen Dienst ist der Start nicht gemessen.

Ansichtswechsel bis zum ersten Bild, Median im bereits benutzten Prozess. 6.2.0 mit zwei Läufen zu je drei Wechseln, bei der Rückkehr je sechs:

| Wechsel | 6.1.0 | 6.2.0 |
|---|---:|---:|
| Apps | 42 ms | 28,4 / 19,6 ms |
| Startseite | 12 ms | 19,8 / 16,6 ms |
| Mediathek | 15,2 ms | 23,8 / 25,3 ms |
| Filmdetails | 26,1 ms | 22,5 / 41,5 ms |
| Details erneut | 16,4 ms | 22 / 20 ms |
| Zurück zur Mediathek | 12,2 ms | 22,1 / 17,6 ms |
| Einstellungen | 22,2 ms | 28,2 / 30 ms |

Die Übergänge machen mehrere Wechsel langsamer, und einzelne Übergangsframes dauern über 33 ms. Der erste Aufruf nach dem Prozessstart brauchte bei Apps 181 ms und bei Filmdetails 84 ms. Die Ziele von 50 und 40 ms sind dafür nicht erreicht, ebenso wenig der Start unter 500 ms.

Im Leerlauf lag die CPU auf der Startseite bei 0 %, in Apps bei 0,1 % und in der Mediathek bei 2 % mit 17 Frames in 12 Sekunden. 6.1.0 zeichnete dort nichts. Die Ursache ist offen.

Für 6.2.0 stehen der Dauertest mit 1.000 Eingaben und Prüfungen bei langsamem oder fehlendem Internet, gehaltenen Tasten und langem Leerlauf noch aus.

## Durchgängig native TV-Oberfläche mit 6.0.0

Messung auf dem Entwicklungsstick mit geladenem Katalog. Ab 6.0.0 erfasst der Launcher den Beginn der ersten Android-Zeichnung einer Ansicht und ordnet ihr den FrameCompleted-Zeitstempel zu. Die WebView-Zeichenfreigabe entfällt. Die Werte umfassen weder Fernbedienungsübertragung noch Fernsehausgabe. Ein Hintergrundbild kann später eintreffen.

| Wechsel | Erster Aufruf im Lauf | Wiederholung |
|---|---:|---:|
| Apps mit zehn Bildern | 89,7 ms | 16,6 ms |
| Apps zur Startseite | 12,1 ms | – |
| Mediathek | 58,7 ms | – |
| Filmdetails | 63,1 ms | 11,5 ms |
| Zurück zur Mediathek | 14,5 ms | 12,5 ms |

Drei Folgen mit je 24 Richtungstasten ergaben 58 zugeordnete Fokuszeichnungen. Median 18,2 ms, p95 35,7 ms. 54 lagen unter 33 ms und alle unter 50 ms. Alle 24 erfassten Rasterzustände beim Blättern meldeten vollständige Bilder. Nach der Installation meldete Android beim Start 686 ms TotalTime. Die Initialisierung der Eingabesteuerung dauerte 74 ms ab onCreate. Sie liegt vor dem ersten sichtbaren Bild.

Ein einzelner Testlauf ist keine Garantie für andere Kataloge, Cachezustände und Systemlasten. Die früheren Messungen nach dem WebView-Callback sind nur eingeschränkt vergleichbar. Die getrennt protokollierten nativen Zeiten von 5.9.0 bieten einen näheren Vergleich.

## Native App-Übersicht und Filmdetails mit 5.9.0

Zwei Läufe auf demselben Fire TV Stick mit geladenem Katalog. Für den direkten Vergleich bleibt die Messung bis FrameCompleted nach dem WebView-Callback erhalten. Android zeichnet die beiden Seiten inzwischen eigenständig und kann schon vor diesem Callback ein Bild liefern.

| Wechsel | 5.8.0 | 5.9.0 Lauf 1 | 5.9.0 Lauf 2 |
|---|---:|---:|---:|
| Apps öffnen | 290–553 ms | 421 ms | 139 ms |
| Apps erneut öffnen | 217–220 ms | 115 ms | 116 ms |
| Apps zur Startseite | 278–281 ms | 239 ms | 337 ms |
| Mediathek öffnen | 191–192 ms | 171 ms | 220 ms |
| Filmdetails öffnen | 380–398 ms | 125 ms | 144 ms |
| Dieselben Details erneut öffnen | 129–293 ms | 98 ms | 120 ms |
| Zurück zur Mediathek | 105–127 ms | 108 ms | 99 ms |
| Erneut zurück zur Mediathek | 132–169 ms | 110 ms | 144 ms |

Die zusätzliche Messung ab der Eingabe bis FrameCompleted der ersten nativen Zeichnung ergab bei den Filmdetails 81 und 113 ms, bei Wiederholung 51 und 53 ms. Dieser Zeitpunkt garantiert kein vollständig geladenes Hintergrundbild. Das erste vollständige native App-Raster erschien nach 375 und 109 ms, bei Wiederholung nach 100 und 96 ms. Die Stichprobe enthält keine TV-Ausgabelatenz. Der erste Aufruf pro Lauf ist kein garantierter Kaltstart.

Alle 55 erfassten Rasterzustände beim schnellen Blättern waren vollständig. Alle 105 zugeordneten Fokuszeichnungen blieben unter 50 ms. Median 17,3 bzw. 16,0 ms, p95 34,3 bzw. 34,7 ms. Der erste App-Aufruf und die Rückkehr zur Startseite schwanken weiterhin deutlich.

## Ansichtswechsel mit 5.8.0

Zwei Durchläufe mit demselben Entwicklungsstick, Profil Balanced und dem unten beschriebenen Test. Die Angaben reichen von der Eingabe im Launcher bis FrameCompleted nach der WebView-Zeichenfreigabe. Der erste Aufruf pro Lauf kann bereits zwischengespeicherte Daten nutzen.

| Wechsel | 5.7.0 | 5.8.0 Lauf 1 | 5.8.0 Lauf 2 |
|---|---:|---:|---:|
| Apps öffnen | 667 ms | 553 ms | 290 ms |
| Apps erneut öffnen | 253 ms | 220 ms | 217 ms |
| Apps zur Startseite | 266 ms | 278 ms | 281 ms |
| Mediathek öffnen | 416 ms | 192 ms | 191 ms |
| Filmdetails öffnen | 463 ms | 398 ms | 380 ms |
| Dieselben Details erneut öffnen | 396 ms | 129 ms | 293 ms |
| Zurück zur Mediathek | 192 ms | 127 ms | 105 ms |
| Erneut zurück zur Mediathek | 189 ms | 169 ms | 132 ms |

Im ersten Lauf waren beim erneuten Aufruf der Apps drei Bilder und beim Einstieg in die Mediathek fünf Poster im ersten erfassten Raster noch offen. Das vollständige Raster war nach 231 bzw. 221 ms fertig. Im zweiten Lauf waren alle erfassten Raster vollständig.

Beim schnellen Blättern waren in beiden Läufen alle 22 bzw. 31 erfassten Rasterzustände vollständig. Die 56 bzw. 52 zugeordneten Fokuszeichnungen blieben unter 50 ms. Der Median stieg von 13,4 auf 18,2 bzw. 19,0 ms, p95 von 29,3 auf 32,6 bzw. 34,5 ms. Die Rückkehr aus Apps und einzelne Fokusbewegungen sind damit langsamer. Die Zielzeiten für komplette Ansichtswechsel bleiben offen.

Nach Installation zeichnete Android die native Startansicht nach 246 ms. Der Systemstartbefehl meldete 511 ms TotalTime. Die vollständige WebView nahm nach 3,80 s Eingaben an. Beim Test über die Fire-TV-Einstellungen meldete der Launcher 172 und 64 ms ab onResume. Die wenigen Stichproben erlauben keine verlässliche Aussage über eine Änderung der Startzeit.

## Navigation und Ansichtswechsel mit 5.7.0

Fire TV Stick der 3. Generation mit Fire OS 7 und Balanced. Für den Vergleich lief auf demselben Stick zuerst der gepushte Stand 4.11.0. Jeweils drei Durchgänge mit je 24 Richtungseingaben ab dem zweiten Poster. Android fasst schnelle Eingaben zusammen. Die Tabelle zählt die zugeordneten Fokuszeichnungen bis FrameCompleted. Die physische Fernbedienung und die Ausgabe am Fernseher sind nicht enthalten.

| Stand | Zeichnungen | Median | p95 | Unter 33 ms | Unter 50 ms |
|---|---:|---:|---:|---:|---:|
| 4.11.0 | 46 | 14,3 ms | 62,3 ms | 37 | 42 |
| 5.7.0 | 47 | 13,4 ms | 29,3 ms | 45 | 47 |

In einer frühen 5.7-Testversion meldete Android in 26 von 32 erfassten Rasterzuständen beim schnellen Hin- und Herblättern fehlende Bilder. Die Endfassung hält einen Vorrat auch für den Richtungswechsel vor. Sie meldete bei 20 von 20 Zuständen in den drei Fokusläufen alle erwarteten Bilder. Der Zähler erfasst Änderungen von Raster, Zeile und Bildanzahl. Er erfasst keine Ladeanzeigen der WebView und garantiert keine Vollständigkeit bei anderen Titeln oder ohne Cache.

| Wechsel | Erster Aufruf | Wiederholung |
|---|---:|---:|
| Startseite zu Apps | 667 ms | 253 ms |
| Startseite zur Mediathek | 416 ms | – |
| Filmdetails | 463 ms | 396 ms |
| Zurück zur Mediathek | 192 ms | 189 ms |

Diese Zeiten laufen ab dem vom Launcher verarbeiteten Befehl bis zum abgeschlossenen Frame nach der WebView-Zeichenfreigabe. Die sichtbare Druckrückmeldung beginnt früher. Der zusätzliche Mess-Callback kann einen weiteren Frame kosten. Die Wechsel liegen über den Zielwerten von 50 bzw. 100 ms.

Nach Installation zeichnete Android die native Startansicht 268 ms nach Beginn von onCreate. Der Systemstartbefehl meldete 502 ms TotalTime. Die vollständige WebView war nach 3,99 s eingabebereit. Die Vorschau kann schon vorher die obere Auswahl bewegen und Navigation entgegennehmen. Beim Wechsel über die Fire-TV-Einstellungen meldete der Launcher 161 und 102 ms ab onResume. Die Rückkehr aus laufender Videowiedergabe wurde nicht gemessen.

### Ablauf wiederholen

Auf dem Entwicklungsstick mit installierter Version 5.7 oder 5.8 und geladenem Filmkatalog führt `node tests/stick.cjs <IP>:5555` den Test aus. Die Messung öffnet Apps und Mediathek, zweimal dieselben Details und navigiert anschließend durch die Poster. Sie erfasst gezielt Zeitstempel und Frame-Statistiken unter `out/stick-*`. Zum Schluss schaltet sie den Messmodus aus und trennt nur die angegebene ADB-Verbindung. Für die automatisierten Oberflächentests ergänzen `tests/top-nav.cjs`, `tests/prewarm.cjs` und `tests/native-details.cjs` die bisherigen Tests.

## Native Hintergrundwechsel und Startleiste mit 4.11.0

Fire TV Stick der 3. Generation, Balanced, drei Folgen zu je 24 Eingaben ab dem zweiten Poster. Android hat mehrere Eingaben für einen Zeichenvorgang zusammengefasst.

| Lauf | Zeichenvorgänge | Median bis onDraw | Median bis FrameCompleted | p95 bis FrameCompleted | Unter 50 ms bis FrameCompleted |
|---|---:|---:|---:|---:|---:|
| 1 | 16 | 7,3 ms | 15,4 ms | 60,4 ms | 15 |
| 2 | 20 | 7,4 ms | 14,1 ms | 36,6 ms | 19 |
| 3 | 18 | 7,0 ms | 25,4 ms | 47,1 ms | 18 |

52 von 54 Fokuszeichnungen blieben unter 50 ms. Die Mediane bis FrameCompleted lagen höher als bei 4.5.3. Die Messung endet vor der Bildausgabe am Fernseher und enthält keine Aussage zur tatsächlichen Verzögerung der Fernbedienung.

Nach der Installation lud der Launcher die passende Startvorschau und meldete nach 3,60 s Eingabebereitschaft. Die beiden vorherigen Testbuilds lagen bei 4,07 und 4,03 s. Das Ziel von unter 3 s ist weiterhin offen. Die ersten zehn Filmkarten waren im letzten Test nach 358 ms vollständig. Beim Rückkehrtest über die Fire-TV-Einstellungen meldete der Launcher 351 ms und bei der erneuten Aktivierung 28 ms ab onResume. Eine laufende Videowiedergabe war kein Teil des Tests.

Nach jeweils sechs Schritten abwärts und aufwärts meldete dumpsys meminfo für den Launcher 234.193 KiB PSS im Zwischenbuild und 218.552 KiB im letzten Build. Davon entfielen 137.094 bzw. 135.575 KiB auf Grafik. Die beiden Stichproben erlauben keine Aussage über dauerhafte Einsparungen.

## App-Raster und Filmnavigation mit 4.5.3

Fire TV Stick der 3. Generation, Balanced mit automatischer Anpassung, drei Folgen zu je 24 Eingaben ab dem zweiten Poster. Android fasst schnelle Eingaben vor dem Zeichnen zusammen. Die Zeiten gelten nur für zugeordnete Fokuszeichnungen und enden bei FrameCompleted, also vor der tatsächlichen Bildausgabe am Fernseher.

| Lauf | Zeichenvorgänge | Median bis onDraw | Median bis FrameCompleted | p95 bis FrameCompleted | Unter 50 ms bis FrameCompleted |
|---|---:|---:|---:|---:|---:|
| 1 | 18 | 6,1 ms | 12,4 ms | 51,3 ms | 17 |
| 2 | 13 | 4,6 ms | 9,5 ms | 43,6 ms | 13 |
| 3 | 17 | 5,8 ms | 9,7 ms | 26,5 ms | 17 |

Vor dem Aufschub der Hintergrundarbeit lagen 49 von 55 zugeordneten Frames unter 50 ms, danach 47 von 48. Last und effektive Grafikstufe schwankten während der Messung. Die erste vollständige Filmansicht mit zehn Bildern brauchte im letzten Lauf 427 ms. Die Kaltstarts bis zur Eingabebereitschaft nach Installation lagen bei 4,46 und 5,39 s in den letzten beiden Builds. Ein Startzeitgewinn ist damit nicht belegt.

Das Raster meldete bei zehn großen und fünf kleinen Filmkarten 6.750 KiB Bitmap-Speicher. Fünfzehn große Karten würden 9.000 KiB belegen. Diese Zahlen beschreiben nur die Karten im Raster. Bildcache, WebView und übriger Prozess kommen hinzu.

Beim aufgezeichneten Wechsel von der Startseite zu Apps erschien kein vorgezogener Fokus. Der Glascontainer zeigt nur die Kacheln. Bei der Filmauswahl blieben die Bedienhinweise sichtbar.

## Glasflächen und Fokus mit 4.5.2

Auf dem Fire TV Stick der 3. Generation liefen unter Balanced wieder drei Folgen zu je 24 Eingaben ab dem zweiten Poster. Android speichert die WebView während der nativen Rasteransicht als Hardware-Layer. Die ausgewählte Karte und die Glanzlichter an ihren Ecken werden separat gezeichnet.

| Lauf | Zugeordnete Zeichenvorgänge | Median bis onDraw | Median bis FrameCompleted | p95 bis FrameCompleted | Unter 50 ms bis FrameCompleted |
|---|---:|---:|---:|---:|---:|
| 1 | 17 | 6,9 ms | 15,6 ms | 48,9 ms | 17 |
| 2 | 17 | 6,7 ms | 13,5 ms | 54,9 ms | 16 |
| 3 | 16 | 8,3 ms | 12,8 ms | 44,7 ms | 16 |

49 von 50 zugeordneten Fokusbildern blieben unter 50 ms. In 4.5.1 waren es 57 von 60. Bei schnellem Blättern fasst die App mehrere Eingaben zu einem Bild zusammen. Die Messung beginnt in der App und endet am Android-Frame. Sie erfasst weder die komplette Gleitbewegung noch die Ausgabe des Fernsehers. Wegen der kleinen Stichprobe reagiert das p95 empfindlich auf einzelne Verzögerungen.

## Durchgängiges Filmraster mit 4.5.1

Auf demselben Stick mit Balanced liefen drei Folgen von je 24 Eingaben ab dem zweiten Poster ohne Bildschirmaufnahme. Die Methode entspricht 4.5.0. Der Fokusrahmen und die Poster werden getrennt gezeichnet.

| Lauf | Zugeordnete Zeichenvorgänge | Median bis onDraw | Median bis FrameCompleted | p95 bis FrameCompleted | Unter 50 ms bis FrameCompleted |
|---|---:|---:|---:|---:|---:|
| 1 | 20 | 7,1 ms | 24,9 ms | 44,2 ms | 19 |
| 2 | 19 | 6,6 ms | 24,9 ms | 55,2 ms | 17 |
| 3 | 21 | 8,4 ms | 30,0 ms | 35,6 ms | 21 |

57 von 60 Fokusbildern blieben unter 50 ms (95 % gegenüber 86 % bei 4.5.0). Die langsamsten Wechsel fielen in diesen Läufen kürzer aus. Die Mediane lagen höher. Bei gehaltenen Tasten können Zwischenpositionen entfallen.

Eine separate Bildschirmaufnahme zeigte bei 4.5.0 eine leere aktive Reihe während des Wechsels. Bei 4.5.1 blieb die bereits sichtbare Reihe bei zwei Wechseln nach unten und zwei zurück durchgehend zu sehen. Für die neu einlaufende untere Reihe erschienen beim ersten Wechsel kurz Platzhalter. Mit laufender Aufnahme meldete Android nach 213, 129, 141 und 130 ms jeweils zehn gezeichnete Poster. Diese Zeiten umfassen die Gleitbewegung, sofern sie lief. Zur Wiederholung mit `--ez measureFocus true` protokolliert `SchleimGrid` die Zeit von der Zeilenauswahl bis zum Zeichnen der ruhenden Ansicht und die Anzahl der tatsächlich verfügbaren Bilder.

## Leistungsprofile mit 4.5.0

Auf Fire OS 7 (API 28) lief **Balanced** mit der nativen Fokusmarkierung. Je Durchgang wurden 24 Richtungstasten ab dem zweiten Poster gesendet. Die Tabelle zählt separat gezeichnete Fokusänderungen. Mehrere Eingaben können in einem Bild zusammenfallen. `tests/focus.cjs` ordnet die Zeichenvorgänge über Zeitstempel den Android-Frames zu.

| Lauf | Zugeordnete Zeichenvorgänge | Median bis onDraw | Median bis FrameCompleted | p95 bis FrameCompleted | Unter 50 ms bis FrameCompleted |
|---|---:|---:|---:|---:|---:|
| 1 | 21 | 9,0 ms | 22,5 ms | 147,8 ms | 17 |
| 2 | 19 | 8,2 ms | 22,9 ms | 136,5 ms | 15 |
| 3 | 18 | 7,1 ms | 15,5 ms | 48,3 ms | 18 |

Die Zeit beginnt bei der Eingabeverarbeitung in der App. Funkübertragung und Ausgabe am Fernseher sind nicht erfasst. Zwei Läufe zeigen weiterhin einzelne deutliche Verzögerungen. Die Messung erlaubt keinen direkten Geschwindigkeitsvergleich mit 4.4.

Die Automatik wertet jeweils 16 Frames aus. Sechs über 50 ms oder zwei ab 110 ms führen zur Reduktion. Bei einer erneuten Überlastung innerhalb von fünf Sekunden nach einer Erholung verdoppelt sich die Ruhezeit von acht auf 16 Sekunden. Zwei flüssige Messfenster erlauben eine frühere Erholung. Temperaturmeldungen sind auf diesem Stick über die Android-API nicht verfügbar. Die Zuordnung der Temperaturstufen wurde lokal getestet.

Im abschließenden Gerätetest wechselte Balanced von Schnell nach acht Sekunden zu Reduziert und nach weiteren acht Sekunden zu Voll. Fire OS lehnte die zusätzlich angeforderte simulierte Speicherwarnung ab. Der Wechsel erfolgte unter realen Gerätebedingungen.

## Lokaler Suchindex mit 4.4.0

Auf dem Stick mit Fire OS 7 und 32-Bit-ARM nutzte die installierte App SQLite FTS4 und die native Rust-Bibliothek. Eine separate Test-App ohne Netzwerkfreigabe verglich dieselbe Bibliothek mit Java anhand von 120 künstlichen Titeln in vier Kategorien. Für jede Variante liefen acht Aufwärmrunden und 31 Messungen in wechselnder Reihenfolge. Die Tabelle zeigt Mediane. Die Rust-Zeit enthält das Packen der Titel und den JNI-Aufruf.

| Test | Java | Rust über JNI |
|---|---:|---:|
| Einzelwort „planet“, nur Bewertung | 0,091 ms | 0,076 ms |
| Einzelwort mit SQLite und Ausgabe | 5,561 ms | 5,541 ms |
| Titel und Genre „planet dra“, nur Bewertung | 0,460 ms | 0,155 ms |
| Titel und Genre mit SQLite und Ausgabe | 6,338 ms | 5,897 ms |

Die kombinierte Suche benötigte mit Rust rund 7 Prozent weniger Zeit einschließlich der Datenbankabfrage und der Bereitstellung von fünf Treffern. Beim Einzelwort war der Unterschied gering. Die Messung endet vor der Übergabe an die WebView. Eingabeverzögerung, Darstellung und JustWatch sind darin nicht enthalten.

Die Tests prüften auch identische Reihenfolgen, Umlaute und ß, erneutes Öffnen der Datenbank, geänderte und entfernte Titel, verspätete Aktualisierungen, Anbieterfilter, doppelte Titel, Ablauf nach 72 Stunden und das Leeren des Caches. Der Index hält bis zu 16 Kombinationen aus Kategorie und Anbieterfilter. Jede Kategorie enthält bis zu 30 Einträge. Nur geänderte Datensätze erhalten neue Indexeinträge. Das Limit der SQLite-Datenbank beträgt 8 MiB.

Mit `./build.ps1 -CatalogTest` entsteht die separate Datei `out/CatalogTest.apk`. Für die Wiederholung auf einem Entwicklungsgerät die Test-App installieren, mit `am start -n de.schleimos.indexcheck/de.schleimos.tv.CatalogTest` starten und in Logcat nach `SchleimIndexTest` filtern. Die App beendet sich selbst. Sie verwendet einen eigenen Cache und kann danach entfernt werden. Die 64-Bit-ARM-Bibliothek wurde mitgebaut, auf diesem Stick lief ausschließlich die 32-Bit-Variante.

## Vergleich der Posteranzeige mit 4.3.0

Auf demselben Stick lief der unten beschriebene Test mit 24 Richtungstasten dreimal je Variante. Die Reihenfolge wechselte zwischen WebView → Android Views → OpenGL ES, Android Views → OpenGL ES → WebView und OpenGL ES → WebView → Android Views. Die Varianten liefen im selben Prozess mit gemeinsamem Bildcache. Die Messung betrifft die Navigation in der geöffneten Mediathek.

| Aktive Reihe | Median je Lauf in ms | Median gesamt | 95. Perzentil | Bilder unter 50 ms |
|---|---|---:|---:|---:|
| WebView | 57,9 / 64,2 / 54,4 | 57,9 ms | 157,8 ms | 22 von 65 |
| Android Views mit Canvas | 43,9 / 36,9 / 43,2 | 40,7 ms | 129,5 ms | 44 von 66 |
| OpenGL ES 2.0 | 38,1 / 46,6 / 45,5 | 46,6 ms | 126,7 ms | 33 von 63 |

Die Tabelle verwendet `FrameCompleted` des Android-Bildes mit dem Fokusrahmen. Die gemeinsame Auswertung zählt die einzelnen zugeordneten Bilder aller drei Läufe. Der Median mit Android Views lag rund 30 Prozent unter dem WebView-Wert. Android Views hatte auch den größten Anteil unter 50 ms und ist deshalb der Standard für die aktive Reihe. 44 von 66 Bildern entsprechen 67 Prozent. Das Ziel von 95 Prozent bleibt offen.

Bei allen Varianten zeichnet Android den Fokus. Die native Reihe nutzt vorgerechnete Karten mit 320 × 480 Pixeln und einem Cache für zwölf Karten. OpenGL ES hält fünf Texturen vor und zeichnet eine Lichtreflexion auf die Beschriftung. Die WebView bleibt während des Ladens und bei fehlenden Bildern als Ersatz verfügbar. Die Messung erfasst weder die Fertigstellung einer separaten GL-Textur noch den Zeitpunkt, zu dem alle neuen Filmdaten auf dem Fernseher zu sehen sind.

Zur Wiederholung in der Mediathek das zweite Poster der ersten Reihe auswählen. Mit `am start -n de.schleimos.tv/.Home --ez measureFocus true --es posterRenderer view` die Android-Variante aktivieren. Für die anderen Varianten `web` oder `gl` einsetzen. Nach drei Sekunden die Tastenfolge aus dem Abschnitt zu 4.2 ausführen und die Zeitstempel wie dort beschrieben auswerten. Zum Abschluss mit `--ez measureFocus false --es posterRenderer view` zurückschalten. Die Renderer-Auswahl gilt nur für die laufende Activity.

## Nativer Fokus mit 4.2.0

Auf dem Stick liefen drei Folgen mit je 24 Richtungstasten in der Mediathek. Der Startpunkt war das zweite Poster der ersten Reihe. Pro Lauf gingen zweimal → → ← ← ↓ ↓ → ← ↑ ↑ und abschließend → → ← ← über `adb shell input keyevent` an die App. Das ist ein Test schneller Einzeltasten. Die Wiederholrate einer gehaltenen physischen Taste kann abweichen.

| Lauf | Gemessene Rahmen | Median bis onDraw | Median bis FrameCompleted | 95. Perzentil bis FrameCompleted | Unter 50 ms bis FrameCompleted |
|---|---:|---:|---:|---:|---:|
| 1 | 21 | 8,1 ms | 63,0 ms | 177,1 ms | 10 |
| 2 | 21 | 6,5 ms | 55,8 ms | 152,0 ms | 9 |
| 3 | 18 | 6,0 ms | 62,4 ms | 319,5 ms | 4 |
| Zusammen | 60 | 7,0 ms | 60,2 ms | 194,3 ms | 23 |

Die Zeit beginnt bei der Verarbeitung der Bewegung im Android-Fokusrahmen. Fallen mehrere Bewegungen in ein Bild, zählt die letzte. Für 72 Tasten gab es 60 einzeln messbare Zeichenvorgänge. Android zeichnete den Rahmen jeweils innerhalb von 50 ms. Das vollständige Bild erreichte diesen Wert in 23 von 60 Fällen. Damit bleibt das Ziel von 95 Prozent offen. Die Messung erfasst weder die Übertragung von der Fernbedienung noch den tatsächlichen Anzeigezeitpunkt am Fernseher.

Für die Messung die Activity mit `am start -n de.schleimos.tv/.Home --ez measureFocus true` aufrufen. Nur die neuen `SchleimFocus`-Zeilen des jeweiligen Laufs aus Logcat und unmittelbar danach die Frame-Daten aus `dumpsys gfxinfo de.schleimos.tv framestats` speichern. `node tests/focus.cjs events.txt frames.txt` ordnet die Zeichenvorgänge über DrawStart und SyncQueued zu. Die Spalten entsprechen Fire OS 7. Anschließend die Activity ohne Messparameter aufrufen.

## Start und Rückkehr mit 4.1.0

Auf demselben Stick lief jeder Kaltstart mit neuem Prozess und vorhandenen App-Daten. Der erste Start unmittelbar nach der Installation dauerte intern 4.166 ms. Danach ergaben sich diese drei Stichproben.

| Messung in ms | Lauf 1 | Lauf 2 | Lauf 3 |
|---|---:|---:|---:|
| Android-Startzeit 4.0.1 (`am start -W`, TotalTime) | 2.086 | 2.095 | 1.787 |
| Android-Startzeit 4.1.0 (TotalTime) | 2.440 | 2.024 | 1.997 |
| 4.1.0 ab onCreate bis zur Eingabefreigabe | 3.707 | 3.053 | 2.437 |
| Rückkehr aus Netflix ab onResume bis zur WebView-Antwort | 384 | 316 | 797 |
| Rückkehr ab Amazon-Home-Ereignis bis zur WebView-Antwort | 4.259 | 1.686 | 2.042 |

Die Android-Startzeit endet vor der Bedienbarkeit der WebView. Erst 4.1 protokolliert die interne Eingabefreigabe und die Antwort auf den Aufruf von `resumeHome` unter `SchleimStart`. Die Zeiten messen weder den Tastendruck noch den ersten sichtbaren Film. Die letzte Zeile enthält die Zeit in Fire OS und die interne Rückkehr. Die Werte der letzten beiden Zeilen werden daher nicht addiert.

Die drei Kaltstarts verfehlten das Ziel von zwei Sekunden. Bei der internen Rückkehr blieben zwei von drei Läufen unter 500 ms. Eine Beschleunigung der Bedienbarkeit gegenüber 4.0.1 lässt sich mit diesen Daten nicht belegen.

Nach den erzwungenen Prozessstopps war der zuvor freigegebene Home-Dienst inaktiv. Nach Wiederherstellung der Freigabe funktionierte die Home-Taste in allen drei Netflix-Tests. Bei weiteren Messungen nach einem erzwungenen Stopp die Rückkehrfunktion prüfen.

## Navigation in der Mediathek mit 4.0.1

Auf demselben Stick unter Fire OS 7.7.1.8 wurde „Entdecken“ geöffnet. Nach dem Aufwärmen mit → und ← wurde die Android-Bildstatistik zurückgesetzt. Dann folgten per ADB 22 Richtungstasten in einem Durchgang. Die Abfolge war viermal →, ↓, viermal ←, ↓, viermal →, ↓, viermal ← und dreimal ↑. Die Tabelle zeigt den Prozessabschnitt von `dumpsys gfxinfo de.schleimos.tv framestats`. Die Zeitspanne umfasst auch die kurze Pause vor dem Auslesen.

| Version und Lauf | Messdauer | Bilder | Median | 90. Perzentil | 95. Perzentil | Als verspätet markiert |
|---|---:|---:|---:|---:|---:|---:|
| 3.6.2 | 3,14 s | 23 | 46 ms | 250 ms | 250 ms | 23 |
| 4.0 erster Entwurf | 4,24 s | 42 | 53 ms | 117 ms | 150 ms | 42 |
| 4.0 Lauf 1 | 6,06 s | 91 | 32 ms | 150 ms | 200 ms | 91 |
| 4.0 Lauf 2 | 3,46 s | 41 | 53 ms | 101 ms | 105 ms | 41 |
| 4.0 Lauf 3 | 3,69 s | 37 | 61 ms | 93 ms | 125 ms | 37 |
| 4.0.1 Lauf 1 | 4,64 s | 173 | 34 ms | 77 ms | 93 ms | 171 |
| 4.0.1 Lauf 2 | 3,83 s | 150 | 36 ms | 53 ms | 69 ms | 150 |
| 4.0.1 Lauf 3 | 4,44 s | 154 | 36 ms | 81 ms | 105 ms | 152 |

In den drei Läufen von 4.0.1 lag die Bildzeit für 90 Prozent der Bilder bei höchstens 53 bis 81 ms. Android markierte weiterhin fast alle Bilder als verspätet. Bei schnellen Bewegungen sind Ruckler möglich. Die längeren Überblendungen liefern zusätzliche Zwischenbilder. Die Zahl der gezeichneten Bilder, die Zeitfenster und der Cachezustand unterscheiden sich. Für 3.6.2 liegt nur ein Vergleichslauf vor. Aus diesen Stichproben lässt sich keine feste Beschleunigung vom Tastendruck bis zur sichtbaren Reaktion ableiten.

### Überblendungen und Bildspeicher prüfen

`node tests/performance.cjs` simuliert in Edge einen langsamen Bildabruf, einen fehlgeschlagenen Abruf und weitere Eingaben während einer Überblendung. Der Test prüft die Deckkraft beider Bilder, die Rückkehr zum Poster und die Auswahl bei 503 Titeln. `./tests/java.ps1` prüft unter anderem die Wiederverwendung des Dateicaches, das Freigeben von Speicher und das Löschen während eines laufenden Schreibvorgangs.

### Lokale Titelsuche

Bei 120 Titeln benötigte die Suche in einem Durchlauf von `node rust/ranking.test.cjs` auf dem Windows-PC 0,0457 ms pro Anfrage in JavaScript und 0,0103 ms in Rust/WebAssembly. Beide lieferten dieselbe Reihenfolge. Die Messung umfasst nur die lokale Suche. Online-Abfragen, Bildabrufe und die Darstellung am Fernseher kommen hinzu.

## Was die Messungen zeigen

Auf diesem Stick liefen SchleimOS und der dazugehörige WebView-Prozess bei einer Messung mit Version 3.2 im animierten Bildschirmschoner auf zusammen rund 1,21 CPU-Kernen. Die Hintergrunddienste hatten in derselben Stichprobe deutlich weniger Rechenzeit verbraucht. Die überarbeitete Version 3.3 begrenzt die Bewegungsrate im Schoner und vermeidet durchlaufende Animationen hinter anderen Ansichten.

| Ansicht | CPU-Sekunden vorher / Messdauer | CPU-Sekunden danach / Messdauer | Änderung pro Sekunde |
|---|---:|---:|---:|
| Startseite ohne Eingaben | 15,50 / 12,71 | 3,97 / 12,68 | −74 % |
| Bildschirmschoner | 15,40 / 12,71 | 3,16 / 12,61 | −79 % |

Die Zahlen sind Differenzen der kumulierten Prozesszeiten in `top` zwischen zwei Ablesungen von `/proc/uptime`. Die Summe kann auf dem Vierkernprozessor größer als die verstrichene Zeit sein. Das sind einzelne kurze Stichproben auf demselben Gerät. Inhalt, Hintergrund und Animationsphase können variieren. Die Zahlen messen weder die Geschwindigkeit beim Öffnen eines Films noch den Stromverbrauch.

## Speicher und Dienste

Fire OS meldete 922.272 KiB Gesamtspeicher. In einer Stichprobe waren rund 51 MiB direkt frei und weitere Teile als Cache rückgewinnbar. Das System meldete zeitweise Speicherdruck.

| Prozess | Beobachtung | Empfehlung |
|---|---|---|
| Amazon Fotos | Rund 43 MiB in einer Stichprobe. Später war der Prozess nicht mehr in der Liste. | Bei Nichtgebrauch optional über die Fire-TV-App-Verwaltung beenden. Das ist nur vorübergehend. |
| Alexa und Sprachdienste | Rund 20 MiB im Hauptprozess, mehrere gebundene Dienste. In der Messung kaum CPU-Zeit. | Aktiv lassen, um die Sprachfernbedienung zu erhalten. |
| Prime Video und Netflix | Rund 101 bzw. 73 MiB in der ersten Stichprobe. Wenig CPU-Zeit. | Aktiv lassen. Beenden kann den nächsten Start verlangsamen. |
| Appstore und Systemupdates | Der Store war zeitweise mit rund 57 MiB im Speicher. | Für App- und Sicherheitsupdates aktiv lassen. |
| HDMI, Bluetooth, Audio und WebView | Für Anzeige, Kopplung, Ton und Eingaben erforderlich. | Aktiv lassen. |

Die vier vorher deaktivierten Messpakete blieben nach dem Neustart deaktiviert. Zu den Grenzen des DNS-Filters und zur Rücknahme der Änderungen siehe [Netzwerk](Netzwerk.md). In dieser Messrunde wurden keine weiteren Systempakete abgeschaltet.

## Amazon-Startseite im Hintergrund

Bei geöffnetem SchleimOS 3.5 war die Amazon-Startseite pausiert. Android hielt den Prozess als System-Startbildschirm und führte dafür einen Mediendienst. In der Speicherstatistik standen 40.458 KiB Gesamt-PSS. Die kumulierte CPU-Zeit des Launchers stieg in zwei Messfenstern um 0,10 Sekunden in 16,62 Sekunden und um 0,01 Sekunden in 12,69 Sekunden. Das entspricht jeweils weniger als einem Prozent eines Prozessorkerns. Diese Stichproben sagen nichts über den Netzwerkverkehr oder eine spätere Lastspitze aus.

Ab 3.6 ist SchleimOS auch als HOME-Ziel registriert. Der Stick meldete bei der Wahl von SchleimOS als Standard zwar „Success“, die direkte Abfrage ergab aber weiter `com.amazon.tv.launcher` mit Priorität 950, gefolgt von `com.amazon.firehomestarter` mit Priorität 1, SchleimOS mit Priorität 0 und dem Fallback der Systemeinstellungen mit Priorität −1000. Ein echter Druck auf Home zeigte die Amazon-Startseite. Eine Deaktivierung des Launchers würde die Home-Taste deshalb nicht automatisch mit SchleimOS verbinden.

## Rückkehr von Amazon Home ab 3.6.2

Beim Test aus Netflix lagen zwischen den beiden Android-Ereignissen `am_resume_activity` für den Amazon-Launcher und SchleimOS zunächst 5,216 Sekunden. Mit der Wiederverwendung des bestehenden SchleimOS-Tasks waren es im nächsten Test 1,496 Sekunden. Bis zur Meldung `am_activity_launch_time` für SchleimOS vergingen im zweiten Test insgesamt 2,893 Sekunden ab dem ersten Ereignis. Das sind einzelne Stichproben bei bereits gestarteter App. Sie messen weder die Zeit ab Tastendruck noch den Zeitpunkt des ersten sichtbaren Pixels.

Der Dienst ist auf `TYPE_WINDOW_STATE_CHANGED` und das Paket `com.amazon.tv.launcher` beschränkt. Fire OS meldete `capabilities=0`. Bei einem fehlenden eigenen Task versucht der Dienst, SchleimOS regulär zu starten. Der Kaltstart kann länger dauern.

## Rust und Anzeige

Ein lokaler Durchlauf von `node rust/ranking.test.cjs` auf dem Windows-PC ergab bei 120 Titeln und 1.000 simulierten Bewertungen 7,82 ms für JavaScript und 1,34 ms für Rust/WebAssembly. Die Rangfolgen stimmten überein. Das ist ein Test der Bewertungsberechnung auf dem PC. Auf dem Stick bestätigt ein kleiner Selbsttest im Datenschutz-Dashboard, dass das Modul tatsächlich ausgeführt wird.

Schnelle Tabwechsel und das Scrollen bis in die unteren Serienreihen wurden am Stick geprüft. Im Test mit Version 3.5 kamen alle 62 Bildanfragen und alle drei Katalogabfragen aus dem Cache. Die Android-Bildstatistik meldete beim schnellen Tastentest 137 von 138 zusätzlich gezeichneten Frames als verspätet. Insbesondere bei gedrückter Richtungstaste können sichtbare Ruckler bleiben. Die TV-Auflösung bleibt bei 1920 × 1080.
