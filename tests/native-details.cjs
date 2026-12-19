const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const {pathToFileURL}=require('node:url')
const path=require('node:path')

;(async()=>{
 const browser=await chromium.launch({channel:'msedge',headless:true})
 try{
  const page=await browser.newPage({offline:true,viewport:{width:1280,height:720},reducedMotion:'no-preference'})
  const errors=[]
  page.on('pageerror',err=>errors.push(err.message))
  page.setDefaultTimeout(4500)
  await page.addInitScript(()=>{
   window.requests=[]
   const data=Array.from({length:10},(_,i)=>({id:'i'+i,title:'Film '+i,offers:[],
    backdrop:'https://images.justwatch.com/backdrop/'+i+'/s1440/a.webp'}))
   window.Stick={
    read:()=>'{"motion":true,"sound":false,"clicks":false}',save(){},
    apps:()=>'[]',readLibrary:()=>'{}',
    browse:(tab,scope,id)=>{if(tab==='popular')setTimeout(()=>Library.result(id,JSON.stringify(data)),1)},
    search:(term,id)=>setTimeout(()=>SearchUI.result(id,JSON.stringify(data)),1),
    nativePage:s=>window.pageState=s?JSON.parse(s):null,
    gridFocus(){},gridWindow(){},nativePosters:()=>true,nativePosterGrid:()=>true,
    detailImage:(id,url,search)=>requests.push({id,url,search})
   }
  })
  await page.goto(pathToFileURL(path.resolve('assets/index.html')).href)
  await page.locator('.sp-title').waitFor()
  await page.evaluate(()=>SearchUI.open('Film'))
  await page.waitForFunction(()=>document.querySelectorAll('.findCard').length===10)
  const press=(...keys)=>page.evaluate(keys=>keys.forEach(n=>key(n,true)),keys)
  await press(20,20,20,20)
  await page.waitForFunction(()=>requests.some(r=>r.id>0&&r.search))
  await page.evaluate(()=>SearchUI.sceneReady(requests.find(r=>r.id>0&&r.search).id,true))
  assert.equal(await page.locator('body.nativeSearch').count(),1)
  await page.evaluate(()=>{
   window.allowPreload=true
   Details.anticipate(SearchUI.current())
  })
  await page.waitForFunction(()=>document.querySelector('#titleDetail[hidden] .td-action'))
  assert.equal(await page.locator('#titleDetail').isVisible(),false)
  await page.evaluate(()=>window.preparedAction=document.querySelector('.td-action'))
  await press(23)
  assert.ok(await page.evaluate(()=>preparedAction===document.querySelector('.td-current')))
  assert.deepEqual(await page.evaluate(()=>[pageState.title,pageState.y,pageState.x,getComputedStyle(document.body).opacity]),['Film 0',1,0,'0'])
  await press(22,22,23)
  assert.equal(await page.evaluate(()=>pageState.sheet),'Deine Bewertung')
  await press(4,21,21)
  const token=await page.evaluate(()=>requests.at(-1).id)
  assert.ok(token>0)
  await page.evaluate(id=>Details.imageReady(id,true),token)
  assert.equal(await page.locator('body.nativeDetail').count(),1)
  assert.equal(await page.locator('.td-art img').count(),0)
  await press(20)
  assert.equal(await page.locator('.td-related .td-card').count(),9)
  assert.equal(await page.evaluate(()=>pageState.cards.length),5)
  await press(4,4)
  assert.equal(await page.evaluate(()=>pageState),null)
  await page.evaluate(id=>Details.imageReady(id,true),token)
  assert.equal(await page.locator('body.nativeDetail').count(),0)
  assert.equal(await page.evaluate(()=>SearchUI.current().id),'i0')
  assert.equal(await page.locator('body.nativeSearch').count(),1)
  await press(23)
  assert.ok(await page.evaluate(()=>preparedAction===document.querySelector('.td-current')))
  await page.evaluate(()=>Details.imageReady(requests.at(-1).id,false))
  assert.equal(await page.locator('body.nativeDetail').count(),0)
  await press(4)
  await page.evaluate(()=>Library.appList(['new.provider']))
  await press(23)
  assert.ok(await page.evaluate(()=>preparedAction!==document.querySelector('.td-current')))
  await press(4,22,23)
  assert.equal(await page.locator('.td-title').textContent(),'Film 1')
  await press(4,4)
  await page.evaluate(()=>Details.trim())
  assert.equal(await page.locator('#titleDetail .td-action').count(),0)
  assert.equal(await page.locator('body.nativeSearch').count(),0)
  assert.deepEqual(errors,[])
  console.log('OK  Native search, detail handoff, cached similar titles, fallback and stale callbacks')
 }finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1})
