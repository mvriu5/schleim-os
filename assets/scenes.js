// Select a different local sky on each launch. Keep only the most recent index.
;(function () {
  const sky = document.getElementById('sky')
  const files = ['sky.webp','violet.webp','ember.webp','aurora.webp','ocean.webp']
  let last = -1
  function read() {
    return JSON.parse((window.Stick ? window.Stick.read() : localStorage.schleim) || '{}')
  }
  let initial
  try { initial=read(); last=initial.scene } catch (_) {}
  window.nextScene = function () {
    const exclude = Number.isInteger(last) && last >= 0 && last < files.length
    let index = Math.floor(Math.random() * (files.length - Number(exclude)))
    if (exclude && index >= last) index++
    last = index
    sky.src = files[index]
    try {
      const state = initial||read()
      state.scene = index
      if(initial)window.bootConfig=state
      else config.scene = index
      if (window.Stick) window.Stick.save(JSON.stringify(state))
      else localStorage.schleim = JSON.stringify(state)
    } catch (_) {}
  }
  window.nextScene()
  initial=null
  // Observe only top-level view changes, not individual tiles or focus moves.
  // No layout reads: the TV can coalesce style work during key repeats.
  const root=document.documentElement, body=document.body
  const reduced=matchMedia('(prefers-reduced-motion: reduce)')
  const clients=[]
  const shown=id=>{
    const node=document.getElementById(id)
    return !!node && !node.hidden
  }
  const motion=window.SceneMotion={
    reduced,
    blocked:()=>document.hidden||reduced.matches||root.matches('.orbiting,.tvPaused')||
      body.matches('.fastNav,.still,.open,.inSystem,.tvSettingsOpen')||
      shown('quickMenu')||shown('pairTV')||shown('safetyTV'),
    covered:()=>body.matches('.searching,.shelving')||shown('titleDetail'),
    watch(fn){clients.push(fn)}
  }
  let measuring=false,lastView=''
  function reportView(){
    if(document.hidden||root.matches('.orbiting,.tvPaused'))return
    const view=shown('titleDetail')?'details':body.classList.contains('tvSettingsOpen')?'settings':
      body.classList.contains('searching')?'search':body.classList.contains('shelving')?'shelf':
      body.classList.contains('apps')?'apps':'home'
    if(view===lastView)return
    lastView=view
    window.Stick?.presented?.(view)
  }
  motion.measure=enabled=>{measuring=enabled;lastView='';if(enabled)reportView()}
  function sync(){
    for(const fn of clients)fn()
    if(measuring)reportView()
  }
  const observer=new MutationObserver(sync)
  observer.observe(root,{attributes:true,attributeFilter:['class']})
  observer.observe(body,{attributes:true,attributeFilter:['class'],childList:true})
  function attach(){
    if(window.Stick?.measuring?.())motion.measure(true)
    for(const id of ['titleDetail','quickMenu','finder','shelf']){
      const el=document.getElementById(id)
      if(el)observer.observe(el,{attributes:true,attributeFilter:id==='finder'?['hidden','class']:['hidden']})
    }
    sync()
  }
  if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',attach,{once:true})
  else setTimeout(attach,0)
  document.addEventListener('visibilitychange',sync)
  if(reduced.addEventListener)reduced.addEventListener('change',sync)
  else reduced.addListener(sync)
  const style = document.createElement('style')
  style.textContent = `
    #starlight{position:absolute;top:0;left:0;pointer-events:none;overflow:hidden;width:100%;height:33vh}
    #starlight i{position:absolute;display:block;width:.2vw;height:.2vw;background:#fff;border-radius:50%;box-shadow:0 0 .45vw #eafaff;opacity:.5}
    #starlight .trail{width:7vw;height:1.5px;border-radius:100%;background:linear-gradient(90deg,white,transparent);box-shadow:none;opacity:0}
    @keyframes glint{0%,100%{opacity:.15;transform:scale(.6)}50%{opacity:.98;transform:scale(1.12)}}
    @keyframes meteor{0%{opacity:0;transform:translate(0,0) rotate(-23deg)}22%{opacity:.9}100%{opacity:0;transform:translate(-23vw,9.76vw) rotate(-23deg)}}
    #starlight[hidden]{display:none}
    #starlight .glow{animation:glint 1.65s ease-in-out}
    #starlight .shoot{animation:meteor 1.16s linear}
  `
  document.head.appendChild(style)
  const stars = document.createElement('div')
  stars.id = 'starlight'
  stars.setAttribute('aria-hidden','true')
  for (const [x,y] of [[11,16],[22,31],[32,9],[39,55],[46,26],[54,41],[62,12],[92,62]]) {
    const glow = document.createElement('i')
    glow.style.cssText = 'left:'+x+'%;top:'+y+'%;opacity:'+(.28+Math.random()*.42)
    stars.appendChild(glow)
  }
  const trail = document.createElement('i')
  trail.className = 'trail'
  trail.style.cssText = 'left:'+(44+Math.random()*25)+'%;top:7%'
  stars.appendChild(trail)
  sky.insertAdjacentElement('afterend',stars)
  // Quiet intervals keep the compositor idle between brief sky events.
  stars.addEventListener('animationend',e=>e.target.classList.remove('glow','shoot'))
  let step=0,timer,wasPaused
  function twinkle(){
    timer=null
    if(stars.hidden||window.configLite)return
    if(++step%3===0)trail.classList.add('shoot')
    else stars.children[Math.floor(Math.random()*8)].classList.add('glow')
    timer=setTimeout(twinkle,8000)
  }
  motion.watch(()=>{
    const hidden=motion.covered()||body.matches('.conserve,.still,.open,.tvSettingsOpen,.inSystem')||
      root.matches('.orbiting,.tvPaused')
    if(stars.hidden!==hidden)stars.hidden=hidden
    const paused=hidden||motion.blocked()||!!window.configLite
    if(paused===wasPaused)return
    wasPaused=paused
    if(paused){
      clearTimeout(timer)
      timer=null
      const running=stars.querySelector('.glow,.shoot')
      if(running)running.classList.remove('glow','shoot')
    }else if(!timer)timer=setTimeout(twinkle,8000)
  })
})()
