;(() => {
 const page=(title,...rows)=>({title,rows})
 const link=(label,page,description,icon='menu',value)=>({label,page,description,icon,value})
 const local=(label,action,description,icon='quick',value)=>({label,action,description,icon,value})
 const system=(label,leaf,description,icon='menu')=>({label,leaf,description,icon,value:'Fire OS'})
 const detail=(label,value,description,icon='info')=>({label,value:value||'Nicht verfügbar',description,icon})

 // Read current preferences each time the panel is opened or a switch changes.
 window.settingPage=(id,info={})=>{
  const prefs=typeof config==='object'&&config||{}
  const toggle=(label,action,description,icon,field=action)=>local(label,action,description,icon,!!prefs[field])
  const refresh=()=>local('Angaben aktualisieren','refresh','Liest die Geräteinformationen erneut aus.')
  const remote=()=>local('Handy verbinden','remote','Steuere SchleimOS mit dem Handy im selben WLAN.','keyboard')
  const services=()=>local('Meine Dienste','services','Wähle die Abos für deine Film- und Serienvorschläge.','star')
  const apps=()=>local('Apps anordnen','apps','Blende Apps ein oder aus und ändere ihre Reihenfolge.','menu')
  const privacy=()=>local('Datenverbrauch','privacy','Sieh dir Bilddaten und Cache-Treffer von SchleimOS an.','shield')
  const lite=()=>toggle('Datensparmodus','lite','Lädt kleinere Bilder und stoppt automatische Trailer.','shield')
  const motion=()=>toggle('Animationsstil','motion','Adaptiv passt sich der Leistung an. Flüssig zeigt alle Übergänge, Schnell kürzt sie, Aus wechselt direkt.','play')
  const preload=()=>local('Vorladen','preload','Automatisch folgt Richtung und Tempo. Sparsam lädt weniger im Voraus, Erweitert mehr Reihen.','quick')
  const contrast=()=>toggle('Stärkerer Kontrast','contrast','Hebt Texte und Bedienelemente in SchleimOS hervor.','eye')
  const clicks=()=>toggle('Klicktöne','sound','Gibt beim Navigieren in SchleimOS einen kurzen Ton aus.','quick','clicks')
  const startup=()=>toggle('Startklang','startupSound','Spielt beim Öffnen von SchleimOS den Startklang.','play','sound')
  const parental=()=>system('Kindersicherung','parental','Wähle in den Benutzereinstellungen die Kindersicherung.','shield')
  const inputs=()=>detail('Eingabegeräte',info.inputs,'Diese Geräte erkennt der Stick derzeit.','keyboard')
  const device=()=>link('Geräteinformationen','device','Modell, Softwareversionen und Bildschirm.','info',info.model)
  const network=()=>link('Netzwerkdetails','network','Verbindung, lokale IP-Adresse und DNS-Server.','info',info.network)
  const audio=()=>link('Ton und Lautstärke','audio','SchleimOS-Klänge und Audioausgabe.','play',info.volume)
  const mirror=()=>link('Bildschirm übertragen','mirror','AirScreen oder die Bildschirmspiegelung von Fire OS.','clip')
  switch(id){
   case 0:return page('Netzwerk',
    network(),
    detail('IP-Adresse',info.ip,'Lokale IPv4-Adresse dieses Sticks.'),
    lite(),privacy(),
    system('WLAN auswählen','wifi','Öffnet die Netzwerkauswahl auf dem Fire TV.'))
   case 'network':return page('Netzwerkdetails',
    detail('Verbindung',info.network,'Aktuell verwendeter Netzwerktyp.'),
    detail('IP-Adresse',info.ip,'Die lokale IPv4-Adresse kann sich beim Neuverbinden ändern.'),
    detail('DNS-Server',info.dns,'Vom Netzwerk gemeldete Server. Ein Werbefilter lässt sich daran allein nicht erkennen.'),
    refresh(),
    system('Netzwerk ändern','wifi','Öffnet die Netzwerkeinstellungen auf dem Fire TV.'))
   case 1:return page('Mein Fire TV',
    device(),
    link('Speicher','storage','Freien Platz prüfen und Cache verwalten.','info',info.storage),
    toggle('Bei Neustart öffnen','boot','Startet SchleimOS beim Hochfahren, sofern Fire OS es erlaubt.','play'),
    ...(info.returnHome?[local('Home-Taste','returnHome','Kehrt von der Amazon-Startseite automatisch zu SchleimOS zurück. Aus pausiert den Dienst.','back',info.returnHome==='on')]:[]),
    system('Systemupdates','update','Wähle unter „Info“ die Suche nach Updates.'),
    system('Entwickleroptionen','developer','Hier findest du auf unterstützten Geräten das ADB-Debugging.','shield'))
   case 'device':return page('Geräteinformationen',
    detail('Modell',info.model,'Modellkennung des Fire TV.'),
    detail('System-Build',info.build,'Kennung der installierten Systemsoftware.'),
    detail('Android-Basis',info.android,'Android-Version und API-Level des Sticks.'),
    detail('SchleimOS',info.version||'4.5.3','Version der installierten Oberfläche.'),
    detail('Bildschirm',info.display,'Aktuelle Auflösung und Bildwiederholrate.','eye'),
    refresh())
   case 'storage':return page('Speicher',
    detail('Interner Speicher',info.storage,'Verfügbarer Platz auf dem Stick.'),
    local('SchleimOS-Cache','privacy','Unter „Cache leeren“ entfernst du zwischengespeicherte Daten.','erase'),
    refresh(),
    system('Installierte Apps','apps','Wähle eine App aus, um ihren Speicherverbrauch zu prüfen.'),
    system('Speicher verwalten','storage','Öffnet die Speicheroptionen des Fire TV.'))
   case 2:return page('Konto und Profile',
    services(),apps(),
    detail('Streaming-Konten','In den Apps','Melde dich bei jedem Anbieter in seiner eigenen App an.','shield'),
    parental(),
    system('Amazon-Konto und Profile','account','Verwalte deine Anmeldung und die Profile auf dem Fire TV.'))
   case 4:return page('Töne und Bildschirm',
    link('Bildschirm','display','Auflösung, Kontrast und Bildschirmschoner.','eye',info.display),
    audio(),mirror(),motion(),preload(),contrast(),
    link('Leistungsprofil','profiles','Wähle, wie SchleimOS die Grafik an die Leistung des Sticks anpasst.','quick',Quality.names[Quality.profile()]))
   case 'profiles':{
    const descriptions={
     balanced:'Passt Effekte und Vorladen automatisch an. Bei ruhigem Bild kehrt die volle Qualität zurück.',
     ultra:'Volle Effekte und Vorschauen gemäß deinen Einstellungen. Kann bei schnellem Blättern ruckeln.',
     performance:'Direkte Wechsel ohne Unschärfe, Kamerafahrten oder automatische Trailer. Poster bleiben scharf.',
     eco:'Lädt kleinere Bilder, pausiert Hintergrundeffekte und zeigt den Schoner mit ruhiger Uhr.'
    }
    return page('Leistungsprofil',...Object.keys(descriptions).map(id=>
     local(Quality.names[id],'profile:'+id,descriptions[id],'quick',id===Quality.profile()?'Aktiv':'')))
   }
   case 'display':return page('Bildschirm',
    detail('Aktuelle Ausgabe',info.display,'Auflösung und Bildwiederholrate der Anzeige.','eye'),
    local('Bildschirmschoner','ambient','Mit OK wechselst du die Wartezeit in SchleimOS.','moon',prefs.delay?prefs.delay+' Min.':'Aus'),
    contrast(),motion(),preload(),
    system('Videoausgabe','display','Wähle in „Töne und Bildschirm“ die Anzeigeeinstellungen.','eye'))
   case 'audio':return page('Ton und Lautstärke',
    detail('Medienlautstärke',info.volume,'Der Pegel am Fernseher kann abweichen.'),
    clicks(),startup(),
    system('Audioausgabe','audio','Öffnet die Tonoptionen des Fire TV.'),
    system('Bluetooth-Kopfhörer','bluetooth','Wähle in Fire OS die anderen Bluetooth-Geräte.'))
   case 'mirror':return page('Bildschirm übertragen',
    local('AirScreen öffnen','cast','Öffnet AirScreen, falls installiert, sonst deine Apps.','play'),
    network(),
    detail('Übertragung starten','Am Sender','Wähle auf Handy oder Computer den angezeigten Empfänger.','clip'),
    system('Bildschirmspiegelung','mirror','Wähle in „Töne und Bildschirm“ die Spiegelung, falls verfügbar.'))
   case 5:return page('Fernbedienungen und Bluetooth',
    remote(),inputs(),
    detail('Bluetooth',info.bluetooth,'Status des Bluetooth-Adapters auf dem Stick.'),
    system('Fernbedienung oder Gamepad','controllers','Wähle den Gerätetyp, um ein neues Gerät zu koppeln.','add'),
    system('Weitere Bluetooth-Geräte','bluetooth','Verbinde Kopfhörer, Tastatur oder Maus.','add'))
   case 6:return page('Benutzereinstellungen',
    link('Sprache und Zeit','region','Systemsprache und Zeitzone prüfen.','info',info.locale),
    parental(),lite(),
    system('Datenschutz bei Amazon','privacy','Prüfe die Datenerfassung in den Fire-TV-Einstellungen.','shield'),
    system('Weitere Einstellungen','preferences','Öffnet die Benutzereinstellungen des Fire TV.'))
   case 'region':return page('Sprache und Zeit',
    detail('Sprache',info.locale,'Aktuelle Sprache des Systems.'),
    detail('Zeitzone',info.timezone,'Die Uhr von SchleimOS folgt der Systemzeit.'),
    system('Sprache ändern','language','Die Änderung gilt für Fire OS und unterstützte Apps.'),
    system('Zeitzone ändern','timezone','Wähle die Zeitzone in den Benutzereinstellungen.'))
   case 7:return page('Gerätesteuerung',
    inputs(),remote(),audio(),
    system('Fernseher und Soundbar','equipment','Richte die Steuerung von Lautstärke und Ein/Aus ein.'),
    system('HDMI-Gerätesteuerung','display','Suche in „Töne und Bildschirm“ nach HDMI-CEC.'))
   case 8:return page('Live-TV',
    apps(),
    detail('Live-Streams','In den Apps','Öffne in der App deines Senders den Bereich für Live-TV.','play'),
    parental(),
    system('Sender und Programmführer','live','Verwalte unterstützte Live-TV-Quellen auf dem Fire TV.'))
   case 9:return page('Benachrichtigungen',
    detail('Hinweise in SchleimOS','Kurz eingeblendet','Bestätigungen verschwinden nach wenigen Sekunden.'),
    clicks(),startup(),
    system('Hinweise von Apps','notifications','Prüfe, welche Apps dir auf dem Fire TV Meldungen zeigen dürfen.'))
   case 10:return page('Alexa',
    detail('Sprachsteuerung','Fire TV','Die Mikrofontaste gehört zur Sprachsteuerung von Fire OS.'),
    remote(),
    system('Alexa-Einstellungen','alexa','Öffnet die verfügbaren Alexa-Optionen auf deinem Fire TV.'),
    system('Amazon-Datenschutz','privacy','Prüfe die Datenschutzeinstellungen des Fire TV.','shield'))
   case 11:return page('Barrierefreiheit',
    contrast(),motion(),clicks(),remote(),
    system('Untertitel und VoiceView','accessibility','Öffnet die Bedienungshilfen des Fire TV.','eye'))
   case 12:return page('Hilfe',
    link('Fernbedienung verwenden','keys','Navigation, Schnellmenü und Direktstart.','keyboard'),
    network(),device(),
    link('Speicher prüfen','storage','Freien Platz prüfen und Cache verwalten.','info',info.storage),
    system('Fire-TV-Hilfe','help','Öffnet die Hilfe von Amazon auf dem Stick.','info'))
   case 'keys':return page('Fernbedienung verwenden',
    detail('Mediathek','Pfeil nach unten','Von der Startseite gelangst du direkt zu den Titeln.','enter'),
    detail('Details','OK','Öffnet die Detailseite des gewählten Titels.'),
    detail('Schnellmenü','OK halten','Markiere einen Titel als gesehen oder merke ihn dir.','quick'),
    detail('Direktstart','Wiedergabe','Öffnet bei einem eindeutigen Angebot die Streaming-App.','play'),
    remote())
   default:return page('Einstellungen',device(),network(),remote(),refresh())
  }
 }
})()
