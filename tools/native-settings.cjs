// Compile the shared labels and system destinations into data, with no script engine on TV.
const fs=require('node:fs')
global.window={}
global.Quality={names:{balanced:'Balanced',ultra:'Ultra',performance:'Performance',eco:'Eco'},profile:()=>'balanced'}
require('../assets/setting-items.js')
const info=new Proxy({},{get:(_,key)=>'$'+key})
const categories=fs.readFileSync('assets/settings.js','utf8').split('const categories = [')[1].split('  ]')[0]
const root={categories:Array.from(categories.matchAll(/\['([^']+)','([^']+)'\]/g),m=>[m[1],m[2]])}
if(root.categories.length!==15)throw Error('Settings catalogue')
function add(id){
 if(root[id])return
 const page=root[id]=window.settingPage(id,info)
 for(const row of page.rows)if(row.page)add(row.page)
}
for(let i=0;i<13;i++)add(i)
fs.writeFileSync(process.argv[2],JSON.stringify(root))
