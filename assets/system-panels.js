;(() => {
  function add(parent,tag,cls,text){
    const el=document.createElement(tag)
    el.className=cls
    if(text!=null)el.textContent=String(text)
    parent.appendChild(el)
    return el
  }
  const root=add(document.body,'div','')
  root.id='systemPanels'
  root.hidden=true
  const back=add(root,'div','sysBack')
  back.setAttribute('role','button')
  back.setAttribute('aria-label','Zurück')
  Ice.add(back,'back')
  const parentName=add(back,'span','')
  const intro=add(root,'div','sysIntro')
  const art=add(intro,'div','sysArt')
  const heading=add(intro,'h1','sysTitle')
  const copy=add(intro,'div','sysCopy')
  copy.setAttribute('aria-live','polite')
  const panel=add(root,'div','sysPanel')
  const list=add(panel,'div','sysList')
  list.setAttribute('data-lens-group','')
  const stack=[]
  const current=()=>stack[stack.length-1]
  let rows=[],info={}
  const valueOf=v=>v==null?'':typeof v==='boolean'?(v?'An':'Aus'):String(v)

  function focus(index){
    const state=current()
    if(!state)return
    state.index=Math.min(rows.length-1,Math.max(0,index))
    const row=rows[state.index],next=list.children[state.index]
    const old=list.querySelector('.lit')
    if(old===next)return
    if(old&&old!==next)old.classList.remove('lit')
    next.classList.add('lit')
    const value=valueOf(row.value)
    const details=[row.description]
    if(row.label.length>40)details.unshift(row.label)
    if(value.length>23)details.push(value)
    copy.textContent=details.filter(Boolean).join('\n')||value
    Lens.move(next)
  }
  function activate(){
    const row=rows[current().index]
    if(row.page!=null){
      stack.push({id:row.page,index:0})
      render()
    }else if(row.leaf)window.settingLeaf(row.leaf)
    else if(row.action)window.settingAction(row.action)
  }
  function render(){
    Lens.reset()
    const state=current()
    const page=window.settingPage(state.id,info)
    state.title=page.title
    parentName.textContent=stack.length>1?stack[stack.length-2].title:'Einstellungen'
    heading.textContent=page.title
    heading.classList.toggle('sysLong',page.title.length>20)
    rows=page.rows.length?page.rows:[{label:'Keine Einträge'}]
    list.textContent=''
    rows.forEach((row,i)=>{
      const el=add(list,'div','sysItem')
      const action=row.page!=null||row.action||row.leaf
      if(action)el.setAttribute('role','button')
      if(row.icon&&/^[a-z-]+$/.test(row.icon))Ice.add(el,row.icon)
      add(el,'span','sysLabel',row.label)
      const value=valueOf(row.value)
      if(value)add(el,'span','sysValue',value)
      if(row.page!=null)Ice.add(el,'arrow')
      else if(row.leaf){
        Ice.add(el,'up').classList.add('sysExternal')
        el.setAttribute('aria-label',row.label+' in Fire OS öffnen')
      }
      el.onpointermove=e=>{if(e.pointerType==='mouse'&&current().index!==i)focus(i)}
      el.onclick=()=>{focus(i);activate()}
    })
    focus(state.index)
  }
  function refresh(read=true){
    if(root.hidden)return
    if(read)info=window.readDeviceInfo()||{}
    render()
  }
  function open(id){
    stack.length=0
    stack.push({id,index:0})
    art.textContent=''
    const source=document.querySelectorAll('.tsGrid .tsCard .iceIcon')[id]
    if(source)art.appendChild(source.cloneNode(false))
    document.body.classList.add('inSystem')
    root.hidden=false
    refresh()
  }
  function suspend(){
    Lens.reset()
    root.hidden=true
    document.body.classList.remove('inSystem')
  }
  function resume(){
    if(!stack.length)return false
    document.body.classList.add('inSystem')
    root.hidden=false
    refresh()
    return true
  }
  function close(){
    suspend()
    stack.length=0
    info={};rows=[]
    list.textContent=copy.textContent=''
  }
  function key(k){
    if(root.hidden)return
    if(k===4||k===21||k===82){
      if(stack.length===1)return window.selectSetting(-2)
      stack.pop()
      return render()
    }
    if(k===19||k===20)return focus(current().index+(k===19?-1:1))
    if(k===23||k===66||(k===22&&rows[current().index].page!=null))activate()
  }
  back.onclick=()=>key(4)
  window.SystemPanels={get active(){return !root.hidden},open,close,key,refresh,suspend,resume}
})()
