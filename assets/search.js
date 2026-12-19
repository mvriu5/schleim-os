;(() => {
 // Each mounted grid has a bounded working set. Retain two rows in the
 // direction of travel, one behind, and at most two on screen (25 images).
 const mounted=new Set()
 // The first row is already on Home. Warm a single row below it, two
 // requests at a time, and hand the actual image nodes to the shelf.
 const nextRow=new Map()
 let warmDelay,warmGeneration=0
 function releaseRow(){
  ++warmGeneration
  clearTimeout(warmDelay)
  nextRow.forEach(img=>{
   img.onload=img.onerror=null
   img.removeAttribute('src')
  })
  nextRow.clear()
 }
 function warmHome(items){
  releaseRow()
  if(window.allowPreload===false||window.configLite||items.length<=5||document.hidden)return
  if(GridFocus.owns?.(2)&&window.Stick?.warmGrid){
   warmDelay=setTimeout(()=>{
    if(window.allowPreload&&!document.hidden&&!document.body.matches('.shelving,.searching,.apps,.open,.inSystem,.tvSettingsOpen,.fastNav')&&!Details.active)
     Stick.warmGrid(items.slice(0,15).map(GridFocus.describe).join('\n'))
   },500)
   return
  }
  const generation=warmGeneration
  const queue=items.slice(5,10).map(i=>i.poster).filter(u=>/^https:\/\/images\.justwatch\.com\/poster\//.test(u))
  function next(){
   if(generation!==warmGeneration||!queue.length||window.allowPreload===false||window.configLite||document.hidden||
      document.body.matches('.shelving,.searching,.apps,.open,.inSystem,.tvSettingsOpen,.fastNav')||
      window.Details?.active||document.documentElement.matches('.orbiting,.tvPaused'))return
   const url=queue.shift()
   if(nextRow.has(url))return next()
   const img=new Image()
   img.fetchPriority='low';img.decoding='async';img.alt=''
   nextRow.set(url,img)
   img.onload=img.onerror=()=>{
    img.onload=img.onerror=null
    if(!img.naturalWidth)nextRow.delete(url)
    next()
   }
   img.src=url
  }
  warmDelay=setTimeout(()=>{next();next()},850)
 }
 const columnOrder=Array.from({length:5},(_,focus)=>
  [0,1,2,3,4].sort((a,b)=>Math.abs(a-focus)-Math.abs(b-focus)))
 function posterWindow(){
  const live=new Map()
  let view=null,running=0,urgent=[],ahead=[],settle,warmTimer,idle,warming=false
  function cancel(){
   clearTimeout(settle);clearTimeout(warmTimer)
   if(idle!=null)window.cancelIdleCallback(idle)
   idle=null;settle=null;warming=false
   urgent=[];ahead=[]
  }
  function discard(i,entry){
   live.delete(i)
   if(entry.pending)running--
   const img=entry.img
   if(!img)return
   img.onload=img.onerror=null
   img.removeAttribute('src')
   img.remove()
  }
  function reset(){
   cancel()
   view=null
   live.forEach((entry,i)=>{if(entry.pending||!entry.img)discard(i,entry)})
  }
  function clear(){
   reset()
   live.forEach((entry,i)=>discard(i,entry))
   mounted.delete(trim)
  }
  function trim(){
   cancel()
   if(!view){clear();return}
   live.forEach((entry,i)=>{
    if(i<view.start||i>=view.limit)discard(i,entry)
   })
   view.trimmed=true
   // If a key repeat delayed the final visible row, do not leave it blank.
   if(!document.hidden){plan();ahead=[];pump()}
  }
  function load(i,warm){
   const box=view.parent(i)
   if(!box)return
   const url=view.items[i].poster
   const entry={url,img:null,pending:false}
   live.set(i,entry)
   if(!/^https:\/\/images\.justwatch\.com\/poster\//i.test(url)){
    box.classList.add('posterMissing')
    return
   }
   box.classList.remove('posterMissing')
   const cached=nextRow.get(url)
   const img=entry.img=cached||new Image()
   if(cached){
    nextRow.delete(url)
    img.onload=img.onerror=null
    if(img.complete&&img.naturalWidth){
     img.classList.add('posterReady')
     box.prepend(img)
     return
    }
   }
   entry.pending=true
   running++
   img.alt='';img.decoding='async';img.fetchPriority=warm?'low':'high'
   function finish(ok){
    // Decode can finish after the same grid slot has been reassigned.
    if(live.get(i)!==entry||!entry.pending)return
    entry.pending=false
    running--
    img.onload=img.onerror=null
    if(ok)img.classList.add('posterReady')
    else{
     if(img.parentNode)img.parentNode.classList.add('posterMissing')
     img.remove();entry.img=null
    }
    pump()
   }
   img.onerror=()=>finish(false)
   img.onload=()=>{
    if(!img.decode){finish(true);return}
    img.decode().then(()=>finish(true),()=>finish(img.naturalWidth>0))
   }
   box.prepend(img)
   if(!cached||img.complete)img.src=url
  }
  function pump(){
   if(!view||settle!=null||document.hidden)return
   const cap=view.lite?2:4
   while(urgent.length&&running<cap)load(urgent.shift(),false)
   if(!warming||urgent.length||!ahead.length||view.lite||window.configLite||window.allowPreload===false)return
   if(window.Details?.active||window.QuickMenu?.active||document.documentElement.classList.contains('orbiting'))return
   if(view.shelf&&document.body.classList.contains('searching'))return
   if(view.shelf&&GridFocus.owns?.(2))return
   // No speculative I/O until the foreground queue has drained. One spare
   // slot remains available for an immediate focus change.
   while(ahead.length&&running<2)load(ahead.shift(),true)
  }
  function startWarm(){
   idle=null;warming=true;pump()
  }
  function plan(){
   const {row,rows,col,start,limit,reverse,from,to}=view
   urgent=[];ahead=[]
   const add=(line,queue)=>{
    for(const c of columnOrder[col]){
     const i=line*5+c
     if(i>=from&&i<to&&!live.has(i))queue.push(i)
    }
   }
   for(let j=0;j<rows;j++)add(row+j,urgent)
   if(view.lite||view.trimmed)return
   for(let j=0;j<2;j++)add(reverse?start/5-1-j:Math.ceil(limit/5)+j,ahead)
  }
  function show(items,row,rows,parent,index=row*5){
   if(!items.length){if(view||live.size)clear();return}
   const lite=!!window.configLite,col=index%5
   const same=view&&view.items===items
   if(same&&view.row===row&&view.rows===rows&&view.lite===lite&&!view.trimmed){
    if(view.col!==col){
     view.col=col
     if(urgent.length||ahead.length)plan()
    }
    pump()
    return
   }
   const now=performance.now()
   const moving=same&&view.row!==row
   const rapid=moving&&now-view.time<145
   const reverse=moving?row<view.row:false
   cancel()
   const start=row*5,limit=Math.min(items.length,(row+rows)*5)
   const from=Math.max(0,start-(lite?0:reverse?10:5))
   const to=Math.min(items.length,limit+(lite?0:reverse||rows===1?5:10))
   view={items,parent,row,rows,col,start,limit,reverse,from,to,lite,time:now,
         shelf:parent!==artAt,trimmed:false}
   mounted.add(trim)
   live.forEach((entry,i)=>{
    const visible=i>=start&&i<limit
    const obsolete=entry.pending&&!visible&&(reverse?i>=limit:i<start)
    const box=i>=from&&i<to?parent(i):null
    if(!box||obsolete||entry.url!==items[i].poster){discard(i,entry);return}
    if(entry.img){
     if(entry.img.parentNode!==box)box.prepend(entry.img)
     if(entry.pending&&visible)entry.img.fetchPriority='high'
    }
    box.classList.toggle('posterMissing',!entry.img)
   })
   plan()
   if(rapid&&urgent.length)settle=setTimeout(()=>{settle=null;pump()},72)
   else pump()
   if(ahead.length)warmTimer=setTimeout(()=>{
    if(window.requestIdleCallback)idle=requestIdleCallback(startWarm,{timeout:160})
    else startWarm()
   },rows===1?400:rapid?210:120)
  }
  return {show,clear,reset,trim}
 }
 const posters=posterWindow()
 const root=document.createElement('div')
 root.id='finder'
 root.hidden=true
 root.innerHTML=`
  <div class="findPanel">
   <div class="findField glass">
    ${window.Ice.html('search')}
    <span role="searchbox" aria-label="Filme und Serien suchen" aria-readonly="true"></span>
    <small class="findLocal" hidden>Lokale Treffer</small>
   </div>
   <div class="findKeys glass" role="group" aria-label="Deutsche Bildschirmtastatur"></div>
   <div class="findMessage" role="status"></div>
  </div>
  <div class="cinema">
   <div class="findSkeletons" aria-hidden="true"><i></i><i></i><i></i><i></i><i></i></div>
   <div class="findCards"></div>
  </div>
  <div class="findFoot"><button class="findBack glass" aria-label="Zurück">
   ${window.Ice.html('back')}
  </button></div>`
 document.body.appendChild(root)
 const preview=Library.preview(root)
 const get=s=>root.querySelector(s)
 const field=get('[role=searchbox]'),keys=get('.findKeys'),cards=get('.findCards'),message=get('.findMessage')
 const localStatus=get('.findLocal')
 get('.findBack').onclick=()=>window.key(4)
 const details=el(root,'movieDetails','')
 const heading=el(details,'movieHeading','')
 const subtitle=el(details,'movieSubtitle','')
 const artAt=i=>cards.children[i].firstChild
 let term='',seq=0,delay,timeout,numbers=false,x=0,y=0,columns,items=[],selected=0
 function el(parent,cls,text){
  const node=document.createElement('div')
  node.className=cls
  node.textContent=text
  parent.appendChild(node)
  return node
 }
 let anchor,centers,lower=false,submitted=false,chosen,layout,lastRow=0
 let hintsTimer,scrollFrame,loading=false,cardPool=[]
 window.addEventListener('resize',()=>{centers=anchor=undefined})
 const controls={
  shift:['Groß- und Kleinschreibung',window.Ice.html('shift')],
  erase:['Zeichen löschen',window.Ice.html('erase')],
  space:['Leerzeichen',window.Ice.html('space')],
  results:['Treffer','Treffer'+window.Ice.html('enter')]
 }
 function keyboard(){
  const next=numbers?'symbols':lower?'lower':'upper'
  if(layout===next)return
  layout=next
  centers=undefined
  keys.textContent=''
  const letters=s=>Array.from(lower?s.toLowerCase():s)
  columns=numbers
   ? [Array.from('1234567890+-'),Array.from('!?:;&/@€%()'),['_','#','*','"',"'",'…',',','.','=', '$','erase']]
   : [letters('QWERTZUIOPÜẞ'),letters('ASDFGHJKLÖÄ'),['shift',...letters('YXCVBNM'),',','.','erase']]
  columns.push(['layout','space','results'])
  columns.forEach((line,j)=>{
   const row=el(keys,'findLine','')
   line.forEach((label,i)=>{
    const node=el(row,'findKey',label)
    if(label==='layout')node.textContent=numbers?'QWERTZ':'123'
    if(controls[label]){
     node.setAttribute('aria-label',controls[label][0])
     node.innerHTML=controls[label][1]
    }
    if(controls[label]||label==='layout')node.classList.add(label)
    node.setAttribute('role','button')
    node.onclick=()=>{x=i;y=j;anchor=undefined;highlight();enter()}
   })
  })
  keys.classList.toggle('lower',lower)
 }
 // Preserve the horizontal aim across the half-key stagger and the wide space bar.
 function vertical(next){
  if(next===y)return
  if(!centers)centers=Array.from(keys.children,row=>Array.from(row.children,node=>node.offsetLeft+node.offsetWidth/2))
  if(anchor===undefined)anchor=centers[y][x]
  const line=centers[next]
  let distance=Infinity
  for(let i=0;i<line.length;i++){
   const d=Math.abs(line[i]-anchor)
   if(d<distance-1){x=i;distance=d}
  }
  y=next
 }
 function highlight(){
  const browsing=y===4&&!!items[selected]
  if(browsing||root.classList.contains('browsing')){
   preview(browsing?items[selected]:null,160)
   Details.anticipate?.(browsing?items[selected]:null)
  }
  const line=browsing?Math.floor(selected/5):0
  root.classList.toggle('browsing',browsing)
  if(line!==lastRow){
   lastRow=line
   cards.style.transform='translate3d(0,-'+line*26.6+'vw,0)'
  }
  if(items.length&&(!browsing||!GridFocus.owns?.(3)))posters.show(items,line,browsing?2:1,artAt,selected)
  if(browsing){
   const item=items[selected]
   if(heading.textContent!==item.title)heading.textContent=item.title
   const caption=cardPool[selected].caption
   if(subtitle.textContent!==caption)subtitle.textContent=caption
  }
  const target=y===4?cards.children[selected]:keys.children[y].children[x]
  GridFocus.sync()
  if(chosen===target)return
  if(chosen)chosen.classList.remove('chosen')
  chosen=target
  if(target)target.classList.add('chosen')
  if(target&&y!==4)Lens.move(target)
 }
 function clearTimers(){clearTimeout(delay);clearTimeout(timeout);clearTimeout(hintsTimer)}
 function waiting(value){
  if(loading===value)return
  loading=value
  root.classList.toggle('finding',value)
  cards.setAttribute('aria-busy',String(value))
 }
 function trim(){
  releaseRow()
  mounted.forEach(release=>release())
  cardPool.length=items.length
 }
 document.addEventListener('visibilitychange',trim)
 function makeCard(i){
  const card=document.createElement('div')
  card.className='findCard'
  el(card,'findArt','')
  const panel=el(card,'findLabel','')
  const name=el(panel,'findName',''),info=el(panel,'findInfo',''),service=el(panel,'findProviders','')
  function text(node,value){if(node.textContent!==value)node.textContent=value}
  card.setItem=item=>{
   text(name,item.title)
   text(info,[item.type,item.year].filter(Boolean).join(' · '))
   const providers=Library.serviceNames(item)
   text(service,providers.length?providers[0]+(providers.length>1?' +'+(providers.length-1):''):'Kein Angebot')
   card.caption=[item.type,item.year,...providers.slice(0,4)].filter(Boolean).join('   ·   ')
   Library.posterBadge(card,item)
  }
  card.onclick=()=>{
   if(!items[i])return
   y=4;selected=i;highlight();Details.open(items[i])
  }
  return card
 }
 function render(data){
  items=data
  const fragment=document.createDocumentFragment()
  while(cards.children.length>items.length)cards.lastChild.remove()
  items.forEach((item,i)=>{
   const card=cardPool[i]||(cardPool[i]=makeCard(i))
   card.setItem(item)
   if(card.parentNode!==cards)fragment.appendChild(card)
  })
  cards.appendChild(fragment)
  if(submitted&&items.length){submitted=false;y=4;selected=0}
  if(y===4)highlight()
  else posters.show(items,0,1,artAt)
 }
 function hints(id,query){
  if(id!==seq||!api.active||!Library.localSearch)return
  let matches
  try{matches=Library.localSearch(query)}catch(e){return}
  if(!Array.isArray(matches))return
  if(matches.length){
   root.classList.add('hinted')
   render(matches.slice(0,5))
  }
  if(matches.length<5&&window.Stick?.localTitles){
   Stick.localTitles(query,JSON.stringify(Library.selected()),id)
  }
 }
 function indexed(id,scope,json){
  if(!api.active||id!==seq||scope!==JSON.stringify(Library.selected()))return
  let data
  try{data=JSON.parse(json)}catch(e){return}
  if(!Array.isArray(data))return
  const merged=items.slice(),known=new Set(items.map(item=>item.id))
  for(const item of data){
   if(merged.length>=5)break
   if(!item?.id||known.has(item.id))continue
   known.add(item.id);merged.push(item)
  }
  if(merged.length===items.length)return
  root.classList.add('hinted')
  render(merged)
 }
 function update(value,retry=false){
  if(value.length>64)return
  const q=term.trim(),query=value.trim()
  term=value
  if(field.textContent!==term){
   field.textContent=term
   cancelAnimationFrame(scrollFrame)
   if(term.length>=20)scrollFrame=requestAnimationFrame(()=>{field.scrollLeft=100000})
  }
  if(!retry&&q.length>=2&&q===query)return
  submitted=false
  clearTimers()
  const id=++seq
  if(window.Stick&&Stick.cancelSearch)Stick.cancelSearch()
  if(query.length<2){posters.clear();cardPool=[]}
  else if(items.length)posters.reset()
  if(items.length){items=[];cards.replaceChildren()}
  selected=0
  if(y===4){y=3;x=2;anchor=undefined;highlight()}
  root.classList.remove('hinted')
  localStatus.hidden=true
  root.classList.toggle('typing',query.length>=2)
  waiting(query.length>=2)
  if(query.length<2){message.textContent=query?'Noch ein Zeichen für die Suche':'';return}
  message.textContent=''
  hintsTimer=setTimeout(()=>hints(id,query),85)
  delay=setTimeout(()=>{
   if(id!==seq||!api.active)return
   if(!window.Stick||typeof Stick.search!=='function'){
    result(id,'{"error":"Die Live-Suche ist auf dem Fire TV verfügbar."}')
    return
   }
   timeout=setTimeout(()=>result(id,'{}'),12000)
   try{Stick.search(query,id)}catch(e){result(id,'{}')}
  },window.configLite?420:290)
 }
 function result(id,json){
  if(!api.active||Number(id)!==seq)return
  clearTimers()
  seq++
  waiting(false)
  root.classList.remove('hinted')
  let data
  try{data=JSON.parse(json)}catch(e){}
  if(items.length&&(!Array.isArray(data)||!data.length)){
   localStatus.hidden=false
   return
  }
  if(!Array.isArray(data)){
   posters.clear()
   message.textContent=(data&&data.error)||'Suche nicht erreichbar. Mit „Treffer“ erneut versuchen.'
   return
  }
  // Keep the currently selected local result under the user's finger when
  // the network answer arrives, even if the remote ranking differs.
  if(y===4&&items[selected]){
   const focus=items[selected]
   const match=data.findIndex(i=>focus.id?i.id===focus.id:i.title===focus.title&&i.year===focus.year)
   const value=match<0?focus:data.splice(match,1)[0]
   selected=Math.min(selected,data.length)
   data.splice(selected,0,value)
  }
  message.textContent=data.length?'':'Keine Treffer in Deutschland. Versuche einen anderen Titel.'
  render(data)
 }
 function enter(){
  if(y===4){Details.open(items[selected]);return}
  const value=columns[y][x]
  switch(value){
   case 'shift':lower=!lower;keyboard();highlight();break
   case 'layout':numbers=!numbers;keyboard();highlight();break
   case 'space':if(term&&!term.endsWith(' '))update(term+' ');break
   case 'erase':update(term.slice(0,-1));break
   case 'results':
    if(items.length){y=4;selected=0;highlight()}
    else if(loading)submitted=true
    else if(term.length>=2)update(term,true)
    break
   default:update(term+value)
  }
 }
 function key(k,target=null){
  if(!api.active)return
  if(k===66)k=23
  if(k===4){
   api.active=false;root.hidden=true;document.body.classList.remove('searching')
   update('');resumeCinema();GridFocus.sync();return
  }
  if(k===67){type('',true);return}
  if(k===23){enter();return}
  if(y===4){
   if(k===85||k===126){Library.quick(items[selected]);return}
   if(k===82){Library.toggle(items[selected]);return}
   if(target!==null)selected=target
   else if(k===19){if(selected<5){y=3;x=2;anchor=undefined}else selected-=5}
   else if(k===20&&(Math.floor(selected/5)+1)*5<items.length)selected=Math.min(selected+5,items.length-1)
   else if(k===21||k===22)selected=Math.max(0,Math.min(items.length-1,selected+(k===21?-1:1)))
  }else if(k===21||k===22){
   const n=columns[y].length
   anchor=undefined
   x=(x+n+(k===21?-1:1))%n
  }else if(k===19||k===20){
   const next=Math.max(0,Math.min(items.length?4:3,y+(k===19?-1:1)))
   if(next===4){selected=0;y=4}
   else vertical(next)
  }
  highlight()
 }
 function open(initial=''){
  if(api.active){if(initial)update(initial);return}
  document.body.classList.add('searching')
  api.active=true;root.hidden=false;numbers=lower=false;x=y=0;anchor=undefined
  keyboard();highlight();update(initial)
 }
 function setText(value){if(api.active)update(value);else open(value)}
 function type(text,erase=false){
  update(erase?Array.from(term).slice(0,-1).join(''):term+text)
  y=3;x=2;anchor=undefined;highlight()
 }
 document.addEventListener('keydown',e=>{
  if(!api.active||e.ctrlKey||e.altKey||e.metaKey)return
  if((window.Details&&Details.active)||document.documentElement.classList.contains('orbiting'))return
  e.preventDefault();e.stopImmediatePropagation()
  const code={ArrowUp:19,ArrowDown:20,ArrowLeft:21,ArrowRight:22,Enter:23,Escape:4,MediaPlay:126,MediaPlayPause:85,ContextMenu:82}[e.key]
  if(code)window.key(code)
  else {
   if(window.Ambient&&Ambient.activity())return
   if(e.key==='Backspace')type('',true)
   else if(e.key&&e.key.length===1)type(e.key)
  }
 },true)
 function refresh(){items.forEach((item,i)=>Library.posterBadge(cards.children[i],item))}
 const api=window.SearchUI={sceneReady:preview.sceneReady,releaseWeb:()=>posters.clear(),open,key,setText,active:false,result,indexed,posterWindow,refresh,trim,warmHome,releaseRow,
  grid:()=>y===4&&items[selected]?{kind:3,index:selected,size:items.length,items,data:i=>GridFocus.describe(items[i])}:null,
  current:()=>y===4?items[selected]:null,type,paint:highlight}
})()
