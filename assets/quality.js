// Only the chosen profile is saved. A temporary reduction never changes
// individual preferences (motion, data saver, mascot or trailer mode).
const Quality=(()=>{
 const names={balanced:'Balanced',ultra:'Ultra',performance:'Performance',eco:'Eco'}
 const ids=Object.keys(names)
 const levels=['Voll','Reduziert','Schnell','Sparsam']
 let pressure=0,thermal=0,level=-1,idle
 function navigating(){
  clearTimeout(idle)
  idle=setTimeout(()=>{idle=null;apply()},350)
 }
 function profile(){return ids.includes(config.profile)?config.profile:'balanced'}
 function apply(force=false){
  const mode=profile()
  const desired=mode==='balanced'?pressure:mode==='eco'?3:mode==='performance'?2:0
  const next=Math.max(desired,thermal)
  document.body.classList.toggle('lowEffects',mode==='performance'||mode==='eco'||thermal>=2)
  if(level===next&&!force)return
  const previous=level
  level=next
  const body=document.body
  const lite=config.lite||mode==='eco'
  const cold=level>=2
  // A slow frame should pause effects, not discard the next rows. Android
  // independently trims the cache when the OS reports memory pressure.
  if(previous<0||force||(previous>=2)!==cold)
   window.Stick?.pressure?.(lite||mode==='performance'||thermal>=2)
  const wasOff=Cinema.mode()==='off'
  const preload=!lite&&level===0
  const wasPreloading=window.allowPreload!==false
  window.allowPreload=preload
  window.configLite=lite
  if(!preload&&wasPreloading)SearchUI.releaseRow()
  body.classList.toggle('conserve',level>0)
  body.classList.toggle('still',cold||!config.motion)
  body.classList.toggle('eco',level===3)
  body.classList.toggle('highContrast',config.contrast)
  Mascot.enable(config.mascot&&!cold)
  Cinema.mode(!config.motion||cold?'off':(lite||level>0)&&config.cinema!=='off'?'still':config.cinema)
  Ambient.motionChanged()
  if(previous<0)return
  if(force||(previous>=2)!==cold)GridFocus.motionChanged?.()
  if(document.hidden||document.documentElement.matches('.orbiting,.tvPaused'))return
  if(wasOff&&Cinema.mode()!=='off')resumeCinema()
  if(!wasPreloading&&preload&&!Shelf.active&&!SearchUI.active&&!Details.active&&!apps)
   SearchUI.warmHome(titles)
 }
 function sample(load,heat){
  pressure=load;thermal=heat
  if(!idle||thermal>level)apply()
  return profile()+'/'+levels[level]
 }
 function cycle(dir){
  config.profile=ids[(ids.indexOf(profile())+dir+ids.length)%ids.length]
 }
 return {names,profile,cycle,apply,sample,navigating,get level(){return level},
  get glide(){return level<2||(profile()==='balanced'&&thermal<2)}}
})()
