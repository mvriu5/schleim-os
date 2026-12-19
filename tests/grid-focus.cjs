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
   const data=Array.from({length:53},(_,i)=>({id:'i'+i,name:'App '+i,title:'Film '+i,offers:[],
    backdrop:'https://images.justwatch.com/backdrop/'+i+'/s1440/a.webp'}))
   window.scenes=[]
   window.Stick={
    read:()=>'{"motion":false,"sound":false,"clicks":false}',save(){},
    apps:()=>JSON.stringify(data),readLibrary:()=>'{}',
    browse:(tab,providers,id)=>setTimeout(()=>Library.result(id,JSON.stringify(data)),1),
    gridFocus:(...args)=>framesSent.push(args),
    gridWindow:(id,start,top,data,warm)=>windows.push({id,start,top,data:data.split('\n').map(s=>s&&JSON.parse(s)),warm}),
    nativePosters:()=>true,
    scene:(id,url)=>{if(url)scenes.push(id)},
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
  assert.equal(await page.locator('section[aria-label="Apps"] > :not(#window), #status').count(),0)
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
  await page.evaluate(()=>{
   window.windows=[]
   Stick.nativePosterGrid=()=>true
   GridFocus.renderer(true)
  })
  await press(20)
  const latest=()=>page.evaluate(()=>windows.at(-1))
  const first=await latest()
  assert.equal(first.data.length,8)
  assert.equal(first.top,50)
  await page.evaluate(()=>GridFocus.ready(windows[0].id))
  const owns=()=>page.evaluate(()=>document.documentElement.hasAttribute('data-poster-grid'))
  assert.equal(await owns(),true)
  await page.waitForFunction(()=>scenes.length>0)
  await page.evaluate(()=>Shelf.sceneReady(scenes.at(-1),true))
  assert.equal(await page.locator('body.nativeScene').count(),1)
  await press(19)
  await page.waitForFunction(()=>windows.at(-1)?.top===45)
  const adjacent=await latest()
  assert.equal(adjacent.data[0][1],'Film 30')
  assert.equal(adjacent.data.slice(15).every(value=>value===''),true)
  await press(19,19,19)
  await page.waitForFunction(()=>windows.at(-1)?.top===30)
  const moved=await latest()
  assert.equal(moved.id,first.id)
  assert.equal(moved.start,15)
  assert.equal(moved.data.length,30)
  assert.equal(moved.data[0][1],'Film 15')
  assert.equal(moved.data[15],'')
  assert.match(await page.locator('.shHelp').innerText(),/Details.*Öffnen.*Merkliste/)
  assert.equal(await owns(),true)
  await page.evaluate(()=>{
   key(20,true,2,30,35,53)
   key(22,true,2,35,36,53)
   key(21,true,2,36,35,53)
   key(19,true,2,35,30,53)
   key(23,true)
  })
  assert.equal(await page.evaluate(()=>Details.current().id),'i30')
  assert.equal(await owns(),false)
  await page.evaluate(()=>GridFocus.ready(windows[0].id))
  assert.equal(await owns(),false)
  await press(4,4,4,4,4,19,22,22,23)
  await page.evaluate(()=>Shelf.sceneReady(scenes.at(-1),true))
  assert.equal(await page.locator('body.nativeScene').count(),0)
  assert.equal(await grid(),1)
  const appsWindow=await latest()
  assert.equal(appsWindow.data[0][1],'App 0')
  await page.evaluate(()=>GridFocus.ready(windows.at(-1).id))
  assert.equal(await page.locator('html').getAttribute('data-poster-grid'),'1')
  await press(82)
  await page.waitForFunction(()=>framesSent.at(-1)[0]===5)
  assert.equal(await owns(),false)
  await page.evaluate(()=>GridFocus.ready(windows.at(-1).id))
  assert.equal(await owns(),false)
  await press(4)
  assert.equal(await grid(),1)
  assert.deepEqual(errors,[])
  console.log('OK  Android grid geometry, concurrent phone input, immediate OK, overlays and tabs')
 }finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1})
