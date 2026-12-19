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
   window.calls=[]
   window.Stick={
    read:()=>'{"motion":false,"sound":false,"clicks":false}',save(){},
    apps:()=>'[]',readLibrary:()=>JSON.stringify({services:['nfx'],watch:[{id:'a',title:'Planet A'}]}),
    localTitles:(q,scope,id)=>calls.push({q,scope,id}),cancelSearch(){},search(){},
    browse:(tab,providers,id)=>setTimeout(()=>Library.result(id,'[]'),1)
   }
  })
  await page.goto(pathToFileURL(path.resolve('assets/index.html')).href)
  const search=async q=>{
   await page.evaluate(q=>SearchUI.setText(q),q)
   await page.waitForFunction(q=>calls.at(-1)?.q===q,q)
   return page.evaluate(()=>calls.at(-1))
  }
  const names=()=>page.locator('.findName').allTextContents()
  const send=(call,data)=>page.evaluate(([{id,scope},data])=>SearchUI.indexed(id,scope,JSON.stringify(data)),[call,data])
  const first=await search('Planet')
  assert.equal(first.scope,'["nfx"]')
  const data=Array.from('abcdef',id=>({id,title:'Planet '+id}))
  await send({...first,scope:'[]'},data)
  assert.deepEqual(await names(),['Planet A'])
  await send(first,data)
  assert.deepEqual(await names(),['Planet A','Planet b','Planet c','Planet d','Planet e'])
  const second=await search('Dämmerung Drama')
  await send(first,data)
  assert.deepEqual(await names(),[])
  await send(second,[{id:'dd',title:'Dämmerung'}])
  await page.evaluate(id=>SearchUI.result(id,'{}'),second.id)
  assert.deepEqual(await names(),['Dämmerung'])
  const third=await search('Sterne')
  await page.evaluate(id=>SearchUI.result(id,'[{"id":"s","title":"Sterne"}]'),third.id)
  await send(third,data)
  assert.deepEqual(await names(),['Sterne'])
  await page.evaluate(()=>key(4))
  assert.deepEqual(errors,[])
  console.log('OK  Indexed results, provider scope, deduplication, offline and stale responses')
 }finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1})
