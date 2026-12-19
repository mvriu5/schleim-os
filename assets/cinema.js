;(() => {
  // Only an explicit switch to "trailer" can activate the isolated native player.
  // In "still" the already displayed artwork is the sole source.
  let setting='scenes', current=null, pendingWake=false
  const gate=window.SceneMotion
  function inView(el){
    if(!el.isConnected||el.closest('[hidden]'))return false
    const details=document.getElementById('titleDetail')
    if(details&&!details.hidden&&!details.contains(el))return false
    if(el.classList.contains('sp-art')&&document.body.matches('.searching,.shelving,.apps'))return false
    if(el.closest('#finder:not(.browsing)'))return false
    if(el.closest('#shelf')&&document.body.classList.contains('searching'))return false
    return true
  }
  function release(session){
    const img=session.extra
    if(!img)return
    session.extra=null
    img.onload=img.onerror=null
    img.removeAttribute('src')
    img.remove()
  }
  function stop(){
    const session=current
    if(!session)return
    current=null
    if(session.slide)Stick.nativeSlide('')
    clearTimeout(session.timer)
    session.el.classList.remove('cinemaPaused','cinemaVideo')
    if(session.motion)session.motion.classList.remove('cinemaMotion')
    release(session)
    if(session.native){
      try{Stick.stopPreview()}catch(e){}
    }
  }
  function pause(session){
    if(session.paused)return
    session.paused=true
    session.el.classList.add('cinemaPaused')
    clearTimeout(session.timer)
    if(session.next)session.delay=Math.max(0,session.due-performance.now())
    if(session.native){
      session.native=false
      session.el.classList.remove('cinemaVideo')
      try{Stick.stopPreview()}catch(e){}
      session.next=trailer
      session.delay=3000
    }
  }
  function sync(){
    if(pendingWake&&!gate.blocked()){
      pendingWake=false
      if(!current&&setting!=='off'&&window.resumeCinema)window.resumeCinema()
    }
    const session=current
    if(!session)return
    if(!session.el.isConnected)return stop()
    if(session.held||gate.blocked()||!inView(session.el))return pause(session)
    if(!session.paused)return
    session.paused=false
    session.el.classList.remove('cinemaPaused')
    if(session.next)after(session,session.delay,session.next)
  }
  // Never run a polling loop. The short delay avoids requests as the focus
  // crosses a row. At most one extra image is loaded or decoded at a time.
  function after(session,ms,callback){
    clearTimeout(session.timer)
    session.next=callback
    session.delay=ms
    if(session.paused)return
    session.due=performance.now()+ms
    session.timer=setTimeout(()=>{
      if(session!==current)return
      sync()
      if(session!==current||session.paused)return
      session.next=null
      callback(session)
    },ms)
  }
  function scene(session){
    const url=session.urls.shift()
    if(!url)return
    if(window.Stick?.nativeSlide&&session.el.classList.contains('td-art')&&GridFocus.owns?.(4)){
      session.slide=true
      Stick.nativeSlide(url)
      after(session,7800,()=>{
        Stick.nativeSlide('')
        session.slide=false
        if(session.urls.length)after(session,1350,scene)
      })
      return
    }
    const img=session.extra=new Image()
    img.alt='';img.decoding='async';img.fetchPriority='low'
    img.referrerPolicy='no-referrer'
    img.className='cinemaSlide'+(session.el.classList.contains('td-art')?' td-image':'')
    function advance(){
      release(session)
      if(session.urls.length)after(session,1350,scene)
    }
    img.onerror=advance
    function show(){
      if(session.extra!==img)return
      session.el.appendChild(img)
      after(session,7800,advance)
    }
    img.onload=()=>{
      if(session!==current||session.extra!==img)return
      sync()
      if(session!==current)return
      if(session.paused)after(session,0,show)
      else show()
    }
    after(session,6500,advance)
    img.src=url
  }
  function unavailable(){
    const session=current
    if(!session||!session.native)return
    session.native=false
    session.el.classList.remove('cinemaVideo')
    after(session,50,scene)
  }
  function trailer(session){
    session.native=true
    session.el.classList.add('cinemaVideo')
    try{
      const {video,imdb,series}=session
      if(Stick.preview(video,imdb,series)===false)unavailable()
    }catch(e){unavailable()}
  }
  function begin(session){
    const base=session.el.querySelector('img:not(.td-poster)')
    if(base){
      base.classList.add('cinemaMotion')
      session.motion=base
    }
    if(setting==='still')return
    if(setting==='trailer'&&session.el.classList.contains('td-art')&&
      (session.video||session.imdb)&&window.Stick&&Stick.preview&&Stick.stopPreview){
      after(session,3000,trailer)
    }else if(session.urls.length)after(session,1750,scene)
  }
  function select(item,el){
    if(!item||!el){
      if(!el||current&&current.el===el)stop()
      return
    }
    if(setting==='off'||!inView(el))return
    if(current&&current.el===el&&current.item===item){
      current.held=false
      return sync()
    }
    stop()
    const urls=[], ids=new Set()
    // A cached cover and a preview can use different resolutions of the same shot.
    for(const url of [item.backdrop,...(Array.isArray(item.backdrops)?item.backdrops:[])]){
      if(typeof url!=='string')continue
      const path=url.match(/^https:\/\/images\.justwatch\.com\/backdrop\/([^/?#]+)/)
      if(!path||ids.has(path[1]))continue
      ids.add(path[1])
      if(url!==item.backdrop)urls.push(url)
      if(urls.length===2)break
    }
    current={
      item,el,urls,
      video:/^[\w-]{11}$/.test(item.trailer||'')?item.trailer:'',
      imdb:/^tt\d{7,10}$/.test(item.imdbId||'')?item.imdbId:'',
      series:item.type==='Serie',native:false
    }
    sync()
    after(current,1500,begin)
  }
  function mode(name){
    if(name===undefined)return setting
    const next=['off','still','scenes','trailer'].includes(name)?name:'off'
    document.body.classList.toggle('trailerMode',next==='trailer')
    if(next===setting)return
    const session=current
    stop()
    setting=next
    if(session)select(session.item,session.el)
  }
  function resumeIfIdle(){
    pendingWake=true
    // Let the native activity restore its focused screen first.
    Promise.resolve().then(sync)
  }
  gate.watch(sync)
  window.addEventListener('pagehide',stop)
  // Hold the exact visible shot, including a partially blended extra scene.
  // Removing its transform or slide here would reveal the first shot again.
  function hold(el){
    if(!current||current.el!==el)return
    current.held=true
    pause(current)
  }
  window.Cinema={select,hold,stop,mode,unavailable,resumeIfIdle}
})()
