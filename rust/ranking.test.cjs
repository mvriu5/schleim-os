// node rust/ranking.test.cjs after running build-ranking.ps1. No network or test data on disk.
const assert=require('node:assert/strict')
const fs=require('node:fs')
const path=require('node:path')
const {performance}=require('node:perf_hooks')
const read=name=>fs.readFileSync(path.join(__dirname,'..','assets',name+'.js'),'utf8')
global.window=global
global.matchMedia=()=>({matches:false})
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
const fallback=TitleRanking
const labels=['Ein Traum','Die Sterne','Batman','München','Straße','Eine Tür','Rückkehr zur Erde',
 'Der Spion','Der letzte Planet','Sommer in Zürich','Der Mond','Küche','Dune','Inception','Die andere Welt',
 'Berlin','Mädchen','Eine Reise','Liebe','Star Wars','Böse','Кот','東京']
const catalogue=Array.from({length:700},(_,i)=>({
 id:String(i),title:labels[random(labels.length)]+' '+labels[random(labels.length)]+' '+String(i)
}))
catalogue.unshift(...labels.map(title=>({id:title,title})))
const querySet=['Dune','Bamtan','Bätman','Batan','Battman','Batmen','Plan','Rückkehr Erde','Mädchen','Muenchen','Strasse','Tokyo','sta','star','星','кОТ']
for(const query of querySet){
 const expected=fallback.search(catalogue,query)
 assert.deepEqual(engine.search(catalogue,query),expected,query)
}
assert.equal(engine.search(catalogue,'Dune')[0],catalogue[12])
assert.equal(engine.lastSearch,'wasm')
for(const query of ['Bamtan','Battman','Batmen','Batan','Batman']){
 assert.ok(engine.search(catalogue,query).includes(catalogue[2]),query)
}
assert.equal(engine.search(catalogue,'strasse')[0].title,'Straße')
assert.equal(engine.search(catalogue,'Muenchen')[0].title,'München')
assert.equal(engine.search(catalogue,'кОТ')[0].title,'Кот')
assert.equal(engine.lastSearch,'js')
assert.equal(engine.search(catalogue,' 東京')[0].title,'東京')
assert.equal(engine.search(catalogue,'').length,0)
catalogue[0].title='Test für Änderung'
assert.equal(engine.search(catalogue,'änderung')[0],catalogue[0])
for(let i=0;i<200;i++){
 const s=catalogue[random(catalogue.length)].title
 const pos=random(s.length)
 const q=s.slice(0,pos)+'z'+s.slice(pos+random(3))
 assert.deepEqual(engine.search(catalogue,q),fallback.search(catalogue,q),q)
}
const queries=['batm','batman','Rückkehr Erde','die Sterne','Eine Reis','batmna','liebe','Erde','Dune','Straße','Mädchen','Sommer in Zürich']
for(const size of [64,120,700]){
 const pool=catalogue.slice(0,size)
 const run=api=>{for(const q of queries)api.search(pool,q)}
 const js=median(()=>run(fallback))/queries.length
 const wasm=median(()=>run(engine))/queries.length
 assert.equal(engine.lastSearch,'wasm')
 console.log(size+' local titles, per query: JS '+js.toFixed(4)+' ms, Rust/Wasm '+wasm.toFixed(4)+' ms, '+(js/wasm).toFixed(2)+'x')
}
console.log('Equal search, ranking order, item identity and Unicode OK')
