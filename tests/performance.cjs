// Offline navigation regression tests. No real search terms, apps or network.
const assert=require('node:assert/strict')
const {chromium}=require('playwright')
const {pathToFileURL}=require('node:url')
const path=require('node:path')

function bridge(){
 window.calls={browse:[],search:[],cancel:0}
 const catalogue=window.entries=Array.from({length:503},(_,i)=>({
   id:'test'+i,title:i===0?'Übermorgen':'Planet '+i,year:2026,type:'Film',
   poster:'https://images.justwatch.com/poster/'+(i+1)+'/s332/poster.webp',
   genres:['Drama'],offers:[{provider:'nfx',name:'Netflix',appId:'com.netflix.ninja',kind:'Abo'}]
 }))
 window.Stick={
  read:()=>'{"sound":false,"clicks":false,"motion":true,"lite":false}',
  readLibrary:()=>'{}',save:()=>{},saveLibrary:()=>{},apps:()=>'[]',
  browse:(tab,providers,id)=>{
   calls.browse.push({tab,id})
   if(tab==='popular')setTimeout(()=>Library.result(id,JSON.stringify(catalogue),true),0)
  },
  search:(term,id)=>calls.search.push({term,id}),
  cancelSearch:()=>calls.cancel++
 }
}
;(async()=>{
 const b=await chromium.launch({channel:'msedge',headless:true})
 try{
  const p=await b.newPage({offline:true,viewport:{width:1280,height:720}})
  p.setDefaultTimeout(4000)
  const errors=[],urls=[]
  p.on('pageerror',e=>errors.push(String(e)))
  await p.addInitScript(bridge)
  await p.route('https://images.justwatch.com/**',r=>{
   urls.push(r.request().url())
   return r.fulfill({path:path.resolve(__dirname,'../res/drawable-nodpi/icon.png'),contentType:'image/png'})
  })
  await p.goto(pathToFileURL(path.resolve(__dirname,'../assets/index.html')).href)
  const press=(...keys)=>p.evaluate(list=>list.forEach(k=>key(k,true)),keys)
  await p.waitForFunction(()=>document.querySelectorAll('.sp-card.sp-loaded').length===5)
  await press(4)
  await p.waitForTimeout(1100)
  assert.equal(new Set(urls).size,10,'Only the next row is warmed on Home')
  // Hold a real image response and inspect both composited layers mid-blend.
  await p.evaluate(async()=>{
    const data=await Library.list('popular')
    data.slice(0,5).forEach((item,i)=>item.backdrop='https://images.justwatch.com/backdrop/'+(i+1)+'/s1440/art.webp')
  })
  let release
  const delayed=new Promise(resolve=>{release=resolve})
  await p.route('https://images.justwatch.com/backdrop/**',async r=>{
    const url=r.request().url()
    if(url.includes('/2/'))await delayed
    if(url.includes('/4/'))return r.abort()
    return r.fulfill({path:path.resolve(__dirname,'../res/drawable-nodpi/icon.png'),contentType:'image/png'})
  })
  await press(20)
  await p.waitForFunction(()=>document.querySelectorAll('.shPoster .posterReady').length>=15)
  assert.equal(urls.filter(u=>u.includes('/poster/8/')).length,1,'Transfers the prepared poster to the grid')
  const settled=part=>p.waitForFunction(path=>{
    const frame=document.querySelector('#shelf .filmPreview')
    const img=frame.firstElementChild
    return frame.childElementCount===1&&img.src?.includes(path)&&img.complete&&getComputedStyle(img).opacity==='1'
  },part)
  await settled('/backdrop/1/')
  const requested=p.waitForRequest('**/backdrop/2/**')
  await press(22)
  await requested
  await settled('/backdrop/1/')
  release()
  await p.waitForFunction(()=>{
    const [old,next]=document.querySelectorAll('#shelf .filmPreview img')
    if(!next)return false
    const opacity=Number(getComputedStyle(next).opacity)
    return old.src.includes('/backdrop/1/')&&getComputedStyle(old).opacity==='1'&&
      next.complete&&next.naturalWidth>0&&opacity>.03&&opacity<.95
  })
  await press(22,22)
  await settled('/poster/4/')
  await press(21,21,21)
  await settled('/backdrop/1/')
  console.log('OK  Slow artwork, opaque outgoing frame, decoded incoming frame, interrupted fade and poster fallback')
  await press(...Array(95).fill(20),22,22)
  await p.waitForFunction(()=>document.querySelector('.shPoster.lit .shName')?.textContent==='Planet 477')
  assert.ok(await p.locator('.shPoster').count()<=30)
  assert.equal(await p.locator('.shPoster.lit img').first().getAttribute('src'),'https://images.justwatch.com/poster/478/s332/poster.webp')
  await press(19,19,23)
  assert.equal(await p.locator('.td-title').textContent(),'Planet 467','OK observes the latest index before the next paint')
  await press(4,4,4)
  assert.equal(await p.locator('#shelf .filmPreview img').count(),0)
  console.log('OK  First row, preload handoff, 503 titles, rapid scrolling, immediate OK')

  const state=await p.evaluate(async()=>{
    const initial=await Library.list('popular')
    const hit=Library.localSearch('ubermorgen')[0]
    const engine=TitleRanking.lastSearch
    const id=calls.browse.find(c=>c.tab==='popular').id
    const fresh=[{...entries[0],title:'Neuer Titel'}]
    Library.result(id,JSON.stringify(fresh))
    const after=await Library.list('popular')
    const result={before:initial[0].title,after:after[0].title,same:initial[0]===hit,engine}
    const pending=Library.list('movies')
    const old=calls.browse.filter(c=>c.tab==='movies').at(-1)
    Library.setProviders(['nfx'])
    const next=Library.list('movies')
    const current=calls.browse.at(-1)
    Library.result(current.id,JSON.stringify(fresh))
    Library.result(old.id,JSON.stringify(entries.slice(1,3)))
    await Promise.all([pending,next])
    result.local=Library.localSearch('Planet 1').length
    Library.trim()
    result.cleared=Library.localSearch('Neuer Titel').length
    return result
  })
  assert.deepEqual(state,{before:'Übermorgen',after:'Neuer Titel',same:true,engine:'wasm',local:0,cleared:0})
  assert.deepEqual(errors,[])
  console.log('OK  Cached first paint, Rust search, stale refresh, provider isolation, trim')
 }finally{await b.close()}
})().catch(err=>{console.error(err);process.exitCode=1})
