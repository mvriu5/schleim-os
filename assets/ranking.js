;(() => {
 // Embedded and synchronous so a first offline visit never waits on the network.
 let wasm,words,values,capacity=0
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

 function batch(items,votes){
  api.lastRun='js'
  if(!wasm||items.length+votes.length>capacity||items.length<8||
     votes.length<8||items.length*votes.length<1024)return null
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
 const api=window.TitleRanking={backend:wasm?'wasm':'js',lastRun:'js',batch}
})()
