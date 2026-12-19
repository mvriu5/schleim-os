// All resources are packaged with the app. Preserve key order on first open,
// including a second lazy load when the user immediately selects pairing.
const OptionalView=(()=>{
 const loaded=new Map()
 let pending
 function load(file){
  if(loaded.has(file))return loaded.get(file)
  const task=new Promise((resolve,reject)=>{
   const css=file.endsWith('.css')
   const el=document.createElement(css?'link':'script')
   if(css){el.rel='stylesheet';el.href=file}
   else {el.async=false;el.src=file}
   el.onload=resolve
   el.onerror=()=>{loaded.delete(file);el.remove();reject(Error(file))}
   document.head.appendChild(el)
  })
  loaded.set(file,task)
  return task
 }
 function open(files,show){
  if(pending)return
  const keys=pending=[]
  Promise.all(files.map(load)).then(()=>{
   if(pending!==keys)return
   pending=null
   show()
   for(const [code,sound] of keys)key(code,sound)
  },()=>{
   if(pending!==keys)return
   pending=null
   Safety.notice('Ansicht konnte nicht geladen werden. Bitte erneut versuchen.')
  })
 }
 window.TVSettings={active:false,close(){}}
 window.SystemPanels={active:false,close(){},resume(){return false}}
 window.Pairing={active:false}
 return {
  settings:()=>open(['settings.css','system-panels.css','setting-items.js','system-panels.js','settings.js'],()=>settings(true)),
  pairing:()=>open(['pairing.css','qrcode.js','pairing.js'],()=>Pairing.open()),
  queue(code,sound){
   if(!pending)return false
   if(pending.length<64)pending.push([code,sound])
   return true
  },
  cancel(){pending=null}
 }
})()
