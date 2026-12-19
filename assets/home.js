'use strict'
const $=s=>document.querySelector(s), tv=window.Stick
let config={hidden:[],order:[],sound:true,motion:true,clicks:true,delay:2,lite:false,mascot:true,cinema:"scenes",boot:true,contrast:false}
try{Object.assign(config,JSON.parse(tv?tv.read():localStorage.schleim||'{}'))}catch(e){}
const demo=['Netflix','Prime Video','YouTube','Disney+','Spotify','ARD Mediathek','ZDF','Joyn','Plex','Silk','Twitch','WOW']
const colors=['#190f19','#095aac','#fff','#10328e','#1ed760','#064d9d','#fc8600','#141523','#25252a','#167788','#7135c6','#2852a5']
const tone=new Audio('start.wav')
tone.preload='none'
function play(){tone.currentTime=0;tone.play().catch(()=>{$('#status').textContent='OK für Klangvorschau';document.addEventListener('keydown',()=>{tone.play().catch(()=>{});$('#status').textContent='Vorschau'},{once:true})})}
let all=[],visible=[],pos=0,edit=false,row=0,start=0,apps=false,nav=-1,hero=0,titles=[],requestNo=0
function save(){
 const json=JSON.stringify(config)
 if(tv)tv.save(json)
 else try{localStorage.schleim=json}catch(e){}
}
function time(){
 let d=new Date()
 $('#clock').textContent=d.toTimeString().slice(0,5)
 $('#date').textContent=d.toLocaleDateString('de-DE',{weekday:'long',day:'numeric',month:'long'})
}
setInterval(()=>{if(apps&&!document.hidden)time()},15000)

const homeNav=['find','saved','apps','cast','gear'],appNav=['backHome','browser','store','gear']
const navIds=()=>apps?appNav:homeNav
const delays=[0,2,5,10,15]
let panel='main',restoreApp
const previewNames={scenes:'Szenen',trailer:'Trailer',off:'Aus',still:'Kamerafahrt'}
function preferences(){
 if(config.lite&&!window.configLite)SearchUI.releaseRow()
 window.configLite=config.lite
 document.body.classList.toggle('highContrast',config.contrast)
 document.body.classList.toggle('still',!config.motion)
 Mascot.enable(config.mascot)
 Cinema.mode(!config.motion?'off':config.lite&&config.cinema!=='off'?'still':config.cinema)
}
preferences()
Ambient.setDelay(config.delay)
function refresh(){
 const old=visible[pos]
 all=tv?JSON.parse(tv.apps()):demo.map((name,i)=>({name,id:name,color:colors[i]}))
 Library.appList(all.map(a=>a.id))
 if(titles.length)Spotlight.update()
 function rank(a){
  const n=config.order.indexOf(a.id)
  if(n>=0)return n
  const i=demo.findIndex(s=>a.name.toLowerCase().includes(s.toLowerCase()))
  return config.order.length+(i<0?100:i)
 }
 all.sort((a,b)=>rank(a)-rank(b)||a.name.localeCompare(b.name))
 if(panel==='apps')row=Math.min(row,all.length)
 visible=all.filter(a=>!config.hidden.includes(a.id))
 if(restoreApp!=null&&all.length){
  pos=Math.max(0,visible.findIndex(a=>a.id===restoreApp))
  restoreApp=null
  nav=visible.length?restoreNav:3
 }else if(old)pos=Math.max(0,visible.findIndex(a=>a.id===old.id))
 if(apps)render()
 if(edit)options()
}
async function refreshHome(){
 const id=++requestNo
 try{
  const results=await Library.list('popular')
  if(id!==requestNo||apps)return
  const same=results.length&&results.length===titles.length&&results.slice(0,5).every((item,i)=>titles[i]===item)
  titles=results
  if(!titles.length)throw Error()
  if(same){Spotlight.update();resumeCinema()}
  else {Spotlight.show(titles);SearchUI.warmHome(titles)}
  Spotlight.focus(nav<0?hero:-1)
 }catch(e){
  if(id!==requestNo||apps)return
  titles=[]
  Spotlight.problem(tv?'Katalog nicht erreichbar. OK zum Wiederholen oder ↑ für deine Apps.':'Die Mediathek lädt auf dem Fire TV. Über ↑ erreichst du die Apps.')
 }
}
function heroAction(which){
 if(!titles.length){refreshHome();return}
 hero=which;nav=-1;paint()
 if(hero===0)Details.open(titles[0])
 else {Library.toggle(titles[0]);Spotlight.update()}
}
function element(parent,cls,label){
 const el=document.createElement('div')
 el.className=cls;el.textContent=label||'';parent.appendChild(el);return el
}
function render(){
 document.body.classList.toggle('open',edit)
 document.body.classList.toggle('still',!config.motion)
 visible=all.filter(a=>!config.hidden.includes(a.id))
 if(!visible.length)nav=3
 pos=Math.max(0,Math.min(pos,visible.length-1))
 const grid=$('#grid');grid.textContent=''
 visible.forEach((app,i)=>{
  const tile=element(grid,'tile')
  if(app.banner){
   tile.style.backgroundImage='url("'+app.banner+'")'
   tile.style.backgroundSize='cover'
   tile.onclick=()=>{nav=-1;pos=i;key(23)}
   return
  }
  if(app.icon){let icon=new Image();icon.src=app.icon;tile.appendChild(icon)}
  if(app.color){
   tile.style.background=app.color
   tile.style.color=app.name==='Netflix'?'#ff243c':['YouTube','Spotify'].includes(app.name)?'#10131b':'white'
   tile.style.fontWeight='bold'
   tile.style.fontSize='2vw'
   tile.textContent=app.name==='Netflix'?'NETFLIX':app.name
  }else{
   const name=document.createElement('span');name.textContent=app.name;tile.appendChild(name)
  }
  tile.onclick=()=>{nav=-1;pos=i;key(23)}
 })
 if(!visible.length)element(grid,'',all.length?'Unter Einstellungen kannst du Apps einblenden.':'Keine startbaren Apps gefunden.')
 focusTile()
 if(edit)options()
}
function focusTile(){
 const current=nav<0?visible[pos]:null
 $('#count').textContent=current?(pos+1)+' / '+visible.length:''
 $('#status').textContent=(tv?'':'Vorschau   ·   ')+(current?current.name:'')
 const last=$('.tile.focus'),next=current?$('#grid').children[pos]:null
 if(last!==next){
  if(last)last.classList.remove('focus')
  if(next)next.classList.add('focus')
 }
 $('#grid').style.transform='translateY(-'+Math.max(0,Math.floor(pos/5)-1)*10.74+'vw)'
 GridFocus.sync()
}

