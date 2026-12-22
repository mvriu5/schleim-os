// Real device measurements, identical for every installed version. No force-stop: that would
// disable the approved Home service. Cold starts reinstall the same APK and keep all data.
//   node tests/measure.cjs <IP>:5555 <label> [start|focus|views|idle|resume] [apk]
// Without arguments only the local self-test runs.
const {execFileSync}=require('node:child_process')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const path=require('node:path')
const {analyse}=require('./stick.cjs')
const pkg='de.schleimos.tv'

function stats(values){
 const a=values.filter(Number.isFinite).sort((x,y)=>x-y),n=a.length
 const at=q=>n?+a[Math.max(0,Math.ceil(q*n)-1)].toFixed(1):null
 return {n,p50:n?+((a[(n-1)>>1]+a[n>>1])/2).toFixed(1):null,p95:at(.95),p99:at(.99),max:at(1)}
}
// Android's own histogram covers every frame since the last reset.
function histogram(text){
 const total=+(text.match(/Total frames rendered: (\d+)/)?.[1]??0)
 const janky=+(text.match(/Janky frames: (\d+)/)?.[1]??0)
 const values=[...(text.match(/^HISTOGRAM: (.*)$/m)?.[1]??'').matchAll(/(\d+)ms=(\d+)/g)].map(m=>[+m[1],+m[2]])
 const at=q=>{
  let left=Math.ceil(q*total)
  for(const [ms,count] of values)if((left-=count)<=0)return ms
  return null
 }
 return {frames:total,jankyPct:total?+(100*janky/total).toFixed(1):null,p50:at(.5),p95:at(.95),p99:at(.99),
  over33:values.filter(([ms])=>ms>33).reduce((n,[,c])=>n+c,0)}
}
function memory(text){
 const kb=(name)=>+(text.match(new RegExp('^\\s*'+name+':\\s+(\\d+)','m'))?.[1]??NaN)
 return {pss:+(text.match(/TOTAL(?: PSS)?:?\s+(\d+)/)?.[1]??NaN),java:kb('Java Heap'),native:kb('Native Heap'),graphics:kb('Graphics')}
}
function cpuTicks(stat){
 // The command name may contain spaces. utime and stime follow the closing bracket.
 const f=stat.slice(stat.lastIndexOf(')')+2).split(' ')
 return +f[11]+ +f[12]
}
function selfTest(){
 assert.deepEqual(stats([1,2,3,4]),{n:4,p50:2.5,p95:4,p99:4,max:4})
 assert.equal(stats([]).p95,null)
 const h=histogram('Total frames rendered: 10\nJanky frames: 2 (20.00%)\nHISTOGRAM: 5ms=8 40ms=1 90ms=1')
 assert.deepEqual(h,{frames:10,jankyPct:20,p50:5,p95:90,p99:90,over33:2})
 assert.deepEqual(memory('  TOTAL   9000 1\n Java Heap:     10\n Native Heap:    20\n   Graphics:   30'),{pss:9000,java:10,native:20,graphics:30})
 assert.equal(cpuTicks('12 (a b) S 1 1 1 0 -1 1 0 0 0 0 30 12 0'),42)
 console.log('OK  Percentiles, frame histogram, memory summary and CPU ticks')
}
function run(device,label,sections,apk){
 assert.match(device,/^[\d.]+:5555$/)
 assert.match(label,/^[\w.-]+$/)
 const binary=path.resolve('.tools/platform-tools/adb.exe')
 const adb=(...args)=>execFileSync(binary,args,{encoding:'utf8',timeout:90000,windowsHide:true,maxBuffer:16<<20})
 const shell=command=>adb('-s',device,'shell',command)
 const launch=(extra='')=>shell('am start -W -n '+pkg+'/.Home --ez measureFocus true '+extra)
 const total=text=>+(text.match(/TotalTime: (\d+)/)?.[1]??NaN)
 const foreground=()=>{
  // Waking the stick can briefly focus a system window. Never send keys into anything else.
  let focus=''
  for(let i=0;i<4;i++){
   focus=shell('dumpsys window windows | grep mCurrentFocus')
   if(focus.includes(pkg+'/'))return
   shell('sleep 1')
  }
  assert.fail('Launcher lost focus. Stopping input. '+focus)
 }
 const file=path.resolve('out','measure-'+label+'.json')
 const result=fs.existsSync(file)?JSON.parse(fs.readFileSync(file)):{label}
 const save=(name,value)=>{result[name]=value;fs.writeFileSync(file,JSON.stringify(result,null,1));console.log(name,JSON.stringify(value))}
 const pid=()=>shell('pidof '+pkg).trim()
 const logs=(id,tags)=>shell('logcat -d --pid='+id+' -s '+tags)
 const cpu=id=>cpuTicks(shell('cat /proc/'+id+'/stat'))
 // One round trip per sample. It sends the keys only while the launcher holds the focus and
 // returns every matched frame, the histogram and the CPU time spent.
 const tags='SchleimNav:I SchleimFocus:I SchleimMotion:I'
 let owner=''
 function sample(sequence,settle=.6){
  owner||=pid()
  const log='logcat -d --pid='+owner+' -s '+tags
  const command='if dumpsys window windows | grep mCurrentFocus | grep -q '+pkg+'/; then '+
   'L=$('+log+' | tail -n 1); dumpsys gfxinfo '+pkg+' reset >/dev/null; cat /proc/'+owner+'/stat; date +%s%N; '+
   sequence+'; sleep '+settle+'; date +%s%N; cat /proc/'+owner+'/stat; echo @@LAST; echo "$L"; echo @@LOG; '+log+
   '; echo @@FRAMES; dumpsys gfxinfo '+pkg+' framestats; else echo @@LOST; fi'
  let text=shell(command)
  if(text.includes('@@LOST')){foreground();text=shell(command)}
  assert.ok(!text.includes('@@LOST'),'Launcher lost focus. Stopping input.')
  const [head,rest]=text.split('@@LAST'),[last,tail]=rest.split('@@LOG'),[all,frames]=tail.split('@@FRAMES')
  const lines=head.trim().split(/\r?\n/).filter(Boolean)
  const at=last.trim()?all.lastIndexOf(last.trim()):-1
  const ms=(Number(lines[2])-Number(lines[1]))/1e6,used=10*(cpuTicks(lines[3])-cpuTicks(lines[0]))
  return {rows:analyse(at<0?all:all.slice(at+last.trim().length),frames),hist:histogram(frames),cpuPct:+(100*used/ms).toFixed(1)}
 }
 const keys=(...codes)=>'input keyevent '+codes.join(' ')
 const home=()=>shell(keys(4,4,4,4,4)+'; sleep .6')
 const merge=(list)=>{
  const focus=list.flatMap(s=>s.rows.filter(r=>r.kind==='focus'))
  const grids=list.flatMap(s=>s.rows.filter(r=>r.missing!==null))
  return {focus:stats(focus.map(r=>r.complete)),grids:grids.length,incomplete:grids.filter(r=>r.missing>0).length,
   frames:list.reduce((n,s)=>n+s.hist.frames,0),frameP50:stats(list.map(s=>s.hist.p50)).p50,
   frameP95:stats(list.map(s=>s.hist.p95)).p50,frameP99:stats(list.map(s=>s.hist.p99)).p50,
   jankyPct:+(list.reduce((n,s)=>n+s.hist.jankyPct*s.hist.frames,0)/list.reduce((n,s)=>n+s.hist.frames,0)).toFixed(1),
   cpuPct:stats(list.map(s=>s.cpuPct)).p50}
 }
 let entered=false
 try{
  adb('connect',device)
  shell(keys(224)+'; sleep 1')
  entered=true
  if(sections.includes('start')){
   const cold=[],input=[],warm=[],hot=[]
   for(let i=0;i<4;i++){
    if(!apk)break
    adb('-s',device,'install','-r',path.resolve(apk))
    shell('sleep 2')
    cold.push(total(launch()))
    shell('sleep 4')
    input.push(+(logs(pid(),'SchleimStart:I').match(/native input (\d+) ms/)?.[1]??NaN))
   }
   for(let i=0;i<5;i++){warm.push(total(launch('-f 0x10008000')));shell('sleep 2')}
   for(let i=0;i<5;i++){shell('am start -W -a android.settings.DEVICE_INFO_SETTINGS >/dev/null; sleep 1');hot.push(total(launch()));shell('sleep 1')}
   save('start',{coldMs:cold,inputReadyMs:input,warmMs:warm,hotMs:hot,cold:stats(cold),warm:stats(warm),hot:stats(hot)})
  }else{launch();shell('sleep 3')}
  if(sections.includes('views')){
   home()
   const view={},add=(name,s,kind)=>{
    const row=s.rows.find(r=>r.kind===kind)
    ;(view[name]??=[]).push(row?.complete??NaN)
    ;(view[name+'Frames']??=[]).push(s.hist)
   }
   for(let i=0;i<3;i++){
    shell(keys(19,22,22)+'; sleep 1')
    add('apps',sample(keys(23)),'view=apps')
    add('home',sample(keys(4)),'view=home');home()
    add('shelf',sample(keys(20)),'view=shelf')
    for(let j=0;j<2;j++){
     add(j?'detailsAgain':'details',sample(keys(23),1),'view=details')
     add('return',sample(keys(4)),'view=shelf')
     if(j)shell(keys(22)+'; sleep .8')
    }
    home()
    add('settings',sample(keys(82)),'view=panel')
    shell(keys(4)+'; sleep .5')
   }
   const out={}
   for(const [name,list] of Object.entries(view)){
    if(name.endsWith('Frames'))out[name]={frames:list.reduce((n,h)=>n+h.frames,0),p50:stats(list.map(h=>h.p50)).p50,
     p95:stats(list.map(h=>h.p95)).p50,over33:list.reduce((n,h)=>n+h.over33,0)}
    else out[name]={first:list[0],...stats(list)}
   }
   save('views',out)
  }
  if(sections.includes('focus')){
   home();shell(keys(20)+'; sleep 2')
   const horizontal=[],vertical=[],turns=[]
   for(let i=0;i<3;i++){
    horizontal.push(sample(keys(22,22,22,22,21,21,21,21,22,22,22,22,21,21,21,21)))
    vertical.push(sample(keys(20,20,20,20,19,19,19,19)))
    turns.push(sample(keys(22,21,20,19,22,20,21,19,20,22,19,21,20,19,22,21)))
   }
   save('horizontal',merge(horizontal));save('vertical',merge(vertical));save('turns',merge(turns))
   save('focus',merge([...horizontal,...vertical,...turns]))
   save('memoryBrowse',memory(shell('dumpsys meminfo '+pkg)))
   home()
  }
  if(sections.includes('idle')){
   const idle={}
   for(const [name,enter] of [['home',''],['apps',keys(19,22,22)+'; sleep .6; '+keys(23)],['shelf',keys(20)]]){
    home();if(enter)shell(enter)
    shell('sleep 6')
    const s=sample('sleep 12',0)
    idle[name]={cpuPct:s.cpuPct,frames:s.hist.frames}
   }
   home()
   save('idle',{...idle,memory:memory(shell('dumpsys meminfo '+pkg))})
  }
  if(sections.includes('resume')){
   home();shell(keys(20)+'; sleep 1; '+keys(22,22)+'; sleep 1')
   // From the system's resume request to the first and to the first complete poster grid.
   const first=[],complete=[]
   for(let i=0;i<6;i++){
    const text=shell('am start -W -a android.settings.DEVICE_INFO_SETTINGS >/dev/null; sleep 2; echo @@$(date +%s.%N); '+
     'am start -W -n '+pkg+'/.Home --ez measureFocus true >/dev/null; sleep 1; logcat -d -b events,main -v epoch -t 900 | '+
     'grep -E "am_new_intent.*'+pkg+'|am_resume_activity.*'+pkg+'|SchleimGrid|SchleimNav"')
    const from=+text.match(/@@([\d.]+)/)[1]
    const rows=text.split(/\r?\n/).map(l=>[+(l.match(/^\s*([\d.]+)/)?.[1]??0),l]).filter(([t])=>t>=from)
    const start=rows.find(([,l])=>/am_(new_intent|resume_activity)/.test(l))?.[0]
    const at=re=>{const row=rows.find(([t,l])=>t>=start&&re.test(l));return row?Math.round(1000*(row[0]-start)):NaN}
    first.push(at(/SchleimGrid|grid=2/));complete.push(at(/images=10\/10/))
   }
   home()
   save('resume',{firstMs:first,completeMs:complete,first:stats(first),complete:stats(complete)})
  }
 }finally{
  if(entered)try{shell('am start -n '+pkg+'/.Home --ez measureFocus false >/dev/null')}catch{}
 }
}
if(require.main===module){
 const [,,device,label,sections,apk]=process.argv
 if(!device)selfTest()
 else run(device,label,(sections??'views,focus,idle,resume').split(','),apk)
}
module.exports={stats,histogram,memory,cpuTicks}
