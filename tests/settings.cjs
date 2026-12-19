// node tests/settings.cjs — offline Fire TV settings navigation in Edge.
const assert = require('node:assert/strict')
const path = require('node:path')
const {pathToFileURL} = require('node:url')
const {chromium} = require('playwright')

function installBridge(){
  const info = window.testDevice = {
    model:'Test-Stick', build:'TEST42', android:'9 / API 28', network:'WLAN',
    ip:'192.0.2.14', dns:'192.0.2.53', display:'1920 × 1080', storage:'3 GB frei',
    bluetooth:'An', inputs:'Test-Fernbedienung', locale:'Deutsch', timezone:'Europe/Berlin',
    volume:'65 %',returnHome:'on'
  }
  const calls = window.externalCalls = []
  window.Stick = {
    read:()=>localStorage.settings||'{"sound":false,"motion":false,"clicks":false,"lite":false,"contrast":false}',
    save:s=>{localStorage.settings=s},
    apps:()=>'[]', readLibrary:()=>'{}', saveLibrary:()=>{},
    browse:(_,filters,id)=>setTimeout(()=>Library.result(id,'[]'),0),
    deviceInfo:()=>JSON.stringify(info),
    toggleHomeReturn:()=>{info.returnHome=info.returnHome==='on'?'off':'on'},
    openSetting:name=>{calls.push(name);return true},
    systemSettings:id=>calls.push('legacy:'+id),
    amazonHome:()=>calls.push('home'),
    launch:name=>calls.push('launch:'+name),
    shortcut:name=>calls.push('shortcut:'+name)
  }
}