function paint(){
 const selected=navIds()[nav]
 document.querySelectorAll('nav button').forEach(el=>el.classList.toggle('focus',el.id===selected))
 if(apps)focusTile()
 else Spotlight.focus(nav<0?hero:-1)
 if(selected)Lens.move(document.getElementById(selected))
 if(!apps)GridFocus.sync()
}
function showApps(value){
 apps=value
 document.body.classList.toggle('apps',apps)
 if(apps){Cinema.stop();time();nav=-1;pos=0;render()}
 else {restoreApp=null;nav=2;$('#grid').textContent='';refreshHome()}
 paint()
}
function openNav(id){
 switch(id){
  case 'find':SearchUI.open();break
  case 'saved':Shelf.open('saved');break
  case 'apps':showApps(true);break
  case 'cast':if(tv&&all.some(a=>a.id==='com.ionitech.airscreen'))tv.launch('com.ionitech.airscreen');else showApps(true);break
  case 'backHome':showApps(false);break
  case 'gear':settings(true);break
  default:if(tv)tv.shortcut(id)
 }
}
function settings(on){
 if(on&&!TVSettings.open)return OptionalView.settings()
 SystemPanels.close()
 edit=false
 document.body.classList.remove('open')
 if(on){Cinema.stop();TVSettings.open()}
 else {TVSettings.close();if(apps)render();paint();resumeCinema()}
}
function selectSetting(i){
 if(i===-2){settings(true);return}
 if(i<0){settings(false);return}
 TVSettings.close()
 if(![3,13,14].includes(i)){
  return SystemPanels.open(i)
 }
 panel=i===3?'apps':i===13?'main':'safety'
 edit=true;row=start=0
 document.body.classList.add('open')
 options()
}
function readDeviceInfo(){
 try{return tv&&tv.deviceInfo?JSON.parse(tv.deviceInfo()):{}}catch(e){return {}}
}
function settingLeaf(name){
 if(tv&&tv.openSetting)tv.openSetting(name)
 else Safety.notice('Diese Einstellung ist auf dem Fire TV verfügbar.')
}
function settingAction(name){
 switch(name){
  case 'refresh':return SystemPanels.refresh()
  case 'returnHome':
   if(tv&&tv.toggleHomeReturn)tv.toggleHomeReturn()
   return SystemPanels.refresh()
  case 'privacy':return Safety.open('privacy')
  case 'remote':return openPairing()
  case 'services':SystemPanels.suspend();return Shelf.open('providers',true)
  case 'apps':SystemPanels.suspend();return selectSetting(3)
  case 'cast':
   if(tv&&all.some(a=>a.id==='com.ionitech.airscreen'))return tv.launch('com.ionitech.airscreen')
   settings(false);return showApps(true)
  case 'sound':config.clicks=!config.clicks;break
  case 'startupSound':config.sound=!config.sound;if(config.sound)play();else tone.pause();break
  case 'ambient':
   config.delay=delays[(delays.indexOf(config.delay)+1)%delays.length]
   Ambient.setDelay(config.delay);break
  case 'motion':case 'lite':case 'contrast':case 'boot':
   config[name]=!config[name];break
  default:return
 }
 save();preferences();SystemPanels.refresh(false)
}
function refreshSettings(){
 if(edit)options()
 if(SystemPanels.active)SystemPanels.refresh(false)
}
function menuItems(){
 if(panel==='apps')return [...all.map(a=>[a.name,!config.hidden.includes(a.id)]),['Apps verwalten · Fire OS','›']]
 if(panel==='safety')return [['Datenschutz-Dashboard','›'],['Datensparmodus',config.lite],['Handy verbinden','›'],['Sicherung & Updates','›']]
 return [
  ['Meine Dienste',Library.selected().length||'Alle'],['Handy verbinden','›'],
  ['Bildschirmschoner',config.delay?config.delay+' Min.':'Aus'],['Schoner starten','›'],
  ['Klicktöne',config.clicks],['Startklang',config.sound],['Animationen',config.motion],
  ['Cinematic Preview',previewNames[config.cinema]],['Schleim-Maskottchen',config.mascot],
  ['Datensparmodus',config.lite],['Bei Stick-Neustart öffnen',config.boot],
  ['Amazon-Startseite','›']]
}
function options(moving=false){
 const box=$('#options'),previousStart=start
 const items=menuItems(),count=8
 start=Math.max(0,Math.min(start,row,items.length-count))
 if(row>=start+count)start=row-count+1
 if(!moving)$('aside h1').textContent=panel==='apps'?'Apps':panel==='main'?'SchleimOS':'Datenschutz & Backup'
 Ice.hint($('aside p'),panel==='apps'?'OK · Sichtbarkeit     ← → · Reihenfolge     ↩ · Zurück':
 panel==='safety'?'Sicherung und APK-Prüfung über ein verbundenes Handy':
 row===2?'← → · Wartezeit einstellen':row===7?(config.lite?'Datensparmodus begrenzt die Vorschau.':'← → · Trailer laden nach 4,5 s von YouTube.'):
 row===9?'Kleinere Bilder und keine automatischen Trailer.':
 row===10?'Gilt beim Neustart, sofern Fire OS es erlaubt.':
 row===11?'OK öffnet die ursprüngliche Fire-TV-Oberfläche.':'OK · Auswählen       ↩ · Zurück')
 if(moving&&start===previousStart&&box.children[row-start]){
  const prev=box.querySelector('.focus'),next=box.children[row-start]
  if(prev!==next){
   if(prev)prev.classList.remove('focus')
   next.classList.add('focus')
   Lens.move(next)
  }
  return
 }
 box.textContent=''
 items.slice(start,start+count).forEach(([name,on],i)=>{
  const at=start+i,isApp=panel==='apps'&&at<all.length
  const el=element(box,'row'+(at===row?' focus':'')+(isApp?' appConfig':''))
  const label=document.createElement('span');label.textContent=name;el.appendChild(label)
  if(isApp)for(const dir of [-1,1]){
   const arrow=element(el,'arrange')
   Ice.add(arrow,dir===-1?'shift':'enter')
   arrow.setAttribute('aria-label',dir===-1?'Nach oben':'Nach unten')
   arrow.onclick=e=>{e.stopPropagation();row=at;settingKey(dir===-1?21:22)}
  }
  const status=document.createElement('span')
  status.textContent=typeof on==='boolean'?on?'An':'Aus':on
  if(on===true)status.className='yes'
  if(on==='›'){status.className='disclosure';status.textContent='';Ice.add(status,'arrow')}
  el.appendChild(status)
  el.onclick=()=>{row=at;key(23)}
 })
 Lens.move(box.querySelector('.focus'))
}
function settingKey(k){
 if(k===4||k===82){
  edit=false;document.body.classList.remove('open')
  if(!SystemPanels.resume())settings(true)
  return
 }
 if(k===19||k===20){row=Math.max(0,Math.min(menuItems().length-1,row+(k===19?-1:1)));options(true);return}
 if(k!==23&&k!==21&&k!==22)return
 const dir=k===21?-1:1
 if(panel==='apps'){
  if(row===all.length){if(k===23)settingLeaf('apps');return}
  if(k===23){
   const id=all[row].id
   config.hidden=config.hidden.includes(id)?config.hidden.filter(x=>x!==id):config.hidden.concat(id)
  }else{
   const next=row+dir
   if(next<0||next>=all.length)return
   all.splice(next,0,all.splice(row,1)[0]);row=next;config.order=all.map(a=>a.id)
  }
  if(apps)render()
 }else if(panel==='safety'){
  if(k!==23)return
  if(row===0)return Safety.open('privacy')
  if(row===1)config.lite=!config.lite
  if(row===2)return openPairing()
  if(row===3)return Safety.open('backup')
 }else if(row===2){
  config.delay=delays[(delays.indexOf(config.delay)+dir+delays.length)%delays.length]
  Ambient.setDelay(config.delay)
 }else if(row===7){
  const modes=Object.keys(previewNames)
  config.cinema=modes[(modes.indexOf(config.cinema)+dir+modes.length)%modes.length]
 }else if(k===23){
  if(row===0){settings(false);Shelf.open('providers',true);return}
  if(row===1){openPairing();return}
  if(row===3){settings(false);Ambient.start();return}
  if(row===4)config.clicks=!config.clicks
  if(row===5){config.sound=!config.sound;if(config.sound)play();else tone.pause()}
  if(row===6){config.motion=!config.motion;document.body.classList.toggle('still',!config.motion)}
  if(row===8)config.mascot=!config.mascot
  if(row===9)config.lite=!config.lite
  if(row===10)config.boot=!config.boot
  if(row===11){
   if(tv&&tv.amazonHome){settings(false);tv.amazonHome()}
   else Safety.notice('Auf dem Fire TV verfügbar.')
   return
  }
 }
 save();preferences();options()
}

