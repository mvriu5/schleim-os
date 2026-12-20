# Poster und Richtungswechsel auf dem Fire TV Stick

Verglichen wurden die Builds 27bc1f14 und 2830b1a9 (SHA-256-Präfixe). Beide tragen die Versionsnummer 6.1.0. Die Tests starteten die App über ADB und behielten den Datencache bei.

| Test | Build | Ansichten | Unvollständig | Zugeordnete Frames | Median (ms) | P95 (ms) | Über 33,33 ms |
|---|---|---:|---:|---:|---:|---:|---:|
| Nach Installation | [Vorher](tv-install-old.json) | 10 | 0 | 9 | 15,47 | 24,45 | 0 |
| Nach Installation | [Nachher](tv-install-final.json) | 10 | 0 | 8 | 17,98 | 23,85 | 0 |
| App-Neustart | [Vorher](tv-start-old.json) | 18 | 0 | 15 | 23,63 | 32,50 | 0 |
| App-Neustart | [Nachher](tv-start-final.json) | 18 | 0 | 12 | 19,69 | 24,59 | 0 |
| Sofort scrollen | [Vorher](tv-rush-old.json) | 9 | 0 | 9 | 20,97 | 63,51 | 3 |
| Sofort scrollen | [Nachher](tv-rush-final.json) | 9 | 0 | 9 | 17,66 | 60,47 | 3 |
| Richtungswechsel | [Vorher](tv-start-old.json) | 59 | 9 | 59 | 20,06 | 34,68 | 3 |
| Richtungswechsel | [Nachher](tv-start-final.json) | 48 | 0 | 48 | 13,34 | 31,32 | 1 |

Die Spalte „Build“ verlinkt die Messdaten. Pro Eingabe zählt die erste protokollierte Rasteransicht. Eine Ansicht gilt als unvollständig, wenn beim ersten Zeichnen mindestens ein erwartetes Poster fehlte. Kleine Vorschaubilder zählen als vorhanden. Android kann mehrere Eingaben in einem Frame zusammenfassen.

Die Zeit beginnt beim Eingang in der App und endet mit Androids FrameCompleted. Die Zeitwerte berücksichtigen nur eindeutig zugeordnete Frames. P95 bezeichnet den Wert, den 95 % der erfassten Zeiten unterschreiten oder erreichen. Bei weniger als 20 Werten entspricht das hier dem Maximum. Die Messung erfasst weder die Bluetooth-Laufzeit noch die Ausgabe des Fernsehers.

Nach jeder Installation erfolgten eine Aufwärmrunde und zehn Zeilenwechsel. Für den Neustarttest wurden drei App-Prozesse neu gestartet, jeweils mit zwei Sekunden Pause vor der Prüfung. Für den Soforttest entfiel diese Pause. Die getrennte Prüfung der Richtungswechsel umfasste zwölf Folgen mit jeweils zehn Eingaben. Die kleinen Stichproben unterliegen Schwankungen der Systemlast.

Die JSON-Dateien enthalten Messwerte ohne Geräteprotokolle. Die Eingaben sind je Durchlauf neu nummeriert. Für die Auswertung zählt der erste Eintrag mit `kind=grid=2` pro Eingabe im jeweiligen Durchlauf.
