// Run with node flows.cjs. All catalogue and app calls are simulated.
const assert = require('node:assert/strict')
const path = require('node:path')
const { pathToFileURL } = require('node:url')
const { chromium } = require('playwright')

function installBridge() {
  const netflix = {provider:'nfx', name:'Netflix', kind:'Abo', installed:true, appId:'com.netflix.ninja'}
  const disney = {provider:'dnp', name:'Disney+', kind:'Abo', installed:false, appId:'com.disney.disneyplus'}
  const title = (n, name, genre, provider) => ({
    id:'test-'+n, imdbId:'tt'+(1100000+n), title:name, type:'Film',
    duration:110, rating:7.3, year:2020, genres:[genre], poster:'', backdrop:'',
    synopsis:'Ein Testtitel für die Fernbedienung.', trailer:'b9EkMc79ZSU',
    offers:[{...provider,url:n===22?'':'https://www.netflix.com/title/'+(10000+n)}]
  })
  const catalogue = [
    title(1,'Sternenpfad','Science-Fiction',netflix),
    title(2,'Landpartie','Komödie',netflix),
    title(3,'Kosmos','Science-Fiction',netflix),
    title(4,'Inselurlaub','Komödie',disney),
    ...Array.from({length:12},(_,i)=>title(i+5,'Folge '+i,'Abenteuer',netflix))
  ]
  const results=[title(21,'Batman','Action',netflix),title(22,'Batman ohne Link','Action',netflix)]
  const calls = window.bridgeCalls={launch:[],offer:[],trailer:[],query:[],catalogue:[]}
  window.Stick = {
    apps:()=>JSON.stringify([{id:netflix.appId,name:netflix.name}]),
    read:()=>localStorage.settings||'{"sound":false,"motion":false}',
    save:value=>{localStorage.settings=value},
    readLibrary:()=>localStorage.media||'{}',
    saveLibrary:value=>{localStorage.media=value},
    launch:pkg=>calls.launch.push(pkg),
    openOffer:(...args)=>calls.offer.push(args),
    trailer:(...args)=>calls.trailer.push(args),
    browse:(category,providersJson,id)=>{
      const providers=JSON.parse(providersJson)
      calls.catalogue.push({category,providers})
      const selected=catalogue.filter(t=>providers.length===0||providers.includes(t.offers[0].provider))
      setTimeout(()=>Library.result(id,JSON.stringify(selected)),10)
    },
    search:(q,id)=>{
      calls.query.push(q)
      setTimeout(()=>SearchUI.result(id,JSON.stringify(results)),10)
    }
  }
}

