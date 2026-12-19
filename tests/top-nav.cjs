const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const {pathToFileURL}=require('node:url')
const path=require('node:path')

;(async()=>{
 const browser=await chromium.launch({channel:'msedge',headless:true})
 try{
  const page=await browser.newPage({offline:true,viewport:{width:1280,height:720}})
  const errors=[]
  page.on('pageerror',err=>errors.push(err.message))
  await page.addInitScript(()=>{
   window.bars=[]
   window.Stick={
    read:()=>'{"motion":false,"sound":false,"clicks":false}',save(){},
    apps:()=>'[{"id":"a","name":"App A"}]',readLibrary:()=>'{}',
    nativePage:s=>window.pageState=s?JSON.parse(s):null,
    gridFocus(){},gridWindow(){},nativePosters:()=>true,nativePosterGrid:()=>true,
    topNav:(index,data,motion,keep)=>bars.push({index,cells:JSON.parse(data),keep}),
    browse:(tab,scope,id)=>setTimeout(()=>Library.result(id,'[{"title":"Test","type":"Film","year":2024,"genres":["Drama"],"offers":[]}]'),1)
   }
  })
  await page.goto(pathToFileURL(path.resolve('assets/index.html')).href)
  await page.waitForFunction(()=>titles.length>0,null,{timeout:4000})
  await page.evaluate(()=>key(19,true))
  const initial=await page.evaluate(()=>bars.at(-1))
  assert.equal(initial.index,0)
  assert.deepEqual(initial.cells.map(c=>c[5]),[0,1,2,3,7])
  for(const [x,y,w,h] of initial.cells){
   assert.ok(x>0&&x+w<1&&y>0&&y+h<.1&&w>.05&&h>.02)
  }
  await page.evaluate(()=>{
   const before=bars.length
   key(21,true,6,0,4,5)
   if(nav!==4||before!==bars.length)throw Error('Native wrap or bridge echo')
   key(21,true,6,4,3,5);key(21,true,6,3,2,5)
   key(23,true)
  })
  assert.equal(await page.evaluate(()=>apps&&document.documentElement.dataset.nativeGrid),'1')
  assert.deepEqual(await page.evaluate(()=>[pageState.apps,pageState.bar.length,pageState.nav]),[true,4,false])
  await page.evaluate(()=>{window.firstApp=document.querySelector('#grid .tile')})
  await page.evaluate(()=>key(19,true))
  assert.ok(await page.evaluate(()=>pageState.nav&&bars.at(-1).keep&&firstApp===document.querySelector('#grid .tile')))
  assert.deepEqual(await page.evaluate(()=>bars.at(-1).cells.map(c=>c[5])),[4,5,6,7])
  await page.evaluate(()=>key(20,true,6,0,0,4))
  assert.equal(await page.evaluate(()=>nav),-1)
  await page.evaluate(()=>{key(4,true);key(23,true)})
  assert.ok(await page.evaluate(()=>apps&&firstApp===document.querySelector('#grid .tile')))
  assert.equal(await page.evaluate(()=>JSON.parse(GridFocus.describe(titles[0]))[7]),'Film   ·   2024   ·   Drama')
  assert.deepEqual(errors,[])
  console.log('OK  Native top row geometry, app nav, immediate OK, wrap and metadata')
 }finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1})
