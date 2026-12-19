// Fire OS 7 gfxinfo framestats. Match a timestamp inside onDraw to the
// corresponding frame, rather than counting a queued or unrelated frame.
const fs=require('node:fs')
const lines=file=>fs.readFileSync(file,'utf8').trim().split(/\r?\n/)
const inputs=lines(process.argv[2]||'out/focus42-events.txt')
 .map(line=>line.match(/input_ns=(\d+) draw_ns=(\d+)/))
 .filter(Boolean).map(match=>match.slice(1).map(Number))
const frames=lines(process.argv[3]||'out/focus42-stats.txt')
 .filter(line=>/^\d+,/.test(line)).map(line=>line.split(',').map(Number))
const draw=[],complete=[]
for(const [start,paint] of inputs){
 const frame=frames.find(row=>row[8]<=paint&&paint<=row[9]&&row[13]>=paint)
 if(!frame)continue
 draw.push((paint-start)/1e6)
 complete.push((frame[13]-start)/1e6)
}
console.log('Matched frames',complete.length,'of',inputs.length,'draws')
if(!complete.length)throw Error('Missing matching frames')
for(const [label,values] of [['onDraw',draw],['FrameCompleted',complete]]){
 values.sort((a,b)=>a-b)
 const n=values.length
 const median=(values[Math.floor((n-1)/2)]+values[Math.floor(n/2)])/2
 console.log(label,'median',median.toFixed(1),'ms, p95',values[Math.ceil(.95*n)-1].toFixed(1),
  'ms, under 50 ms',values.filter(v=>v<50).length,'of',n)
}
