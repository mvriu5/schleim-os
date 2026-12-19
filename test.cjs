const {chromium}=require('playwright')
const assert=require('node:assert/strict')
;(async()=>{
const browser=await chromium.launch({channel:'msedge',headless:true})
try {
 const p=await browser.newPage({viewport:{width:1280,height:720},offline:true})
 const faults=[]
 p.on('pageerror',error=>faults.push(error.message))
 p.setDefaultTimeout(5000)
 await p.goto(require('url').pathToFileURL(require('node:path').join(__dirname,'assets/index.html')).href)
 const keys=async(...codes)=>{for(const code of codes)await p.keyboard.press(code)}
 const down=n=>Array(n).fill('ArrowDown')
 const openApps=()=>keys('ArrowUp','ArrowRight','ArrowRight','Enter')
 const openConfig=async()=>{
  await keys('m','ArrowRight','ArrowRight','ArrowRight','Enter')
  await p.locator('body.open aside').waitFor()
 }
 await openApps()
 assert.equal(await p.locator('.tile').count(),12)
 await keys('ArrowDown','ArrowDown','ArrowRight')
 assert.equal(await p.locator('.focus').textContent(),'WOW')
 await openConfig()
 await keys('ArrowRight','Enter','Escape','Escape')
 await p.reload()
 await openApps()
 assert.equal(await p.locator('.tile').count(),11)
 await openConfig()
 await keys('ArrowDown','Enter','Escape','Escape')
 assert.equal(await p.locator('.tile').nth(1).textContent(),'NETFLIX')
 await openConfig()
 for(let i=0;i<12;i++)await keys('Enter','ArrowDown')
 await keys('Escape','Escape')
 assert.equal(await p.locator('.tile').count(),0)
 await openConfig()
 await keys('Enter','Escape','Escape')
 assert.equal(await p.locator('.tile').count(),1)
 await keys('m',...down(2),'ArrowRight','ArrowRight','ArrowRight','Enter',...down(3),'Enter')
 assert.equal(await p.locator('#orbit').isVisible(),true)
 await keys('ArrowRight')
 assert.equal(await p.locator('#orbit').isVisible(),false)
 assert.equal(await p.locator('#gear.focus').isVisible(),true)
 await p.addInitScript(()=>{
  window.Stick={
   apps:()=>JSON.stringify([{id:'tv.demo',name:'Test',banner:'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw=='}]),
   read:()=>'{"motion":false,"sound":false}',
   launch:id=>window.launched=id
  }
 })
 await p.reload()
 await openApps()
 await keys('Enter')
 assert.equal(await p.evaluate(()=>window.launched),'tv.demo')
 assert.equal(await p.locator('#intro').isVisible(),false)
 await p.evaluate(()=>{
  Stick.search=(q,id)=>SearchUI.result(id,JSON.stringify(Array.from({length:13},(_,i)=>({
   title:'Test '+i,type:'Film',offers:[{name:'Netflix',url:'https://www.netflix.com/title/1',installed:true}]
  }))))
  Stick.openOffer=(url,name,title)=>window.opened=title
 })
 await keys('Escape','Escape','ArrowUp','Enter')
 const finder=p.locator('#finder')
 const focused=()=>finder.locator('.findKey.chosen').textContent()
 const query=()=>finder.locator('.findField span').textContent()
 const letters=()=>finder.locator('.findLine').allTextContents()
 assert.deepEqual((await letters()).slice(0,3),['QWERTZUIOPÜẞ','ASDFGHJKLÖÄ','YXCVBNM,.'])
 assert.equal(await finder.getByText(/JustWatch|Schließen/).count(),0)
 assert.equal(await finder.locator('.movieIndex').count(),0)
 await keys('ArrowLeft','Enter','ArrowLeft','Enter','ArrowDown','Enter','ArrowLeft','Enter')
 assert.equal(await query(),'ẞÜÖL')
 await keys('ArrowDown','ArrowDown','ArrowUp','ArrowUp')
 assert.equal(await focused(),'L')
 await keys('Escape','Enter','ArrowDown','ArrowDown','Enter','ArrowRight','Enter')
 assert.equal(await query(),'y')
 await keys('ArrowLeft','ArrowLeft','Enter')
 assert.equal(await query(),'')
 await keys('ArrowRight','ArrowDown','Enter','ArrowUp','ArrowUp','ArrowUp','Enter')
 assert.equal(await query(),'1')
 await keys('ArrowDown','ArrowDown','ArrowDown','Enter')
 assert.equal((await letters())[0],'qwertzuiopüß')
 await keys('ArrowUp','ArrowUp','ArrowUp','ArrowLeft','Enter')
 assert.equal(await query(),'1ß')
 await keys('Escape','Enter','t','v')
 await p.locator('.findCard').first().waitFor()
 for(const selector of ['.findField','.findKeys','.findCards']){
  const b=await p.locator(selector).boundingBox()
  assert.ok(Math.abs(b.x+b.width/2-640)<1)
 }
 await keys(...Array(6).fill('ArrowDown'),'ArrowRight','Enter')
 assert.equal(await p.locator('.td-title').textContent(),'Test 11')
 await keys('Escape')
 await p.evaluate(()=>window.key(126))
 assert.equal(await p.evaluate(()=>window.opened),'Test 11')
 await keys('ArrowUp','ArrowUp','ArrowUp','Escape')
 assert.equal(await p.locator('#finder').isVisible(),false)
 await keys('Enter')
 await finder.locator('.findBack').click()
 assert.equal(await finder.isVisible(),false)
 assert.deepEqual(faults,[])
 console.log('OK')
}finally{await browser.close()}
})()