function openPairing(){
 if(Pairing.open)Pairing.open()
 else OptionalView.pairing()
}
function resetViews(){
 OptionalView.cancel()
 if(QuickMenu.active)QuickMenu.close()
 SystemPanels.close()
 if(TVSettings.active)settings(false)
 if(Details.active)Details.close()
 if(SearchUI.active)SearchUI.key(4)
 if(Shelf.active)Shelf.close()
 if(edit)settings(false)
}
function returnHome(resume=true){
 if(Safety.active)Safety.close()
 if(Safety.active)return
 if(Pairing.active)Pairing.close()
 Ambient.activity()
 resetViews()
 if(apps)showApps(false)
 nav=-1;hero=0;paint();if(resume)resumeCinema()
}
function resumeHome(returning,hdmiLost,updated,rotate){
 if(returning)returnHome(false)
 if(!hdmiLost){
  Ambient.resume()
  if(!returning)Ambient.activity()
 }
 if(apps)time()
 GridFocus.rebind?.()
 requestAnimationFrame(()=>{
  if(document.hidden)return
  if(updated)refresh()
  if(SystemPanels.active)SystemPanels.refresh()
  if(!hdmiLost)resumeCinema()
  if(rotate)nextScene()
 })
}
function phoneSearch(q){
 if(Pairing.active)return
 Ambient.activity()
 if(!SearchUI.active||Details.active||QuickMenu.active)resetViews()
 SearchUI.setText(q)
}
let lastArrowTime=-Infinity,navIdle
function navigationActivity(){
 const now=performance.now()
 if(now-lastArrowTime<160||navIdle){
  if(!navIdle)document.body.classList.add('fastNav')
  clearTimeout(navIdle)
  navIdle=setTimeout(()=>{navIdle=null;document.body.classList.remove('fastNav')},200)
 }
 lastArrowTime=now
}
function key(k,nativeSound=false,kind,from,to,size){
 if(OptionalView.queue(k,nativeSound))return
 scheduleNavigation()
 if(!$('#intro').classList.contains('skip'))$('#intro').className='skip'
 if(Ambient.activity())return
 if(k===66)k=23
 if(k>=19&&k<=22)navigationActivity()
 if(!nativeSound&&config.clicks&&tv&&tv.click)tv.click(k===23)
 if(Safety.active){Safety.key(k);return}
 if(Pairing.active){Pairing.key(k);return}
 if(QuickMenu.active){QuickMenu.key(k);return}
 if(k>=19&&k<=22)Mascot.react('move',k)
 if(k===23)Mascot.react('click')
 if(TVSettings.active&&!(k>=100&&k<=103)){TVSettings.key(k);return}
 if(SystemPanels.active&&!(k>=100&&k<=103)){SystemPanels.key(k);return}
 if(k===104){QuickMenu.open();return}
 if(k>=100&&k<=103){
  resetViews()
  if(k===100)SearchUI.open()
  if(k===101||k===102)Shelf.open(k===101?'popular':'saved')
  if(k===103)Ambient.start()
  return
 }
 if(Details.active){Details.key(k);return}
 if(SearchUI.active){SearchUI.key(k);return}
 if(Shelf.active){Shelf.key(k,nativeSound,GridFocus.accept(kind,from,to,size)?to:null);return}
 if(edit){settingKey(k);return}
 if(k===82){settings(true);return}
 if(k===4){
  if(apps)showApps(false)
  else if(nav>=0||hero){nav=-1;hero=0;paint()}
  // Back at the root stays in SchleimOS. Only the settings shortcut opens Fire TV.
  return
 }
 if(nav>=0){
  if(k===21||k===22)nav=(nav+(k===21?-1:1)+navIds().length)%navIds().length
  if(k===20&&(!apps||visible.length))nav=-1
  if(k===23){openNav(navIds()[nav]);return}
 }else if(!apps){
  if(k===19)nav=0
  if(k===20){Shelf.open('popular',true);return}
  if(k===21||k===22)hero=k===21?0:1
  if(k===23){heroAction(hero);return}
  if((k===126||k===85)&&titles.length)Library.quick(titles[0])
 }else{
  if(GridFocus.accept(kind,from,to,size))pos=to
  else if(k===19){if(pos<5)nav=0;else pos-=5}
  else if(k===20&&(Math.floor(pos/5)+1)*5<visible.length)pos=Math.min(pos+5,visible.length-1)
  else if(k===21&&pos>0)pos--
  else if(k===22&&pos<visible.length-1)pos++
  if(k===23&&visible[pos]){
   if(tv)tv.launch(visible[pos].id)
   else $('#status').textContent=visible[pos].name+' öffnet sich auf dem Stick'
   return
  }
 }
 paint()
}
document.querySelectorAll('nav button').forEach(el=>el.onclick=()=>{if(TVSettings.active)settings(false);nav=navIds().indexOf(el.id);paint();key(23)})
document.addEventListener('keydown',e=>{
 if(e.ctrlKey&&e.key==='f'){e.preventDefault();key(100);return}
 if(e.key==='F1'){e.preventDefault();key(82);return}
 if(e.key==='Tab'){e.preventDefault();key(e.shiftKey?21:22);return}
 if(e.key==='F6'){e.preventDefault();key(104);return}
 const code={ArrowUp:19,ArrowDown:20,ArrowLeft:21,ArrowRight:22,Enter:23,Escape:4,Backspace:4,m:82,M:82,MediaPlay:126,MediaPlayPause:85,ContextMenu:82}[e.key]
 if(code){e.preventDefault();key(code)}else if(e.key.length===1&&!e.ctrlKey&&!e.metaKey)physicalText(e.key)
})
document.addEventListener('pointerdown',()=>Ambient.activity(),true)
document.body.classList.toggle('still',!config.motion)
function navigationState(){
 // Keep only a navigation anchor, never search text, dialogs or pairing data.
 return JSON.stringify({app:apps?(visible[pos]?.id||restoreApp||''):null,
  shelf:Shelf.anchor(),nav,hero})
}
let rememberTimer,restoreNav=-1
function rememberNavigation(){
 clearTimeout(rememberTimer)
 if(tv?.rememberNavigation)tv.rememberNavigation(navigationState())
}
function scheduleNavigation(){
 if(!tv?.rememberNavigation)return
 clearTimeout(rememberTimer)
 rememberTimer=setTimeout(rememberNavigation,250)
}
document.addEventListener('click',scheduleNavigation,true)
function startHome(){
 GridFocus.start?.()
 let state
 if(tv?.takeNavigation){
  try{state=JSON.parse(tv.takeNavigation())}catch(e){}
 }
 if(state){
  $('#intro').className='skip'
  hero=state.hero===1?1:0
  if(typeof state.app==='string'){apps=true;restoreApp=state.app;document.body.classList.add('apps');time()}
  if(Number.isInteger(state.nav)&&navIds()[state.nav])nav=state.nav
  restoreNav=nav
 }else if(config.sound)play()
 refresh()
 paint()
 if(tv?.inputReady)tv.inputReady()
 if(state?.shelf)Shelf.restore(state.shelf)
 else if(!apps)refreshHome()
}
startHome()

