// Render once so the remote stays responsive on older sticks.
(function(){
const ctx=document.querySelector('canvas').getContext('2d')
ctx.scale(1.5,1.5)
let seed=123
function rand(){seed=seed*16807%2147483647;return seed/2147483647}
function fill(style){ctx.fillStyle=style;ctx.fillRect(0,0,1280,720)}
function gradient(g,colors){colors.forEach((v,i)=>g.addColorStop(i/(colors.length-1),v));return g}
fill(gradient(ctx.createLinearGradient(0,0,0,420),['#061328','#13415d','#51c1c3','#071125']))
fill(gradient(ctx.createRadialGradient(910,235,20,910,235,470),['#fff2bb','#84ffe2aa','#00b9ff00']))
for(let i=0;i<580;i++){
 ctx.fillStyle='rgba(255,255,255,'+rand()+')'
 let r=rand()*1.7;ctx.fillRect(rand()*1280,rand()*290,r,r)
}
ctx.save();ctx.translate(899,190);ctx.rotate(-.27)
function rings(front){
 for(let i=0;i<115;i++){
 let r=165+rand()*105
 ctx.beginPath();ctx.ellipse(0,0,r,r*.145,0,front?0:Math.PI,front?Math.PI:2*Math.PI)
 ctx.strokeStyle='rgba(205,255,244,'+(r>227&&r<240?.003:rand()*.16)+')';ctx.stroke()
 }
}
rings(false)
ctx.beginPath();ctx.arc(0,0,108,0,Math.PI*2)
ctx.fillStyle=gradient(ctx.createRadialGradient(-53,65,10,35,-20,161),['#112d51','#15405d','#238a96','#87ffdd','#faffeb'])
ctx.fill();ctx.strokeStyle='#bdffef';ctx.stroke()
rings(true);ctx.restore()
for(let layer=0;layer<5;layer++){
 ctx.fillStyle=['#347d91','#235674','#163552','#0c203a','#060c18'][layer]
 let y=0
 for(let x=0;x<1280;x++){
 y=y*.975+(rand()-.5)*4
 let h=248+layer*31+Math.sin(x*.019+layer*4)*14+Math.cos(x*.008+layer)*23+y-90*Math.pow(Math.abs(x-790)/790,2)-Math.max(0,x-1050)*.39
 ctx.fillRect(x,h,1,720-h)
 if(layer>=3&&rand()<.16){
 let t=rand()*43+5
 for(let j=0;j<4;j++){
 let b=h-t+j*t*.21
 ctx.beginPath();ctx.moveTo(x,b);ctx.lineTo(x-t*.14,b+t*.5);ctx.lineTo(x+t*.14,b+t*.5);ctx.fill()
 }
 }
 }
}
fill(gradient(ctx.createLinearGradient(0,0,820,0),['#040b19eb','#05112799','#06122400']))
fill(gradient(ctx.createLinearGradient(0,245,0,448),['#060c1800','#060c1899','#060c18']))
})()