async function run(browser) {
  const page=await browser.newPage({viewport:{width:1280,height:720},offline:true})
  const faults=[]
  page.on('pageerror',err=>faults.push(err.message))
  page.setDefaultTimeout(5000)
  await page.addInitScript(installBridge)
  const keys=async (...seq)=>{for(const key of seq)await page.keyboard.press(key)}
  const arrows=(key,n)=>keys(...Array(n).fill('Arrow'+key))
  const visible=selector=>page.locator(selector).first().waitFor({state:'visible'})
  const text=selector=>page.locator(selector).textContent()
  const play=()=>page.evaluate(()=>window.key(126))
  const spotlight=()=>visible('#spotlight .sp-card')
  const home=pathToFileURL(path.resolve(__dirname,'assets/index.html')).href
  await page.goto(home)
  await spotlight()
  assert.deepEqual(await page.evaluate(()=>Library.serviceNames({offers:[
    {name:'Amazon Prime Video'},{name:'Paramount+ Amazon Channel'},{name:'Amazon Prime Video'}
  ]})),['Prime Video','Paramount+ via Prime'])
  const glass=async selector=>page.locator(selector).first().evaluate(el=>{
    const style=getComputedStyle(el)
    return style.backdropFilter.includes('blur(')&&style.backgroundImage==='none'
  })
  assert.ok(await glass('nav'))
  assert.ok(await glass('#spotlight .sp-action:not(.sp-focused)'))
  assert.equal(await page.locator('#spotlight .sp-card').count(),5)
  const first=await text('#spotlight .sp-card:first-child .sp-fallback')
  await keys('ArrowDown')
  await visible('#shelf .shPoster.lit')
  assert.equal(await text('.shPoster.lit .shName'),first)
  // Select a known title even when discovery personalizes its order.
  const posters=await page.locator('.shPoster .shName').allTextContents()
  const target=posters.indexOf('Sternenpfad')
  assert.ok(target>=0)
  await arrows('Right',target)
  await keys('Enter')
  await visible('.td-title')
  assert.ok(await glass('.td-action:not(.td-current)'))
  assert.ok(await glass('.td-window'))
  assert.equal(await page.locator('.td-divided').count(),0)
  assert.equal(await text('.td-title'),'Sternenpfad')
  assert.equal(await text('.td-current .td-label'),'Netflix öffnen')
  await keys('ArrowRight','Enter')
  const trailer=await page.evaluate(()=>bridgeCalls.trailer[0])
  assert.deepEqual(trailer,['tt1100001',false,'b9EkMc79ZSU','Sternenpfad 2020'])
  await keys('ArrowRight','Enter')
  assert.equal(await text('.td-current .td-label'),'Gemerkt')
  await keys('ArrowRight','Enter','ArrowRight','ArrowRight','Enter')
  assert.equal(await text('.td-current .td-label'),'5 / 5')
  await keys('Escape')
  await page.reload()
  await spotlight()
  await keys('ArrowDown')
  await visible('.shPoster.lit')
  await keys('ArrowUp')
  await arrows('Right',4)
  await keys('Enter')
  await visible('.shPoster.lit .shMark')
  assert.equal(await text('.shTab.picked'),'Merkliste')
  assert.deepEqual(await page.locator('.shPoster .shName').allTextContents(),['Sternenpfad'])
  await keys('Enter')
  assert.equal(await page.locator('.td-rated').textContent(),'5 / 5')
  await keys('Escape','ArrowUp','ArrowRight','Enter')
  await visible('.shPoster.lit')
  assert.equal(await text('.shTab.picked'),'Für dich')
  const picks=await page.locator('.shPoster .shName').allTextContents()
  assert.equal(picks[0],'Kosmos','Matching genre should outrank unrelated equally rated titles')
  assert.ok(!picks.includes('Sternenpfad'),'Rated title should not be recommended again')
  console.log('OK  Spotlight, Mediathek, Trailer, Merkliste, Sterne und lokale Empfehlungen')

  await keys('ArrowUp','ArrowRight','Enter')
  await visible('.shProvider.lit')
  const providers=await page.locator('.shProviderName').allTextContents()
  const nfx=providers.indexOf('Netflix')
  assert.ok(nfx>=0)
  await arrows('Right',nfx)
  await keys('Enter')
  assert.deepEqual(await page.evaluate(()=>Library.selected()),['nfx'])
  await page.reload()
  await spotlight()
  assert.deepEqual(await page.evaluate(()=>Library.selected()),['nfx'])
  assert.ok(await page.evaluate(()=>bridgeCalls.catalogue.some(c=>c.providers.includes('nfx'))))
  await keys('ArrowDown')
  await visible('.shPoster.lit')
  assert.ok(!(await page.locator('.shPoster .shName').allTextContents()).includes('Inselurlaub'))
  await play()
  assert.equal(await page.evaluate(()=>bridgeCalls.offer.length),1)
  console.log('OK  Diensteauswahl, Persistenz und gefilterter Direktstart')

  await keys('ArrowUp','ArrowLeft','Enter')
  await visible('#finder .findKeys')
  await page.keyboard.type('Batman')
  await visible('#finder .findCard')
  assert.deepEqual(await page.evaluate(()=>bridgeCalls.query),['Batman'])
  await arrows('Down',4)
  await keys('Enter')
  assert.equal(await text('.td-title'),'Batman')
  await keys('Escape')
  await play()
  assert.deepEqual(await page.evaluate(()=>bridgeCalls.offer.at(-1)),['https://www.netflix.com/title/10021','Netflix','Batman'])
  await keys('ArrowRight')
  await play()
  const fallback=await page.evaluate(()=>bridgeCalls.launch.includes('com.netflix.ninja')||
    bridgeCalls.offer.some(([url,name,title])=>!url&&name==='Netflix'&&title==='Batman ohne Link'))
  assert.ok(fallback,'An installed provider must still be offered without a direct URL')
  assert.deepEqual(faults,[])
  console.log('OK  Suche, Detailansicht, Wiedergabetaste, App-Fallback ohne URL')
}

;(async()=>{
  const browser=await chromium.launch({channel:'msedge',headless:true})
  try {await run(browser)} finally {await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1})
