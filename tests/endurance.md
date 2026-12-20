# Dauertest auf dem Fire TV

`node tests/endurance.cjs` führt lokal eine Simulation mit synthetischen Messdaten aus. Sie prüft Ablauf, Messwertauswertung und Versionsvergleich ohne Gerätezugriff.

Für den echten Lauf den Stick einschalten und SchleimOS öffnen. Mindestens eine sichtbare App sowie zwei geladene Filmreihen werden benötigt. Der Test öffnet Filmdetails und kann dadurch den lokalen Verlauf ändern. Während des Tests die Fernbedienung ruhen lassen.

```powershell
node tests/endurance.cjs 192.168.1.100:5555 online
node tests/endurance.cjs 192.168.1.100:5555 slow 40
node tests/endurance.cjs 192.168.1.100:5555 offline
```

Die Beispieladresse durch die Adresse des Sticks ersetzen. Die Netzwerkbedingungen vorab am Router herstellen. Für `offline` nach dem Laden des Katalogs nur den Internetzugang des Sticks unterbrechen. Die LAN-Verbindung für ADB muss bestehen bleiben. Für `slow` die Bandbreite am Router begrenzen. Der Parameter kennzeichnet den Lauf. Das Skript verändert und prüft die Netzwerkbedingungen nicht.

20 Runden à 50 Tasten ergeben 1.000 Eingaben zuzüglich der Vorbereitung. Alle fünf Runden öffnet der Test die Systemeinstellungen und kehrt zu SchleimOS zurück. Die optionale Rundenzahl erlaubt bis zu 1.000 Runden. Bei Fokusverlust vor einer Tastengruppe, Prozesswechsel, fehlender erwarteter Ansicht oder gemeldeter starker Überhitzung stoppt der Lauf. Am Ende schaltet das Skript die Fokusmessung aus und trennt nur die Verbindung zum angegebenen Stick.

Die Berichte unter `out/endurance/` enthalten PSS-Speicher, CPU-Stichproben, verfügbare Temperaturwerte, den Anteil unvollständiger Raster und Fokuszeiten aus Android-Framestatistiken. Fehlende Messwerte erscheinen als `null`, ein unbekannter thermischer Status als `-1`. Der Speicheranstieg allein belegt kein Leck. Beim Versionswechsel vergleicht das Skript automatisch mit dem letzten Lauf einer anderen Version mit gleichem Gerätemodell, Android-API-Level, Szenario und Rundenzahl. Positive Differenzen bedeuten höhere Werte im aktuellen Lauf.
