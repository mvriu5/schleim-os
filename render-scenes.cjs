// Rebuild the four alternative backgrounds with node render-scenes.cjs.
const {chromium}=require('playwright')
const fs=require('node:fs/promises')
const path=require('node:path')

function draw(n) {
 const c=document.createElement('canvas')
 c.width=1920;c.height=1080
 const g=c.getContext('2d')
 g.scale(1.5,1.5)
 let seed=341+n
 function rand(){seed=seed*16807%2147483647;return seed/2147483647}
 function gradient(obj,colors){colors.forEach((v,i)=>obj.addColorStop(i/(colors.length-1),v));return obj}
 function vertical(a,b,...colors){return gradient(g.createLinearGradient(0,a,0,b),colors)}
 function rect(style,x=0,y=0,w=1280,h=720){g.fillStyle=style;g.fillRect(x,y,w,h)}
 function circle(x,y,r,style){
  g.beginPath();g.arc(x,y,r,0,Math.PI*2);g.fillStyle=style;g.fill()
 }
 function glow(x,y,r,color){
  rect(gradient(g.createRadialGradient(x,y,0,x,y,r),[color,color.slice(0,7)+'00']))
 }
 function sphere(x,y,r,colors){
  circle(x,y,r,gradient(g.createRadialGradient(x+r*.34,y-r*.46,r*.01,x+r*.23,y-r*.4,r*1.41),colors))
 }
 const [a,b,d,f,layers]=[
  ['#090d2c','#482b87','#fc99d7','#fac2ff',['#965ba9','#613e91','#382e68','#181d42']],
  ['#110f29','#733452','#ff9957','#fff098',['#d56b4a','#983e42','#5a283b','#2d1d32']],
  ['#021732','#074463','#57cdcc','#caffd8',['#417a97','#195373','#133453','#091e36']],
  ['#061333','#204784','#e279ae','#ffc291',['#725b94','#453e79','#282757','#10193d']]
 ][n]
 rect(vertical(0,298,a,b,d));glow(885,262,320,f)
 for(let i=0;i<650;i++){
  g.globalAlpha=rand()*.78
  const r=rand()**3*1.8
  rect('#ffffff',rand()*1280,rand()*248,r,r)
 }
 g.globalAlpha=1
 if(n===0){
  sphere(949,158,103,['#100f37','#30225b','#9257ad','#ffc4fe','#fffaff'])
  sphere(731,128,31,['#341365','#824295','#ffc6de'])
  glow(845,178,38,'#ffb4f7aa')
 }else if(n===1){
  glow(878,181,173,'#ffee83')
  g.shadowColor='#fff9b7';g.shadowBlur=22
  circle(878,181,89,'#fffee0');g.shadowBlur=0
  circle(879,179,86,vertical(81,272,'#1c1029','#32162c','#aa4031'))
  glow(835,259,43,'#fffebe')
 }else if(n===2){
  for(let i=0;i<1360;i++){
   const y=85+49*Math.sin(i/103)+21*Math.sin(i/51)
   g.globalAlpha=.54+.16*Math.sin(i/9)+rand()*.29
   rect(vertical(y-138,y+14,'#41fbca00','#38e6c826','#7cfdaa80','#77fcdf00'),i,0,1,240)
  }
  g.globalAlpha=1
  glow(919,167,138,'#99fefd')
  sphere(919,167,49,['#ffffff','#c4fafa','#7dc0d4'])
 }else{
  g.save();g.translate(841,210);g.rotate(.26)
  circle(0,0,138,vertical(-138,138,'#ffdda0','#ff879e','#635397','#272365'))
  g.clip()
  for(let j=-138;j<138;j+=rand()*8){
   g.beginPath();g.moveTo(-145,j);g.quadraticCurveTo(10,j+20,145,j)
   g.strokeStyle=rand()<.5?'#ffe6c84a':'#4612523b';g.lineWidth=rand()*6;g.stroke()
  }
  rect(gradient(g.createLinearGradient(-137,0,130,0),['#18226c00','#1d1b6566','#16123edf']),-145,-145,290,290)
  g.restore()
  sphere(1030,133,22,['#0f1b58','#50417d','#ffdbb6'])
 }
 for(let k=0;k<4;k++){
  let noise=0
  const h=Array.from({length:1280},(_,x)=>{
   noise=noise*.96+(rand()-.5)*3
   const u=x*.012+k*3.1
   if(n===1)return 241+k*30+noise*.44+Math.sin(u*1.6)*7-(Math.abs(x-861)>154?Math.min(1,Math.max(0,(Math.sin(u)+.14)*6))*65:0)
   if(n===3)return 254+k*17+noise*.47+Math.sin(u)*13-Math.min(95,Math.max(0,Math.abs(842-x)-145)*.36)
   return 255+k*30+noise-68*Math.abs(Math.sin(u))**6+Math.sin(u*.33)*24+Math.sin(u*2.7)*12
  })
  for(let x=0;x<1280;x++){
   rect(layers[k],x,h[x],1,460)
   if(n===2&&k<3&&h[x]<226&&h[x+4]>h[x]) rect('#d9faff85',x,h[x],1,Math.min(23,(226-h[x])*.35))
  }
 }
 if(n===3){
  rect(vertical(294,390,'#995992','#25214f'),0,294)
  for(let j=0;j<620;j++)rect('#ffd7b548',832+(rand()-.5)*rand()*265,294+rand()*74,rand()*30,1)
 }
 rect(gradient(g.createLinearGradient(0,0,794,0),['#040b19ee','#051127aa','#06122400']))
 rect(vertical(245,410,'#060c1800','#060c1899','#060c18'))
 return c.toDataURL('image/webp',.94).split(',')[1]
}
;(async()=>{
 const browser=await chromium.launch({channel:'msedge',headless:true})
 try{
  const page=await browser.newPage()
  for(const [index,name] of ['violet','ember','aurora','ocean'].entries()){
   const data=Buffer.from(await page.evaluate(draw,index),'base64')
   await fs.writeFile(path.join(__dirname,'assets',name+'.webp'),data)
   console.log(name,data.length)
  }
 }finally{await browser.close()}
})()
