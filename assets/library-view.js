;(() => {
 const tabs=[
  ['popular','Entdecken'],['new','Neu'],['movies','Filme'],['shows','Serien'],
  ['saved','Merkliste'],['recommended','Für dich'],['providers','Meine Dienste'],['search','Suche']
 ]
 function node(parent,cls,text=''){
  const el=document.createElement('div')
  el.className=cls
  el.textContent=text
  parent.appendChild(el)
  return el
 }
 const root=node(document.body,'')
 root.id='shelf'
 root.hidden=true
 const preview=Library.preview(root)
 const bar=node(root,'shBar')
 const glass=node(bar,'shGlass')
 const lead=node(root,'shLead')
 const title=node(lead,'shTitle')
 const caption=node(lead,'shCaption')
 const stage=node(root,'shStage')
 const track=node(stage,'shTrack')
 const skeletons=node(stage,'shSkeletons')
 skeletons.setAttribute('aria-hidden','true')
 for(let i=0;i<10;i++)node(skeletons,'shSkeleton')
 const message=node(root,'shMessage')
 const foot=node(root,'shFoot')
 const help=node(foot,'shHelp')
 const buttons=tabs.map(([id,text],index)=>{
  const btn=node(glass,'shTab',text)
  if(id==='search'){
   btn.replaceChildren()
   window.Ice.add(btn,'search')
   btn.setAttribute('aria-label',text)
  }
  btn.onclick=()=>{select(index,true);if(id==='search')SearchUI.open()}
  return btn
 })
 let tab=0, cursor=0, index=0, browse=false, items=[], ticket=0, timer, waiting=false, failed=false
 let lastMove=-Infinity,settle,rapid=false
 function settleMotion(){
  rapid=false
  root.classList.remove('shRapid')
 }
 function motion(){
  const now=performance.now()
  if(now-lastMove<175){
   if(!rapid)root.classList.add('shRapid')
   rapid=true
   clearTimeout(settle)
   settle=setTimeout(settleMotion,185)
  }
  lastMove=now
 }
 let picked,focused,lit,lastHint,posters,providerCards=false
 const visited=new Set()
 const mode=()=>tabs[tab][0]
 const services=()=>mode()==='providers'
 const columns=()=>services()?4:5
 const empty=()=>{
  if(mode()==='saved')return 'Noch keine Titel gemerkt. Öffne einen Film oder eine Serie und wähle die Merkliste.'
  if(mode()==='recommended')return 'Bewerte Filme und Serien für persönliche Empfehlungen auf diesem Gerät.'
  if(services())return 'Keine Dienste verfügbar.'
  return Library.selected().length?'Keine passenden Titel. Ändere die Auswahl unter „Meine Dienste“.':'Aktuell keine Titel verfügbar.'
 }
 function text(el,value){
  if(el.textContent!==value)el.textContent=value
 }
 function poster(i){
  const card=node(track,'shPoster')
  const fallback=node(card,'shFallback')
  const label=node(card,'shLabel')
  const name=node(label,'shName'),detail=node(label,'shDetail'),service=node(label,'shService')
  let mark,previous
  card.update=item=>{
   if(previous!==item){
    previous=item
    text(fallback,item.title)
    text(name,item.title)
    text(detail,[item.type,item.year].filter(Boolean).join(' · '))
    const providers=Library.serviceNames(item)
    text(service,providers.length?providers[0]+(providers.length>1?' +'+(providers.length-1):''):'Kein Angebot')
   }
   Library.posterBadge(card,item)
   if(Library.saved(item)){
    if(!mark){
     mark=node(card,'shMark')
     window.Ice.add(mark,'mark')
    }
   }else if(mark){mark.remove();mark=null}
  }
  card.onclick=()=>{if(items[i]){index=i;browse=true;paint();Details.open(items[i])}}
  return card
 }
 function provider(i){
  const card=node(track,'shProvider')
  const name=node(card,'shProviderName'),check=node(card,'shCheck')
  card.update=(item,selected)=>{
   text(name,item.name)
   const active=selected.includes(item.id)
   if(card.getAttribute('aria-pressed')===String(active))return
   card.classList.toggle('checked',active)
   if(active)window.Ice.add(check,'check')
   else check.replaceChildren()
   card.setAttribute('aria-pressed',String(active))
  }
  card.onclick=()=>{index=i;browse=true;toggleProvider()}
  return card
 }
 const cardAt=i=>track.children[i]
 function syncCards(){
  const providers=services()
  if(providers!==providerCards){track.textContent='';providerCards=providers}
  while(track.children.length>items.length)track.lastChild.remove()
  const selected=providers?Library.selected():null
  const make=providers?provider:poster
  items.forEach((item,i)=>(cardAt(i)||make(i)).update(item,selected))
 }
 function toggleProvider(){
  const chosen=Library.selected().slice()
  const id=items[index].id
  const p=chosen.indexOf(id)
  if(p<0)chosen.push(id)
  else chosen.splice(p,1)
  Library.setProviders(chosen)
  visited.clear()
  cardAt(index).update(items[index],chosen)
  paint()
 }
 function highlight(old,next,cls){
  if(old!==next){
   if(old)old.classList.remove(cls)
   if(next)next.classList.add(cls)
  }
  return next
 }
 function paint(){
  picked=highlight(picked,buttons[tab],'picked')
  focused=highlight(focused,!browse&&buttons[cursor],'lit')
  lit=highlight(lit,browse&&items.length&&cardAt(index),'lit')
  if(!browse)Lens.move(buttons[cursor])
  const row=Math.floor(index/columns())
  const scroll=services()?Math.max(0,Math.min(row,Math.ceil(items.length/4)-4)):row
  const transform='translate3d(0px, '+(-scroll*(services()?7.75:26.6))+'vw, 0px)'
  if(track.style.transform!==transform)track.style.transform=transform
  const current=items[index]
  preview(services()?null:current)
  text(title,!services()&&current?current.title:tabs[tab][1])
  let subtitle=''
  if(services()){
   subtitle='Wähle deine Abos. Ohne Auswahl siehst du alle Dienste. Keine automatische Kontoprüfung.'
  }else if(current){
   if(!posters)posters=SearchUI.posterWindow()
   posters.show(items,scroll,2,cardAt)
   const providers=Library.serviceNames(current)
   const genres=Array.isArray(current.genres)?current.genres.slice(0,2):[]
   subtitle=[current.type,current.year,...genres,...providers.slice(0,3)].filter(Boolean).join('   ·   ')
  }
  text(caption,subtitle)
  const hint=browse?(services()?'OK  Auswahl ändern':'OK  Details     ·     ▶  Öffnen     ·     ☰  Merkliste'):
   (cursor===tabs.length-1?'OK  Suche öffnen':failed?'OK  Erneut versuchen':'↓  Auswählen')
  if(lastHint!==hint){
   lastHint=hint
   window.Ice.hint(help,hint)
  }
 }
 function pending(active){
  root.classList.toggle('shPending',active)
  stage.setAttribute('aria-busy',String(active))
 }
 function load(retain=false,delay=false){
  clearTimeout(timer)
  timer=null
  const id=++ticket,category=mode()
  const previous=retain&&items[index]?items[index].id:null
  waiting=true;failed=false
  if(!retain||!items.length){
   if(posters)posters.reset()
   items=[];index=0
   track.style.transition='none'
   root.classList.toggle('shProviders',services())
   pending(!services())
   text(message,'')
   paint()
  }
  // When holding a direction skip building 30 cards for each passing tab.
  // A single cached selection or explicit OK/Down resolves immediately.
  if(delay&&!services()&&category!=='saved'&&(rapid||!visited.has(category))){
   timer=setTimeout(()=>resolveList(id,category,previous),rapid?95:55)
  }else resolveList(id,category,previous)
 }
 async function resolveList(id,category,previous){
  if(id!==ticket||!api.active)return
  timer=null
  try{
   const list=services()?Library.providers:await Library.list(category)
   if(id!==ticket||!api.active)return
   items=Array.isArray(list)?list:[]
   const next=previous===null?-1:items.findIndex(i=>i.id===previous)
   index=next<0?Math.max(0,Math.min(items.length-1,index)):next
   if(posters){
    if(items.length&&!services())posters.reset()
    else posters.clear()
   }
   syncCards()
   visited.add(category)
   text(message,items.length?'':empty())
  }catch(e){
   if(id!==ticket||!api.active)return
   failed=true;items=[];track.textContent=''
   if(posters)posters.clear()
   message.textContent='Die Mediathek ist gerade nicht erreichbar. Mit OK erneut versuchen.'
  }
  pending(false)
  waiting=false
  if(!items.length)browse=false
  paint()
  requestAnimationFrame(()=>{if(id===ticket)track.style.transition=''})
 }
 function select(i,now=false){
  cursor=i;browse=false
  if(i===tabs.length-1){paint();return}
  if(tab===i&&(items.length||waiting)&&!failed&&!(now&&timer)){paint();return}
  tab=i
  load(false,!now)
 }
 function open(which='popular',focusItems=false){
  api.active=true;root.hidden=false;document.body.classList.add('shelving')
  tab=cursor=Math.max(0,tabs.findIndex(t=>t[0]===which&&which!=='search'))
  browse=focusItems
  load()
 }
 function close(){
  clearTimeout(settle);lastMove=-Infinity;settleMotion()
  clearTimeout(timer);timer=null;ticket++
  api.active=false;root.hidden=true;document.body.classList.remove('shelving')
  preview(null)
  if(posters)posters.clear()
  items=[];track.textContent='';waiting=false;lit=null
  pending(false)
  SystemPanels.resume()
  if(typeof window.refreshHome==='function')window.refreshHome()
 }
 function refresh(){if(api.active)load(true)}
 function key(k){
  if(!api.active)return
  if(k>=19&&k<=22)motion()
  if(k===66)k=23
  if(k===4){
   if(browse){browse=false;cursor=tab;paint()}else close()
   return
  }
  if(!browse){
   if(k===21||k===22)select((cursor+(k===21?-1:1)+tabs.length)%tabs.length)
   if(k===20||k===23){
    if(cursor===tabs.length-1){if(k===23){SearchUI.open();return}cursor=tab}
    if(cursor!==tab||failed||timer)select(cursor,true)
    browse=waiting||items.length>0;paint()
   }
   return
  }
  if(!items.length){
   if(k===19){browse=false;paint()}
   return
  }
  if((k===126||k===85)&&!services()){Library.quick(items[index]);return}
  if(k===23){
   if(services())toggleProvider()
   else Details.open(items[index])
   return
  }
  if(k===82&&!services()){
   Library.toggle(items[index])
   refresh()
   return
  }
  const width=columns()
  if(k===19){
   if(index<width)browse=false
   else index-=width
  }
  if(k===20&&(Math.floor(index/width)+1)*width<items.length)index=Math.min(items.length-1,index+width)
  if(k===21&&index>0)index--
  if(k===22&&index<items.length-1)index++
  paint()
 }
 const api=window.Shelf={active:false,open,close,key,refresh,current:()=>browse&&!services()?items[index]:null,paint}
})()
