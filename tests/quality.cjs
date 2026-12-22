const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const {pathToFileURL}=require('node:url')
const path=require('node:path')

;(async()=>{
 const browser=await chromium.launch({channel:'msedge',headless:true})
 try{
  const page=await browser.newPage({offline:true,viewport:{width:1280,height:720}})
  page.setDefaultTimeout(4000)
  const errors=[]
  page.on('pageerror',err=>errors.push(err.message))
  await page.addInitScript(()=>{
   window.Stick={
    read:()=>localStorage.settings||'{"sound":false,"clicks":false}',
    save:s=>{localStorage.settings=s},apps:()=>'[]',readLibrary:()=>'{}',
    deviceInfo:()=>'{}',browse:(_,filters,id)=>setTimeout(()=>Library.result(id,'[]'),0)
   }
  })
  await page.goto(pathToFileURL(path.resolve('assets/index.html')).href)
  const sample=(load,heat=0)=>page.evaluate(([load,heat])=>{
   Quality.sample(load,heat)
   return [Quality.profile(),Quality.level,Cinema.mode(),allowPreload,configLite,document.body.classList.contains('still')]
  },[load,heat])
  const normal=['balanced',0,'scenes',true,false,false]
  const glass=selector=>page.evaluate(selector=>{
   const style=getComputedStyle(document.querySelector(selector))
   return [style.backgroundColor,style.backdropFilter]
  },selector)
  const saved=await page.evaluate(()=>localStorage.settings)
  assert.deepEqual(await sample(0),normal)
  const original=await glass('nav')
  assert.equal(original[0],'rgba(255, 255, 255, 0.125)')
  assert.match(original[1],/blur\(/)
  assert.deepEqual(await sample(1),['balanced',1,'still',false,false,false])
  assert.deepEqual(await glass('nav'),original)
  assert.deepEqual(await sample(2),['balanced',2,'off',false,false,true])
  assert.deepEqual(await glass('nav'),original)
  assert.deepEqual(await sample(0),normal)
  assert.equal(await page.evaluate(()=>localStorage.settings),saved)
  await page.evaluate(()=>Quality.navigating())
  assert.deepEqual(await sample(2),normal)
  await page.waitForFunction(()=>Quality.level===2)
  assert.deepEqual(await sample(0),normal)
  await page.evaluate(()=>key(82))
  await page.locator('#tvSettings .tsCard').first().waitFor()
  assert.deepEqual(await glass('.tsCard:not(.lit)'),original)
  const selection=await page.locator('.tsCard.lit').evaluate(el=>({
   corners:getComputedStyle(el,'::before').backgroundImage,
   shadow:getComputedStyle(el).boxShadow,
   fill:getComputedStyle(el).backgroundColor
  }))
  assert.equal((selection.corners.match(/radial-gradient/g)||[]).length,4)
  assert.doesNotMatch(selection.shadow,/0px 0px 0px [1-9]/)
  assert.notEqual(selection.fill,original[0])
  await page.locator('#tvSettings .tsCard').nth(4).click()
  assert.deepEqual(await glass('.sysPanel'),original)
  const rows=page.locator('#systemPanels .sysItem')
  await rows.filter({hasText:'Leistungsprofil'}).click()
  assert.deepEqual(await rows.locator('.sysLabel').allTextContents(),['Balanced','Ultra','Performance','Eco'])
  await rows.nth(1).click()
  assert.deepEqual(await sample(2),['ultra',0,'scenes',true,false,false])
  assert.deepEqual(await sample(0,2),['ultra',2,'off',false,false,true])
  await rows.nth(2).click()
  assert.deepEqual(await sample(0),['performance',2,'off',false,false,true])
  assert.equal((await glass('.sysPanel'))[1],'none')
  await rows.nth(3).click()
  await page.reload()
  assert.deepEqual(await sample(0),['eco',3,'off',false,true,true])
  await page.evaluate(()=>{config.motion=false;config.lite=true;config.profile='balanced';preferences()})
  assert.deepEqual(await sample(0),['balanced',0,'off',false,true,true])
  assert.deepEqual(errors,[])
  console.log('Profiles, pressure, recovery, thermal floor and preferences OK')
 }finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1})
