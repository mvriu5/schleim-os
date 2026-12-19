;(() => {
 const layer=document.createElement('div')
 layer.id='safetyTV'
 layer.setAttribute('role','dialog')
 layer.setAttribute('aria-modal','true')
 layer.setAttribute('aria-labelledby','safeTitle')
 const toast=document.createElement('div')
 toast.id='safeNotice'
 toast.setAttribute('role','status')
 let timer,toastTimer,mode,panel,rows,x,y,digits='',boxes,values,waiting,phase
 const api=window.Safety={active:false,open,close,key,restorePrompt,notice,type(text){
  if(phase!=='entry')return
  for(const digit of text)if(/[0-9]/.test(digit)){
   const pos=digit==='0'?10:Number(digit)-1
   rows[Math.floor(pos/3)][pos%3].click()
  }
 }}

 function request(action){
  try{
   const data=JSON.parse(window.Stick.safety(action))
   if(data&&typeof data==='object')return data
  }catch(e){}
  return {state:'error',error:'Diese Funktion ist auf dem Gerät gerade nicht verfügbar.'}
 }
 function node(parent,cls,text){
  const el=document.createElement('div')
  el.className='safe-'+cls
  if(text!=null)el.textContent=text
  parent.appendChild(el)
  return el
 }
 function notice(text){
  clearTimeout(toastTimer)
  toast.textContent=text
  document.body.appendChild(toast)
  toastTimer=setTimeout(()=>toast.remove(),3600)
 }
 function show(title,description){
  clearInterval(timer)
  layer.textContent=''
  rows=[]
  x=y=0
  panel=node(layer,'panel')
  node(panel,'eyebrow',mode==='privacy'?'SchleimOS   /   Datenschutz':'SchleimOS   /   Datensicherung')
  const heading=node(panel,'title',title)
  heading.id='safeTitle'
  heading.setAttribute('role','heading')
  heading.setAttribute('aria-level','1')
  if(description)node(panel,'text',description)
 }
 function select(j,i){
  const old=layer.querySelector('.safe-lit')
  if(old)old.classList.remove('safe-lit')
  y=Math.max(0,Math.min(rows.length-1,j))
  x=Math.max(0,Math.min(rows[y].length-1,i))
  rows[y][x].classList.add('safe-lit')
 }
 function buttons(choices,parent=panel){
  const line=node(parent,'line')
  const j=rows.length
  rows.push(choices.map(([text,callback],i)=>{
   const button=node(line,'key',text==='⌫'?'':text)
   if(text==='⌫'){window.Ice.add(button,'erase');button.setAttribute('aria-label','Zeichen löschen')}
   button.setAttribute('role','button')
   button.onclick=()=>{select(j,i);callback()}
   return button
  }))
  if(!j)select(0,0)
 }
 function close(){
  if(!api.active||phase==='importing')return
  clearInterval(timer)
  request('cancel')
  digits=''
  rows=boxes=values=panel=null
  phase=mode=''
  layer.textContent=''
  layer.remove()
  api.active=false
 }
 function key(k){
  if(!api.active)return false
  if(k===67&&phase==='entry'){rows[3][0].click();return true}
  if(k===4){
   if(phase==='confirm')entry()
   else if(phase==='clearing')privacy()
   else close()
  }else if(rows.length){
   if(k===19||k===20)select(y+(k===19?-1:1),x)
   if(k===21||k===22)select(y,x+(k===21?-1:1))
   if(k===23||k===66)rows[y][x].click()
  }
  return true
 }
 function open(which){
  if(api.active)return
  document.body.appendChild(layer)
  mode=which
  api.active=true
  if(mode==='privacy')privacy()
  else status(request('stats'))
 }
 function restorePrompt(){
  if(phase==='importing'||phase==='entry'||phase==='confirm')return
  if(!api.active){
   document.body.appendChild(layer)
   api.active=true
  }
  mode='backup'
  digits=''
  entry()
 }
 function groups(parent){
  const strip=node(parent,'strip')
  return [0,1,2,3].map(()=>node(strip,'group'))
 }
 function drawDigits(){
  boxes.forEach((box,i)=>{
   box.textContent=(digits+'························').slice(i*6,i*6+6)
   box.classList.toggle('safe-next',i===Math.floor(digits.length/6))
  })
 }
 function entry(){
  phase='entry'
  show('Code eingeben')
  const body=node(panel,'entry')
  const left=node(body,'left')
  node(left,'text','Gib die 24 Ziffern deiner Sicherung mit der TV-Fernbedienung ein.')
  boxes=groups(left)
  node(left,'hint','Zurück bricht die Wiederherstellung ab.')
  const pad=node(body,'pad')
  function digit(n){
   if(digits.length>=24)return
   digits+=n
   drawDigits()
   if(digits.length===24)select(3,2)
  }
  const num=n=>[String(n),()=>digit(n)]
  for(let n=1;n<10;n+=3)buttons([num(n),num(n+1),num(n+2)],pad)
  buttons([['⌫',()=>{digits=digits.slice(0,-1);drawDigits()}],num(0),['Weiter',()=>{
   if(digits.length===24)confirmRestore()
   else notice('Der Code muss 24 Ziffern haben.')
  }]],pad)
  rows[3][0].setAttribute('aria-label','Letzte Ziffer löschen')
  drawDigits()
 }
 function confirmRestore(){
  phase='confirm'
  show('Sicherung wiederherstellen?','Die Daten aus der Sicherung ersetzen deine aktuellen SchleimOS-Einstellungen und deine persönliche Bibliothek. Fahre nur fort, wenn du diese Datei selbst ausgewählt hast.')
  buttons([['Zurück',entry],['Wiederherstellen',()=>{
   const result=request('import:'+digits)
   digits=''
   phase='importing'
   status(result)
  }]])
 }
 function watch(){
  timer=setInterval(()=>{
   const data=request('stats')
   if(data.state!==phase||data.error||data.paired!==waiting)status(data)
  },1000)
 }
 function status(data){
  waiting=data.paired
  const previous=phase
  phase=data.state||'idle'
  if(phase==='error'||data.error){
   phase='error'
   show('Vorgang fehlgeschlagen',data.error||'Bitte versuche es erneut.')
   buttons([['Schließen',close]])
  }else if(phase==='upload'){
   restorePrompt()
  }else if(phase==='importing'||phase==='encrypting'){
   const importing=phase==='importing'
   show(importing?'Sicherung wird geladen …':'Sicherung wird verschlüsselt …','Lass SchleimOS geöffnet, bis der Vorgang abgeschlossen ist.')
   if(!importing)buttons([['Abbrechen',close]])
   watch()
  }else if(phase==='ready'){
   const code=String(data.code||'').replace(/\s/g,'')
   if(!/^\d{24}$/.test(code)){
    show('Kein gültiger Sicherungscode','Erstelle eine neue Sicherung.')
   }else{
    show('Sicherung bereit','Speichere die verschlüsselte Datei auf der Fernbedienungs-Webseite deines gekoppelten Handys.')
    groups(panel).forEach((el,i)=>{el.textContent=code.slice(6*i,6*i+6)})
    node(panel,'text','Notiere diesen Code getrennt von der Datei. Er verschwindet beim Schließen. Ohne ihn kannst du die Sicherung nicht wiederherstellen.')
   }
   buttons([['Schließen',close]])
  }else if(previous==='importing'){
   show('Sicherung wiederhergestellt','Deine Daten wurden übernommen.')
   buttons([['Fertig',close]])
  }else if(!data.paired){
   show('Handy verbinden','Öffne in den Einstellungen „Handy verbinden“. Mit dem gekoppelten Handy kannst du eine Sicherung speichern, wiederherstellen oder eine lokale APK auf ein Update prüfen.')
   buttons([['Zurück',close]])
   watch()
  }else{
   show('Sichern und wiederherstellen','Erstelle eine verschlüsselte Kopie deiner Einstellungen und deiner Bibliothek. Der Code erscheint nur auf diesem Fernseher.')
   node(panel,'note','Zum Wiederherstellen wählst du die Sicherungsdatei auf der Fernbedienungs-Webseite deines Handys aus. Dort kannst du auch eine lokale APK auf ein Update prüfen.')
   buttons([['Sicherung erstellen',()=>status(request('export'))],['Zurück',close]])
   watch()
  }
 }

 function bytes(n){
  let unit=0
  while(n>=1000&&unit<3){unit++;n/=1000}
  return n.toLocaleString('de-DE',{maximumFractionDigits:unit?2:0})+' '+['B','kB','MB','GB'][unit]
 }
 function metrics(data){
  const number=key=>Number.isFinite(data[key])?data[key].toLocaleString('de-DE'):'–'
  const counts=[
   Number.isFinite(data.networkBytes)?bytes(data.networkBytes):'–',
   number('hits')+' / '+number('requests'),
   number('catalogHits')+' / '+number('catalogRequests'),
   number('searches'),number('trailers')
  ]
  values.forEach((v,i)=>{if(v.textContent!==counts[i])v.textContent=counts[i]})
 }
 function privacy(){
  phase='privacy'
  const data=request('stats')
  show('Daten seit App-Start',data.error||'Die Zähler erfassen nur SchleimOS. Bei Bildern und Katalog steht die Zahl der Cache-Treffer vor der Gesamtzahl der Anfragen.'+(data.lite?' Der Datensparmodus lädt kleinere Bilder.':''))
  const grid=node(panel,'metrics')
  values=['Bilddaten im Netz','Bildanfragen','Katalog','Suchen','Trailer'].map(label=>{
   const cell=node(grid,'cell')
   const value=node(cell,'value')
   node(cell,'caption',label)
   return value
  })
  metrics(data)
  const engine=window.TitleRanking?.backend==='wasm'?'Rust und JavaScript':'JavaScript'
  const index=data.indexEngine?' Lokaler Suchindex mit SQLite und '+data.indexEngine+'.':''
  node(panel,'note','Empfehlungen entstehen lokal mit '+engine+'.'+index+' JustWatch liefert Katalog und Bilder und erhält deine Suchbegriffe. Trailer können Cinemeta und YouTube aufrufen. Streaming-Apps und Fire OS verwalten ihre Daten selbst.')
  buttons([['Zurück',close],['Cache leeren',()=>{
   phase='clearing'
   show('Cache leeren?','SchleimOS muss zwischengespeicherte Daten bei Bedarf neu laden.')
   buttons([['Abbrechen',privacy],['Cache leeren',()=>{
    const result=request('clear')
    privacy()
    notice(result.error||'Cache geleert')
   }]])
  }]])
  timer=setInterval(()=>metrics(request('stats')),1000)
 }
})()
