;(() => {
 const symbols={'↓':'enter','↑':'shift','←':'left','→':'arrow','↩':'back','▶':'play','☰':'menu'}
 function add(parent,name){
   const el=document.createElement('i')
   el.className='ice ic-'+name
   el.setAttribute('aria-hidden','true')
   parent.appendChild(el)
   return el
 }
 // Only static key labels use markup. Filenames, movie and app names remain text.
 function hint(parent,label){
   if(parent.dataset.hint===label)return
   parent.dataset.hint=label
   parent.replaceChildren()
   for(const part of label.split(/([↓↑←→↩▶☰])/)){
     if(symbols[part])add(parent,symbols[part])
     else if(part)parent.append(part)
   }
   parent.setAttribute('aria-label',label)
 }
 window.Ice={add,hint,html:name=>'<i aria-hidden="true" class="ice ic-'+name+'"></i>'}
})()
