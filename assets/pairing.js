;(() => {
  const layer = document.createElement('div')
  layer.id = 'pairTV'
  layer.setAttribute('role','dialog')
  layer.setAttribute('aria-modal','true')
  layer.setAttribute('aria-labelledby','pairTitle')
  let interval, timeout, buttons, selected, waiting

  function control(action) {
    try { return JSON.parse(window.Stick.remote(action)) || {error:true} }
    catch(e) { return {error:true} }
  }
  function clearTimers(){
    clearInterval(interval)
    clearTimeout(timeout)
  }
  function close(){
    if(!api.active)return
    clearTimers()
    if(waiting)control('cancel')
    waiting=api.active=false
    layer.textContent=''
    layer.remove()
    if(typeof window.refreshSettings==='function')window.refreshSettings()
  }
  function node(parent,tag,text){
    const el=document.createElement(tag)
    if(text)el.textContent=text
    parent.appendChild(el)
    return el
  }
  function highlight(i){
    selected=i
    buttons.forEach((b,j)=>b.classList.toggle('chosen',i===j))
  }
  function draw(title,description,choices,info){
    clearTimers()
    layer.textContent=''
    const panel=node(layer,'div')
    panel.className='pairPanel'
    if(info){
      const box=node(panel,'div')
      box.className='pairCode'
      try{
        const qr=window.qrcode(0,'M')
        qr.addData(info.url)
        qr.make()
        box.innerHTML=qr.createSvgTag(5,20)
      }catch(e){box.remove()}
    }
    const content=node(panel,'div')
    node(content,'h2',title).id='pairTitle'
    node(content,'p',description)
    if(info){
      node(content,'div',info.url).className='pairURL'
      node(content,'div',info.pin).className='pairDigits'
      node(content,'div','PIN gültig für 2:00 min · 5 Versuche').id='pairTime'
      node(content,'p','HTTP ist unverschlüsselt. Nutze die Fernbedienung nur in einem vertrauenswürdigen privaten WLAN.').className='pairNote'
    }
    const actions=node(content,'div')
    actions.className='pairActions'
    buttons=choices.map(([label,action])=>{
      const button=node(actions,'button',label)
      button.onclick=action
      return button
    })
    highlight(0)
  }
  function finished(title){
    waiting=false
    draw(title,'',[])
    timeout=setTimeout(close,1000)
  }
  function failed(expired){
    if(waiting)control('cancel')
    waiting=false
    draw(expired?'PIN ungültig':'Verbindung nicht möglich',
      expired?'Die Zeit oder die fünf Versuche sind abgelaufen. Fordere eine neue PIN an.':
      'Prüfe, ob dein Stick mit dem privaten WLAN verbunden ist.',
      [[expired?'Neue PIN':'Erneut versuchen',start],['Zurück',close]])
  }
  function disconnect(){
    const state=control('stop')
    if(state.error||state.paired)draw('Trennen fehlgeschlagen','',[['Erneut versuchen',disconnect],['Zurück',close]])
    else finished('Handy getrennt')
  }
  function start(){
    if(control('status').paired){
      draw('Handy verbunden','Du kannst SchleimOS mit deinem Handy steuern.',[['Zurück',close],['Trennen',disconnect]])
      return
    }
    waiting=true
    const info=control('pair')
    if(info.error||!info.url||!/^\d{6}$/.test(info.pin))return failed(false)
    const end=Date.now()+120000
    draw('Handy verbinden','Verbinde dein Handy mit demselben WLAN. Scanne den QR-Code oder öffne diese Adresse und gib die PIN ein.',[['Abbrechen',close]],info)
    interval=setInterval(()=>{
      const state=control('status')
      if(state.error)return failed(false)
      if(state.paired)return finished('Handy verbunden')
      const seconds=Math.ceil((end-Date.now())/1000)
      if(seconds<=0||!state.pin)return failed(true)
      layer.querySelector('#pairTime').textContent='PIN gültig für '+Math.floor(seconds/60)+':'+('0'+seconds%60).slice(-2)+' min · 5 Versuche'
    },1000)
  }
  const api=window.Pairing={
    active:false,
    open(){
      if(api.active)return
      api.active=true
      document.body.appendChild(layer)
      start()
    },
    close,
    key(k){
      if(!api.active)return false
      if(k===4||k===82)close()
      else if(buttons.length){
        if(k===21||k===19)highlight(0)
        if(k===22||k===20)highlight(buttons.length-1)
        if(k===23||k===66)buttons[selected].click()
      }
      return true
    }
  }
})()
