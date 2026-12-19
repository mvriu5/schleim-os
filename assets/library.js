;(() => {
 const providers=Object.entries({
  nfx:'Netflix',prv:'Prime Video',dnp:'Disney+',wow:'WOW',atv:'Apple TV+',pmp:'Paramount+',
  hbo:'HBO Max',rtl:'RTL+',joy:'Joyn',ard:'ARD',zdf:'ZDF',crn:'Crunchyroll',mgn:'MagentaTV',mubi:'MUBI',ytp:'YouTube Premium'
 }).map(([id,name])=>({id,name}))
 const native=window.Stick
 const store={services:[],watch:[],scores:{},seen:[]}
 try{Object.assign(store,JSON.parse(native&&native.readLibrary?native.readLibrary():localStorage.media||'{}'))}catch(e){}
 let changed=false,serial=0
 const pending=new Map(),cache=new Map()
 const installed=new Set()
 const key=item=>item.id||[item.type,item.title,item.year].join('|')
 function persist(){
  const data=JSON.stringify(store)
  if(native&&native.saveLibrary)native.saveLibrary(data)
  else localStorage.media=data
  changed=true
 }
 const saved=item=>store.watch.some(value=>key(value)===key(item))
 function toggle(item){
  if(saved(item))store.watch=store.watch.filter(value=>key(value)!==key(item))
  else {store.watch.unshift(item);window.Mascot?.react('saved')}
  persist()
 }
 const seen=item=>store.seen.includes(key(item))
 function toggleSeen(item){
  if(seen(item))store.seen=store.seen.filter(value=>value!==key(item))
  else {store.seen.push(key(item));window.Mascot?.react('seen')}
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
  cache.clear()
  persist()
 }
 function offers(item){
  const ranked=(item.offers||[]).map(o=>Object.assign({},o,{installed:o.appId?installed.has(o.appId):!!o.installed}))
  const cost=o=>o.kind==='Leihen'?3:o.kind==='Kaufen'?4:0
  const rank=o=>(o.installed?0:30)+(store.services.includes(o.provider)?0:6)+cost(o)+(o.url?0:1)
  return ranked.sort((a,b)=>rank(a)-rank(b))
 }
 function serviceName(o){
  return (o.name||'').replace(/^Amazon Prime Video Free with Ads$/i,'Prime Video Free')
   .replace(/^Amazon Prime Video/i,'Prime Video').replace(/ Amazon Channel$/i,' via Prime')
 }
 function serviceNames(item){
  return Array.from(new Set(offers(item).map(serviceName).filter(Boolean)))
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
 function result(id,json){
  const request=pending.get(id)
  if(!request)return
  clearTimeout(request.timer)
  pending.delete(id)
  let data
  try{data=JSON.parse(json)}catch(e){}
  if(!Array.isArray(data)){cache.delete(request.name);request.reject(new Error('Katalog nicht erreichbar'));return}
  request.resolve(data)
 }
 function fetchCategory(tab){
  const name=tab+'|'+store.services.join(',')
  const entry=cache.get(name)
  if(entry&&Date.now()-entry.time<600000)return entry.promise
  if(!native||!native.browse)return Promise.resolve([])
  const id=++serial
  const promise=new Promise((resolve,reject)=>{
   const timer=setTimeout(()=>result(id,'{}'),15000)
   pending.set(id,{name,resolve,reject,timer})
   try{native.browse(tab,JSON.stringify(store.services),id)}catch(e){result(id,'{}')}
  })
  cache.set(name,{time:Date.now(),promise})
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
 async function similar(item){
  // Rank locally. The selected title, viewing history and votes never enter the query.
  const categories=window.configLite?['popular']:['popular',item.type==='Serie'?'shows':'movies','new']
  const sets=await Promise.all(categories.map(t=>fetchCategory(t).catch(()=>[])))
  const pool=new Map()
  for(const list of sets)for(const other of list){
   if(key(other)!==key(item)&&other.title!==item.title)pool.set(key(other),other)
  }
  const ranked=Array.from(pool.values(),other=>({other,score:similarity(item,other)+(other.rating||0)*.04}))
  return ranked.sort((a,b)=>b.score-a.score).slice(0,15).map(r=>r.other)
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
 // One reusable frame per view. Reuse the same image URL as the full detail
 // view so opening a previewed film can hit the WebView image cache.
 function preview(root){
  const frame=document.createElement('div')
  frame.className='filmPreview'
  frame.setAttribute('aria-hidden','true')
  root.prepend(frame)
  let url='',timer,pending
  return item=>{
   const next=item&&/^https:\/\/images\.justwatch\.com\/backdrop\//.test(item.backdrop)?item.backdrop:''
   if(next===url){if(next)Cinema.select(item,frame);return}
   Cinema.select(null,frame)
   url=next
   clearTimeout(timer)
   if(pending){
    pending.onload=pending.onerror=null
    pending.removeAttribute('src')
    pending=null
   }
   frame.textContent=''
   if(!next)return
   timer=setTimeout(()=>{
    const img=pending=new Image()
    img.alt='';img.decoding='async';img.fetchPriority='low'
    img.onload=()=>{
     if(img!==pending)return
     pending=null
     frame.appendChild(img)
     Cinema.select(item,frame)
    }
    img.onerror=()=>{if(img===pending)pending=null}
    img.src=next
   },340)
  }
 }
 function appList(ids){installed.clear();ids.forEach(id=>installed.add(id))}
 window.Library={providers,selected:()=>store.services.slice(),setProviders,saved,toggle,rating,rate,launch,quick,trailer,offers,
   seen,toggleSeen,posterBadge,similar,list,result,onDetailsClosed,appList,preview,serviceName,serviceNames,trim:()=>cache.clear()}
})()
