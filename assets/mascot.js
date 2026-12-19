;(() => {
  const mark = document.querySelector('header img[src="mark.svg"]')
  if (!mark) return

  // Keep a stable space in the header when the character celebrates over a detail view.
  const nook = document.createElement('div')
  nook.id = 'slimeNook'
  nook.setAttribute('aria-hidden', 'true')
  mark.replaceWith(nook)
  const buddy = document.createElement('div')
  buddy.id = 'slimeBuddy'
  buddy.setAttribute('aria-hidden', 'true')
  buddy.innerHTML = `
    <svg class="slimeBody" viewBox="0 0 100 100">
      <defs>
        <radialGradient id="slimeMint" cx=".35" cy=".22" r=".83">
          <stop stop-color="#adffe2"/><stop offset=".62" stop-color="#79ffcf"/>
          <stop offset="1" stop-color="#34d9ac"/>
        </radialGradient>
      </defs>
      <path fill="url(#slimeMint)" d="M6 65Q14 15 50 15T94 65Q99 93 76 86Q65 78 55 86Q50 91 45 86Q35 78 24 86Q1 93 6 65"/>
      <g fill="none" stroke="#fff" stroke-linecap="round">
        <path stroke-width="5" d="M24 39Q27 33 33 30"/>
        <path stroke-width="3" opacity=".6" d="M85 62q3 10 0 14"/>
      </g>
      <g class="slimeFace" stroke="#082435" stroke-linecap="round" fill="none">
        <g class="slimeEyes" stroke-width="9">
          <path d="M35 47v9"/><path class="slimeRight" d="M65 47v9"/>
        </g>
        <g stroke-width="5.8">
          <path class="slimeWink" d="M59 53q6-8 12 0"/>
          <path class="slimeDream" d="M28 52q7 8 14 0m16 0q7 8 14 0"/>
          <path class="slimeJoy" d="M28 52q7-11 14 0m16 0q7-11 14 0"/>
        </g>
        <path class="slimeSmile" stroke-width="3.8" d="M44 62q6 8 12 0"/>
        <g class="slimeJoy" stroke="none">
          <path fill="#082435" d="M40 58h20q-1 13-10 13T40 58"/>
          <path fill="#ff91a9" d="M44 68q6-7 12 0-5 6-12 0"/>
          <path fill="#ff94ae" d="M19 61a7 4 0 1 0 14 0a7 4 0 1 0-14 0m48 0a7 4 0 1 0 14 0a7 4 0 1 0-14 0"/>
        </g>
      </g>
    </svg>
    <svg class="slimeBits" viewBox="0 0 100 100">
      <path class="slimeLove" fill="#ff96ad" d="M50 14Q27-1 35-10q6-6 15 1 9-7 15-1Q73-1 50 14"/>
      <path class="slimeCheck" fill="none" stroke="#cdffeb" stroke-width="7" stroke-linecap="round" stroke-linejoin="round" d="M66 14l9 9L94 2"/>
      <g class="slimeStars" fill="#ffebae">
        <path d="M50-25Q53-10 66-9 53-7 50 7 47-7 34-9 47-11 50-25"/>
        <path d="M11 0Q13 11 23 12 13 14 11 25 9 14-1 12 9 11 11 0M89 0Q91 11 101 12 91 14 89 25 87 14 77 12 87 11 89 0"/>
        <path fill="#fff" d="M-9 31l3 7 7 3-7 3-3 7-3-7-7-3 7-3zm118 0 3 7 7 3-7 3-3 7-3-7-7-3 7-3z"/>
      </g>
    </svg>`
  nook.appendChild(buddy)

  const gate = window.SceneMotion
  const gaze = {19:[0,-6],20:[0,6],21:[-7,0],22:[7,0]}
  const duration = {move:440,click:460,saved:1120,seen:920,five:1580}
  let enabled = true, timer, celebrating = false, remaining=0, deadline=0

  function reset(){
    clearTimeout(timer)
    timer = null
    remaining = 0
    buddy.classList.remove('slimePaused')
    if (buddy.parentNode !== nook) nook.appendChild(buddy)
    buddy.removeAttribute('data-act')
    celebrating = false
  }
  function sync(){
    if(!remaining)return
    if(document.hidden||document.documentElement.matches('.orbiting,.tvPaused')||
      gate.reduced.matches||document.body.classList.contains('still'))return reset()
    // A celebration floats above the detail view. Ordinary gestures belong
    // to the header and should never replay after that screen has gone.
    if(buddy.parentNode===nook&&gate.covered())return reset()
    if(gate.blocked()){
      if(timer){
        clearTimeout(timer)
        timer=null
        remaining=deadline-performance.now()
        if(remaining<=0)return reset()
      }
      buddy.classList.add('slimePaused')
    }else if(!timer){
      buddy.classList.remove('slimePaused')
      deadline=performance.now()+remaining
      timer=setTimeout(reset,remaining)
    }
  }
  function enable(value){
    enabled = !!value
    reset()
    if (enabled && !nook.isConnected) mark.replaceWith(nook)
    if (!enabled && nook.isConnected) nook.replaceWith(mark)
  }
  function react(act, key){
    if (!enabled || !Object.prototype.hasOwnProperty.call(duration,act)) return
    const special = act === 'five' || act === 'saved' || act === 'seen'
    // A held arrow should never restart a gesture or interrupt the dance.
    if (!special && (celebrating || (act === 'move' && remaining) || gate.blocked())) return
    const covered = gate.covered()
    if (covered && !special) return
    reset()
    celebrating = special
    if (special && covered) document.body.appendChild(buddy)
    if (act === 'move'){
      const [x,y] = gaze[key] || gaze[22]
      buddy.style.setProperty('--look', 'translate(' + x + 'px,' + y + 'px)')
    }
    buddy.dataset.act = act
    remaining=duration[act]
    sync()
  }
  gate.watch(sync)
  window.Mascot = {enable,react}
})()
