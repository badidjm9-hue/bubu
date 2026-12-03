const fs=require('fs'),path=require('path');const d=__dirname;const out={en:{},fr:{},ar:{}};
for(const f of ['a','b','c','d']){for(const [i,l] of fs.readFileSync(path.join(d,f+'.txt'),'utf8').split('\n').entries()){if(!l.trim())continue;const p=l.split('|');if(p.length!==4){console.error('BAD',f,i+1,l.slice(0,60));process.exit(1)}out.en[p[0]]=p[1];out.fr[p[0]]=p[2];out.ar[p[0]]=p[3];}}
const dest=path.join(d,'..','..','..','admin-site','i18n');
for(const k of Object.keys(out))fs.writeFileSync(path.join(dest,k+'.json'),JSON.stringify(out[k],null,1));
console.log(Object.keys(out.en).length,'keys');
