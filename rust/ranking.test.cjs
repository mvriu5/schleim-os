// node rust/ranking.test.cjs after running build-ranking.ps1. No network or test data on disk.
const assert=require('node:assert/strict')
const fs=require('node:fs')
const path=require('node:path')
const {performance}=require('node:perf_hooks')
const read=name=>fs.readFileSync(path.join(__dirname,'..','assets',name+'.js'),'utf8')
global.window=global
require('../assets/ranking-wasm.js')
require('../assets/ranking.js')
assert.equal(TitleRanking.backend,'wasm')
let seed=2026
function random(n){
 seed=(Math.imul(seed,1664525)+1013904223)>>>0
 return Math.floor(seed*n/4294967296)
}
function titles(n){
 return Array.from({length:n},(_,i)=>({
  id:'title-'+i,title:'title-'+i,year:random(9)?1940+random(86):0,
  type:random(2)?'Film':'Serie',genres:Array.from(new Set(Array.from({length:random(7)},()=>String(random(24))))),
  rating:random(100)/10,value:random(5)+1
 }))
}
const items=titles(120),votes=titles(1000)
function reference(items,votes){
 return Float64Array.from(items,a=>{
  let sum=0
  for(const b of votes){
   let count=0
   for(const g of a.genres)if(b.genres.includes(g))count++
   const overlap=count/Math.sqrt(Math.max(1,a.genres.length*b.genres.length))
   const value=overlap*5+(a.type===b.type?1:0)+(a.year&&b.year?Math.max(0,1-Math.abs(a.year-b.year)/25):0)
   sum+=(b.value-3)*value
  }
  return sum+(a.rating||0)*.05
 })
}
for(const size of [10,100,1000]){
 const history=votes.slice(0,size)
 assert.deepEqual(TitleRanking.batch(items,history),reference(items,history))
}
assert.equal(TitleRanking.batch(items,[votes[0]]),null)
assert.equal(TitleRanking.batch(items,Array(8192).fill(votes[0])),null)
for(const genres of [['A','A'],Array.from({length:33},(_,i)=>String(i))]){
 assert.equal(TitleRanking.batch([{genres},...items],votes),null)
}
const source=read('library').replace('window.Library={','window.testRanking=personalize;window.Library={')
const engine=TitleRanking
function median(run){
 for(let i=0;i<8;i++)run()
 const times=[]
 for(let i=0;i<23;i++){
  const start=performance.now()
  run()
  times.push(performance.now()-start)
 }
 return times.sort((a,b)=>a-b)[11]
}
for(const [size,count] of [[30,40],[120,100],[120,1000]]){
 const pool=items.slice(0,size)
 const scores=Object.fromEntries(votes.slice(0,count).map((v,i)=>[i<5?v.id:'score'+i,v]))
 window.Stick={readLibrary:()=>JSON.stringify({scores})}
 Function(source)()
 const run=()=>testRanking(pool,true)
 window.TitleRanking=null
 const expected=run()
 const js=median(run)
 window.TitleRanking=engine
 assert.deepEqual(run(),expected)
 assert.equal(engine.lastRun,'wasm')
 const wasm=median(run)
 console.log(size+' titles × '+count+' votes: JS '+js.toFixed(3)+' ms, Rust/Wasm '+wasm.toFixed(3)+' ms, '+(js/wasm).toFixed(2)+'x')
}
const old=global.WebAssembly
global.WebAssembly=undefined
Function(read('ranking-wasm')+'\n'+read('ranking'))()
assert.equal(TitleRanking.backend,'js')
assert.equal(TitleRanking.batch(items,votes),null)
global.WebAssembly=old
console.log('Equal scores, order, exclusion and fallback OK')