async function run(browser){
  const page=await browser.newPage({offline:true,viewport:{width:1280,height:720}})
  page.setDefaultTimeout(4000)
  const errors=[]
  page.on('pageerror',e=>errors.push(e.message))
  await page.addInitScript(installBridge)
  await page.goto(pathToFileURL(path.resolve(__dirname,'../assets/index.html')).href)
  const press=(...keys)=>page.evaluate(keys=>keys.forEach(n=>window.key(n)),keys)
  const model=id=>page.evaluate(id=>window.settingPage(id,testDevice),id)
  const external=()=>page.evaluate(()=>externalCalls)
  const cards=page.locator('#tvSettings .tsCard')
  const rows=page.locator('#systemPanels .sysItem')
  const title=page.locator('#systemPanels .sysTitle')
  const label=page.locator('#systemPanels .sysItem.lit .sysLabel')
  const expectPage=async(id,index=0)=>{
    const data=await model(id)
    assert.ok(await page.evaluate(()=>SystemPanels.active),'Expected local panel '+id)
    assert.ok(await title.isVisible())
    assert.equal(await title.textContent(),data.title)
    assert.deepEqual(await rows.locator('.sysLabel').allTextContents(),data.rows.map(r=>r.label))
    assert.equal(await label.count(),1)
    assert.equal(await label.textContent(),data.rows[index].label)
    const box=await label.boundingBox()
    assert.ok(box && box.x>=0 && box.y>=0 && box.x+box.width<=1281 && box.y+box.height<=721,
      'Focus outside TV screen on '+id)
    return data.rows
  }
  const expectGrid=async id=>{
    assert.ok(await page.evaluate(()=>TVSettings.active&&!SystemPanels.active))
    assert.equal(await page.locator('#tvSettings .tsCard.lit').count(),1)
    assert.ok(await cards.nth(id).evaluate(el=>el.classList.contains('lit')))
  }
  const toggle=async (data,action,field)=>{
    const index=data.findIndex(row=>row.action===action)
    assert.ok(index>=0,'Missing switch '+action)
    const row=rows.nth(index)
    await row.click()
    assert.equal(await row.locator('.sysValue').textContent(),'An')
    assert.equal(await page.evaluate(field=>JSON.parse(Stick.read())[field],field),true)
    await press(23)
    assert.equal(await row.locator('.sysValue').textContent(),'Aus')
    assert.equal(await page.evaluate(field=>JSON.parse(Stick.read())[field],field),false)
  }

  await press(82)
  await cards.first().waitFor()
  assert.equal(await cards.count(),15)
  const pages=new Set()
  for(let id=0;id<=12;id++){
    if(id)await press(22)
    if(id===3)continue // Apps, SchleimOS and Datenschutz retain their own editors.
    await expectGrid(id)
    await cards.nth(id).click()
    const data=await expectPage(id)
    await press(20)
    await expectPage(id,1)
    await press(19)
    for(const [index,row] of data.entries()){
      if(row.page==null)continue
      pages.add(row.page)
      await rows.nth(index).click()
      const nested=await expectPage(row.page)
      if(row.page==='device')assert.equal(await rows.first().locator('.sysValue').textContent(),'Test-Stick')
      if(row.page==='network'){
        const address=rows.nth(1).locator('.sysValue')
        assert.equal(await address.textContent(),'192.0.2.14')
        await page.evaluate(()=>{testDevice.ip='192.0.2.27'})
        const refresh=nested.findIndex(entry=>entry.action==='refresh')
        await rows.nth(refresh).click()
        assert.equal(await address.textContent(),'192.0.2.27')
        await page.evaluate(()=>{testDevice.ip='192.0.2.14'})
      }
      if(row.page==='mirror'){
        const link=nested.findIndex(entry=>entry.page==='network')
        await rows.nth(link).click()
        await expectPage('network')
        await press(21)
        await expectPage('mirror',link)
      }
      await press(4)
      await expectPage(id,index)
    }
    if(id===0)await toggle(data,'lite','lite')
    if(id===1){
      const homeKey=rows.nth(data.findIndex(row=>row.action==='returnHome'))
      assert.equal(await homeKey.locator('.sysValue').textContent(),'An')
      await homeKey.click()
      assert.equal(await homeKey.locator('.sysValue').textContent(),'Aus')
      await press(23)
      assert.equal(await homeKey.locator('.sysValue').textContent(),'An')
    }
    if(id===2){
      const apps=data.findIndex(row=>row.action==='apps')
      await rows.nth(apps).click()
      assert.equal(await page.evaluate(()=>edit && !SystemPanels.active),true)
      await press(4)
      await expectPage(id,apps)
      const services=data.findIndex(row=>row.action==='services')
      await rows.nth(services).click()
      assert.equal(await page.evaluate(()=>Shelf.active&&!SystemPanels.active),true)
      await press(4,4)
      await expectPage(id,services)
    }
    if(id===11)await toggle(data,'contrast','contrast')
    assert.deepEqual(await external(),[],'Unexpected Fire OS launch in category '+id)
    if(id%2)await page.locator('#systemPanels .sysBack').click()
    else await press(4)
    await expectGrid(id)
  }
  assert.deepEqual([...pages].sort(),['audio','device','display','keys','mirror','network','profiles','region','storage'])
  console.log('OK  12 lokale Kategorien, 9 Untermenüs, Gerätewerte, Schalter und Rückkehr zum Fokus')

  // Only an explicit Fire OS leaf may cross the bridge. Focusing it is local.
  await cards.first().click()
  const network=await expectPage(0)
  const wifi=network.findIndex(row=>row.leaf==='wifi')
  assert.ok(wifi>=0)
  await press(...Array(wifi).fill(20))
  await expectPage(0,wifi)
  assert.deepEqual(await external(),[])
  await press(23)
  assert.deepEqual(await external(),['wifi'])
  await page.evaluate(()=>returnHome())
  assert.equal(await page.evaluate(()=>SystemPanels.active||TVSettings.active||Shelf.active||edit||apps),false)
  await press(4,4,4,4)
  assert.deepEqual(await external(),['wifi'])
  assert.deepEqual(errors,[])
  console.log('OK  Fire OS wird nur nach ausdrücklicher Auswahl aufgerufen')
}

;(async()=>{
  const browser=await chromium.launch({channel:'msedge',headless:true})
  try{await run(browser)}finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1})
