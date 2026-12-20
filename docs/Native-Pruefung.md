# Funktionsvergleich mit der früheren TV-Oberfläche

Verglichen wurden die lokalen Referenzdateien unter `assets/` und die Java-Implementierung unter `src/`. Die Tabelle beschreibt den Quellcode. Darstellung, Tastendrücke und verfügbare Fire-OS-Ziele sind am Stick noch zu prüfen.

| Bereich | Referenz | Nativer Stand und offene Punkte |
|---|---|---|
| Start, Apps und Navigation | `home.js`, `grid-focus.js` | `Launcher`, `GridFocus` und `NavStrip` übernehmen Auswahl, App-Start und Zurück. Bei der Rückkehr aus einer externen App Fokus und App-Reihenfolge prüfen. |
| Mediathek und Suche | `library-view.js`, `library.js`, `search.js` | `Launcher`, `CatalogIndex` und `NativePage` enthalten Kategorien, Dienste, Merkliste, Bewertungen, lokale und ergänzende Online-Suche. Bei schlechtem WLAN auf verspätete Ergebnisse achten. |
| Details und Schnellmenü | `details.js`, `cinema.js` | Anbieter, Direktstart, ähnliche Titel, Gesehen-Markierung, Bewertung und Langtext sind vorhanden. Szenenbilder bleiben in der Oberfläche. Trailer öffnen sich vereinbarungsgemäß extern. |
| Einstellungen | `settings.js`, `setting-items.js`, `system-panels.js` | `Panels` nutzt die gemeinsam gepflegten Kategorien und `SettingsLinks` für Systemziele. Die Suche öffnet die Systemtastatur. App-Liste, Profilanzeige und Suche ohne Umlaute wurden korrigiert. |
| Datenschutz und Handy | `safety.js`, `pairing.js`, `remote.html` | `Panels`, `Remote` und `BackupManager` unterstützen PIN, QR-Code, Statistik, Cache, Sicherung und Wiederherstellung. Der lokale Detailverlauf lässt sich separat löschen. Geräteprüfung mit Testdaten ausstehend. |
| Bildschirmschoner | `ambient.js`, `mascot.js` | Uhr, Datum und wechselnde Position sind vorhanden. Der Astronaut folgt der zweiminütigen Flugbahn aus der Referenz. Seine Vektorgrafik verwendet vereinfachte Farbflächen. Unter Last wechselt die Position nur einmal pro Minute. |

## Abgleich der Einstellungen

Mit `node tools/native-settings.cjs out/settings-check.json` lässt sich das Schema erneut erzeugen. Aus den 15 Kategorien leiten die IDs 3, 13 und 14 in eigene native Menüs. Für die übrigen zwölf Kategorien und ihre neun Unterseiten wurden 102 Zeilen ausgewertet. Für alle 18 unterschiedlichen Aktionswerte einschließlich der vier Profile gibt es eine Behandlung in `Panels.java`. Alle 22 unterschiedlichen Systemziele kommen in `SettingsLinks.openLeaf` vor. Die tatsächliche Verfügbarkeit dieser Ziele hängt vom Stick ab.

## Gezielter Test am Fernseher

1. In der Einstellungssuche „Tone“ eingeben, „Töne und Bildschirm“ wählen, das Profil wechseln und nach Zurück die Anzeige prüfen. Das ursprüngliche Profil wiederherstellen.
2. Unter „Apps“ eine Kachel verschieben, zurückschieben und in der Übersicht kontrollieren. In einer langen Liste auch die letzte Seite prüfen.
3. „Verlauf löschen“ öffnen und abbrechen. Prüfen, ob Verlauf und Fokus erhalten bleiben. Dasselbe für „Cache leeren“ prüfen.
4. Ein Handy koppeln, eine Testsicherung erstellen und vor dem Wiederherstellen zur Codeeingabe zurückgehen. Eine abgelaufene Sitzung muss sich schließen lassen. Nur mit entbehrlichen Testdaten tatsächlich wiederherstellen.
5. Einen langen Filmtitel, seine Beschreibung und ähnliche Filme öffnen. Mehrfach zurückgehen und die zuletzt ausgewählte Kachel sowie den weißen Rahmen prüfen.
