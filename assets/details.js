;(() => {
 const view=document.createElement('div')
 view.id='titleDetail'
 view.hidden=true
 view.setAttribute('role','dialog')
 view.setAttribute('aria-modal','true')
 document.body.appendChild(view)
 function node(parent,name,text){
  const el=document.createElement('div')
  el.className='td-'+name
  if(text!=null)el.textContent=text
  parent.appendChild(el)
  return el
 }
 function icon(parent,name){
  const el=node(parent,'glyph')
  window.Ice.add(el,name)
  return el
 }
 const history=[]
 let item,offers,rows,level,which,overlay,track,saveBtn,rateBtn,seenBtn,seenMark,closing,related,nearby
 let warmRelated,lastArt,artTimer,prepared,expiry
 function discard(){
  clearTimeout(expiry)
  prepared=null
  view.textContent=''
  item=overlay=offers=rows=track=saveBtn=rateBtn=seenBtn=seenMark=nearby=focusedControl=null
 }
 function retain(){
  prepared={width:innerWidth,height:innerHeight}
  clearTimeout(expiry)
  expiry=setTimeout(discard,12000)
 }
 function matches(value,ranked){
  return prepared&&item===value&&offers===ranked&&prepared.width===innerWidth&&prepared.height===innerHeight
 }
 let failed=false
 let serial=0,nativeId=0,prediction,prepTimer,relatedTimer
 const native=window.Stick
 const supportsNative=()=>native?.detailImage&&GridFocus.owns?.(4)
 function anticipate(value){
  clearTimeout(prepTimer)
  prediction=null
  if(!value||!supportsNative()||window.configLite)return
  prepTimer=setTimeout(()=>{
   if(document.hidden||api.active||SceneMotion.blocked()||!window.allowPreload)return
   prediction={value,items:lib().cachedSimilar(value)}
   const ranked=lib().offers(value)
   if(!matches(value,ranked)){
    discard()
    item=value
    offers=ranked
    // Measure the one predicted title offscreen without starting playback or moving focus.
    view.classList.add('preparing')
    try{build();retain()}finally{view.classList.remove('preparing')}
   }else retain()
   if(valid(value.backdrop))native.detailImage(-(++serial),value.backdrop,false)
  },325)
 }
 function imageReady(id,ok){
  if(!api.active||nativeId!==id)return
  if(ok){
   document.body.classList.add('nativeDetail')
  }else{
   nativeId=0
   native.detailImage(0,'',false)
   failed=true
   artwork(view.querySelector('.td-art'),true)
   GridFocus.sync()
  }
 }
 const lib=()=>window.Library
 const ready=o=>o.installed
 const valid=s=>/^https:\/\/images\.justwatch\.com\//i.test(s)
 const limit=(v,min,max)=>Math.max(min,Math.min(v,max))
 function artwork(art,fallback=false){
  if(art.firstChild||nativeId)return
  if(!fallback&&!failed&&valid(item.backdrop)&&supportsNative()){
   nativeId=++serial
   native.detailImage(nativeId,item.backdrop,false)
   return
  }
  if(native?.nativePage&&supportsNative())return
  const url=valid(item.backdrop)?item.backdrop:item.poster
  if(!valid(url))return
  if(lastArt&&lastArt.src===url&&lastArt.lite===!!window.configLite){
   art.appendChild(lastArt)
   lastArt=null
   clearTimeout(artTimer)
   return
  }
  const pic=new Image(),source=item
  function poster(){
   if(source!==item||!pic.isConnected||!valid(item.poster))return
   pic.onerror=()=>pic.remove()
   pic.className='td-poster'
   pic.src=item.poster
  }
  pic.alt=''
  pic.decoding='async';pic.fetchPriority='high'
  pic.lite=!!window.configLite
  art.appendChild(pic)
  if(valid(item.backdrop)){
   pic.onerror=poster
   pic.className='td-image'
   pic.src=item.backdrop
  }else poster()
 }
 // Keep one decoded hero for a brief return visit, never a page per title.
 function trim(){
  if(prepared)discard()
  clearTimeout(prepTimer)
  clearTimeout(relatedTimer)
  prediction=null
  clearTimeout(artTimer)
  lastArt=warmRelated=null
 }
 document.addEventListener('visibilitychange',()=>{if(document.hidden)trim()})
 let focusedControl
 function focus(y,x){
  const old=focusedControl
  level=y
  which[y]=limit(x,0,rows[y].length-1)
  const active=rows[y][which[y]]
  if(old===active)return
  if(old)old.classList.remove('td-current')
  active.classList.add('td-current')
  focusedControl=active
  if(y===2){
   const start=limit(which[y]-2,0,Math.max(0,offers.length-4))
   track.style.transform='translate3d(-'+start*22.45+'vw,0,0)'
   separators(start)
  }
  if(y===3&&nearby)paintRelated()
  GridFocus.sync()
  window.Lens?.move(active)
 }
 function separators(start){
  rows[2].forEach((el,i)=>el.classList.toggle('td-divided',i>start&&i<start+4))
 }
 function control(parent,name,y,activate){
  const el=node(parent,name),x=rows[y].length
  el.setAttribute('role','button')
  el.onclick=()=>{focus(y,x);activate()}
  rows[y].push(el)
  return el
 }
 function label(el,glyph,text){
  if(el.getAttribute('aria-label')===text&&el.dataset.glyph===glyph)return
  el.dataset.glyph=glyph
  el.textContent=''
  if(glyph)icon(el,glyph)
  node(el,'label',text)
  el.setAttribute('aria-label',text)
 }
 function update(){
  const saved=lib().saved(item)
  label(saveBtn,saved?'check':'add',saved?'Gemerkt':'Merkliste')
  saveBtn.setAttribute('aria-pressed',String(saved))
  const rating=lib().rating(item)
  label(rateBtn,'star',rating?rating+' / 5':'Bewerten')
  rateBtn.classList.toggle('td-rated',!!rating)
  const seen=lib().seen(item)
  label(seenBtn,seen?'check':'eye','Gesehen')
  seenBtn.setAttribute('aria-pressed',String(seen))
  seenMark.hidden=!seen
  if(api.active&&native?.nativePage)queueMicrotask(GridFocus.sync)
 }
 function refresh(){
  if(!api.active)return
  update()
  if(related&&nearby)rows[3].forEach((el,i)=>markRelated(el,nearby[i]))
 }
 function dismiss(){
  overlay.remove()
  overlay=null
  rows[4]=[]
  focus(closing,which[closing])
  playPreview()
 }
 function panel(title){
  window.Cinema?.stop()
  closing=level
  overlay=node(view,'scrim')
  overlay.onclick=e=>{if(e.target===overlay)dismiss()}
  const box=node(overlay,'sheet')
  node(box,'heading',title)
  return box
 }
 function info(title,copy){
  const box=panel(title)
  node(box,'copy',copy).onscroll=GridFocus.sync
  label(control(box,'action',4,dismiss),null,'Schließen')
  focus(4,0)
 }
 function rate(){
  const box=panel('Deine Bewertung')
  const stars=node(box,'stars')
  function choose(n){lib().rate(item,n);update();dismiss()}
  for(let n=1;n<=5;n++){
   const el=control(stars,'score',4,()=>choose(n))
   icon(el,'star')
   el.setAttribute('aria-label',n===1?'Ein Stern':n+' Sterne')
  }
  if(lib().rating(item))label(control(stars,'clear',4,()=>choose(0)),null,'Entfernen')
  focus(4,(lib().rating(item)||3)-1)
  preview()
 }
 function preview(){
  rows[4].forEach((el,i)=>el.classList.toggle('td-filled',which[4]<5&&i<=which[4]))
 }
 function providers(){
  const area=node(view,'providers')
  const head=node(area,'head')
  node(head,'heading','Anbieter in Deutschland')
  if(!offers.length){
   node(area,'empty','Für diesen Titel ist aktuell kein Angebot gelistet.')
   return
  }
  track=node(node(area,'window'),'track')
  if(offers.length<4)track.parentNode.style.width=(offers.length*22.45+.8)+'vw'
  offers.forEach(o=>{
   const card=control(track,'offer',2,()=>{
    if(ready(o))lib().launch(item,o)
    else info(o.name,'Die passende App wurde auf diesem Gerät nicht gefunden.')
   })
   const content=node(card,'offerBody')
   node(content,'provider',lib().serviceName(o))
   node(content,'kind',[o.kind,ready(o)?o.url?'In App öffnen':'App öffnen':'Nur Info'].filter(Boolean).join(' · '))
   icon(card,ready(o)?'arrow':'info')
  })
  separators(0)
 }
 function playPreview(){
  if(!api.active||overlay)return
  if(related){
   if(nearby)related.preview(nearby[which[3]])
   return
  }
  const art=view.querySelector('.td-art')
  artwork(art)
  window.Cinema?.select(item,art)
 }
 function markRelated(card,value){
  const seen=lib().seen(value)
  card.querySelector('.td-badge').hidden=!seen
  card.setAttribute('aria-label',value.title+(seen?', gesehen':''))
 }
 function paintRelated(){
  const i=which[3],value=nearby[i]
  const start=limit(i-2,0,Math.max(0,nearby.length-5))
  related.title.textContent=value.title
  const genres=(value.genres||[]).slice(0,2)
  related.facts.textContent=[value.type,value.year,...genres,...lib().serviceNames(value).slice(0,2)].filter(Boolean).join('   ·   ')
  related.summary.textContent=value.synopsis||''
  related.preview(value)
  if(related.start===start)return
  related.start=start
  related.strip.style.transform='translate3d(-'+start*18.1+'vw,0,0)'
  if(GridFocus.owns?.(4))return
  // Keep only the visible posters plus one on either side. Wait for the
  // remote to settle before warming neighbours; skip that work in Lite.
  const state=related
  const margin=window.configLite?0:1
  clearTimeout(state.timer)
  state.live.forEach((pic,j)=>{
   if(j>=start-margin&&j<start+5+margin)return
   state.live.delete(j)
   if(pic){pic.onerror=null;pic.removeAttribute('src');pic.remove()}
  })
  const small=innerWidth*devicePixelRatio*.166<=166
  function load(j,warm=false){
   if(state.live.has(j)||!nearby[j])return
   const url=nearby[j].poster
   if(!/^https:\/\/images\.justwatch\.com\/poster\//i.test(url))return
   const pic=new Image()
   pic.alt='';pic.decoding='async'
   pic.fetchPriority=warm?'low':j===i?'high':'auto'
   state.live.set(j,pic)
   pic.onerror=()=>{pic.remove();state.live.set(j,null)}
   rows[3][j].querySelector('.td-cover').appendChild(pic)
   pic.src=small?url.replace('/s332/','/s166/'):url
  }
  load(i)
  for(let j=start;j<start+5;j++)load(j)
  if(margin)state.timer=setTimeout(()=>{
   if(state!==related||document.hidden||document.documentElement.classList.contains('orbiting'))return
   load(start-1,true);load(start+5,true)
  },110)
 }
 function visit(value){
  // Retain data and cursors only, never the previous screen's images.
  history.push({item,nearby,which})
  if(history.length>8)history.shift()
  show(value)
 }
 async function openRelated(){
  if(related)return
  clearTimeout(relatedTimer)
  window.Cinema?.stop()
  const old=focusedControl
  focusedControl=null
  if(old)old.classList.remove('td-current')
  level=3
  if(warmRelated&&warmRelated.items===nearby){
   related=warmRelated
   warmRelated=null
   view.appendChild(related.root)
   rows[3]=related.cards
   rows[3].forEach((el,i)=>markRelated(el,nearby[i]))
   focus(3,which[3])
   return
  }
  warmRelated=null
  const root=node(view,'related')
  const state=related={root,preview:native?.nativePage&&supportsNative()?()=>{}:lib().preview(root),live:new Map()}
  const link=node(root,'origin')
  icon(link,'up')
  node(link,'label','Ähnlich wie „'+item.title+'“')
  link.onclick=leaveRelated
  if(!nearby&&supportsNative()){
   const cached=lib().cachedSimilar(item)
   if(cached.length)nearby=cached
  }
  if(!nearby){
   const status=node(root,'message','Ähnliche Titel werden geladen …')
   GridFocus.sync()
   status.setAttribute('role','status')
   let values
   try{values=await lib().similar(item)}catch(e){}
   if(state!==related)return
   if(!Array.isArray(values)||!values.length){
    status.textContent=Array.isArray(values)?'Gerade keine ähnlichen Titel gefunden.':'Die Vorschläge sind gerade nicht erreichbar.'
    const retry=control(status,'action',3,()=>{removeRelated();openRelated()})
    label(retry,null,'Erneut versuchen')
    focus(3,0)
    return
   }
   nearby=values
   status.remove()
  }
  const lead=node(root,'lead')
  state.title=node(lead,'relatedTitle')
  state.facts=node(lead,'relatedFacts')
  state.summary=node(lead,'relatedSummary')
  state.strip=node(node(root,'rail'),'strip')
  nearby.forEach(value=>{
   const card=control(state.strip,'card',3,()=>visit(value))
   const cover=node(card,'cover')
   node(cover,'fallback',value.title)
   icon(node(cover,'badge'),'check')
   markRelated(card,value)
   node(card,'cardName',value.title)
   node(card,'year',[value.type,value.year].filter(Boolean).join(' · '))
  })
  focus(3,which[3])
 }
 function removeRelated(){
  if(!related)return
  clearTimeout(related.timer)
  related.preview(null)
  related.root.remove()
  if(nearby){
   related.items=nearby
   related.cards=rows[3]
   related.start=-1
   warmRelated=related
  }
  related=null
  rows[3]=[]
 }
 function leaveRelated(){
  removeRelated()
  const y=offers.length?2:1
  focus(y,which[y])
  playPreview()
 }
 function back(){
  if(overlay){dismiss();return}
  if(related){leaveRelated();return}
  const prev=history.pop()
  if(prev)show(prev.item,prev)
  else close()
 }
 function open(value){
  if(api.active&&related&&value===current()){visit(value);return}
  if(api.active&&!overlay&&!related&&value===item){refresh();focus(1,0);playPreview();return}
  if(api.active)close()
  show(value)
 }
 function show(value,previous){
  if(api.active)clear()
  clearTimeout(prepTimer)
  failed=false
  const ranked=lib().offers(value)||[]
  const reuse=!previous&&matches(value,ranked)
  if(prepared&&!reuse)discard()
  clearTimeout(expiry)
  prepared=null
  item=value
  offers=ranked
  nearby=previous?.nearby||(prediction?.value===item&&prediction.items.length?prediction.items:null)
  prediction=null
  if(!previous&&supportsNative()&&window.allowPreload&&!window.configLite){
   const ticket=++serial
   relatedTimer=setTimeout(async()=>{
    if(document.hidden||SceneMotion.blocked()||!window.allowPreload||related||overlay)return
    try{
     const items=await lib().similar(value)
     if(api.active&&item===value&&!related&&ticket===relatedTimerId&&items.length)nearby=items
    }catch(e){}
   },500)
   relatedTimerId=ticket
  }
  which=previous?.which||[0,0,0,0,0]
  api.active=true
  view.hidden=false
  if(reuse){
   update()
   if(track){track.style.transform='';separators(0)}
   artwork(view.querySelector('.td-art'))
  }else build(!previous)
  if(previous){
   if(offers.length)focus(2,which[2])
   openRelated()
  }else{
   focus(1,0)
   playPreview()
  }
 }
 function build(display=false){
  rows=[[],[],[],[],[]]
  view.setAttribute('aria-label',item.title)
  const art=node(view,'art')
  if(display)artwork(art)
  const backButton=control(view,'back',0,back)
  icon(backButton,'back')
  backButton.setAttribute('aria-label','Zurück')
  const hero=node(view,'hero')
  const duration=typeof item.duration==='number'?(item.duration?item.duration+' Min.':''):item.duration
  const meta=node(hero,'meta')
  if(item.type)node(meta,'type',item.type)
  node(meta,'facts',[item.year,duration,...(item.genres||[]).slice(0,2)].filter(Boolean).join('  ·  '))
  if(item.rating){
   const score=node(meta,'rating')
   icon(score,'star')
   node(score,'value',typeof item.rating==='number'?'IMDb '+item.rating.toFixed(1).replace('.',',')+' / 10':item.rating)
  }
  seenMark=node(meta,'seenMark')
  icon(seenMark,'check')
  seenMark.setAttribute('aria-label','Gesehen')
  const title=node(hero,'title',item.title)
  if(item.title.length>35)title.classList.add('td-long')
  if(item.synopsis)node(hero,'summary',item.synopsis)
  const actions=node(hero,'actions')
  const first=offers.find(ready)
  if(first)label(control(actions,'action',1,()=>lib().launch(item,first)),'play',lib().serviceName(first)+' öffnen')
  label(control(actions,'action',1,()=>lib().trailer(item)),'clip',item.trailer||item.imdbId?'Trailer':'Trailer suchen')
  saveBtn=control(actions,'action',1,()=>{lib().toggle(item);update()})
  rateBtn=control(actions,'action',1,rate)
  if(item.synopsis&&hero.querySelector('.td-summary').scrollHeight>hero.querySelector('.td-summary').clientHeight+1){
   label(control(actions,'action',1,()=>info(item.title,item.synopsis)),'info','Mehr')
  }
  seenBtn=control(actions,'action',1,()=>{lib().toggleSeen(item);update()})
  seenBtn.classList.add('td-seen')
  if(rows[1].length>=6)actions.classList.add('td-compact')
  update()
  providers()
  const more=node(view,'more')
  node(more,'label','Ähnliche Titel')
  icon(more,'down')
  more.onclick=openRelated
  if(first){
   const text=actions.querySelector('.td-label')
   if(text.scrollWidth>text.clientWidth+1)label(actions.firstChild,'play','In App öffnen')
  }
 }
 function clear(keep=false){
  clearTimeout(relatedTimer)
  relatedTimerId=0
  if(nativeId){
   nativeId=0
   document.body.classList.remove('nativeDetail')
   native.detailImage(0,'',false)
  }
  window.Cinema?.stop()
  removeRelated()
  const pic=view.querySelector('.td-art > img')
  if(pic&&pic.complete&&pic.naturalWidth&&!document.hidden){
   clearTimeout(artTimer)
   lastArt=pic
   pic.onerror=null
   pic.remove()
   artTimer=setTimeout(()=>{lastArt=null},12000)
  }
  if(keep){
   focusedControl?.classList.remove('td-current')
   focusedControl=nearby=null
   retain()
  }else discard()
 }
 function close(){
  if(!api.active)return
  api.active=false
  view.hidden=true
  const keep=supportsNative()&&!overlay&&!related&&!history.length&&!document.hidden&&!window.configLite
  history.length=0
  clear(keep)
  warmRelated=null
  lib().onDetailsClosed()
  GridFocus.sync()
 }
 function current(){
  if(!api.active||overlay)return null
  return related?nearby?.[which[3]]||null:item
 }
 function key(k,target=null){
  if(!api.active)return
  if(k===4){back();return}
  if(k===23||k===66){rows[level][which[level]]?.click();return}
  if(overlay){
   const copy=overlay.querySelector('.td-copy')
   if(copy&&(k===19||k===20))copy.scrollTop+=(k===19?-1:1)*copy.clientHeight*.8
   if(!copy&&(k===21||k===22)){focus(4,which[4]+(k===21?-1:1));preview()}
   return
  }
  if(related){
   if(k===19)leaveRelated()
   else if(nearby&&(k===21||k===22))focus(3,target??(which[3]+(k===21?-1:1)))
   return
  }
  if(k===21||k===22)focus(level,which[level]+(k===21?-1:1))
  if(k===19&&level>0)focus(level-1,which[level-1])
  if(k===20){
   if(level===2||(level===1&&!offers.length))openRelated()
   else focus(level+1,which[level+1])
  }
 }
 // The DOM remains the accessible input map. Android lays out and draws the scene.
 function scene(){
  const text=name=>view.querySelector('.td-'+name)?.textContent||''
  const state={title:item.title,failed,art:valid(item.backdrop)?item.backdrop:"",poster:item.poster,y:level,x:which[level],seen:!seenMark.hidden}
  if(related){
   const selected=nearby?.[which[3]]
   const start=Math.max(0,related.start||0)
   return {...state,related:true,art:selected?.backdrop,poster:selected?.poster,
    message:related.root.querySelector('.td-message')?.firstChild?.textContent,retry:!!rows[3].length,
    name:text('relatedTitle'),facts:text('relatedFacts'),summary:text('relatedSummary'),
    cards:nearby?.slice(start,start+5).map(v=>[v.title,[v.type,v.year].filter(Boolean).join(' · ')])}
  }
  const action=el=>[el.dataset.glyph,el.getAttribute('aria-label')]
  const start=limit(which[2]-2,0,Math.max(0,offers.length-4))
  return {...state,type:item.type,facts:text('facts'),score:text('value'),summary:item.synopsis,
   actions:rows[1].map(action),start,offers:rows[2].slice(start,start+4).map(el=>[
    el.querySelector('.td-provider').textContent,el.querySelector('.td-kind').textContent,
    el.querySelector('.ic-arrow')?'arrow':'info']),
   sheet:overlay?.querySelector('.td-heading').textContent,copy:text('copy'),
   scroll:overlay?.querySelector('.td-copy')?.scrollTop/innerWidth||0,remove:rows[4].length===6}
 }
 function grid(){
  if(level!==3||!related||overlay||!nearby?.[which[3]])return null
  return {kind:4,index:which[3],items:nearby,size:nearby.length,data:i=>GridFocus.describe(nearby[i])}
 }
 let relatedTimerId=0
 const api=window.Details={anticipate,imageReady,open,close,key,current,refresh,trim,grid,scene,resumeCinema:playPreview,active:false}
})()
