// The only motion timer runs while the saver is visible and motion is enabled.
;(function () {
  const root = document.documentElement
  const reduced = window.SceneMotion.reduced
  const still = () => reduced.matches || document.body.classList.contains('still')
  const sky = document.getElementById('sky')
  const tint = document.createElement('div')
  tint.id = 'daySky'
  tint.setAttribute('aria-hidden', 'true')
  sky.insertAdjacentElement('afterend', tint)

  const saver = document.createElement('div')
  saver.id = 'orbit'
  saver.hidden = true
  document.body.appendChild(saver)
  let awake = true, delay = 5, idleTimer, idleAt=0, minuteTimer
  let clock, calendar, astronaut, flightTimer, started
  // Seconds in the two-minute orbit, astronaut x/y, clock x/y.
  const route = [
    [0,65,54,8,21], [18,73,17,7,54], [37.2,39,8,28,63],
    [55.2,8,16,57,56], [74.4,10,55,59,20], [97.2,36,63,35,10],
    [120,65,54,8,21]
  ]

  function fly() {
    if (saver.hidden || !foreground() || still()) return
    const elapsed = (performance.now()-started)/1000
    const t = elapsed%120
    let i = 1
    while (route[i][0] < t) i++
    const a=route[i-1], b=route[i]
    const phase = .5-.5*Math.cos(Math.PI*(t-a[0])/(b[0]-a[0]))
    const at = k => (a[k]+(b[k]-a[k])*phase).toFixed(3)
    const hover = Math.cos(2*Math.PI*elapsed/11)
    astronaut.style.transform = 'translate3d('+at(1)+'vw,'+at(2)+'vh,0) translateY('+
      (.7*hover-.1).toFixed(3)+'vw) rotate('+(-.5-12.5*hover).toFixed(2)+'deg)'
    clock.parentNode.style.transform = 'translate3d('+at(3)+'vw,'+at(4)+'vh,0)'
    flightTimer=setTimeout(fly,document.body.classList.contains('conserve')?168:84)
  }

  function prepare() {
    if (clock) return
    saver.innerHTML = `
      <div class="orbitStars" aria-hidden="true"></div>
      <div class="orbitTime"><time></time><div></div></div>
      <div class="orbitPath" aria-hidden="true">
        <svg viewBox="0 0 270 226">
          <defs>
            <linearGradient id="porcelain" x1="0" y1="0" x2=".36" y2="1">
              <stop stop-color="#fff"/><stop offset=".62" stop-color="#def1fc"/>
              <stop offset="1" stop-color="#8097bc"/>
            </linearGradient>
            <linearGradient id="glass" x1=".2" y1="0" x2=".8" y2="1">
              <stop stop-color="#477594"/><stop offset=".44" stop-color="#0b213c"/>
              <stop offset="1" stop-color="#163456"/>
            </linearGradient>
            <linearGradient id="jelly" x1=".4" y1="0" x2=".6" y2="1">
              <stop stop-color="#9dffe2"/><stop offset=".65" stop-color="#5aefc5"/>
              <stop offset="1" stop-color="#28bbae"/>
            </linearGradient>
          </defs>
          <g fill="none" stroke="#90b5d7" stroke-width="2.1" stroke-linecap="round">
            <path d="M92 140C46 154 86 202 40 200S8 153 38 173"/>
            <path stroke="#496387" stroke-width="5" d="M39 173l5 4"/>
          </g>
          <g stroke="#0e2342" stroke-width="3" stroke-linejoin="round" fill="url(#porcelain)">
            <rect x="84" y="89" width="79" height="62" rx="14" fill="#6a86a7"/>
            <path d="M123 144l-4 23-19 9-7-10 5-15 8-16m40 8 15 14 2 19-17 5-7-16-11-8"/>
            <path fill="#405579" d="M97 160l20 9-5 12q-3 6-10 3l-14-6q-5-3-1-10zm42 9 23-6q11 0 10 14l-25 7z"/>
            <path d="M104 105Q81 107 71 82q-6-9-11-2t1 20q10 25 40 26m61-22q15-1 27 9l21 8-4 17q-36-5-51-15"/>
            <path d="M60 93Q45 74 53 73q0-12 11-6 7 0 7 9 8-4 6 6l-4 6zm146 28q8-10 12 0l11 6q6 5-1 10-1 10-24 0z"/>
            <path stroke="var(--aura)" stroke-width="5" d="M63 99l14-8m116 44 6-16"/>
            <path d="M101 104q-7 12-3 33l3 13q24 12 56-3l4-36z"/>
            <rect x="108" y="118" width="43" height="26" rx="7" fill="#6682a2"/>
            <rect x="111" y="120" width="37" height="18" rx="5" fill="#142a46"/>
            <path d="M116 130h12" stroke="#67ffd8" stroke-width="3.5"/>
            <circle cx="140" cy="130" r="3" stroke="none" fill="#ffb479"/>
            <path stroke="#849bb5" d="M170 58l16-34"/>
            <circle cx="186" cy="24" r="4" fill="var(--aura)"/>
            <rect x="67" y="54" width="128" height="34" rx="12" fill="#6682a2"/>
            <rect x="74" y="17" width="114" height="99" rx="47"/>
            <rect x="81" y="28" width="100" height="80" rx="38" fill="url(#glass)"/>
          </g>
          <path fill="url(#jelly)" d="M92 81Q97 44 131 44t39 37q2 19-15 14-9-4-16 0t-16 0-19 0Q91 99 92 81"/>
          <g stroke-linecap="round" fill="none">
            <path stroke="#0a3446" stroke-width="7" d="M118 68v6m26-6v6"/>
            <path stroke="#0a3446" stroke-width="2.4" d="M126 79q5 6 10 0"/>
            <path stroke="white" opacity=".8" stroke-width="4" d="M106 61q4-6 10-7"/>
            <path stroke="white" opacity=".6" stroke-width="3" d="M93 48q9-14 30-14m5 0h4"/>
            <path stroke="#89caff" opacity=".6" stroke-width="2" d="M172 82q-3 8-9 12"/>
          </g>
        </svg>
      </div>`
    clock = saver.querySelector('time')
    calendar = clock.nextElementSibling
    astronaut = saver.querySelector('.orbitPath')
    // Stars are painted once, with a few brighter accents.
    const stars = saver.querySelector('.orbitStars')
    for (let i=0;i<42;i++) {
      const star = document.createElement('i')
      star.style.cssText = 'left:' + Math.random()*99 + '%;top:' + (32+Math.random()*67) +
        '%;opacity:' + (.2+Math.random()*.55)
      stars.appendChild(star)
    }
  }

  function foreground() { return awake && !document.hidden }

  function updateTime() {
    clearTimeout(minuteTimer)
    if (!foreground()) return
    const now = new Date(), hour = now.getHours()
    const theme = hour < 5 ? 'night' : hour < 9 ? 'dawn' : hour < 17 ? 'day' : hour < 21 ? 'dusk' : 'night'
    if (root.dataset.light !== theme) root.dataset.light = theme
    if (!saver.hidden) {
      clock.textContent = now.toTimeString().slice(0,5)
      calendar.textContent = now.toLocaleDateString('de-DE',{weekday:'long', day:'numeric', month:'long'})
      // Stationary mode still changes positions once per minute to protect the panel.
      if (still()) {
        const side = now.getMinutes()%2
        astronaut.style.transform = 'translate('+(side ? 13 : 68)+'vw,'+(10+Math.random()*45)+'vh)'
        clock.parentNode.style.transform = 'translate('+(side ? 57 : 9)+'vw,'+(16+Math.random()*45)+'vh)'
      }
    }
    minuteTimer = setTimeout(updateTime, 60050 - now.getSeconds()*1000 - now.getMilliseconds())
  }

  function idleCheck(){
    idleTimer=null
    const remaining=idleAt-performance.now()
    if(remaining>0)idleTimer=setTimeout(idleCheck,Math.ceil(remaining))
    else start()
  }
  function arm() {
    if (!foreground() || delay<=0 || !saver.hidden) {
      clearTimeout(idleTimer)
      idleTimer=null
      return
    }
    // Holding a direction changes only the deadline, never recreates timers.
    const target=performance.now()+delay*60000
    if(idleTimer && target<idleAt){
      clearTimeout(idleTimer)
      idleTimer=null
    }
    idleAt=target
    if(!idleTimer)idleTimer=setTimeout(idleCheck,delay*60000)
  }
  function start() {
    if (!foreground() || !saver.hidden) return
    clearTimeout(idleTimer)
    idleTimer=null
    prepare()
    saver.hidden = false
    root.classList.add('orbiting')
    updateTime()
    started=performance.now()
    fly()
  }
  function stop() {
    clearTimeout(flightTimer)
    saver.hidden = true
    root.classList.remove('orbiting')
  }
  function activity() {
    const consumed = !saver.hidden
    if (consumed) stop()
    arm()
    return consumed
  }
  function sync() {
    if (!foreground()) stop()
    updateTime()
    arm()
  }
  function pause() { awake=false; root.classList.add('tvPaused'); sync() }
  function resume() {
    const wasPaused=!awake
    awake=true
    root.classList.remove('tvPaused')
    sync()
    // Activity resume already calls resumeCinema(). HDMI wake only calls us.
    if(wasPaused&&window.Cinema)window.Cinema.resumeIfIdle()
  }
  function motionChanged(){
    if(saver.hidden)return
    clearTimeout(flightTimer)
    updateTime()
    fly()
  }
  if(reduced.addEventListener)reduced.addEventListener('change',motionChanged)
  else reduced.addListener(motionChanged)
  function setDelay(minutes) {
    delay = Number.isFinite(+minutes) ? Math.min(1440,Math.max(0,+minutes)) : 5
    arm()
  }
  window.Ambient = {start,activity,pause,resume,setDelay,motionChanged}
  document.addEventListener('visibilitychange',sync)
  saver.addEventListener('click',event=>{event.stopPropagation();activity()})
  sync()
})()
