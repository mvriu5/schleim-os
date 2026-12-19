// Simulate Android restoring a task while the film catalogue is unavailable.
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
  page.setDefaultTimeout(4000)
  await page.addInitScript(()=>{
   window.events=[]
   window.Stick={
    read:()=>'{"motion":false,"sound":false,"clicks":false}',save(){},
    apps:()=>JSON.stringify([{id:'a',name:'Alpha'},{id:'b',name:'Beta'}]),
    readLibrary:()=>'{}',inputReady:()=>events.push('ready'),
    homeSnapshot:scope=>scope==='[]'&&sessionStorage.saved||'[]',
    takeNavigation:()=>sessionStorage.nav||null,
    rememberNavigation:value=>sessionStorage.nav=value,
    browse:(tab,providers,id)=>{events.push(tab);window.requestId=id},
    launch:id=>events.push(id)
   }
  })
  await page.goto(pathToFileURL(path.resolve(__dirname,'../assets/index.html')).href)
  assert.deepEqual(await page.evaluate(()=>events),['ready','popular'])
  assert.equal(await page.evaluate(()=>!!(TVSettings.open||Pairing.open||window.qrcode)),false)
  const press=(...keys)=>page.evaluate(keys=>keys.forEach(n=>key(n,true)),keys)
  await press(19,22,22,23,22)
  await page.evaluate(()=>rememberNavigation())
  await page.reload()
  await press(23)
  assert.deepEqual(await page.evaluate(()=>events),['ready','b'])
  await press(4,4,20)
  const reply=ids=>page.evaluate(ids=>Library.result(requestId,JSON.stringify(ids.map(id=>({id,title:id,offers:[]})))),ids)
  await reply(['a','b'])
  await press(22)
  await page.evaluate(()=>rememberNavigation())
  await page.reload()
  await reply(['b','a'])
  assert.equal(await page.evaluate(()=>Shelf.current()?.id),'b')
  await page.evaluate(()=>resumeHome(true,false,false,false))
  assert.equal(await page.evaluate(()=>Shelf.active||apps),false)
  await press(82,22,22,22,23)
  await page.locator('body.open aside').waitFor()
  assert.equal(await page.evaluate(()=>!!window.qrcode),false)
  await page.evaluate(()=>{
   sessionStorage.removeItem('nav')
   sessionStorage.saved=JSON.stringify([{id:'last',title:'Gespeichert',offers:[]}])
  })
  await page.reload()
  await page.waitForFunction(()=>events.includes('popular'))
  assert.equal(await page.locator('.sp-title').textContent(),'Gespeichert')
  await page.evaluate(()=>Library.result(requestId,'{}'))
  assert.equal(await page.locator('.sp-title').textContent(),'Gespeichert')
  assert.deepEqual(errors,[])
  console.log('OK  Offline apps, input order, task restoration, reordered shelf, lazy settings')
 }finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1})
