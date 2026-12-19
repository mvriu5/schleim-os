;(() => {
  const categories = [
    ['Netzwerk','wlan wifi internet ip dns'],
    ['Mein Fire TV','info gerät version neustart update entwickleroptionen speicher home-taste adb debugging'],
    ['Konto- und Profileinstellungen','konto profil amazon'],
    ['Apps','sortieren ausblenden einblenden anwendungen installierte'],
    ['Töne und Bildschirm','bild audio sound spiegeln ton lautstärke leistungsprofil ultra balanced performance eco'],
    ['Fernbedienungen und Bluetooth-Geräte','controller kopfhörer koppeln tastatur maus keyboard gamepad'],
    ['Benutzereinstellungen','sprache uhrzeit jugendschutz standort'],
    ['Gerätesteuerung','infrarot fernseher hdmi'],
    ['Live-TV','sender fernsehen'],
    ['Benachrichtigungen','meldungen nachrichten'],
    ['Alexa','sprachsteuerung'],
    ['Barrierefreiheit','untertitel sehschwäche vorlesen kontrast animationen'],
    ['Hilfe','support'],
    ['SchleimOS','dienste anbieter handy koppeln animationen klicktöne startklang maskottchen bildschirmschoner trailer vorschau autostart neustart boot amazon-startseite'],
    ['Datenschutz & Backup','sicherheit sicherung daten cache updates speicher wiederherstellen']
  ]
  const root=document.createElement('div')
  root.id='tvSettings'
  root.hidden=true
  root.innerHTML=`
    <div class="tsPane">
      <div class="tsSearch" role="searchbox" aria-label="Einstellungen durchsuchen">
        <i class="ice ic-search" aria-hidden="true"></i>
        <span></span>
      </div>
      <div class="tsGrid"></div>
      <div class="tsEmpty" role="status">Keine passende Einstellung gefunden</div>
    </div>
    <div class="tsKeys" data-lens-group hidden></div>`
  document.body.appendChild(root)
  const field=root.querySelector('.tsSearch'), value=field.querySelector('span')
  const grid=root.querySelector('.tsGrid'), keys=root.querySelector('.tsKeys')
  const clean=s=>s.toLowerCase().replace(/ß/g,'ss').normalize('NFD').replace(/[\u0300-\u036f]/g,'').replace(/[^a-z0-9]/g,'')
  let matches=[],query='',index=0,x=0,y=0,focus=null
  const cards=categories.map(([name,tags],id)=>{
    const card=document.createElement('div')
    card.className='tsCard'
    card.setAttribute('role','button')
    card.setAttribute('aria-label',name)
    card.innerHTML='<i class="iceIcon" aria-hidden="true"></i><span></span>'
    // Each 298 × 290 window shares one decoded 1619 × 971 ice sprite.
    const sx=[42,354,658,966,1283][id%5],sy=[51,342,640][Math.floor(id/5)]
    card.firstChild.style.backgroundPosition=(100*sx/1321)+'% '+(100*sy/681)+'%'
    card.lastChild.textContent=name
    card.dataset.terms=clean(name+' '+tags)
    card.onclick=()=>{index=matches.indexOf(id);keys.hidden=true;paint();window.selectSetting(id)}
    grid.appendChild(card)
    return card
  })
  const layout=[Array.from('QWERTZUIOPÜẞ'),Array.from('ASDFGHJKLÖÄ'),[...Array.from('YXCVBNM'),'⌫'],['Leertaste','Leeren','Fertig']]
  layout.forEach((letters,j)=>{
    const row=document.createElement('div')
    letters.forEach((char,i)=>{
      const el=document.createElement('div')
      if(char==='⌫'){
        window.Ice.add(el,'erase')
        el.setAttribute('aria-label','Zeichen löschen')
      }else el.textContent=char
      el.setAttribute('role','button')
      el.onclick=()=>{x=i;y=j;press()}
      row.appendChild(el)
    })
    keys.appendChild(row)
  })
  function paint(){
    const editing=!keys.hidden
    root.classList.toggle('tsTyping',editing)
    root.classList.toggle('tsLower',!editing&&index>=10)
    const next=editing?keys.children[y].children[x]:index<0?field:cards[matches[index]]
    if(focus!==next){
      if(focus)focus.classList.remove('lit')
      focus=next
      focus.classList.add('lit')
      if(editing&&window.Lens)Lens.move(next)
    }
    GridFocus.sync()
  }
  function filter(){
    const term=clean(query)
    matches=[]
    cards.forEach((card,id)=>{
      card.hidden=!card.dataset.terms.includes(term)
      if(!card.hidden)matches.push(id)
    })
    value.textContent=query||'Einstellungen durchsuchen'
    root.querySelector('.tsEmpty').hidden=!!matches.length
  }
  function setText(text){
    if(!api.active)return
    query=String(text).slice(0,40)
    filter()
    index=matches.length?0:-1
    paint()
  }
  function type(text){setText(query+text)}
  function press(){
    const c=layout[y][x]
    if(c==='Fertig'){keys.hidden=true;paint();return}
    setText(c==='Leeren'?'':c==='⌫'?query.slice(0,-1):query+(c==='Leertaste'?' ':c))
  }
  field.onclick=()=>{x=y=0;keys.hidden=false;index=matches.length?0:-1;paint()}
  function key(k,target=null){
    if(!api.active)return
    if(k===66)k=23
    if(k===67)return setText(query.slice(0,-1))
    if(!keys.hidden){
      if(k===23)return press()
      if(k===4)keys.hidden=true
      if(k===21||k===22)x=(x+(k===21?-1:1)+layout[y].length)%layout[y].length
      if(k===19||k===20){
        const row=Math.min(3,Math.max(0,y+(k===19?-1:1)))
        x=Math.floor((x+.5)*layout[row].length/layout[y].length)
        y=row
      }
    }else if(k===4||k===82){
      query='';index=0
      return window.selectSetting(-1)
    }else if(k===23){
      if(index<0)return field.onclick()
      return window.selectSetting(matches[index])
    }else if(target!==null)index=target
    else if(k===19)index=index<5?-1:index-5
    else if(k===20){
      if(index===-1&&matches.length)index=0
      else if((Math.floor(index/5)+1)*5<matches.length)index=Math.min(index+5,matches.length-1)
    }else if(k===21&&index>0)index--
    else if(k===22&&index>=0&&index+1<matches.length)index++
    paint()
  }
  function open(){
    api.active=true;root.hidden=false
    document.body.classList.add('tvSettingsOpen')
    filter()
    paint()
  }
  function close(){
    api.active=false;root.hidden=true;keys.hidden=true
    document.body.classList.remove('tvSettingsOpen')
    if(window.Lens)Lens.reset()
  }
  document.addEventListener('keydown',e=>{
    if(!api.active||e.ctrlKey||e.altKey||e.metaKey||!e.key)return
    if(e.key.length!==1&&e.key!=='Backspace')return
    e.preventDefault();e.stopImmediatePropagation()
    if(window.Ambient&&Ambient.activity())return
    if(e.key==='Backspace')key(67)
    else type(e.key)
  },true)
  const api=window.TVSettings={active:false,open,close,key,type,
    grid:()=>keys.hidden&&index>=0?{kind:5,index,size:matches.length}:null}
})()
