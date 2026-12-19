# SchleimOS auf dem Fire TV Stick der 3. Generation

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
