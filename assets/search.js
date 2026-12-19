;(() => {
 // Both grids retain nearby rows. Moving focus is synchronous, but a held
 // direction key replaces pending fetches before another batch hits the TV.
 function posterWindow(){
  const live=new Map()
  let visibleTimer,warmTimer,first=-1,end=-1,previous=null,last=0
  function reset(){
   clearTimeout(visibleTimer)
   clearTimeout(warmTimer)
   first=end=-1
   previous=null
  }
  function discard(i,entry){
   live.delete(i)
   const img=entry.img
   if(img){img.onload=img.onerror=null;img.removeAttribute('src');img.remove()}
  }
  function clear(){
   reset()
   live.forEach((entry,i)=>discard(i,entry))
  }
  function show(items,row,rows,parent){
   if(previous===items&&first===row&&end===row+rows)return
   const now=performance.now()
   const moving=previous===items&&row!==first
   const fast=moving&&now-last<150
   const reverse=moving&&row<first
   reset()
   previous=items;first=row;end=row+rows;last=now
   const lite=!!window.configLite
   const before=lite||!reverse?1:2
   const after=lite||reverse||rows===1?1:2
   const from=Math.max(0,(first-before)*5),to=Math.min(items.length,(end+after)*5)
   live.forEach((entry,i)=>{
    if(i<from||i>=to||entry.url!==items[i].poster){discard(i,entry);return}
    const box=parent(i)
    if(entry.img&&entry.img.parentNode!==box)box.prepend(entry.img)
    if(!entry.img)box.classList.add('posterMissing')
   })
   function load(i,warm=false){
    if(live.has(i))return
    const box=parent(i),url=items[i].poster
    const entry={url,img:null}
    live.set(i,entry)
    if(!/^https:\/\/images\.justwatch\.com\/poster\//i.test(url)){
     box.classList.add('posterMissing')
     return
    }
    box.classList.remove('posterMissing')
    const img=entry.img=new Image()
    img.alt='';img.decoding='async';img.fetchPriority=warm?'low':'auto'
    img.onload=()=>{
     img.onload=img.onerror=null
     img.classList.add('posterReady')
    }
    img.onerror=()=>{
     img.onload=img.onerror=null
     if(live.get(i)!==entry)return
     if(img.parentNode)img.parentNode.classList.add('posterMissing')
     img.remove();entry.img=null
    }
    box.prepend(img)
    img.src=url
   }
   const start=first*5,limit=Math.min(to,end*5)
   function reveal(){
    for(let i=start;i<limit;i++)load(i)
    if(lite)return
    const queue=[]
    if(reverse)for(let i=start-1;i>=from;i--)queue.push(i)
    else for(let i=limit;i<to;i++)queue.push(i)
    function warm(){
     if(document.hidden||window.Details?.active||document.documentElement.classList.contains('orbiting'))return
     while(queue.length&&live.has(queue[0]))queue.shift()
     if(!queue.length)return
     load(queue.shift(),true)
     if(queue.length)warmTimer=setTimeout(warm,42)
    }
    if(queue.length)warmTimer=setTimeout(warm,rows===1?380:105)
   }
   if(fast)visibleTimer=setTimeout(reveal,90)
   else reveal()
  }
  return {show,clear,reset}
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
 let anchor,centers,lower=false,submitted=false
 window.addEventListener('resize',()=>{centers=anchor=undefined})
 const controls={
  shift:['Groß- und Kleinschreibung',window.Ice.html('shift')],
  erase:['Zeichen löschen',window.Ice.html('erase')],
  space:['Leerzeichen',window.Ice.html('space')],
  results:['Treffer','Treffer'+window.Ice.html('enter')]
 }
 function keyboard(){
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
  preview(browsing?items[selected]:null)
  const line=browsing?Math.floor(selected/5):0
  if(browsing||root.classList.contains('browsing')){
   root.classList.toggle('browsing',browsing)
   cards.style.transform='translate3d(0,-'+line*26.6+'vw,0)'
  }
  posters.show(items,line,browsing?2:1,artAt)
  if(browsing){
   const item=items[selected]
   heading.textContent=item.title
   subtitle.textContent=[item.type,item.year,...Library.serviceNames(item).slice(0,4)].filter(Boolean).join('   ·   ')
  }
  const prev=get('.chosen')
  const target=y===4?cards.children[selected]:keys.children[y].children[x]
  if(prev===target)return
  if(prev)prev.classList.remove('chosen')
  if(target)target.classList.add('chosen')
  if(target&&y!==4)Lens.move(target)
 }
 function clearTimers(){clearTimeout(delay);clearTimeout(timeout)}
 function waiting(value){
  root.classList.toggle('finding',value)
  cards.setAttribute('aria-busy',String(value))
 }
 function update(value,retry=false){
  if(value.length>64)return
  submitted=false
  const q=term.trim()
  term=value
  field.textContent=term
  field.scrollLeft=100000
  if(!retry&&q.length>=2&&q===value.trim())return
  clearTimers()
  const id=++seq
  posters.clear()
  items=[];selected=0;cards.textContent=''
  if(y===4){y=3;x=2;anchor=undefined;highlight()}
  const query=term.trim()
  root.classList.toggle('typing',query.length>=2)
  waiting(query.length>=2)
  if(query.length<2){message.textContent=query?'Noch ein Zeichen für die Suche':'';return}
  message.textContent=''
  delay=setTimeout(()=>{
   if(id!==seq||!api.active)return
   if(!window.Stick||typeof Stick.search!=='function'){
    waiting(false)
    message.textContent='Die Live-Suche ist auf dem Fire TV verfügbar.'
    return
   }
   timeout=setTimeout(()=>result(id,'{}'),12000)
   try{Stick.search(query,id)}catch(e){result(id,'{}')}
  },400)
 }
 function result(id,json){
  if(!api.active||Number(id)!==seq)return
  clearTimers()
  seq++
  waiting(false)
  let data
  try{data=JSON.parse(json)}catch(e){}
  if(!Array.isArray(data)){
   message.textContent=(data&&data.error)||'Suche nicht erreichbar. Mit „Treffer“ erneut versuchen.'
   return
  }
  items=data
  message.textContent=items.length?'':'Keine Treffer in Deutschland. Versuche einen anderen Titel.'
  items.forEach((item,i)=>{
   const card=el(cards,'findCard','')
   el(card,'findArt','')
   Library.posterBadge(card,item)
   const panel=el(card,'findLabel','')
   el(panel,'findName',item.title)
   el(panel,'findInfo',[item.type,item.year].filter(Boolean).join(' · '))
   const providers=Library.serviceNames(item)
   const label=providers.length>1?providers[0]+' +'+(providers.length-1):providers[0]
   el(panel,'findProviders',label||'Kein Angebot')
   card.onclick=()=>{y=4;selected=i;highlight();Details.open(item)}
  })
  posters.show(items,0,1,artAt)
  if(submitted&&items.length){submitted=false;y=4;selected=0;highlight()}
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
    else if(root.classList.contains('finding'))submitted=true
    else if(term.length>=2)update(term,true)
    break
   default:update(term+value)
  }
 }
 function key(k){
  if(!api.active)return
  if(k===66)k=23
  if(k===4){
   api.active=false;root.hidden=true;document.body.classList.remove('searching')
   update('');resumeCinema();return
  }
  if(k===67){type('',true);return}
  if(k===23){enter();return}
  if(y===4){
   if(k===85||k===126){Library.quick(items[selected]);return}
   if(k===82){Library.toggle(items[selected]);return}
   if(k===19){if(selected<5){y=3;x=2;anchor=undefined}else selected-=5}
   if(k===20&&(Math.floor(selected/5)+1)*5<items.length)selected=Math.min(selected+5,items.length-1)
   if(k===21||k===22)selected=Math.max(0,Math.min(items.length-1,selected+(k===21?-1:1)))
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
 const api=window.SearchUI={open,key,setText,active:false,result,posterWindow,refresh,
  current:()=>y===4?items[selected]:null,type,paint:highlight}
})()
