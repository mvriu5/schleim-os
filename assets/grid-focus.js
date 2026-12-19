// Publish geometry only on entry or resize. Android owns the cursor between
// moves. Browser, phone, pointer and accessibility input can still reposition it.
const GridFocus=(()=>{
 const bridge=window.Stick
 if(!bridge?.gridFocus)return {sync(){},accept(){return false}}
 const root=document.documentElement
 let grid=0,selected=-1,count=0,geometry
 let row,serial=0,nativeRows=false,canvas=false
 const extended=!!bridge.gridWindow
 function owns(kind){return canvas&&extended&&kind>=1&&kind<=4}
 function describe(item){
  const providers=Library.serviceNames(item)
  const genres=Array.isArray(item.genres)?item.genres.slice(0,2):[]
  return JSON.stringify([item.poster||'',item.title||'',[item.type,item.year].filter(Boolean).join(' · '),
   providers.length?providers[0]+(providers.length>1?' +'+(providers.length-1):''):'Kein Angebot',
   Library.saved(item),Library.seen(item),!!config.contrast,
   [item.type,item.year,...genres,...providers.slice(0,3)].filter(Boolean).join('   ·   ')])
 }
 function release(){
  if(!row)return
  root.removeAttribute('data-poster-grid')
  for(const card of row.cards)card.removeAttribute('data-native-poster')
  row=null
 }
 function ready(id){
  if(row?.id!==id)return
  if(row.canvas){
   root.setAttribute('data-poster-grid',String(row.kind||2))
   if(row.kind===2)Shelf.releaseWeb?.()
   if(row.kind===3)SearchUI.releaseWeb?.()
   return
  }
  for(const card of row.cards)card.setAttribute('data-native-poster','')
 }
 function publish(state){
  if(owns(state.kind)){
   const {kind,items,index,size}=state
   const first=kind===4?Math.max(0,Math.min(index-2,size-5)):
    Math.max(0,index-index%5-(kind===1?5:0))
   if(!row||row.items!==items||row.kind!==kind){
    release()
    row={canvas:true,kind,id:++serial,items,cards:[],sent:new Map()}
   }
   if(row.first===first)return
   const reverse=first<row.first
   const warm=!window.configLite&&Quality.profile()!=='performance'
   const visible=kind===4?5:10
   const left=kind===4?3:reverse?15:5
   const start=Math.max(0,first-(warm?left:0))
   const end=Math.min(size,first+visible+(warm?(kind===4?3:20-left):0))
   const entries=[],next=new Map()
   for(let i=start;i<end;i++){
    const data=state.data(i)
    if(!data)return
    // Positions refer to an immutable list revision. The receiver retains
    // precisely the preceding window, even if a decode was superseded.
    entries.push(row.sent.get(i)===data?'':data)
    next.set(i,data)
   }
   row.first=first;row.sent=next
   bridge.gridWindow(row.id,start,first,entries.join('\n'),warm)
   return
  }
  if(!nativeRows||state.kind!==2){release();return}
  const first=state.index-state.index%5
  if(row&&row.items===state.items&&row.first===first)return
  if(canvas){
   if(!row||row.items!==state.items){
    release()
    row={canvas:true,id:++serial,items:state.items,cards:[]}
   }
   const start=Math.max(0,first-10)
   const end=Math.min(state.size,first+20)
   const entries=[]
   for(let i=start;i<end;i++){
    const card=state.cardAt(i)
    if(!card)return
    entries.push(card.posterData)
   }
   row.first=first
   bridge.posterGrid(row.id,start,first,'['+entries.join(',')+']',!window.configLite&&Quality.profile()!=='performance')
   return
  }
  release()
  const entries=state.items.slice(first,first+5)
  const cards=entries.map((_,i)=>state.cardAt(first+i))
  // A repeat may advance the logical cursor before the next animation frame
  // recycles the corresponding DOM cards. paint() will publish that row.
  if(cards.some(card=>!card))return
  const data=entries.map((item,i)=>{
   const card=cards[i]
   return [item.poster||'',item.title||'',card.querySelector('.shDetail').textContent,
    card.querySelector('.shService').textContent,Library.saved(item),Library.seen(item)]
  })
  row={first,items:state.items,cards,id:++serial}
  bridge.posterRow(serial,first,JSON.stringify(data))
 }
 function renderer(enabled){
  release()
  nativeRows=enabled
  canvas=enabled&&!!bridge.nativePosterGrid?.()
  root.classList.toggle('nativeCaption',!!bridge.topNav&&owns(2))
  rebind()
 }
 function current(){
  if(document.hidden||root.matches('.orbiting,.tvPaused')||edit||Safety.active||
     Pairing.active||QuickMenu.active||SystemPanels.active)return null
  if(TVSettings.active)return extended&&TVSettings.grid?.()||null
  if(Details.active)return owns(4)&&Details.grid?.()||null
  if(SearchUI.active)return owns(3)&&SearchUI.grid?.()||null
  if(Shelf.active)return Shelf.grid()
  if(nav>=0&&bridge.topNav)return {kind:6,index:nav,size:navIds().length}
  if(apps&&nav<0&&visible[pos])return appState()
 }
 function appState(){
  return {kind:1,index:pos,size:visible.length,items:visible,
   data:i=>JSON.stringify([visible[i].id,visible[i].name,!!visible[i].banner,visible[i].revision])}
 }
 function measure(kind){
  if(kind===3||kind===4||kind===5){
   // Resting vw geometry, independent of the WebView entrance transition.
   if(kind===5){
    const width=(100-11.1-4*.92)/5
    return [5.55-width*.0275,9.84+3.75+2.05-12.06*.0275,width*1.055,12.06*1.055,width+.92,12.98,2.16*1.055].map(n=>n/100)
   }
   const related=kind===4,w=related?16.6:16.5,h=related?24.9:24.75
   return [(related?5.5:5.75)-w*.0215,(related?23.6:11.4)-h*.0215-.1,
    w*1.043,h*1.043,related?18.1:18,0,(related?1.28:1.35)*1.043].map(n=>n/100)
  }
  const app=kind===1
  const card=document.querySelector(app?'#grid .tile':'.shTrack .shPoster')
  if(!card||!card.offsetWidth)return
  // Fire OS can report a larger visual viewport when offscreen content
  // overflows. Use the same layout width as the grid's vw dimensions.
  const css=getComputedStyle(card),screen=document.body.getBoundingClientRect().width
  const w=parseFloat(css.width),h=parseFloat(css.height)
  const scale=app?1.073:1.043
  // Use the stationary clipping container, never the translated track.
  const clip=document.querySelector(app?'#window':'.shStage').getBoundingClientRect()
  const track=card.parentElement
  const x=track.getBoundingClientRect().left+parseFloat(css.marginLeft)
  const y=clip.top+(app?parseFloat(getComputedStyle(track.parentElement).paddingTop):parseFloat(getComputedStyle(track).marginTop))
  const dx=w+parseFloat(css.marginLeft)+parseFloat(css.marginRight)
  return [x-w*(scale-1)/2,y-h*(scale-1)/2-(app?0:screen*.001),w*scale,h*scale,
   dx,app?h+parseFloat(css.marginBottom):0,scale*parseFloat(css.borderTopLeftRadius)].map(n=>n/screen)
 }
 let lastPage='',appBar
 function barGeometry(){
  const host=document.querySelector('nav'),box=host.getBoundingClientRect()
  const unit=document.body.getBoundingClientRect().width
  if(!box.width||!unit)return
  return navIds().map(id=>{
   const el=document.getElementById(id)
   return [(box.left+host.clientLeft+el.offsetLeft)/unit,(box.top+host.clientTop+el.offsetTop)/unit,
    el.offsetWidth/unit,el.offsetHeight/unit,el.textContent,
    ['find','saved','apps','cast','backHome','browser','store','gear'].indexOf(id)]
  })
 }
 function page(state){
  if(!bridge.nativePage)return
  const allowed=owns(1)&&!document.hidden&&!root.matches('.orbiting,.tvPaused')&&!edit&&!Safety.active&&
   !Pairing.active&&!QuickMenu.active&&!SystemPanels.active&&!TVSettings.active&&!document.getElementById('safeNotice')?.isConnected
  let data
  if(allowed&&Details.active)data=Details.scene()
  else if(allowed&&apps&&!SearchUI.active&&!Shelf.active){
   if(!appBar)appBar=barGeometry()
   if(appBar)data={apps:true,bar:appBar,nav:state?.kind===6,empty:visible.length?'':document.querySelector('#grid').textContent,
    time:document.querySelector('#clock').textContent,date:document.querySelector('#date').textContent,
    scene:config.scene,light:root.dataset.light,stars:!document.querySelector('#starlight')?.hidden}
  }else appBar=null
  let json=data?JSON.stringify(data):''
  if(json.length>262144)json=''
  if(json===lastPage)return
  lastPage=json
  root.toggleAttribute('data-native-page',!!json)
  bridge.nativePage(json)
 }
 function sync(){
  const state=current()
  page(state)
  if(!state){
   if(grid){
    release()
    grid=0;geometry=null
    root.removeAttribute('data-native-grid')
    bridge.gridFocus(0,0,0,false,0,0,0,0,0,0,0)
   }
   return
  }
  const {kind,index,size}=state
  if(kind===6){
   if(!apps&&(index===1||index===2))Spotlight.prepareApps?.()
   const keep=!!(apps&&owns(1)&&visible[pos])
   if(keep&&(row?.kind!==1||row.items!==visible)){
    const box=measure(1)
    if(!box)return
    bridge.gridFocus(1,pos,visible.length,false,...box)
    publish(appState())
    geometry=null
   }
   if(!keep)release()
   if(grid===kind&&selected===index&&count===size&&geometry)return
   if(grid!==kind||count!==size||!geometry){
    geometry=JSON.stringify(apps&&appBar||barGeometry())
    if(!geometry)return
   }
   grid=kind;selected=index;count=size
   root.dataset.nativeGrid='6'
   bridge.topNav(index,geometry,config.motion&&Quality.level<2&&!SceneMotion.reduced.matches,keep)
   return
  }
  if(grid===kind&&selected===index&&count===size&&geometry){
   if(nativeRows)publish(state)
   return
  }
  if(grid!==kind||!geometry)geometry=measure(kind)
  if(!geometry)return
  grid=kind;selected=index;count=size
  root.dataset.nativeGrid=String(kind)
  const glide=(kind===2||kind===3)&&canvas&&Quality.glide
  bridge.gridFocus(kind,index,size,config.motion&&(glide||Quality.level<2)&&!SceneMotion.reduced.matches,...geometry)
  publish(state)
 }
 function accept(kind,from,to,size){
  if(!kind)return false
  const state=current()
  if(!state||state.kind!==kind||state.index!==from||state.size!==size||to<0||to>=size){
   // A concurrent phone command or a refreshed list invalidated the move.
   geometry=null
   return false
  }
  selected=to
  return true
 }
 const rebind=()=>{lastPage=null;appBar=null;geometry=null;release();sync()}
 function motionChanged(){selected=-1;sync()}
 function start(){
  nativeRows=!!bridge.nativePosters?.()
  canvas=nativeRows&&!!bridge.nativePosterGrid?.()
  root.classList.toggle('nativeCaption',!!bridge.topNav&&owns(2))
  SceneMotion.watch(sync)
  window.addEventListener('resize',rebind)
  SceneMotion.reduced.addListener(rebind)
 }
 return {sync,accept,rebind,motionChanged,start,ready,renderer,owns,describe}
})()
