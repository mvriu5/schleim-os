;(() => {
 // Paint the travelling highlight in the row itself. Scroll and entrance
 // transforms then move it with its buttons, without changing child indices.
 const groups='nav,.sp-actions,.shGlass,.findKeys,.td-actions,.td-stars,#options,[data-lens-group]'
 const reduced=matchMedia('(prefers-reduced-motion: reduce)')
 const supported=window.KeyframeEffect && 'pseudoElement' in KeyframeEffect.prototype
 const last=new WeakMap()
 let serial=0,flight

 function box(el){
  // offset* excludes the ongoing focus scale. Match the destination's resting
  // scale so the ordinary focus fill takes over seamlessly after the flight.
  let scale=1,dy=0
  if(el.matches('nav button'))scale=1.025
  else if(el.matches('.qPanel button'))scale=1.015
  else if(el.matches('.shTab'))scale=1.035
  else if(el.matches('.tsKeys .lit'))scale=1.03
  else if(el.matches('.sp-action'))scale=1.055
  else if(el.matches('.td-current')){scale=1.041;dy=-innerWidth*.001}
  else if(el.matches('.findKey')){
   if(el.matches('.layout,.space,.results'))scale=1.025
   else {scale=1.09;dy=-innerWidth*.0007}
  }
  const w=el.offsetWidth,h=el.offsetHeight
  return {x:el.offsetLeft+w*(1-scale)/2,y:el.offsetTop+h*(1-scale)/2+dy,w:w*scale,h:h*scale}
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
  serial++
 }
 function move(el){
  if(!el||!supported)return
  if(document.hidden||reduced.matches||document.body.classList.contains('still'))return reset()
  const host=el.closest(groups)
  if(!host||!el.isConnected||el.offsetParent!==host||getComputedStyle(el).visibility!=='visible')return reset()
  const to=box(el)
  if(!to.w||!to.h)return reset()
  const prior=last.get(host)
  let from=prior&&prior.serial===serial?prior.box:null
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
  if(Math.abs(dx)>innerWidth*.32||Math.abs(dy)>innerHeight*.25)return finish()
  const repeat=now-prior.time<135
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
  const duration=repeat?78:host.matches('.findKeys,.tsKeys')?112:142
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
