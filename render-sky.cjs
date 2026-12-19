// Run node render-sky.cjs after changing assets/sky.js.
const {chromium} = require('playwright')
const path = require('node:path')
const fs = require('node:fs/promises')

async function render() {
  const browser = await chromium.launch({channel:'msedge', headless:true})
  try {
    const page = await browser.newPage()
    await page.setContent('<canvas width="1920" height="1080"></canvas>')
    await page.evaluate(await fs.readFile(path.join(__dirname,'assets/sky.js'),'utf8'))
    const data = await page.evaluate(async () => {
      const source = document.querySelector('canvas')
      const uri = source.toDataURL('image/webp',0.96)
      const test = new Image()
      test.src = uri
      await test.decode()
      if (!uri.startsWith('data:image/webp;') || test.naturalWidth !== 1920 ||
          test.naturalHeight !== 1080 || source.getContext('2d').getImageData(0,0,1,1).data[3] !== 255)
        throw new Error('Sky rendering failed')
      return uri.split(',')[1]
    })
    const image = Buffer.from(data,'base64')
    await fs.writeFile(path.join(__dirname,'assets/sky.webp'),image)
    console.log('sky.webp 1920x1080', image.length, 'bytes')
  } finally { await browser.close() }
}
render().catch(err => {console.error(err); process.exitCode = 1})
