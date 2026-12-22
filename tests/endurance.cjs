// Explicit device run only. With no arguments this runs the local self-test.
const {execFileSync}=require('node:child_process')
const assert=require('node:assert/strict')
const {isIPv4}=require('node:net')
const fs=require('node:fs')
const path=require('node:path')
const {analyse,summary}=require('./stick.cjs')
const pkg='de.schleimos.tv'
const plan=[
 ['apps',[19,22,22,23],'grid=1'],
 ['icons',[22,22,21,21,22,21,22,21]],
 ['home',[4,4]],
 ['shelf',[20],'grid=2'],
 ['details',[23],'view=details'],
 ['return',[4],'grid=2'],
 ...Array.from({length:4},()=>['browse',[20,19,22,22,21,21,22,21]]),
 ['back',[4]]
]

function sample(mem,cpu,heat){
 const pss=mem.match(/TOTAL PSS:\s*(\d+)|^\s*TOTAL\s+(\d+)/m)
 const load=cpu.match(/^\s*([\d.]+)%\s+\d+\/de\.schleimos\.tv:/m)
 const temperatures=[...heat.matchAll(/mValue=([\d.]+),\s*mType=0\b/g)].map(m=>Number(m[1]))
 return {pssKiB:pss?Number(pss[1]||pss[2]):null,cpuPct:load?Number(load[1]):null,
  cpuC:temperatures.length?Math.max(...temperatures):null,
  thermalStatus:Number(heat.match(/Thermal Status:\s*(\d+)/i)?.[1]??-1)}
}
function metrics(rows,samples){
 const focus=summary(rows.filter(r=>r.kind==='focus'))
 const peak=field=>{
  const values=samples.map(s=>s[field]).filter(Number.isFinite)
  return values.length?Math.max(...values):null
 }
 const start=samples[0].pssKiB,end=samples.at(-1).pssKiB
 const grids=rows.filter(r=>r.missing!==null)
 return {medianMs:focus.median,p95Ms:focus.p95,matched:focus.matched,
  incompletePct:grids.length?100*grids.filter(r=>r.missing>0).length/grids.length:null,
  peakKiB:peak('pssKiB'),growthKiB:start!==null&&end!==null?end-start:null,
  peakCpuPct:peak('cpuPct'),peakCpuC:peak('cpuC')}
}
function compare(previous,next){
 assert.equal(previous.profile,next.profile,'Different test conditions')
 const delta={}
 for(const [key,value] of Object.entries(next.metrics)){
  const old=previous.metrics[key]
  delta[key]=Number.isFinite(value)&&Number.isFinite(old)?+(value-old).toFixed(2):null
 }
 return {from:previous.version,to:next.version,delta}
}
function run(device,scenario,rounds,simulate){
 assert.ok(device.endsWith(':5555')&&isIPv4(device.slice(0,-5)))
 assert.ok(['online','offline','slow'].includes(scenario))
 assert.ok(Number.isInteger(rounds)&&rounds>=20&&rounds<=1000)
 const adb=simulate||((...args)=>execFileSync(path.resolve('.tools/platform-tools/adb.exe'),args,
  {encoding:'utf8',timeout:45000,windowsHide:true,maxBuffer:8<<20}))
 const shell=command=>adb('-s',device,'shell',command)
 const start=on=>shell('am start -W -n '+pkg+'/.Home --ez measureFocus '+on)
 const active=()=>shell('dumpsys window windows | grep mCurrentFocus').includes(pkg+'/')
 const dir=path.resolve('out','endurance')
 if(!simulate)fs.mkdirSync(dir,{recursive:true})
 let measuring=false
 try{
  adb('connect',device)
  assert.match(shell('dumpsys power'),/mWakefulness=Awake/,'Turn on the TV first')
  const version=shell('dumpsys package '+pkg).match(/versionName=([^\s]+)/)?.[1]
  assert.ok(version)
  const profile=['v1',shell('getprop ro.product.model').trim(),shell('getprop ro.build.version.sdk').trim(),scenario,rounds].join('|')
  measuring=true
  start(true)
  shell('sleep 7')
  const pid=shell('pidof '+pkg).trim()
  assert.match(pid,/^\d+$/)
  function check(){
   assert.ok(active(),'Unexpected foreground, stopping input')
   assert.equal(shell('pidof '+pkg).trim(),pid,'Launcher restarted')
  }
  check()
  shell('input keyevent 4 4 4 4 4; sleep 1')
  const logs=()=>shell('logcat -d --pid='+pid+' -s SchleimNav:I SchleimFocus:I')
  const samples=[],rows=[]
  const started=Date.now()
  function resources(keys){
   const data=sample(shell('dumpsys meminfo '+pkg),shell('dumpsys cpuinfo || true'),shell('dumpsys thermalservice || true'))
   samples.push({keys,seconds:Math.round((Date.now()-started)/1000),...data})
   assert.ok(data.thermalStatus<3,'Stopping at severe thermal status')
  }
  let keys=0,switches=0
  resources(keys)
  for(let i=1;i<=rounds;i++){
   let last=logs().trimEnd().split('\n').at(-1)
   for(const [name,sequence,required] of plan){
    check()
    shell('input keyevent '+sequence.join(' ')+'; sleep 0.4')
    keys+=sequence.length
    const log=logs(),offset=last?log.lastIndexOf(last):-1
    assert.ok(!last||offset>=0,'Log buffer rotated, repeat the test')
    const fresh=offset<0?log:log.slice(offset+last.length)
    last=log.trimEnd().split('\n').at(-1)
    const batch=analyse(fresh,shell('dumpsys gfxinfo '+pkg+' framestats'))
    if(required)assert.ok(batch.some(r=>r.kind===required),'Missing '+required+' at '+name+' round '+i)
    rows.push(...batch)
   }
   if(i%5===0){
    check()
    shell('am start -W -a android.settings.DEVICE_INFO_SETTINGS')
    assert.ok(!active(),'System settings did not open')
    start(true)
    check()
    switches++
   }
   resources(keys)
   if(!simulate)console.log(keys,samples.at(-1))
  }
  check()
  const result={profile,version,keys,switches,samples,metrics:metrics(rows,samples)}
  assert.ok(result.metrics.matched,'No completed focus frames')
  if(simulate)return result
  const files=fs.readdirSync(dir).filter(f=>/^\d+\.json$/.test(f)).sort().reverse()
  for(const file of files){
   const prior=JSON.parse(fs.readFileSync(path.join(dir,file),'utf8'))
   if(prior.profile===profile&&prior.version!==version){
    result.comparison=compare(prior,result)
    break
   }
  }
  const output=path.join(dir,started+'.json')
  fs.writeFileSync(output,JSON.stringify(result,null,2))
  console.log(output,result.metrics,result.comparison??'Baseline')
 }finally{
  try{if(measuring)start(false)}finally{adb('disconnect',device)}
 }
}
function selfTest(){
 assert.equal(plan.reduce((n,[,sequence])=>n+sequence.length,0)*20,1000)
 const a=sample(' TOTAL 12000 8400','  12.5% 123/de.schleimos.tv:','Thermal Status: 1\nTemperature{mValue=47.8, mType=0, mName=cpu}')
 const b=sample('TOTAL PSS: 13300','','')
 assert.deepEqual(a,{pssKiB:12000,cpuPct:12.5,cpuC:47.8,thermalStatus:1})
 assert.equal(b.cpuC,null)
 const data=analyse('SchleimFocus: input_ns=1000000 draw_ns=4000000','0,0,0,0,0,0,0,0,3000000,5000000,0,0,0,16000000')
 const old={profile:'offline',version:'a',metrics:metrics(data,[a,b])}
 assert.equal(old.metrics.growthKiB,1300)
 assert.equal(old.metrics.medianMs,15)
 const next={profile:'offline',version:'b',metrics:metrics([{kind:'focus',complete:12,missing:null}],[b])}
 assert.equal(compare(old,next).delta.p95Ms,-3)
 assert.equal(compare(old,next).delta.peakCpuC,null)
 assert.throws(()=>compare(old,{...next,profile:'online'}))
 let foreground=true,log='',step=0,disconnected=false
 function fake(...args){
  const command=args.at(-1)
  if(args[0]==='disconnect')disconnected=true
  if(command==='dumpsys power')return 'mWakefulness=Awake'
  if(command.startsWith('dumpsys package'))return 'versionName=6.0.0'
  if(command.startsWith('am start'))foreground=command.includes(pkg)
  if(command.startsWith('dumpsys window'))return foreground?pkg+'/Home':'Settings'
  if(command.startsWith('pidof'))return '123'
  if(command.startsWith('input keyevent')&&!command.includes('4 4 4 4 4')){
   const [,sequence,kind]=plan[step++%plan.length]
   assert.ok(command.startsWith('input keyevent '+sequence.join(' ')+';'))
   log+=step+' '+(kind?'SchleimNav: '+kind:'SchleimFocus:')+' input_ns=1000000 draw_ns=4000000\n'
  }
  if(command.startsWith('logcat'))return log
  if(command.startsWith('dumpsys gfxinfo'))return '0,0,0,0,0,0,0,0,3000000,5000000,0,0,0,16000000'
  return ''
 }
 const dry=run('192.0.2.1:5555','offline',20,fake)
 assert.equal(dry.keys,1000)
 assert.equal(dry.switches,4)
 assert.equal(dry.samples.length,21)
 assert.ok(disconnected)
 console.log('OK  1,000-key plan, resource parsers, synthetic frame timings and version deltas')
}
if(require.main===module){
 if(process.argv.length===2)selfTest()
 else run(process.argv[2],process.argv[3]??'online',Number(process.argv[4]??20))
}
