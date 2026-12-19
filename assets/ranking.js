;(() => {
 // Skip compilation on startup and on small lists handled by JavaScript.
 let wasm,words,values,capacity=0
 function init(){
 if(wasm!==undefined)return
 wasm=null
 try{
  const raw=atob(window.rankingBytes)
  const binary=Uint8Array.from(raw,c=>c.charCodeAt(0))
  const module=new WebAssembly.Module(binary)
  const instance=new WebAssembly.Instance(module).exports
  const offset=instance.table()
  capacity=instance.capacity()
  words=new Uint32Array(instance.memory.buffer,offset,capacity*6)
  values=new Float64Array(instance.memory.buffer,offset,capacity*3)
  // Check the host layout and arithmetic with one synthetic pair before use.
  words.set([1,1,1,2020,0,0,1,1,1,2020,0,0])
  values[2]=1
  if(!instance.rank(1,1)||values[5]!==7)throw Error('Ranking self-test')
  wasm=instance
 }catch(_){/* Older WebViews may disallow WebAssembly. */}
 delete window.rankingBytes
 }

 function batch(items,votes){
  api.lastRun='js'
  if(items.length<8||votes.length<8||items.length*votes.length<1024)return null
  init()
  if(!wasm||items.length+votes.length>capacity)return null
  const genres=new Map(),types=new Map()
  function write(entry,index,value){
   const list=entry.genres||[],year=entry.year||0
   if(!Array.isArray(list)||!Number.isInteger(year)||year<0||year>9999||!Number.isFinite(value))return false
   let mask=0
   for(const g of list){
    if(typeof g!=='string')return false
    let bit=genres.get(g)
    if(bit===undefined){
     if(genres.size===32)return false
     bit=1<<genres.size
     genres.set(g,bit)
    }
    if(mask&bit)return false // Retain original JS semantics for duplicate genres.
    mask|=bit
   }
   if(!types.has(entry.type))types.set(entry.type,types.size)
   words[index*6]=mask
   words[index*6+1]=list.length
   words[index*6+2]=types.get(entry.type)
   words[index*6+3]=year
   values[index*3+2]=value
   return true
  }
  try{
   for(let i=0;i<votes.length;i++)if(!write(votes[i],i,votes[i].value-3))return null
   for(let i=0;i<items.length;i++)if(!write(items[i],votes.length+i,(items[i].rating||0)*.05))return null
   if(!wasm.rank(votes.length,items.length))return null
   const result=new Float64Array(items.length)
   for(let i=0;i<items.length;i++)result[i]=values[(votes.length+i)*3+2]
   api.lastRun='wasm'
   return result
  }catch(_){
   wasm=null
   api.backend='js'
   return null
  }
 }
 // Keep normalized titles only, never full catalogue entries or previous queries.
 // The word boundaries and folding are shared by both backends.
 const slots=1024,queryLimit=96,storage=20480
 let names=[],titles=[],searchData,encoded=false
 function normalize(text){
  return String(text||'').toLowerCase().normalize('NFKD').replace(/[\u0300-\u036f]/g,'')
   .replace(/ß/g,'ss').replace(/[^\p{L}\p{N}]+/gu,' ').trim()
 }
 function index(items){
  let changed=items.length!==names.length
  for(let i=0;i<items.length;i++){
   const name=items[i].title||''
   if(names[i]===name)continue
   changed=true
   names[i]=name
   titles[i]=normalize(name)
  }
  if(!changed)return
  names.length=titles.length=items.length
  encoded=false
 }
 function encode(){
  if(!searchData)searchData=new Uint16Array(wasm.memory.buffer,wasm.search_data(),storage)
  let offset=slots+queryLimit
  for(const s of titles){
   if(offset+s.length+1>storage)return false
   searchData[offset++]=s.length
   for(let j=0;j<s.length;j++)searchData[offset++]=s.charCodeAt(j)
  }
  encoded=true
  return true
 }
 function near(word,q){
  if(q.length<4||word.length+1<q.length)return false
  let i=0
  while(i<q.length&&word[i]===q[i])i++
  if(i===q.length)return true
  const tail=q.slice(i+1)
  return word.startsWith(tail,i)||word.startsWith(tail,i+1)||word.startsWith(q.slice(i),i+1)||
   (i+1<q.length&&word[i]===q[i+1]&&word[i+1]===q[i]&&word.startsWith(q.slice(i+2),i+2))
 }
 function score(s,q,tokens){
  const pos=s.indexOf(q)
  if(pos===0)return q.length===s.length?6:5
  if(pos>0)return s.includes(' '+q)?4:3
  if(tokens.length===1&&q.length<4)return 0
  let value=2
  const words=s.split(' ')
  for(const token of tokens){
   let hit=0
   for(const word of words){
    if(word.startsWith(token)){hit=2;break}
    if(near(word,token))hit=1
   }
   if(!hit)return 0
   value=Math.min(value,hit)
  }
  return value
 }
 function match(q){
  if(titles.length<64||titles.length>slots||q.length<4||q.length>queryLimit)return false
  init()
  if(!wasm)return false
  try{
   if(!encoded&&!encode())return false
   for(let i=0;i<q.length;i++)searchData[slots+i]=q.charCodeAt(i)
   return !!wasm.search(titles.length,q.length)
  }catch(_){return false}
 }
 function search(items,query,limit=30){
  api.lastSearch='js'
  const q=normalize(query)
  if(!q||!items.length||limit<=0)return []
  index(items)
  const native=match(q)
  if(native)api.lastSearch='wasm'
  const tokens=q.split(' '),groups=[[],[],[],[],[],[]]
  for(let i=0;i<items.length;i++){
   const n=native?searchData[i]:score(titles[i],q,tokens)
   if(n&&groups[n-1].length<limit)groups[n-1].push(items[i])
  }
  // A transliterated German query such as "Muenchen" may have no literal matches.
  const matches=[].concat(...groups.reverse()).slice(0,limit)
  if(!matches.length&&/[aou]e/.test(q))return search(items,q.replace(/([aou])e/g,'$1'),limit)
  return matches
 }
 const api=window.TitleRanking={get backend(){init();return wasm?'wasm':'js'},lastRun:'js',lastSearch:'js',batch,search}
})()
