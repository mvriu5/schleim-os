;(() => {
  const root = document.createElement('div')
  root.id = 'spotlight'
  document.body.appendChild(root)
  let current, provider, buttons = [], cards = [], selected = -1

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
  function image(parent,url,hero=false) {
    if (!/^https:\/\/images\.justwatch\.com\//i.test(url)) return
    const img = new Image()
    img.alt = ''
    img.decoding = 'async'
    if (hero) img.fetchPriority = 'high'
    img.onload = () => parent.classList.add('sp-loaded')
    img.onerror = () => img.remove()
    parent.appendChild(img)
    img.src = url
  }
  function focus(x) {
    selected = x
    buttons.forEach((button,index)=>button.classList.toggle('sp-focused',index===x))
    if(buttons[x])Lens.move(buttons[x])
  }
  function update() {
    if (!current) return
    const offers = window.Library && Library.offers ? Library.offers(current) : current.offers
    const name = offers && offers[0] && Library.serviceName(offers[0])
    provider.hidden = !name
    provider.textContent = name || ''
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
    const seen=root.querySelector('.sp-seen')
    if(seen)seen.hidden=!Library.seen(current)
  }
  function clear() {
    current = null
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
  function show(items,index=0) {
    if (!items || !items.length) return problem()
    const item = items[index] || items[0]
    if (item===current && cards.length===Math.min(items.length,5) &&
      cards.every((card,i)=>card.item===items[i])) return update()
    clear()
    current = item
    const art = node(root,'art')
    image(art,item.backdrop,true)
    if(!document.body.matches('.shelving,.searching,.apps,.open,.inSystem,.tvSettingsOpen'))Cinema.select(item,art)
    node(root,'shade')
    const copy = node(root,'copy')
    const title = item.title || 'Ohne Titel'
    const heading = node(copy,'title',title)
    if (title.length>19) heading.classList.add('sp-medium')
    if (title.length>40) heading.classList.add('sp-long')
    const meta = node(copy,'meta')
    provider = node(meta,'provider')
    const seen = node(meta,'seen')
    window.Ice.add(seen,'check')
    seen.append('Gesehen')
    if (item.type) node(meta,'type',item.type)
    const duration = typeof item.duration==='number' && item.duration ? item.duration+' Min.' : item.duration
    const genres = Array.isArray(item.genres) ? item.genres.slice(0,2) : []
    const facts = [item.year,duration,...genres].filter(Boolean)
    if (facts.length) node(meta,'facts',facts.join('  ·  '))
    if (item.rating) node(meta,'score',typeof item.rating==='number' ?
      'IMDb '+item.rating.toFixed(1).replace('.',',') : item.rating)
    if (item.synopsis) node(copy,'blurb',item.synopsis)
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
    items.slice(0,5).forEach((value,i)=>{
      const card = node(row,'card')
      card.setAttribute('role','button')
      card.setAttribute('aria-label',value.title)
      card.style.animationDelay = (i*35)+'ms'
      node(card,'fallback',value.title)
      image(card,value.poster)
      const flag = icon(card,'mark')
      flag.hidden = true
      cards.push({item:value,flag})
      card.onclick = ()=>window.Details.open(value)
    })
    update()
    focus(selected)
  }
  window.Spotlight = {show,focus,problem,update}
})()
