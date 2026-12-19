// Offline integration coverage. Run with node tests-v3.cjs in a clean Edge context.
const assert = require('node:assert/strict')
const path = require('node:path')
const { pathToFileURL } = require('node:url')
const { chromium } = require('playwright')

function installBridge() {
  const calls = window.bridgeCalls = {catalogue:[], queries:[], playback:[], safety:[]}
  const provider = {provider:'nfx', name:'Netflix', kind:'Abo', appId:'com.netflix.ninja', installed:true}
  window.catalogue = ['Orbit','Sonnenaufgang','Heimkehr','Mondreise','Wildnis','Musik','Herbst','Frühling'].map((title,i)=>({
    id:'movie-'+i, title, type:'Film', duration:90, year:2020, rating:7,
    genres:[['Science-Fiction','Komödie','Drama','Science-Fiction','Natur','Konzert','Krimi','Liebesfilm'][i]],
    synopsis:'Eine Geschichte aus dem Testkatalog.', imdbId:'', poster:'', backdrop:'', trailer:'',
    offers:[{...provider,url:'https://www.netflix.com/title/'+(10000+i)}]
  }))
  window.Stick = {
    amazonHome:()=>{calls.amazon=(calls.amazon||0)+1},
    close:()=>{calls.closed=true},
    remote:()=>JSON.stringify({paired:false,url:'http://192.0.2.1:8787',pin:'123456'}),
    apps:()=>JSON.stringify([{id:provider.appId,name:provider.name}]),
    read:()=>localStorage.settings||'{"sound":false,"motion":false,"clicks":false}',
    save:value=>{localStorage.settings=value},
    readLibrary:()=>localStorage.media||'{}',
    saveLibrary:value=>{localStorage.media=value},
    launch:(...args)=>calls.playback.push(args),
    openOffer:(...args)=>calls.playback.push(args),
    trailer:(...args)=>calls.playback.push(args),
    browse:(category,providers,id)=>{
      calls.catalogue.push({category,providers:JSON.parse(providers)})
      setTimeout(()=>Library.result(id,JSON.stringify(window.catalogue)),15)
    },
    search:(q,id)=>{
      calls.queries.push(q)
      setTimeout(()=>SearchUI.result(id, JSON.stringify(window.catalogue)),15)
    },
    safety:action=>{
      calls.safety.push(action)
      if(action==='stats')return JSON.stringify({
        state:'idle', paired:!!window.paired, networkBytes:1250000, hits:9, requests:12,
        catalogHits:2, catalogRequests:8, searches:3, trailers:1
      })
      if(action==='export')return JSON.stringify({state:'ready',code:'123456789012345678901234'})
      return JSON.stringify({})
    }
  }
}

