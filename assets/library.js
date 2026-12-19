;(() => {
 const providers=Object.entries({
  nfx:'Netflix',prv:'Prime Video',dnp:'Disney+',wow:'WOW',atv:'Apple TV+',pmp:'Paramount+',
  hbo:'HBO Max',rtl:'RTL+',joy:'Joyn',ard:'ARD',zdf:'ZDF',crn:'Crunchyroll',mgn:'MagentaTV',mubi:'MUBI',ytp:'YouTube Premium'
 }).map(([id,name])=>({id,name}))
 const native=window.Stick
 const store={services:[],watch:[],scores:{},seen:[]}
 try{Object.assign(store,JSON.parse(native&&native.readLibrary?native.readLibrary():localStorage.media||'{}'))}catch(e){}
 let changed=false,serial=0,localPool=null
 const pending=new Map(),cache=new Map()
 const installed=new Set()
 const key=item=>item.id||[item.type,item.title,item.year].join('|')
 const savedIds=new Set(store.watch.map(key)),seenIds=new Set(store.seen)
 let rankedOffers=new WeakMap(),names=new WeakMap()
 function invalidateOffers(){rankedOffers=new WeakMap();names=new WeakMap()}
 function persist(){
  const data=JSON.stringify(store)
  if(native&&native.saveLibrary)native.saveLibrary(data)
  else localStorage.media=data
  changed=true
 }
 const saved=item=>savedIds.has(key(item))
 function toggle(item){
  localPool=null
  if(savedIds.delete(key(item)))store.watch=store.watch.filter(value=>key(value)!==key(item))
  else {savedIds.add(key(item));store.watch.unshift(item);window.Mascot?.react('saved')}
  persist()
 }
 const seen=item=>seenIds.has(key(item))
 function toggleSeen(item){
  if(seenIds.delete(key(item)))store.seen=store.seen.filter(value=>value!==key(item))
  else {seenIds.add(key(item));store.seen.push(key(item));window.Mascot?.react('seen')}
  persist()
 }
 function posterBadge(parent,item){
  let mark=parent.querySelector('.seenBadge')
  if(!seen(item)){if(mark)mark.remove();return}
  if(!mark){
   mark=document.createElement('span')
   mark.className='seenBadge'
   mark.setAttribute('aria-label','Gesehen')
   window.Ice.add(mark,'check')
   parent.appendChild(mark)
  }
 }
 function rating(item){return (store.scores[key(item)]||{}).value||0}
 function rate(item,n){
  if(n===5)window.Mascot?.react('five')
  if(!n)delete store.scores[key(item)]
  else store.scores[key(item)]={value:n,genres:item.genres||[],type:item.type,year:item.year}
  persist()
 }
 function setProviders(ids){
  store.services=providers.filter(p=>ids.includes(p.id)).map(p=>p.id)
  cache.clear();localPool=null;invalidateOffers()
  persist()
 }
 function offers(item){
  if(rankedOffers.has(item))return rankedOffers.get(item)
  const ranked=(item.offers||[]).map(o=>Object.assign({},o,{installed:o.appId?installed.has(o.appId):!!o.installed}))
  const cost=o=>o.kind==='Leihen'?3:o.kind==='Kaufen'?4:0
  const rank=o=>(o.installed?0:30)+(store.services.includes(o.provider)?0:6)+cost(o)+(o.url?0:1)
  ranked.sort((a,b)=>rank(a)-rank(b))
  rankedOffers.set(item,ranked)
  return ranked
 }
 function serviceName(o){
  return (o.name||'').replace(/^Amazon Prime Video Free with Ads$/i,'Prime Video Free')
   .replace(/^Amazon Prime Video/i,'Prime Video').replace(/ Amazon Channel$/i,' via Prime')
 }
 function serviceNames(item){
  if(!names.has(item))names.set(item,Array.from(new Set(offers(item).map(serviceName).filter(Boolean))))
  return names.get(item)
 }
 function launch(item,o){
  if(!o||!o.installed)return
  if(native&&native.openOffer)native.openOffer(o.url||'',o.name,item.title)
 }
 function quick(item){
  const ready=offers(item).filter(o=>o.installed)
  const preferred=ready.filter(o=>store.services.includes(o.provider)&&['Abo','Gratis'].includes(o.kind))
  const candidates=preferred.length?preferred:ready
  if(new Set(candidates.map(o=>o.appId||o.name)).size===1)launch(item,candidates[0])
  else Details.open(item)
 }
 function trailer(item){
  if(native&&native.trailer)native.trailer(item.imdbId||'',item.type==='Serie',item.trailer||'',item.title+' '+(item.year||''))
 }
 function localSearch(query){
  if(!window.TitleRanking?.search)return []
  if(!localPool){
   const unique=new Map()
   for(const entry of cache.values())if(entry.data)for(const item of entry.data)unique.set(key(item),item)
   for(const item of store.watch)if(!unique.has(key(item)))unique.set(key(item),item)
   localPool=Array.from(unique.values())
  }
  return TitleRanking.search(localPool,query,5)
 }
 function result(id,json,provisional=false){
  const request=pending.get(id)
  if(!request)return
  if(!provisional){clearTimeout(request.timer);pending.delete(id)}
  let data
  try{data=JSON.parse(json)}catch(e){}
  const active=cache.get(request.name)===request
  if(!Array.isArray(data)){
   if(provisional)return
   if(request.data){request.time=Date.now()-540000;return}
   if(active)cache.delete(request.name)
   request.reject(new Error('Katalog nicht erreichbar'));return
  }
  // Resolve immediately with a saved catalogue. Fresh data is used on the
  // next visit, so a late reply never replaces a title under the cursor.
  if(active){
   request.data=data
   request.promise=Promise.resolve(data)
   request.time=Date.now()
   localPool=null
  }
  request.resolve(data)
 }
 function fetchCategory(tab){
  const name=tab+'|'+store.services.join(',')
  const entry=cache.get(name)
  if(entry&&Date.now()-entry.time<600000)return entry.promise
  if(!native||!native.browse)return Promise.resolve([])
  const id=++serial,request={name,time:Date.now()}
  const promise=request.promise=new Promise((resolve,reject)=>Object.assign(request,{resolve,reject}))
  request.timer=setTimeout(()=>result(id,'{}'),15000)
  pending.set(id,request)
  cache.set(name,request)
  try{native.browse(tab,JSON.stringify(store.services),id)}catch(e){result(id,'{}')}
  return promise
 }
 // Ratings never leave the device. Match genres, medium and vintage with both
 // positive and negative votes; the catalog requests are independent of the votes.
 function similarity(a,b){
  const ga=a.genres||[],gb=b.genres||[]
  let matches=0
  for(let i=0;i<ga.length;i++)if(gb.includes(ga[i]))matches++
  const overlap=matches/Math.sqrt(Math.max(1,ga.length*gb.length))
  return overlap*5+(a.type===b.type?1:0)+(a.year&&b.year?Math.max(0,1-Math.abs(a.year-b.year)/25):0)
 }
 function personalize(items,excludeRated){
  const votes=Object.values(store.scores)
  if(!votes.length)return excludeRated?[]:items
  const batch=window.TitleRanking&&TitleRanking.batch(items,votes)
  const scores=new Map()
  for(let i=0;i<items.length;i++){
   const item=items[i]
   if(batch){scores.set(item,batch[i]);continue}
   const relevance=votes.reduce((s,v)=>s+(v.value-3)*similarity(item,v),0)
   scores.set(item,relevance+(item.rating||0)*.05)
  }
  return items.filter(i=>!excludeRated||!rating(i)).sort((a,b)=>scores.get(b)-scores.get(a))
 }
 function rankRelated(item,sets){
  const pool=new Map()
  for(const list of sets)for(const other of list){
   if(key(other)!==key(item)&&other.title!==item.title)pool.set(key(other),other)
  }
  const ranked=Array.from(pool.values(),other=>({other,score:similarity(item,other)+(other.rating||0)*.04}))
  return ranked.sort((a,b)=>b.score-a.score).slice(0,15).map(r=>r.other)
 }
 function cachedSimilar(item){
  const sets=[]
  for(const entry of cache.values())if(entry.data)sets.push(entry.data)
  return rankRelated(item,sets)
 }
 async function similar(item){
  // Rank locally. The selected title, viewing history and votes never enter the query.
  const categories=window.configLite?['popular']:['popular',item.type==='Serie'?'shows':'movies','new']
  const sets=await Promise.all(categories.map(t=>fetchCategory(t).catch(()=>[])))
  return rankRelated(item,sets)
 }
 async function list(tab){
  if(tab==='saved')return store.watch.slice()
  if(tab==='recommended'){
   if(!Object.keys(store.scores).length)return []
   const sets=await Promise.all(['popular','movies','shows','new'].map(t=>fetchCategory(t).catch(()=>[])))
   const unique=new Map()
   sets.forEach(items=>items.forEach(item=>unique.set(key(item),item)))
   if(!unique.size)throw new Error('Keine Daten')
   return personalize(Array.from(unique.values()),true).slice(0,40)
  }
  const items=await fetchCategory(tab)
  return tab==='popular'?personalize(items,false):items
 }
 function onDetailsClosed(){
  if(ambientReady())Ambient.activity()
  if(native&&native.cancelTrailer)native.cancelTrailer()
  if(window.resumeCinema)resumeCinema()
  if(!changed)return
  changed=false
  if(Shelf.active)Shelf.refresh()
  if(SearchUI.active)SearchUI.refresh()
  if(window.refreshHome)refreshHome()
 }
 function ambientReady(){return !!window.Ambient}
 // Keep the outgoing shot opaque until the new shot covers it. Changing focus
 // cancels speculative work, never the blend already visible on the screen.
 const reduced=matchMedia('(prefers-reduced-motion: reduce)')
 function preview(root){
  const frame=document.createElement('div')
  frame.className='filmPreview'
  frame.setAttribute('aria-hidden','true')
  root.prepend(frame)
  let timer,pending,desired,displayed,blend,queued
  let serial=0,nativeShot
  const search=root.id==='finder'
  const scene=search&&native?.detailImage?((id,url)=>native.detailImage(id,url,true)):
   root.id==='shelf'&&native?.scene?((id,url,motion)=>native.scene(id,url,motion)):null
  const sceneClass=search?'nativeSearch':'nativeScene'
  function resetScene(){
   if(!scene)return
   nativeShot=null
   document.body.classList.remove(sceneClass)
   scene(0,'',false)
  }
  select.sceneReady=(id,ok)=>{
   if(!nativeShot||nativeShot.id!==id||nativeShot!==desired)return
   const shot=nativeShot
   nativeShot=null
   if(!ok){load(shot,shot.backup);return}
   Cinema.select(null,frame)
   frame.textContent=''
   document.body.classList.add(sceneClass)
   displayed=shot
   shot.native=true
   Cinema.select(shot.item,frame)
  }
  function freeze(){
   Cinema.hold(frame)
   if(nativeShot){
    nativeShot=null
    scene(displayed?.native?++serial:0,'',false)
   }
   desired=queued=null
   clearTimeout(timer)
   if(pending){
    pending.onload=pending.onerror=null
    pending.removeAttribute('src')
    pending=null
   }
  }
  function clear(){
   freeze()
   if(blend){blend.onfinish=null;blend.cancel();blend=null}
   Cinema.select(null,frame)
   frame.textContent=''
   displayed=null
   resetScene()
  }
  function present(shot){
   if(shot!==desired)return
   if(blend){queued=shot;return}
   const layer=shot.img||document.createElement('div')
   if(!shot.img)layer.className='noArtwork'
   frame.appendChild(layer)
   const previous=displayed
   displayed=shot
   shot.layer=layer
   function finish(){
    if(displayed!==shot)return
    blend=null
    Cinema.select(null,frame)
    previous?.layer?.remove()
    if(previous?.native)resetScene()
    if(queued){
     const next=queued
     queued=null
     present(next)
    }else if(desired===shot&&shot.img)Cinema.select(shot.item,frame)
   }
   if(!layer.animate||reduced.matches||document.body.classList.contains('still'))return finish()
   // Only the incoming layer fades. Two opposing opacity ramps would expose
   // the background halfway through. No per-frame work on the JS thread.
   blend=layer.animate([{opacity:0},{opacity:1}],{
    duration:previous?580:440,easing:'cubic-bezier(.36,0,.24,1)'
   })
   blend.onfinish=finish
  }
  function load(shot,url,backup){
   if(shot!==desired)return
   if(!url)return present(shot)
   const img=pending=new Image()
   img.alt='';img.decoding='async';img.fetchPriority='low'
   img.referrerPolicy='no-referrer'
   function done(ok){
    if(pending!==img||desired!==shot)return
    pending=img.onload=img.onerror=null
    if(!ok)return load(shot,backup)
    shot.img=img
    present(shot)
   }
   img.onerror=()=>done(false)
   img.onload=()=>{
    if(!img.decode)return done(true)
    img.decode().then(()=>done(true),()=>done(img.naturalWidth>0))
   }
   img.src=url
  }
  function select(item,delay=165){
   // An explicit null closes the view. Empty categories fade to neutral.
   if(item===null)return clear()
   const art=/^https:\/\/images\.justwatch\.com\/backdrop\//.test(item?.backdrop)?item.backdrop:''
   const poster=/^https:\/\/images\.justwatch\.com\/poster\//.test(item?.poster)?item.poster:''
   const url=art||poster
   if(desired?.url!==url){
    freeze()
    if(displayed?.url!==url){
     const shot=desired={url,item}
     timer=setTimeout(()=>{
      if(scene&&art&&GridFocus.owns?.(2)&&!blend&&(!search||!reduced.matches&&!document.body.classList.contains('still'))){
       shot.id=++serial
       shot.backup=poster
       nativeShot=shot
       scene(shot.id,art,!reduced.matches&&!document.body.classList.contains('still'))
      }else load(shot,url,art&&poster)
     },delay)
     return
    }
    desired=displayed
   }
   desired.item=item
   if(!blend&&displayed===desired&&(displayed.img||displayed.native))Cinema.select(item,frame)
  }
  select.freeze=freeze
  return select
 }
 function appList(ids){installed.clear();ids.forEach(id=>installed.add(id));invalidateOffers()}
 function trim(){
  cache.clear();localPool=null;invalidateOffers()
  window.SearchUI?.trim?.()
  window.Details?.trim?.()
 }
 window.Library={providers,selected:()=>store.services.slice(),setProviders,saved,toggle,rating,rate,launch,quick,trailer,offers,
   seen,toggleSeen,posterBadge,similar,cachedSimilar,list,result,onDetailsClosed,appList,preview,serviceName,serviceNames,trim,localSearch}
})()
