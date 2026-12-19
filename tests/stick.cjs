// Fire OS 7, installed release APK. Run with node tests/stick.cjs 192.168.x.y:5555
// No force-stop, log wipe, playback, settings changes or persistent instrumentation.
const {execFileSync}=require('node:child_process')
const fs=require('node:fs')
const path=require('node:path')
const assert=require('node:assert/strict')
const pkg='de.schleimos.tv'

function analyse(log,stats){
 const frames=stats.split(/\r?\n/).filter(s=>/^\d+,/.test(s)).map(s=>s.split(',').map(Number))
 const rows=[],seen=new Set()
 for(const line of log.split(/\r?\n/)){
  const m=line.match(/Schleim(Focus|Nav): (.*?)input_ns=(\d+) draw_ns=(\d+)/)
  if(!m||seen.has(m[4]))continue
  const start=+m[3],draw=+m[4]
  if(draw<start)continue
  seen.add(m[4])
  // OnDrawListener runs during traversal just before DrawStart. View.onDraw
  // itself is inside DrawStart..SyncQueued on the API 28 device.
  const first=m[2].startsWith('view=')?7:8
  const frame=frames.find(f=>f[first]<=draw&&draw<=f[9]&&draw<=f[13])
  const images=m[2].match(/images=(\d+)\/(\d+)/)
  rows.push({kind:m[2].trim().split(' ')[0]||'focus',input:m[3],
   draw:(draw-start)/1e6,complete:frame?(frame[13]-start)/1e6:null,
   missing:images?+images[2]- Number(images[1]):null})
 }
 return rows
}
function summary(rows){
 const times=rows.map(r=>r.complete).filter(t=>t!==null).sort((a,b)=>a-b)
 const n=times.length
 return {draws:rows.length,matched:n,median:n?+((times[(n-1)>>1]+times[n>>1])/2).toFixed(1):null,
  p95:n?+times[Math.ceil(.95*n)-1].toFixed(1):null,
  under33:times.filter(t=>t<33).length,under50:times.filter(t=>t<50).length}
}
function run(device){
 assert.match(device,/^[\d.]+:5555$/)
 const binary=path.resolve('.tools/platform-tools/adb.exe')
 const adb=(...args)=>execFileSync(binary,args,{encoding:'utf8',timeout:45000,windowsHide:true,maxBuffer:4<<20})
 const shell=(...args)=>adb('-s',device,'shell',...args)
 const dir=path.resolve('out','stick-'+Date.now())
 fs.mkdirSync(dir,{recursive:true})
 const start=value=>shell('am','start','-n',pkg+'/.Home','--ez','measureFocus',String(value))
 let measuring=false
 try{
  adb('connect',device)
  assert.match(shell('dumpsys','package',pkg),/versionName=[56]\./)
  shell('input','keyevent','224')
  start(true);measuring=true
  shell('sleep','7')
  const pid=shell('pidof',pkg).trim()
  assert.match(pid,/^\d+$/)
  const check=()=>assert.ok(shell('dumpsys window windows | grep mCurrentFocus').includes(pkg+'/'),
    'Launcher lost focus. Stopping input.')
  const logs=()=>shell('logcat','-d','--pid='+pid,'-s','SchleimNav:I','SchleimFocus:I')
  const samples=[]
  function sample(name,sequence){
   check()
   const before=logs().trimEnd().split('\n').at(-1)
   shell(sequence+'; sleep 1')
   const all=logs(),at=before?all.lastIndexOf(before):-1
   const log=at<0?all:all.slice(at+before.length)
   const stats=shell('dumpsys','gfxinfo',pkg,'framestats')
   const rows=analyse(log,stats)
   fs.writeFileSync(path.join(dir,name+'.json'),JSON.stringify({log,stats,rows}))
   const focus=rows.filter(r=>r.kind==='focus')
   const views=rows.filter(r=>r.kind.startsWith('view=')).map(r=>[r.kind,r.complete?.toFixed(1)??'unmatched'])
   const pages=rows.filter(r=>r.kind.startsWith('native=')).map(r=>[r.kind,r.complete?.toFixed(1)??'unmatched'])
   const grids=rows.filter(r=>r.missing!==null)
   console.log(name,JSON.stringify({views,pages,focus:summary(focus),gridDraws:grids.length,
    incomplete:grids.filter(r=>r.missing>0).length,firstGrid:grids[0]?.complete?.toFixed(1)}))
   samples.push({name,rows})
   return rows
  }
  check()
  shell('input keyevent 4 4 4 4 4; sleep 2')
  const enterApps='input keyevent 19 22 22; sleep 1; input keyevent 23'
  const apps=sample('apps',enterApps)
  assert.ok(apps.some(r=>r.kind==='grid=1'),'No native app grid')
  sample('home','input keyevent 4; sleep 1; input keyevent 4')
  sample('apps-repeat',enterApps)
  check();shell('input keyevent 4 4; sleep 2')
  let shelf=sample('shelf','input keyevent 20')
  for(let i=1;i<=2;i++){
   check()
   assert.ok(shelf.some(r=>r.kind==='grid=2')&&shelf.some(r=>r.kind==='view=shelf'),'No native film grid')
   const detail=sample('details-'+i,'input keyevent 23')
   assert.ok(detail.some(r=>r.kind==='view=details'),'Title did not open')
   shelf=sample('return-'+i,'input keyevent 4')
  }
  check();shell('input keyevent 22; sleep 1')
  for(let i=1;i<=3;i++)sample('focus-'+i,'input keyevent 22 22 21 21 20 20 22 21 19 19 22 22 21 21 20 20 22 21 19 19 22 22 21 21')
  const focus=samples.filter(s=>s.name.startsWith('focus-')).flatMap(s=>s.rows.filter(r=>r.kind==='focus'))
  console.log('Combined',summary(focus),dir)
  assert.ok(summary(focus).matched>0,'Missing focus frame timestamps')
  assert.ok(samples.some(s=>s.rows.some(r=>r.kind==='view=details')),'Missing details transition')
  check();shell('input keyevent 4 4 4')
 }finally{
  try{if(measuring)start(false)}finally{adb('disconnect',device)}
 }
}
if(require.main===module)run(process.argv[2])
module.exports={analyse,summary}
