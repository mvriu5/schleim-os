;(() => {
 // Paint the travelling highlight in the row itself. Scroll and entrance
 // transforms then move it with its buttons, without changing child indices.
 const groups='nav,.sp-actions,.shGlass,.findKeys,.td-actions,.td-stars,#options,[data-lens-group]'
 const reduced=matchMedia('(prefers-reduced-motion: reduce)')
 const supported=window.KeyframeEffect && 'pseudoElement' in KeyframeEffect.prototype
 const last=new WeakMap()
 let serial=0,flight,layout
 // One measurement pass per active row. Only text/child changes invalidate
 // it, never the classes toggled by focus, the lens, or the user's D-pad.
 const content=new MutationObserver(()=>{layout=null})
 function measure(host,apps){
  content.disconnect()
  const width=innerWidth,height=innerHeight,boxes=new WeakMap()
  const keyboard=host.matches('.findKeys,.tsKeys')
  const keys=keyboard?host.querySelectorAll('.findKey,[role=button]'):host.children
  let scale=1,dy=0
  if(host.matches('nav'))scale=1.025
  else if(host.matches('.qPanel'))scale=1.015
  else if(host.matches('.shGlass'))scale=1.035
  else if(host.matches('.tsKeys'))scale=1.03
  else if(host.matches('.sp-actions'))scale=1.055
  else if(host.matches('.td-actions,.td-stars')){scale=1.041;dy=-width*.001}
  // offset* ignores the focus transform. Account for its resting scale.
  for(const key of keys){
   if(key.offsetParent!==host)continue
   if(key.classList.contains('findKey')){
    const wide=key.matches('.layout,.space,.results')
    scale=wide?1.025:1.09
    dy=wide?0:-width*.0007
   }
   const w=key.offsetWidth,h=key.offsetHeight
   if(w&&h)boxes.set(key,{x:key.offsetLeft+w*(1-scale)/2,y:key.offsetTop+h*(1-scale)/2+dy,w:w*scale,h:h*scale})
  }
  content.observe(host,{childList:true,characterData:true,subtree:true})
  layout={boxes,width,height,keyboard,apps}
 }
 // WAAPI already knows the eased progress. Matching its two linear segments
 // avoids syncing the compositor to read and parse a CSS matrix on every repeat.
 function liveBox({animation,from,mid,to}){
  const p=animation.effect.getComputedTiming().progress
  if(p==null)return to
  const a=p<.5?from:mid,b=p<.5?mid:to,t=p<.5?p*2:p*2-1
  return {x:a.x+(b.x-a.x)*t,y:a.y+(b.y-a.y)*t,w:a.w+(b.w-a.w)*t,h:a.h+(b.h-a.h)*t}
 }
 function finish(keep){
  if(!flight)return
  const {host,animation,origin,timer}=flight
  flight=null
  clearTimeout(timer)
  animation.onfinish=animation.oncancel=null
  animation.cancel()
  origin.removeAttribute('data-lens-origin')
  if(host===keep)return
  host.removeAttribute('data-gliding')
  host.style.removeProperty('--lens-w')
  host.style.removeProperty('--lens-h')
 }
 function reset(){
  finish()
  content.disconnect()
  layout=null
  serial++
 }
 function move(el){
  if(!el||!supported)return
  const body=document.body.classList
  if(document.hidden||reduced.matches||body.contains('still')||body.contains('fastNav')){
   if(flight||layout)reset()
   return
  }
  const host=el.closest(groups)
  if(!host||!el.isConnected||el.closest('[hidden]')||host.style.visibility==='hidden')return reset()
  const prior=last.get(host)
  let from=prior&&prior.serial===serial?prior.box:null
  const apps=body.contains('apps')
  if(!from||!layout||layout.apps!==apps||!layout.boxes.has(el)||content.takeRecords().length){
   if(getComputedStyle(el).visibility!=='visible')return reset()
   measure(host,apps)
  }
  const to=layout.boxes.get(el)
  if(!to)return reset()
  if(from&&from.x===to.x&&from.y===to.y&&from.w===to.w&&from.h===to.h){
   prior.el=el
   return
  }
  const now=performance.now()
  last.set(host,{box:to,el,serial:++serial,time:now})

  // A held D-pad can outrun the animation. Retarget from its live position
  // instead of jumping to an earlier destination or queuing key presses.
  if(!from)return finish()
  if(flight&&flight.host===host)from=liveBox(flight)
  const dx=to.x+to.w/2-from.x-from.w/2,dy=to.y+to.h/2-from.y-from.h/2
  // Wrapping from the final key to the first must not cross the whole row.
  if(Math.abs(dx)>layout.width*.32||Math.abs(dy)>layout.height*.25)return finish()
  const repeat=body.contains('fastNav')||now-prior.time<135
  finish(host)
  const horizontal=Math.abs(dx)>Math.abs(dy)
  const w=(from.w+to.w)*(horizontal ? .54 : .48)
  const h=(from.h+to.h)*(horizontal ? .48 : .54)
  const mid={x:from.x+from.w/2+dx/2-w/2,y:from.y+from.h/2+dy/2-h/2,w,h}
  const frame=(b,opacity)=>({
   transform:'translate3d('+b.x+'px,'+b.y+'px,0) scale('+b.w/to.w+','+b.h/to.h+')',opacity
  })
  host.style.setProperty('--lens-w',to.w+'px')
  host.style.setProperty('--lens-h',to.h+'px')
  if(!host.hasAttribute('data-gliding'))host.setAttribute('data-gliding','')
  prior.el.setAttribute('data-lens-origin','')
  const duration=repeat?78:layout.keyboard?104:120
  const animation=host.animate([frame(from,.97),frame(mid,.77),frame(to,1)],{
   pseudoElement:'::before',duration,
   easing:'cubic-bezier(.21,.76,.25,1)',fill:'both'
  })
  // A paused or detached WebView can defer animation events. Do not let the
  // previous focus linger if the compositor stalls while another panel opens.
  const settle=()=>{if(flight&&flight.animation===animation)finish()}
  flight={host,animation,origin:prior.el,from,mid,to,timer:setTimeout(settle,duration+85)}
  animation.onfinish=animation.oncancel=settle
 }
 window.addEventListener('resize',reset)
 document.addEventListener('visibilitychange',reset)
 reduced.addListener(reset)
 window.Lens={move,reset}
})()
