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
 let prefetch,step=1
 function anticipate(){
  clearTimeout(prefetch)
  if(api.active&&!Details.active&&!SearchUI.active)
   window.Details?.anticipate?.(browse&&!services()&&!waiting?items[index]:null)
  if(!window.Stick?.anticipate||!window.allowPreload||!browse||services())return
  const next=items[index+step]?.backdrop
  if(!next)return
  prefetch=setTimeout(()=>{
   if(api.active&&browse&&!document.hidden&&!SceneMotion.blocked()&&!Details.active&&!SearchUI.active&&
      window.allowPreload&&items[index+step]?.backdrop===next)Stick.anticipate(next)
  },480)
 }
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
 let lastMove=-Infinity,settle,rapid=false,frame=0,captionPending=false,catchUp
 function flush(){
  if(!frame&&!catchUp)return
  clearTimeout(catchUp);catchUp=null
  cancelAnimationFrame(frame);frame=0
  if(api.active)paint()
 }
 function settleMotion(){
  flush()
  rapid=false
  root.classList.remove('shRapid')
  if(captionPending&&api.active)paintCaption()
  if(api.active&&!waiting&&!document.hidden&&!Details.active&&!SearchUI.active&&!window.QuickMenu?.active){
   preview(services()?undefined:items[index],0)
   anticipate()
  }
 }
 function motion(){
  const now=performance.now()
  if(rapid||now-lastMove<150){
   if(!rapid){
    rapid=true
    clearTimeout(prefetch)
    window.Details?.anticipate?.(null)
    root.classList.add('shRapid')
    preview.freeze()
   }
   clearTimeout(settle)
   settle=setTimeout(settleMotion,205)
  }
  lastMove=now
 }
 let picked,focused,lit,lastHint,posters,providerCards=false
 const visited=new Set(),positions=new Map()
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
 function poster(){
  const card=document.createElement('div')
  card.className='shPoster'
  const fallback=node(card,'shFallback')
  const label=node(card,'shLabel')
  const name=node(label,'shName'),detail=node(label,'shDetail'),service=node(label,'shService')
  let mark,previous,i
  card.update=(item,at)=>{
   i=at
   if(previous!==item){
    if(previous&&previous.poster!==item.poster)card.classList.remove('posterMissing')
    previous=item
    text(fallback,item.title)
    text(name,item.title)
    text(detail,[item.type,item.year].filter(Boolean).join(' · '))
    const providers=Library.serviceNames(item)
    text(service,providers.length?providers[0]+(providers.length>1?' +'+(providers.length-1):''):'Kein Angebot')
    const genres=Array.isArray(item.genres)?item.genres.slice(0,2):[]
    card.subtitle=[item.type,item.year,...genres,...providers.slice(0,3)].filter(Boolean).join('   ·   ')
   }
   const saved=Library.saved(item)
   card.posterData=JSON.stringify([item.poster||'',item.title||'',detail.textContent,service.textContent,saved,Library.seen(item),!!config.contrast,card.subtitle])
   Library.posterBadge(card,item)
   if(mode()==='saved'||saved){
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
 // The image loader uses global catalogue indices. Keep its two visible
 // rows and up to two warm rows on each side, even for long watchlists.
 const cards=[],spares=[]
 let first=0,lastScroll=-1,slide,travel=0,nativeWindow=false
 const reduced=matchMedia('(prefers-reduced-motion: reduce)')
 const cardAt=i=>cards[i-first]
 function stopSlide(){
  if(slide){slide.cancel();slide=null}
 }
 function scrollToRow(scroll){
  // Retarget a row already in motion from its current visual position.
  // Read the animation clock instead of forcing a synchronous style/layout pass.
  const progress=slide?.effect?.getComputedTiming?.().progress
  const remaining=progress==null?0:travel*(1-progress)
  stopSlide()
  if(items.length)syncCards(scroll)
  // Keep the transform relative to the recycled rows. The resting position
  // is committed first, so an interrupted animation never moves focus offscreen.
  const offset=scroll-first/5,step=services()?7.75:26.6
  const move=n=>'translate3d(0,'+(-n*step)+'vw,0)'
  const target=move(offset),delta=scroll-lastScroll
  track.style.transform=target
  if(lastScroll>=0&&Math.abs(delta)===1&&!waiting&&track.animate&&
     !document.documentElement.hasAttribute('data-poster-grid')&&
     !(rapid&&document.documentElement.dataset.nativeGrid==='2')&&
     !reduced.matches&&!document.body.classList.contains('still')){
   travel=Math.max(-1.25,Math.min(1.25,delta+remaining))
   slide=track.animate([{transform:move(offset-travel)},{transform:target}],{
    duration:rapid?90:140,easing:'cubic-bezier(.22,.74,.24,1)'
   })
  }
  lastScroll=scroll
 }
 function clearCards(){
  stopSlide()
  track.textContent=''
  cards.length=spares.length=0
  first=0;lastScroll=-1;lit=null
 }
 function recycle(card){
  card.remove()
  spares.push(card)
 }
 function syncCards(scroll,refresh=false){
  if(providerCards!==services()){
   clearCards()
   providerCards=services()
  }
  if(providerCards){
   if(refresh){
    const selected=Library.selected()
    items.forEach((item,i)=>{
     if(!cards[i])cards.push(provider(i))
     cards[i].update(item,selected)
    })
   }
   return
  }
  // Android already owns the reserve. Keep DOM hit targets for only
  // the two rows on screen. grid().data supplies the rest directly.
  const start=Math.max(0,scroll-(nativeWindow?0:2))*5
  const end=Math.min(items.length,(scroll+(nativeWindow?2:4))*5)
  if(!refresh&&first===start&&first+cards.length===end)return
  if(refresh)first=start
  while(first<start&&cards.length){recycle(cards.shift());first++}
  while(first+cards.length>end&&cards.length)recycle(cards.pop())
  if(!cards.length)first=start
  while(first>start){
   const card=spares.pop()||poster()
   first--
   card.update(items[first],first)
   cards.unshift(card)
   track.prepend(card)
  }
  if(refresh)cards.forEach((card,i)=>card.update(items[first+i],first+i))
  while(first+cards.length<end){
   const i=first+cards.length,card=spares.pop()||poster()
   card.update(items[i],i)
   cards.push(card)
   track.appendChild(card)
  }
 }
 function toggleProvider(){
  const chosen=Library.selected().slice()
  const id=items[index].id
  const p=chosen.indexOf(id)
  if(p<0)chosen.push(id)
  else chosen.splice(p,1)
  Library.setProviders(chosen)
  visited.clear();positions.clear()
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
 function paintCaption(){
  captionPending=false
  const current=items[index]
  text(title,!services()&&current?current.title:tabs[tab][1])
  text(caption,services()?'Wähle deine Abos. Ohne Auswahl siehst du alle Dienste. Keine automatische Kontoprüfung.':
   current?cardAt(index).subtitle:'')
 }
 function paint(){
  const row=Math.floor(index/columns())
  const scroll=services()?Math.max(0,Math.min(row,Math.ceil(items.length/4)-4)):row
  const native=!!(browse&&!services()&&GridFocus.owns?.(2))
  const moved=scroll!==lastScroll||nativeWindow!==native
  nativeWindow=native
  if(moved)scrollToRow(scroll)
  picked=highlight(picked,buttons[tab],'picked')
  const next=(!browse||!items.length)&&buttons[cursor]
  if(next&&next!==focused&&!rapid)Lens.move(next)
  focused=highlight(focused,next,'lit')
  lit=highlight(lit,browse&&items.length&&cardAt(index),'lit')
  const current=items[index]
  if(waiting&&!current)preview.freeze()
  else if(!rapid){preview(services()?undefined:current,180);anticipate()}
  if(!services()&&current){
   if(!posters)posters=SearchUI.posterWindow()
   if(!browse||!GridFocus.owns?.(2))posters.show(items,scroll,2,cardAt,index)
  }
  // The native cursor responds immediately. Avoid rasterizing text for
  // intermediate titles while the remote is repeating.
  if(rapid&&browse&&current&&!services()&&document.documentElement.hasAttribute('data-poster-grid'))
   captionPending=true
  else paintCaption()
  const hint=browse?(services()?'OK  Auswahl ändern':'OK  Details     ·     ▶  Öffnen     ·     ☰  Merkliste'):
   (cursor===tabs.length-1?'OK  Suche öffnen':failed?'OK  Erneut versuchen':'↓  Auswählen')
  if(lastHint!==hint){
   lastHint=hint
   window.Ice.hint(help,hint)
  }
  GridFocus.sync()
 }
 function pending(active){
  root.classList.toggle('shPending',active)
  stage.setAttribute('aria-busy',String(active))
 }
 function load(retain=false,delay=false){
  clearTimeout(timer)
  timer=null
  const id=++ticket,category=mode()
  waiting=true;failed=false
  if(!retain||!items.length){
   if(posters)posters.reset()
   items=[];index=0
   root.classList.toggle('shProviders',services())
   pending(!services())
   text(message,'')
   paint()
  }
  // Skip intermediate tabs on a held key. Explicit OK/Down is immediate.
  if(delay&&!services()&&category!=='saved'&&(rapid||!visited.has(category))){
   timer=setTimeout(()=>resolveList(id,category,retain),rapid?65:35)
  }else resolveList(id,category,retain)
 }
 async function resolveList(id,category,retain){
  if(id!==ticket||!api.active)return
  timer=null
  try{
   const list=services()?Library.providers:await Library.list(category)
   if(id!==ticket||!api.active)return
   // A refresh may resolve after the user has moved to a different title.
   const previous=retain?items[index]?.id:positions.get(category)?.id
   const fallback=retain?index:positions.get(category)?.index||0
   items=Array.isArray(list)?list:[]
   index=Math.max(0,Math.min(items.length-1,fallback))
   if(previous!=null&&items[index]?.id!==previous){
    const next=items.findIndex(i=>i.id===previous)
    if(next>=0)index=next
   }
   if(posters){
    if(items.length&&!services())posters.reset()
    else posters.clear()
   }
   if(items.length){
    lastScroll=-1
    nativeWindow=!!(browse&&!services()&&GridFocus.owns?.(2))
    syncCards(Math.floor(index/columns()),true)
   }
   else clearCards()
   visited.add(category)
   text(message,items.length?'':empty())
  }catch(e){
   if(id!==ticket||!api.active)return
   failed=true;items=[];clearCards()
   if(posters)posters.clear()
   message.textContent='Die Mediathek ist gerade nicht erreichbar. Mit OK erneut versuchen.'
  }
  pending(false)
  waiting=false
  if(!items.length)browse=false
  paint()
 }
 function select(i,now=false){
  cursor=i;browse=false
  if(i===tabs.length-1){paint();return}
  if(tab===i&&(items.length||waiting)&&!failed&&!(now&&timer)){paint();return}
  if(items[index])positions.set(mode(),{index,id:items[index].id})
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
  clearTimeout(prefetch)
  window.Details?.anticipate?.(null)
  clearTimeout(catchUp);catchUp=null
  captionPending=false
  if(frame){cancelAnimationFrame(frame);frame=0}
  api.active=false
  clearTimeout(settle);lastMove=-Infinity;settleMotion()
  clearTimeout(timer);timer=null;ticket++
  root.hidden=true;document.body.classList.remove('shelving')
  preview(null)
  if(posters)posters.clear()
  if(items[index]&&!services())positions.set(mode(),{index,id:items[index].id})
  items=[];waiting=false;clearCards()
  pending(false)
  SystemPanels.resume()
  if(typeof window.refreshHome==='function')window.refreshHome()
 }
 function refresh(){if(api.active)load(true)}
 function key(k,native=false,target=null){
  if(!api.active)return
  if(!native||k<19||k>22||!browse)flush()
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
  if(k>=19&&k<=22)step=k===19?-width:k===20?width:k===21?-1:1
  if(target!==null)index=target
  else if(k===19){
   if(index<width)browse=false
   else index-=width
  }
  else if(k===20&&(Math.floor(index/width)+1)*width<items.length)index=Math.min(items.length-1,index+width)
  else if(k===21&&index>0)index--
  else if(k===22&&index<items.length-1)index++
  // Keep the logical selection current for OK even if the device delivers
  // multiple D-pad repeats in one frame. Only paint the final cursor position.
  if(native&&rapid&&browse){
   // Android already knows the cursor and owns a window of decoded rows.
   // Keep the reserve populated when approaching either edge, otherwise
   // coalesce WebView work until the remote pauses.
   clearTimeout(catchUp);catchUp=null
   const line=Math.floor(index/5)
   if(target!==null&&document.documentElement.hasAttribute('data-poster-grid')&&
      Math.abs(line-lastScroll)<=1&&!frame){
    catchUp=setTimeout(flush,85)
   }else if(!frame)frame=requestAnimationFrame(()=>{frame=0;if(api.active)paint()})
  }else paint()
 }
 function anchor(){
  if(api.active&&!services())return {category:mode(),index,id:items[index]?.id,browse}
 }
 function restore(saved){
  if(!tabs.some(([name])=>name===saved.category&&name!=='providers'&&name!=='search'))return
  positions.set(saved.category,{index:saved.index,id:saved.id})
  open(saved.category,saved.browse)
 }
 function grid(){
  if(browse&&!services()&&items[index])return {kind:2,index,size:items.length,items,cardAt,
   data:i=>cardAt(i)?.posterData||GridFocus.describe(items[i])}
 }
 const api=window.Shelf={releaseWeb:()=>posters?.clear(),sceneReady:preview.sceneReady,active:false,open,close,key,refresh,current:()=>browse&&!services()?items[index]:null,paint,anchor,restore,grid}
})()
