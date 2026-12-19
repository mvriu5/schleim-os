;(() => {
 const menu=document.createElement('div')
 menu.id='quickMenu'
 menu.setAttribute('role','dialog')
 menu.setAttribute('aria-modal','true')
 menu.hidden=true
 document.body.appendChild(menu)
 let choices=[],at=0
 function current(){
  if(Details.active)return Details.current()
  if(SearchUI.active)return SearchUI.current()
  if(Shelf.active)return Shelf.current()
  if(!edit&&!apps&&nav<0)return titles[0]
 }
 function close(){
  menu.hidden=true;menu.textContent='';choices=[]
  resumeCinema()
 }
 function paint(i){
  at=i
  choices.forEach((b,j)=>b.classList.toggle('focus',j===i))
  Lens.move(choices[i])
 }
 function redraw(){
  if(Details.active)Details.refresh()
  if(SearchUI.active)SearchUI.refresh()
  if(Shelf.active)Shelf.refresh()
  Spotlight.update()
 }
 function open(){
  const item=current()
  if(!item)return
  Cinema.stop()
  menu.hidden=false
  const panel=document.createElement('div')
  panel.className='qPanel'
  panel.dataset.lensGroup=''
  menu.appendChild(panel)
  const title=document.createElement('h2')
  title.textContent=item.title
  panel.appendChild(title)
  const options=[
   [Library.seen(item)?'Gesehen-Markierung entfernen':'Als gesehen markieren',()=>{Library.toggleSeen(item);redraw()}],
   [Library.saved(item)?'Von der Merkliste entfernen':'Auf die Merkliste',()=>{Library.toggle(item);redraw()}],
   ['Direkt öffnen',()=>Library.quick(item)],
   ['Trailer',()=>Library.trailer(item)],
   ['Schließen',()=>{}]
  ]
  if(!Details.active)options.splice(3,0,['Details',()=>Details.open(item)])
  choices=options.map(([label,run],i)=>{
    const b=document.createElement('button')
    b.textContent=label
    b.onpointermove=e=>{if(e.pointerType==='mouse'&&at!==i)paint(i)}
    b.onclick=()=>{close();run()}
    panel.appendChild(b)
    return b
  })
  paint(0)
 }
 menu.onclick=e=>{if(e.target===menu)close()}
 function key(k){
  if(k===4||k===82||k===104)close()
  else if(k===19||k===20)paint((at+(k===19?-1:1)+choices.length)%choices.length)
  else if(k===23)choices[at].click()
 }
 window.QuickMenu={get active(){return !menu.hidden},open,close,key}
})()

function resumeCinema(){
 if(QuickMenu.active||Safety.active||TVSettings.active||SystemPanels.active||Pairing.active||edit)return
 if(Details.active){
  const item=Details.current()
  if(item)Cinema.select(item,document.querySelector('.td-art'))
 }else if(SearchUI.active)SearchUI.paint()
 else if(Shelf.active)Shelf.paint()
 else if(titles.length&&!apps)Cinema.select(titles[0],document.querySelector('.sp-art'))
}
function physicalText(text){
 if(!text||Pairing.active||QuickMenu.active)return
 Ambient.activity()
 if(Safety.active){Safety.type(text);return}
 if(TVSettings.active){TVSettings.type(text);return}
 if(edit||SystemPanels.active)return
 if(Details.active)Details.close()
 if(!SearchUI.active)SearchUI.open()
 SearchUI.type(text)
}
function phoneInput(code,text){
 if(Safety.active)return
 if(text!=null)phoneSearch(text)
 else key(code)
}
function restoreFromPhone(){
 Ambient.activity()
 Cinema.stop()
 if(Pairing.active)Pairing.close()
 Safety.restorePrompt()
}
document.addEventListener('contextmenu',e=>{e.preventDefault();key(4)})
document.addEventListener('wheel',e=>{
 if(e.deltaY){e.preventDefault();key(e.deltaY<0?19:20)}
},{passive:false})
