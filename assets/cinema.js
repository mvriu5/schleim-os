;(() => {
  // Only an explicit switch to "trailer" can activate the isolated native player.
  // In "still" the already displayed artwork is the sole source.
  let setting='scenes', current=null
  const reduced=window.matchMedia('(prefers-reduced-motion: reduce)')

  function allowed(){
    return !document.hidden&&!reduced.matches&&!document.body.matches('.still,.open,.inSystem,.tvSettingsOpen')&&
      !document.documentElement.classList.contains('orbiting')
  }
  function visible(el){
    if(!allowed()||!el.isConnected||el.closest('[hidden]'))return false
    const details=document.getElementById('titleDetail')
    if(details&&!details.hidden&&!details.contains(el))return false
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
    clearTimeout(session.timer)
    if(session.motion)session.motion.classList.remove('cinemaMotion')
    release(session)
    if(session.native){
      try{Stick.stopPreview()}catch(e){}
    }
  }
  function active(session){
    if(current!==session)return false
    if(visible(session.el)&&session.el.offsetWidth&&getComputedStyle(session.el).visibility!=='hidden')return true
    stop()
    return false
  }
  // Never run a polling loop. The short delay avoids requests as the focus
  // crosses a row. At most one extra image is loaded or decoded at a time.
  function after(session,ms,callback){
    clearTimeout(session.timer)
    session.timer=setTimeout(()=>{if(active(session))callback(session)},ms)
  }
  function scene(session){
    const url=session.urls.shift()
    if(!url)return
    const img=session.extra=new Image()
    img.alt='';img.decoding='async';img.fetchPriority='low'
    img.referrerPolicy='no-referrer'
    img.className='cinemaSlide'+(session.el.classList.contains('td-art')?' td-image':'')
    function advance(){
      release(session)
      if(session.urls.length)after(session,1350,scene)
    }
    img.onerror=advance
    img.onload=()=>{
      if(!active(session)||session.extra!==img)return
      session.el.appendChild(img)
      after(session,7800,advance)
    }
    after(session,6500,advance)
    img.src=url
  }
  function unavailable(){
    const session=current
    if(!session||!session.native||!active(session))return
    session.native=false
    after(session,50,scene)
  }
  function trailer(session){
    session.native=true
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
    if(setting==='off'||!visible(el))return
    if(current&&current.el===el&&current.item===item)return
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
  function onVisibilityChange(){if(current&&!allowed())stop()}
  const observer=new MutationObserver(onVisibilityChange)
  observer.observe(document.documentElement,{attributes:true,attributeFilter:['class']})
  observer.observe(document.body,{attributes:true,attributeFilter:['class']})
  document.addEventListener('visibilitychange',onVisibilityChange)
  window.addEventListener('pagehide',stop)
  reduced.addEventListener('change',onVisibilityChange)
  window.Cinema={select,stop,mode,unavailable}
})()
