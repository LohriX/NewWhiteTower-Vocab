const fs=require('fs'),path=require('path'),vm=require('vm');
const html=fs.readFileSync(path.join(__dirname,'..','app','assets','index.html'),'utf8');
const code=html.slice(html.lastIndexOf('<script>')+8, html.lastIndexOf('</script>'));
const els={}; function El(id){return{id,textContent:'',innerHTML:'',hidden:false,className:'',value:'',checked:false,disabled:false,style:{},files:[],addEventListener(){},getAttribute(){return null;},setAttribute(){},closest(){return null;},appendChild(){},click(){},getElementsByTagName(){return[];},focus(){}};}
global.document={getElementById(id){return els[id]||(els[id]=El(id));},createElement(){return El('n');},getElementsByClassName(){return[];},getElementsByTagName(){return[];},body:{appendChild(){},removeChild(){}},addEventListener(){}};
global.window=global; global.addEventListener=function(){}; global.history={pushState(){},back(){}}; global.location={hash:''};
const store={}; global.localStorage={getItem(k){return store[k]===undefined?null:store[k];},setItem(k,v){store[k]=v;},removeItem(k){delete store[k];}};
global.URL={createObjectURL(){return 'b';},revokeObjectURL(){}}; global.Blob=function(){}; global.FileReader=function(){};
vm.runInThisContext(code,{filename:'app.js'});

for(const f of ['cet4.csv','cet6.csv','kaoyan2.csv']){
  const t=Date.now();
  const csv=fs.readFileSync(path.join(__dirname,'..','app','assets','wordbooks',f),'utf8');
  const name={'cet4.csv':'四级核心词汇','cet6.csv':'六级核心词汇','kaoyan2.csv':'考研英语二'}[f];
  window.__onFileText(name+'.csv', csv);
  const b=S.books[S.books.length-1];
  const ms=Date.now()-t;
  console.log(f, '->', b.name, b.words.length+'词', 'queue='+S.daily.newIds.length, ms+'ms', '|', b.words[0].w, b.words[0].ipa, b.words[0].def.slice(0,12), '|', (b.words[0].ex||'').slice(0,20));
  S.activeBook=b.id;
}
console.log('books total', S.books.length);