async function run(browser) {
  const page=await browser.newPage({offline:true,viewport:{width:1280,height:720}})
  const errors=[]
  page.on('pageerror',err=>errors.push(err.message))
  page.setDefaultTimeout(4500)
  await page.addInitScript(installBridge)
  const visible=selector=>page.locator(selector).first().waitFor({state:'visible'})
  const hidden=selector=>page.locator(selector).first().waitFor({state:'hidden'})
  const press=async (...codes)=>{for(const n of codes)await page.evaluate(code=>window.key(code),n)}
  const focusInFrame=async selector=>{
    const loc=page.locator(selector)
    await visible(selector)
    assert.equal(await loc.count(),1,selector+' should have a single focused item')
    const box=await loc.boundingBox()
    const {width,height}=page.viewportSize()
    assert.ok(box.width>0 && box.height>0 && box.x>=-1 && box.y>=-1 &&
      box.x+box.width<=width+1 && box.y+box.height<=height+1,selector+' outside TV bounds: '+JSON.stringify(box))
  }
  const isGlass=selector=>page.locator(selector).evaluate(node=>{
    const style=getComputedStyle(node)
    return style.backdropFilter.includes('blur(')&&style.backgroundImage==='none'
  })
  const state=()=>page.evaluate(()=>({
    seen:Library.seen(catalogue[0]), saved:Library.saved(catalogue[0]),
    otherSeen:Library.seen(catalogue[1])
  }))
  await page.goto(pathToFileURL(path.resolve(__dirname,'assets/index.html')).href)
  await visible('#spotlight .sp-card')
  assert.deepEqual(await state(),{seen:false,saved:false,otherSeen:false})
  const similar=await page.evaluate(async ()=>(await Library.similar(catalogue[0])).map(item=>item.id))
  assert.equal(similar[0],'movie-3','The matching genre should be first')
  assert.ok(!similar.includes('movie-0'),'The selected title cannot recommend itself')
  assert.equal(similar.length,new Set(similar).size,'Duplicate hits from different tabs')
  assert.deepEqual(await page.evaluate(()=>bridgeCalls.queries),[],'Related titles should be ranked locally')
  assert.ok(await page.evaluate(()=>bridgeCalls.catalogue.every(({category,providers})=>
    ['new','popular','movies','shows'].includes(category)&&providers.every(p=>p==='nfx'))))
  await press(20)
  await visible('.shPoster.lit')
  assert.equal(await page.locator('.shPoster.lit .shName').textContent(),'Orbit')
  await press(23)
  await focusInFrame('#titleDetail .td-current')
  assert.equal(await page.locator('.td-seen').getAttribute('aria-pressed'),'false')
  await press(22,22,22,22,23)
  await focusInFrame('.td-seen.td-current')
  assert.equal(await page.locator('.td-seen').getAttribute('aria-pressed'),'true')
  await visible('.td-seenMark')
  await press(23)
  await hidden('.td-seenMark')
  assert.deepEqual(await state(),{seen:false,saved:false,otherSeen:false})
  await press(20,20)
  await focusInFrame('.td-related .td-card.td-current')
  assert.equal(await page.locator('.td-relatedTitle').textContent(),'Mondreise')
  await press(23)
  assert.equal(await page.locator('.td-title').textContent(),'Mondreise')
  await press(4)
  await focusInFrame('.td-related .td-card.td-current')
  assert.equal(await page.locator('.td-relatedTitle').textContent(),'Mondreise')
  await press(4,4)
  await hidden('#titleDetail')
  await visible('.shPoster.lit')
  assert.deepEqual(await page.evaluate(()=>bridgeCalls.playback),[])
  console.log('OK  Ähnliche Titel, Deduplizierung, Detailverlauf und Fokus')

  const quick=async ()=>{
    await press(104)
    await focusInFrame('#quickMenu button.focus')
    assert.equal(await page.locator('#quickMenu h2').textContent(),'Orbit')
    assert.ok(await isGlass('#quickMenu .qPanel'))
  }
  await quick()
  assert.equal(await page.locator('#quickMenu .focus').textContent(),'Als gesehen markieren')
  await press(19)
  await focusInFrame('#quickMenu button.focus')
  assert.equal(await page.locator('#quickMenu .focus').textContent(),'Schließen')
  await press(4)
  await hidden('#quickMenu')
  assert.deepEqual(await state(),{seen:false,saved:false,otherSeen:false})
  await quick()
  await press(23)
  await hidden('#quickMenu')
  assert.deepEqual(await state(),{seen:true,saved:false,otherSeen:false})
  await visible('.shPoster.lit .seenBadge[aria-label="Gesehen"]')
  await quick()
  assert.equal(await page.locator('#quickMenu .focus').textContent(),'Gesehen-Markierung entfernen')
  await press(20)
  assert.equal(await page.locator('#quickMenu .focus').textContent(),'Auf die Merkliste')
  await press(23)
  await hidden('#quickMenu')
  assert.deepEqual(await state(),{seen:true,saved:true,otherSeen:false})
  assert.deepEqual(await page.evaluate(()=>bridgeCalls.playback),[])
  await page.reload()
  await visible('#spotlight .sp-card')
  assert.deepEqual(await state(),{seen:true,saved:true,otherSeen:false})
  await quick()
  await press(20)
  assert.equal(await page.locator('#quickMenu .focus').textContent(),'Von der Merkliste entfernen')
  await press(4,100)
  await visible('#finder .findKeys')
  await press(104)
  await hidden('#quickMenu')
  await page.keyboard.type('Orbit')
  await visible('#finder .findCard .seenBadge')
  // Physical typing focuses Treffer. A single Down reaches the first match.
  await press(20)
  await quick()
  await press(23)
  await hidden('#finder .findCard .seenBadge')
  assert.deepEqual(await state(),{seen:false,saved:true,otherSeen:false})
  // The local hit is usable before the debounced network search fires.
  await page.waitForFunction(()=>bridgeCalls.queries.length>0 && !document.querySelector('#finder').classList.contains('finding'))
  assert.deepEqual(await page.evaluate(()=>bridgeCalls.queries),['Orbit'])
  assert.deepEqual(await page.evaluate(()=>bridgeCalls.playback),[])
  await press(4)
  await hidden('#finder')
  console.log('OK  Langes OK, Abbruch, Gesehen und Merkliste bleiben unabhängig und persistent')

  await page.evaluate(()=>Safety.open('privacy'))
  await page.waitForFunction(()=>Safety.active)
  await page.waitForFunction(()=>bridgeCalls.safety.includes('stats'))
  await focusInFrame('#safetyTV .safe-lit')
  assert.ok(await isGlass('#safetyTV .safe-panel'))
  assert.deepEqual(await page.locator('#safetyTV .safe-value').allTextContents(),
    ['1,25 MB','9 / 12','2 / 8','3','1'])
  assert.equal(await page.locator('.safe-lit').textContent(),'Zurück')
  await press(22,23)
  await focusInFrame('#safetyTV .safe-lit')
  assert.equal(await page.locator('.safe-lit').textContent(),'Abbrechen')
  await press(4)
  assert.ok(!await page.evaluate(()=>bridgeCalls.safety.includes('clear')))
  await press(22,23,22,23)
  assert.equal(await page.evaluate(()=>bridgeCalls.safety.filter(call=>call==='clear').length),1)
  assert.deepEqual(await state(),{seen:false,saved:true,otherSeen:false})
  await press(4)
  await page.waitForFunction(()=>!Safety.active)
  await page.evaluate(()=>Safety.open('backup'))
  await focusInFrame('#safetyTV .safe-lit')
  assert.equal(await page.locator('#safeTitle').textContent(),'Handy verbinden')
  await press(4)
  assert.equal(await page.evaluate(()=>Safety.active),false)
  assert.equal(await page.evaluate(()=>bridgeCalls.safety.at(-1)),'cancel')
  await page.evaluate(()=>{window.paired=true; Safety.open('backup')})
  assert.equal(await page.locator('.safe-lit').textContent(),'Sicherung erstellen')
  await press(23)
  await focusInFrame('#safetyTV .safe-lit')
  assert.deepEqual(await page.locator('.safe-group').allTextContents(),['123456','789012','345678','901234'])
  await press(4)
  assert.equal(await page.locator('#safetyTV .safe-group').count(),0)

  // An incoming backup must wait for an explicit TV confirmation.
  await page.evaluate(()=>Safety.restorePrompt())
  await focusInFrame('#safetyTV .safe-lit')
  await press(20,20,20,22,22,23)
  assert.equal(await page.locator('#safeTitle').textContent(),'Code eingeben')
  assert.equal(await page.locator('#safeNotice').textContent(),'Der Code muss 24 Ziffern haben.')
  await press(19,19,19,21,21,...Array(24).fill(23))
  assert.equal(await page.locator('.safe-lit').textContent(),'Weiter')
  await press(23)
  assert.equal(await page.locator('#safeTitle').textContent(),'Sicherung wiederherstellen?')
  assert.equal(await page.locator('.safe-lit').textContent(),'Zurück')
  await press(4,4)
  assert.equal(await page.evaluate(()=>Safety.active),false)
  assert.ok(!await page.evaluate(()=>bridgeCalls.safety.some(a=>a.startsWith('import:'))))
  await press(4,4,4,4,4)
  assert.ok(await page.evaluate(()=>!bridgeCalls.closed&&!bridgeCalls.amazon))
  await press(82)
  await page.locator('#tvSettings .tsCard').first().waitFor()
  assert.equal(await page.locator('#tvSettings .iceIcon').count(),15)
  assert.ok(await isGlass('.tsCard.lit'))
  assert.equal(await page.locator('#tvSettings').getByText('Amazon-Startseite').count(),0)
  assert.equal((await page.locator('header').textContent()).trim(),'')
  assert.equal(await page.locator('nav button i').count(),8)
  await press(20,20,22,22,22)
  await focusInFrame('.tsCard.lit')
  await press(23)
  assert.ok(await isGlass('aside'))
  const sheet=await page.locator('aside').boundingBox()
  assert.ok(sheet.x+sheet.width<=1280*.95 && sheet.y>=720*.05 && sheet.y+sheet.height<=720*.95)
  assert.ok(await page.locator('aside').evaluate(e=>e.scrollHeight<=e.clientHeight))
  await press(20,23)
  await focusInFrame('#pairTV .pairPanel')
  assert.ok(await isGlass('#pairTV .pairPanel'))
  await hidden('aside')
  await press(4,...Array(9).fill(20))
  await focusInFrame('#options .focus')
  assert.equal(await page.locator('#options .focus span:first-child').textContent(),'Bei Stick-Neustart öffnen')
  await press(23)
  assert.equal(await page.evaluate(()=>JSON.parse(Stick.read()).boot),false)
  await press(20)
  assert.equal(await page.locator('#options .focus span:first-child').textContent(),'Amazon-Startseite')
  assert.ok(!await page.evaluate(()=>bridgeCalls.amazon))
  await press(23)
  assert.equal(await page.evaluate(()=>bridgeCalls.amazon),1)
  await hidden('aside')
  await page.reload()
  assert.equal(await page.evaluate(()=>config.boot),false)
  console.log('OK  Zurück, Amazon-Startseite, 15 Glas-Icons, Handy-Dialog, Autostart-Schalter')
  assert.deepEqual(errors,[])
  console.log('OK  Datenschutzwerte, Cache-Bestätigung, Backup mit und ohne Kopplung, Abbruch beim Import')
}

;(async()=>{
  const browser=await chromium.launch({channel:'msedge',headless:true})
  try {await run(browser)} finally {await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1})
