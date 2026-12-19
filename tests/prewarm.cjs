const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const {pathToFileURL}=require('node:url')
const path=require('node:path')

;(async()=>{
 const browser=await chromium.launch({channel:'msedge',headless:true})
 try{
  const page=await browser.newPage({offline:true})
  const errors=[]
  page.on('pageerror',err=>errors.push(err.message))
  page.setDefaultTimeout(5000)
  await page.addInitScript(()=>{
   const data=Array.from({length:53},(_,i)=>({id:'i'+i,name:'App '+i,title:'Film '+i,offers:[],
    type:'Film',genres:['Drama'],year:2025,poster:'https://images.justwatch.com/poster/'+i+'/s332/a.webp'}))
   window.sent={}
   window.Stick={
    read:()=>'{"motion":false,"sound":false,"clicks":false}',save(){},
    apps:()=>JSON.stringify(data),readLibrary:()=>'{}',
    browse:(tab,providers,id)=>setTimeout(()=>Library.result(id,JSON.stringify(data)),1),
    nativePosters:()=>true,nativePosterGrid:()=>true,gridFocus(){},
    gridWindow:(id,start,top,json)=>{
     sent.current=json.split('\n')
     setTimeout(()=>GridFocus.ready(id),0)
    },
    warmApps:json=>{sent.apps=json.split('\n')},
    warmGrid:json=>{sent.films=json.split('\n')}
   }
  })
  await page.goto(pathToFileURL(path.resolve('assets/index.html')).href)
  const press=(...keys)=>page.evaluate(keys=>keys.forEach(n=>key(n,true)),keys)
  await page.waitForFunction(()=>sent.apps&&sent.films)
  assert.deepEqual(await page.evaluate(()=>[sent.apps.length,sent.films.length]),[10,15])
  await press(19,22,22,23)
  assert.equal(await page.evaluate(()=>sent.apps.every((s,i)=>s===sent.current[i])),true)
  await press(4,4,20)
  await page.waitForFunction(()=>Shelf.current()?.id==='i0')
  assert.equal(await page.evaluate(()=>sent.films.every((s,i)=>s===sent.current[i])),true)
  assert.equal(await page.locator('.shPoster').count(),10)
  await press(20,20,22)
  assert.equal(await page.evaluate(()=>Shelf.current().id),'i11')
  await press(4,4,20)
  await page.waitForFunction(()=>Shelf.current()?.id==='i11')
  assert.equal(await page.locator('.shPoster.lit .shName').textContent(),'Film 11')
  assert.deepEqual(errors,[])
  console.log('OK  First ten apps and fifteen films match native cache keys, bounded DOM, return position')
 }finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1})
