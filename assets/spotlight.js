;(() => {
  const root = document.createElement('div')
  root.id = 'spotlight'
  document.body.appendChild(root)
  let revision=0,signature=''
  let appTimer
  function prepareApps(){
    if(!GridFocus.owns?.(1)||!window.Stick?.warmApps||!visible.length||apps)return
    clearTimeout(appTimer)
    const approaching=nav>=1&&nav<=2
    appTimer=setTimeout(()=>{
      if(apps||Shelf.active||Details.active||SearchUI.active||TVSettings.active||edit||
         document.hidden||document.documentElement.matches('.orbiting,.tvPaused'))return
      // These banners are local, but still avoid decoding under pressure.
      if(!approaching&&!window.allowPreload)return
      Stick.warmSky?.(config.scene)
      const entries=visible.slice(0,10).map(a=>JSON.stringify([a.id,a.name,!!a.banner,a.revision]))
      if(entries.length)Stick.warmApps(entries.join('\n'))
    },approaching?0:280)
  }
  function imageReady(id,index,ok){
    if(id!==revision||!cards[index])return
    cards[index].card.classList.toggle('nativeImage',ok)
  }
  let current, hero, buttons = [], cards = [], selected = -1

  function node(parent, name, text, tag='div') {
    const el = document.createElement(tag)
    el.className = 'sp-' + name
    if (text) el.textContent = text
    parent.appendChild(el)
    return el
  }
  function icon(parent, name) {
    const slot = node(parent,'icon')
    window.Ice.add(slot,name)
    return slot
  }
  function image(parent,url,priority) {
    // Keep an already decoded image across fresh catalogue objects and resorting.
    const previous=parent.querySelector('img:not(.cinemaSlide)')
    if(previous&&previous.getAttribute('src')===url)return
    if(previous){
      previous.onload=previous.onerror=null
      previous.removeAttribute('src')
      previous.remove()
    }
    parent.classList.remove('sp-loaded')
    if (!/^https:\/\/images\.justwatch\.com\/(poster|backdrop)\//i.test(url)) return
    const img = new Image()
    img.alt = ''
    img.decoding = 'async'
    img.fetchPriority = priority
    img.onload = () => {
      img.onload=img.onerror=null
      parent.classList.add('sp-loaded')
    }
    img.onerror = () => img.remove()
    parent.insertBefore(img,parent.querySelector('.sp-icon'))
    img.src = url
  }
  function focus(x) {
    if(selected===x&&(x<0||buttons[x]?.classList.contains('sp-focused')))return
    buttons[selected]?.classList.remove('sp-focused')
    selected = x
    buttons[x]?.classList.add('sp-focused')
    if(buttons[x])Lens.move(buttons[x])
  }
  function write(el,value){
    const text=value||''
    if(el.textContent!==text)el.textContent=text
    if(el.hidden!==!text)el.hidden=!text
  }
  function update() {
    if (!current) return
    const offers = window.Library && Library.offers ? Library.offers(current) : current.offers
    const name = offers && offers[0] && Library.serviceName(offers[0])
    write(hero.provider,name)
    const saved = item => !!(window.Library && Library.saved(item))
    const active = saved(current)
    const button = buttons[1]
    if (button.getAttribute('aria-pressed')!==String(active)) {
      button.setAttribute('aria-pressed',String(active))
      button.textContent = ''
      icon(button,active?'check':'add')
      node(button,'label',active?'Gemerkt':'Merkliste')
    }
    cards.forEach(({item,flag})=>{flag.hidden=!saved(item);Library.posterBadge(flag.parentNode,item)})
    hero.seen.hidden=!Library.seen(current)
  }
  function clear() {
    revision++;signature=''
    document.body.classList.remove('nativeHome')
    current = hero = null
    buttons = []
    cards = []
    root.textContent = ''
  }
  function problem(message) {
    clear()
    const panel = node(root,'problem')
    node(panel,'title','Entdecken')
    node(panel,'blurb',message || 'Im Moment sind keine Titel verfügbar.')
  }
  function create() {
    clear()
    const art = node(root,'art')
    node(root,'shade')
    const copy = node(root,'copy')
    const heading = node(copy,'title')
    const meta = node(copy,'meta')
    const provider = node(meta,'provider')
    const seen = node(meta,'seen')
    window.Ice.add(seen,'check')
    seen.append('Gesehen')
    const type=node(meta,'type'),facts=node(meta,'facts'),score=node(meta,'score')
    const blurb=node(copy,'blurb')
    const actions = node(copy,'actions')
    buttons = [0,1].map(i=>{
      const el = node(actions,'action',null,'button')
      el.type='button'
      el.onclick=()=>window.heroAction(i)
      return el
    })
    icon(buttons[0],'info')
    node(buttons[0],'label','Details')
    const shelf = node(root,'shelf')
    node(shelf,'caption','Entdecken')
    const row = node(shelf,'row')
    hero={art,heading,provider,seen,type,facts,score,blurb,row}
  }
  function posters(items){
    const row=hero.row
    const small=innerWidth*devicePixelRatio*.1668<=166
    const native=GridFocus.owns?.(2)&&window.Stick?.homeImages
    const urls=[]
    const previous=cards.slice()
    cards=items.slice(0,5).map((value,i)=>{
      const key=value.id||value.poster||value.title
      const old=previous.findIndex(card=>card.key===key)
      let entry
      if(old>=0)entry=previous.splice(old,1)[0]
      else{
        const card=node(row,'card')
        card.setAttribute('role','button')
        card.style.animationDelay=(i*5)+'ms'
        entry={card,key,fallback:node(card,'fallback'),flag:icon(card,'mark')}
        card.onclick=()=>window.Details.open(entry.item)
      }
      entry.item=value
      const {card,fallback}=entry
      if(row.children[i]!==card)row.insertBefore(card,row.children[i])
      if(card.getAttribute('aria-label')!==value.title)card.setAttribute('aria-label',value.title)
      write(fallback,value.title)
      const url=value.poster||''
      if(native)urls.push(url)
      else image(card,small?url.replace('/s332/','/s166/'):url,i===0?'high':'auto')
      return entry
    })
    previous.forEach(entry=>entry.card.remove())
    document.body.classList.toggle('nativeHome',!!native)
    if(native){
      const data=JSON.stringify(urls)
      if(signature!==data||previous.length){
        signature=data
        cards.forEach(({card})=>card.classList.remove('nativeImage'))
        Stick.homeImages(++revision,data)
      }
    }
  }
  function show(items,index=0) {
    if (!items || !items.length) return problem()
    if(!hero)create()
    const item=current=items[index]||items[0]
    image(hero.art,item.backdrop,'high')
    if(!document.body.matches('.shelving,.searching,.apps,.open,.inSystem,.tvSettingsOpen'))Cinema.select(item,hero.art)
    const title=item.title||'Ohne Titel'
    write(hero.heading,title)
    hero.heading.classList.toggle('sp-medium',title.length>19)
    hero.heading.classList.toggle('sp-long',title.length>40)
    write(hero.type,item.type)
    const duration=typeof item.duration==='number'&&item.duration?item.duration+' Min.':item.duration
    const genres=Array.isArray(item.genres)?item.genres.slice(0,2):[]
    write(hero.facts,[item.year,duration,...genres].filter(Boolean).join('  ·  '))
    write(hero.score,item.rating&&typeof item.rating==='number'?'IMDb '+item.rating.toFixed(1).replace('.',','):item.rating)
    write(hero.blurb,item.synopsis)
    posters(items)
    update()
    focus(selected)
  }
  window.Spotlight = {imageReady,show,focus,problem,update,prepareApps}
})()
