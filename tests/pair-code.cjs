const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict')
const ref=fs.readFileSync('assets/qrcode.js','utf8').replace('makeImpl(false, getBestMaskPattern() )','makeImpl(false, 0 )')
const make=vm.runInNewContext(ref+';qrcode')
const urls=['http://192.168.2.33:8787','http://10.0.0.1:8787','http://192.168.123.123:8787']
const java=fs.readdirSync('.tools').find(x=>x.startsWith('jdk'))
const {execFileSync}=require('node:child_process')
const run=(cmd,args)=>execFileSync('.tools/'+java+'/bin/'+cmd,args,{encoding:'utf8',windowsHide:true})
run('javac',['-d','out','src/PairCode.java','tests/PairCodeTest.java'])
const matrices=run('java',['-cp','out','de.schleimos.tv.PairCodeTest',...urls]).trim().split(/\r?\n/)
urls.forEach((url,i)=>{
 const qr=make(2,'L');qr.addData(url);qr.make()
 let expected=''
 for(let y=0;y<25;y++)for(let x=0;x<25;x++)expected+=+qr.isDark(y,x)
 assert.equal(matrices[i],expected)
})
console.log('Native phone QR matrices match the previous encoder')
