# Netzwerkverbrauch des Fire TV Stick

## Getesteter DNS-Filter

Auf dem Stick AFTSSS wurde der private DNS-Anbieter auf AdGuard DNS umgestellt. Der Filter betrifft den gesamten Stick. AdGuard verarbeitet dabei die DNS-Anfragen, die über diesen Dienst laufen.

| Globale Einstellung | Vorher | Jetzt |
|---|---|---|
| `private_dns_mode` | `null` | `hostname` |
| `private_dns_specifier` | `null` | `dns.adguard-dns.com` |

Die Testabfragen für `doubleclick.net` und `pagead2.googlesyndication.com` lieferten jeweils die lokale Adresse `127.0.0.1`. Die geprüften Domains von Netflix, JustWatch und Amazon wurden normal aufgelöst. Das bestätigt nur die Namensauflösung. Werbung oder Telemetrie über dieselben Domains wie die eigentlichen Inhalte kann weiterhin durchkommen.

### DNS-Änderung zurücknehmen

Bei Problemen mit der Verbindung oder einzelnen Apps kannst du den bisherigen Systemstandard wiederherstellen. Verbinde den ursprünglichen Stick per ADB mit diesem PC unter `<Stick-IP>:5555`. Führe dann im Projektordner in PowerShell `.\DNS-wiederherstellen.ps1 -Adresse <Stick-IP>` aus. Das Skript prüft das Modell AFTSSS und beide aktuellen DNS-Werte vor der Änderung. Es entfernt ausschließlich die beiden oben genannten Einstellungen und prüft anschließend, ob beide wieder `null` sind. Das Skript wurde nicht ausgeführt.

## Messwerte

Die Tabelle zeigt die größten gemessenen Datenmengen einzelner Amazon-Pakete beim Empfang oder Versand. Die Angaben stammen aus den kumulierten Fire-OS-Zählern während der Einrichtung. Der genaue Zeitraum ist im Export nicht enthalten.

| Paket | Empfang in Byte | Versand in Byte |
|---|---:|---:|
| com.amazon.tv.launcher | 29.394.616 | 930.029 |
| com.amazon.device_remote_config_sync_service | 16.089.868 | 188.242 |
| com.amazon.firebat | 5.631.212 | 4.881.411 |
| com.amazon.neo.minerva | 50.690 | 351.259 |
| com.amazon.vizzini | 50.543 | 252.236 |

Der Amazon-Startbildschirm hatte den größten Empfang. Seine automatische Video- und Audiowiedergabe ist jetzt aus. Den Systemstartbildschirm und die Konfigurationsdienste habe ich wegen ihrer Systemfunktionen aktiv gelassen.

## Änderungen an diesem Stick

Unter Benutzereinstellungen → Datenschutzeinstellungen sind Gerätenutzungsdaten, App-Nutzungsdaten, personalisierte Werbung und die Weitergabe von Wiedergabeinformationen an Amazon aus. Die Schalter USAGE_METRICS_UPLOAD_ENABLED und usage_metrics_marketing_enabled meldeten danach beide 0. Die Einstellungen gelten für die jeweiligen Amazon-Funktionen. Streaminganbieter können weiterhin selbst Daten erheben.

Vier zuvor standardmäßig aktive Pakete wurden für den Hauptnutzer deaktiviert und anschließend in der Liste der deaktivierten Pakete geprüft.

- com.amazon.neo.minerva
- com.amazon.neo.minerva.logcat
- com.amazon.wirelessmetrics.service
- com.amazon.tv.fw.metrics

Bei Problemen stellt `./Messdienste-wiederherstellen.ps1` diese vier Pakete mit ADB auf den Systemstandard zurück. Die Datenschutzoptionen bleiben dabei erhalten. Das Löschen von SchleimOS allein ändert diese systemweiten Einstellungen nicht.

Fire OS blockierte die Deaktivierung von com.amazon.device.metrics und com.amazon.device.crashmanager sowie einzelner Messdienste in Alexa und WebView. Die vollständigen Apps blieben aktiv. Netflix ließ sich nach den Änderungen starten. Es wurde kein Film abgespielt.

Für SchleimOS sowie die Pakete com.amazon.device.metrics, com.amazon.wirelessmetrics.service und com.amazon.device.crashmanager gab es keine eigenen Datenverkehrseinträge. Dienste können Daten über andere Prozesse übertragen. Eine Momentaufnahme laufender Dienste allein belegt keinen Netzwerkzugriff.

## Einordnung

Die Auswertung summiert die Empfangs- und Sendewerte je Android-Benutzerkennung (UID) und ordnet sie der Paketliste zu. Nur eindeutige Zuordnungen stehen in der Tabelle. Die Zähler umfassen auch lokale Verbindungen wie ADB. Sie zeigen weder Ziele noch Inhalte und trennen Werbung, Telemetrie und normale App-Daten nicht. Für die tatsächliche Einsparung wäre eine Vergleichsmessung bei gleicher Nutzung erforderlich.

## Zusätzliche Bereinigung für SchleimOS 3.6

Auf dem AFTSSS mit Fire OS 7.7.1.8 standen die folgenden zehn Pakete zunächst auf Systemstandard. Nach der Änderung bestätigte die Paketliste für Nutzer 0 den Zustand `disabled-user`. Es wurden keine Apps deinstalliert und keine App-Daten gelöscht.

| Bereich | Deaktivierte Pakete |
|---|---|
| Amazon Shopping | `com.amazon.shoptv.client`, `com.amazon.shoptv.firetv.client` |
| Werbeauktionen und Vorschauen | `com.amazon.kso.blackbird`, `com.amazon.sneakpeek` |
| Automatische Inhaltserkennung | `com.amazon.tv.acr` |
| Amazon Photos | `com.amazon.bueller.photos` |
| Hinweise zu neuen Versionen | `com.amazon.tv.releasenotes` |
| Messung und Diagnose | `com.amazon.perfc`, `com.amazon.dp.logger`, `com.amazon.ceviche` |

Die Zuordnung basiert auf den Paketinformationen des Sticks und dem [Paketvergleich für den Fire TV Stick 2020](https://tidytv.winkle.dev/tv/amazon-fire-tv-stick-2020/). Die installierten Komponenten können sich je nach Systemversion unterscheiden.

Amazon Photos und persönliche Fotodiashows stehen dadurch möglicherweise nicht zur Verfügung. `./Optionale-Dienste-wiederherstellen.ps1 -NurFotos` stellt nur Photos zurück. Ohne diesen Schalter setzt das Skript die zehn Pakete auf den vorherigen Systemstandard zurück. Mit `-WhatIf` kannst du die Änderungen vorab prüfen. Die vier früheren Messpakete bleiben dabei aus.

Fire OS schützte `com.amazon.ftvads.deeplinking` und `com.amazon.diode` vor der Deaktivierung. Die beiden Minerva-Prozesse blieben trotz deaktivierter Pakete in der Prozessliste. Das belegt allein keinen Datenversand. Die Amazon-Empfehlungen und Benachrichtigungen teilen sich einen Systemprozess. Die Systemdienste, Updates, Sprachbedienung und der eigentliche Startbildschirm bleiben verfügbar. Netflix, Prime Video und YouTube erreichten nach der Änderung im Test jeweils den Vordergrund. Es wurde kein Titel abgespielt.
