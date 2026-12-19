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
  page.setDefaultTimeout(4000)
  await page.addInitScript(()=>{
   // The Fire TV WebView can report innerWidth larger than the grid layout.
   Object.defineProperty(window,'innerWidth',{value:1920})
   window.framesSent=[]
   window.rows=[]
   const data=Array.from({length:53},(_,i)=>({id:'i'+i,name:'App '+i,title:'Film '+i,offers:[]}))
   window.Stick={
    read:()=>'{"motion":false,"sound":false,"clicks":false}',save(){},
    apps:()=>JSON.stringify(data),readLibrary:()=>'{}',
    browse:(tab,providers,id)=>setTimeout(()=>Library.result(id,JSON.stringify(data)),1),
    gridFocus:(...args)=>framesSent.push(args),
    nativePosters:()=>true,
    posterRow:(id,first,json)=>rows.push({id,first,data:JSON.parse(json)})
   }
  })
  await page.goto(pathToFileURL(path.resolve('assets/index.html')).href)
  const press=(...keys)=>page.evaluate(keys=>keys.forEach(n=>key(n,true)),keys)
  const grid=()=>page.evaluate(()=>framesSent.at(-1)?.[0])
  async function check(kind,index){
   const rect=await page.locator(kind===1?'.tile.focus':'.shPoster.lit').boundingBox()
   const [id,,,motion,x,y,w,h,dx,dy]=await page.evaluate(()=>framesSent.at(-1))
   assert.equal(id,kind)
   assert.equal(motion,false)
   const width=page.viewportSize().width
   for(const [a,b] of [[rect.x,x+index%5*dx],[rect.y,y+(index>=5?dy:0)],[rect.width,w],[rect.height,h]]){
    assert.ok(Math.abs(a-width*b)<2,'Native outline mismatch '+a+' vs '+width*b)
   }
  }
  await press(19,22,22,23)
  await check(1,0)
  await page.evaluate(()=>key(20,true,1,0,5,53))
  await check(1,5)
  await press(22)
  // A phone command overtook a native move. Apply the direction once.
  await page.evaluate(()=>key(22,true,1,5,6,53))
  await check(1,7)
  await press(4,4,20)
  await page.locator('.shPoster.lit').waitFor()
  await check(2,0)
  assert.equal(await page.evaluate(()=>rows.length),1)
  assert.equal(await page.evaluate(()=>rows[0].data[0][1]),'Film 0')
  const native=page.locator('[data-native-poster]')
  assert.equal(await native.count(),0)
  await page.evaluate(()=>GridFocus.ready(rows[0].id))
  assert.equal(await native.count(),5)
  await press(22,21)
  assert.equal(await page.evaluate(()=>rows.length),1)
  await press(20)
  await page.waitForFunction(()=>rows.at(-1).first===5)
  await page.evaluate(()=>GridFocus.ready(rows[0].id))
  assert.equal(await native.count(),0)
  await page.evaluate(()=>GridFocus.ready(rows.at(-1).id))
  assert.equal(await native.count(),5)
  await page.evaluate(()=>GridFocus.renderer(false))
  assert.equal(await native.count(),0)
  await press(19)
  await page.waitForFunction(()=>Shelf.current()?.id==='i0')
  await page.evaluate(()=>GridFocus.renderer(true))
  await page.evaluate(()=>{
   const before=framesSent.length
   for(let i=0;i<50;i++)key(22,true,2,i,i+1,53)
   if(framesSent.length!==before)throw Error('Bridge echo on native move')
   key(23,true)
  })
  assert.equal(await page.evaluate(()=>Details.current().id),'i50')
  assert.equal(await grid(),0)
  assert.equal(await native.count(),0)
  await press(4)
  await check(2,50)
  assert.equal(await page.evaluate(()=>rows.at(-1).data.length),3)
  await press(104)
  assert.equal(await grid(),0)
  await press(4)
  await check(2,50)
  await press(4)
  assert.equal(await grid(),0)
  assert.deepEqual(errors,[])
  console.log('OK  Android grid geometry, concurrent phone input, immediate OK, overlays and tabs')
 }finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1})
