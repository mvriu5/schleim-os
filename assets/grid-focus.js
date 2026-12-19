// Publish geometry only on entry or resize. Android owns the cursor between
// moves. Browser, phone, pointer and accessibility input can still reposition it.
const GridFocus=(()=>{
 const bridge=window.Stick
 if(!bridge?.gridFocus)return {sync(){},accept(){return false}}
 const root=document.documentElement
 let grid=0,selected=-1,count=0,geometry
 let row,serial=0,nativeRows=false
 function release(){
  if(!row)return
  for(const card of row.cards)card.removeAttribute('data-native-poster')
  row=null
 }
 function ready(id){
  if(row?.id!==id)return
  for(const card of row.cards)card.setAttribute('data-native-poster','')
 }
 function publish(state){
  if(!nativeRows||state.kind!==2){release();return}
  const first=state.index-state.index%5
  if(row&&row.items===state.items&&row.first===first)return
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
  rebind()
 }
 function current(){
  if(document.hidden||root.matches('.orbiting,.tvPaused')||edit||Safety.active||
     Pairing.active||QuickMenu.active||TVSettings.active||SystemPanels.active||
     Details.active||SearchUI.active)return null
  if(Shelf.active)return Shelf.grid()
  if(apps&&nav<0&&visible[pos])return {kind:1,index:pos,size:visible.length}
 }
 function measure(kind){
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
 function sync(){
  const state=current()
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
  if(grid===kind&&selected===index&&count===size&&geometry){
   if(nativeRows)publish(state)
   return
  }
  if(grid!==kind||!geometry)geometry=measure(kind)
  if(!geometry)return
  grid=kind;selected=index;count=size
  root.dataset.nativeGrid=String(kind)
  bridge.gridFocus(kind,index,size,config.motion&&Quality.level<2&&!SceneMotion.reduced.matches,...geometry)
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
 const rebind=()=>{geometry=null;sync()}
 function start(){
  nativeRows=!!bridge.nativePosters?.()
  SceneMotion.watch(sync)
  window.addEventListener('resize',rebind)
  SceneMotion.reduced.addListener(rebind)
 }
 return {sync,accept,rebind,start,ready,renderer}
})()
