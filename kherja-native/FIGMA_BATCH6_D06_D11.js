await figma.loadFontAsync({family:'Inter',style:'Regular'});
await figma.loadFontAsync({family:'Inter',style:'Medium'});
await figma.loadFontAsync({family:'Inter',style:'Semi Bold'});
await figma.loadFontAsync({family:'Inter',style:'Bold'});
await figma.loadFontAsync({family:'Inter',style:'Extra Bold'});

const C = {
  blue:{r:0.0275,g:0.357,b:1}, wine:{r:0.518,g:0,b:0.247}, ink:{r:0.075,g:0.102,b:0.165},
  muted:{r:0.42,g:0.463,b:0.549}, line:{r:0.902,g:0.914,b:0.949}, bg:{r:0.968,g:0.973,b:0.988},
  white:{r:1,g:1,b:1}, sky:{r:0.863,g:0.914,b:0.969},
  green:{r:0.055,g:0.624,b:0.431}, amber:{r:0.961,g:0.62,b:0.043}, softBlue:{r:0.91,g:0.937,b:1},
  softWine:{r:0.984,g:0.918,b:0.945}, softGreen:{r:0.88,g:0.96,b:0.93}, avatar:{r:0.95,g:0.55,b:0.2}
};
function S(c){return [{type:'SOLID',color:c}];}
function T(s,size,weight,color,align){
  const t=figma.createText();
  t.fontName={family:'Inter',style:weight};
  t.characters=String(s); t.fontSize=size; t.fills=S(color);
  t.textAutoResize='HEIGHT';
  if(align) t.textAlignHorizontal=align;
  t.layoutAlign='STRETCH';
  return t;
}
function VS(gap,pad,bg,radius,stroke){
  const f=figma.createFrame();
  f.layoutMode='VERTICAL'; f.itemSpacing=gap;
  f.paddingLeft=f.paddingRight=pad; f.paddingTop=f.paddingBottom=pad;
  f.primaryAxisSizingMode='AUTO'; f.counterAxisSizingMode='AUTO';
  f.fills=bg?S(bg):[];
  if(radius) f.cornerRadius=radius;
  if(stroke){ f.strokes=S(stroke); f.strokeWeight=1.5; }
  f.layoutAlign='STRETCH';
  return f;
}
function HS(gap){
  const f=figma.createFrame();
  f.layoutMode='HORIZONTAL'; f.itemSpacing=gap;
  f.paddingLeft=f.paddingRight=0; f.paddingTop=f.paddingBottom=0;
  f.primaryAxisSizingMode='AUTO'; f.counterAxisSizingMode='AUTO';
  f.counterAxisAlignItems='CENTER';
  f.fills=[]; f.layoutAlign='STRETCH';
  return f;
}
function spacer(){ const f=figma.createFrame(); f.layoutMode='VERTICAL'; f.primaryAxisSizingMode='AUTO'; f.counterAxisSizingMode='AUTO'; f.layoutGrow=1; f.fills=[]; f.layoutAlign='STRETCH'; return f; }
function shadow(n){ n.effects=[{type:'DROP_SHADOW',color:{r:0.075,g:0.102,b:0.165,a:0.06},offset:{x:0,y:4},radius:12,spread:0,visible:true,blendMode:'NORMAL'}]; }
function card(){ const c=VS(6,14,C.white,16); shadow(c); return c; }
function chip(s,bg,color){
  const f=figma.createFrame();
  f.layoutMode='HORIZONTAL'; f.primaryAxisSizingMode='AUTO'; f.counterAxisSizingMode='AUTO';
  f.paddingLeft=f.paddingRight=10; f.paddingTop=f.paddingBottom=5; f.cornerRadius=99; f.fills=S(bg);
  const t=figma.createText();
  t.fontName={family:'Inter',style:'Semi Bold'}; t.characters=String(s); t.fontSize=11; t.fills=S(color);
  t.textAutoResize='WIDTH_AND_HEIGHT';
  f.appendChild(t); return f;
}
function btn(label,kind){
  const b=figma.createFrame();
  b.layoutMode='HORIZONTAL'; b.primaryAxisSizingMode='AUTO'; b.counterAxisSizingMode='AUTO';
  b.primaryAxisAlignItems='CENTER'; b.counterAxisAlignItems='CENTER';
  b.paddingTop=b.paddingBottom=14; b.cornerRadius=28; b.layoutAlign='STRETCH';
  let bg=C.blue, tc=C.white, st=null;
  if(kind==='wine'){ bg=C.wine; }
  else if(kind==='green'){ bg=C.green; }
  else if(kind==='ghost'){ bg=C.white; tc=C.blue; st=C.blue; }
  else if(kind==='ghost-wine'){ bg=C.white; tc=C.wine; st=C.wine; }
  b.fills=S(bg);
  if(st){ b.strokes=S(st); b.strokeWeight=1.5; }
  b.appendChild(T(label,15,'Semi Bold',tc,'CENTER'));
  return b;
}
function statusBar(){
  const r=HS(8);
  r.appendChild(T('9:41',14,'Semi Bold',C.ink));
  r.appendChild(spacer());
  r.appendChild(T('●●●',12,'Regular',C.ink));
  return r;
}
function topbar(title){
  const r=HS(12);
  r.appendChild(T('←',20,'Semi Bold',C.ink));
  const t=T(title,17,'Bold',C.ink); t.layoutGrow=1;
  r.appendChild(t);
  return r;
}
function mapBox(labels){
  const m=figma.createFrame();
  m.layoutMode='VERTICAL'; m.primaryAxisSizingMode='FIXED'; m.counterAxisSizingMode='FIXED';
  m.resize(358,190); m.cornerRadius=20; m.fills=S(C.sky); m.layoutAlign='STRETCH'; m.clipsContent=true;
  function abs(node,x,y){ m.appendChild(node); node.layoutPositioning='ABSOLUTE'; node.x=x; node.y=y; return node; }
  for(const gx of [70,150,230,300]){ const v=figma.createRectangle(); v.resize(4,190); v.fills=S(C.white); abs(v,gx,0); }
  for(const gy of [50,100,150]){ const h=figma.createRectangle(); h.resize(358,4); h.fills=S(C.white); abs(h,0,gy); }
  const p1=figma.createEllipse(); p1.resize(14,14); p1.fills=S(C.blue); abs(p1,60,40);
  const p2=figma.createEllipse(); p2.resize(14,14); p2.fills=S(C.wine); abs(p2,280,140);
  if(labels && labels[0]){ abs(chip(labels[0],C.white,C.ink),24,16); }
  if(labels && labels[1]){ abs(chip(labels[1],C.white,C.wine),190,150); }
  return m;
}
function routeCard(pickup,dest){
  const c=card();
  const r1=HS(10);
  const d1=figma.createEllipse(); d1.resize(10,10); d1.fills=S(C.blue); r1.appendChild(d1);
  const v1=VS(2,0); v1.layoutGrow=1;
  v1.appendChild(T('Pickup location',11,'Medium',C.muted));
  v1.appendChild(T(pickup,15,'Bold',C.ink));
  r1.appendChild(v1); c.appendChild(r1);
  const r2=HS(10);
  const d2=figma.createEllipse(); d2.resize(10,10); d2.fills=S(C.wine); r2.appendChild(d2);
  const v2=VS(2,0); v2.layoutGrow=1;
  v2.appendChild(T('Destination',11,'Medium',C.muted));
  v2.appendChild(T(dest,15,'Bold',C.ink));
  r2.appendChild(v2); c.appendChild(r2);
  return c;
}
function optCard(b){
  const c=card();
  if(b.sel){ c.strokes=S(C.blue); c.strokeWeight=2; }
  if(b.wine && !b.sel){ c.strokes=S(C.wine); c.strokeWeight=2; }
  const m=b.text.match(/^(Moto|Eco|Comfort|XL Van|XL)\s+(.*?)\s+([\d,]+ DA)\s+(.*)$/);
  if(m){
    const r=HS(10);
    const v=VS(2,0); v.layoutGrow=1;
    v.appendChild(T(m[1],15,'Bold',C.ink));
    v.appendChild(T(m[2],12,'Regular',C.muted));
    r.appendChild(v);
    const pv=VS(2,0);
    pv.appendChild(T(m[3],15,'Bold',C.blue,'RIGHT'));
    pv.appendChild(T(m[4],11,'Regular',C.muted,'RIGHT'));
    r.appendChild(pv);
    c.appendChild(r);
  } else {
    c.appendChild(T(b.text,13,'Regular',C.ink));
  }
  return c;
}
function driverCard(b){
  const c=card();
  const r=HS(12);
  const av=figma.createFrame();
  av.layoutMode='HORIZONTAL'; av.primaryAxisSizingMode='AUTO'; av.counterAxisSizingMode='AUTO';
  av.primaryAxisAlignItems='CENTER'; av.counterAxisAlignItems='CENTER';
  av.primaryAxisSizingMode='FIXED'; av.counterAxisSizingMode='FIXED'; av.resize(52,52); av.cornerRadius=26; av.fills=S(C.avatar);
  const at=figma.createText();
  at.fontName={family:'Inter',style:'Bold'}; at.characters=b.ini; at.fontSize=18; at.fills=S(C.white);
  at.textAutoResize='WIDTH_AND_HEIGHT';
  av.appendChild(at);
  r.appendChild(av);
  const v=VS(2,0); v.layoutGrow=1;
  const nm=HS(8);
  nm.appendChild(T(b.name,16,'Bold',C.ink));
  nm.appendChild(T('★ '+b.rating,14,'Bold',{r:0.961,g:0.62,b:0.043}));
  v.appendChild(nm);
  v.appendChild(T(b.line,12,'Regular',C.muted));
  r.appendChild(v);
  c.appendChild(r);
  return c;
}
function services(){
  const r=HS(10);
  const defs=[['🚗','Ride'],['🏍️','Moto'],['📦','Parcel']];
  for(const [ic,lb] of defs){
    const t=VS(6,12,C.white,16); t.layoutGrow=1; t.primaryAxisAlignItems='CENTER'; shadow(t);
    t.appendChild(T(ic,26,'Regular',C.ink,'CENTER'));
    t.appendChild(T(lb,13,'Bold',C.ink,'CENTER'));
    r.appendChild(t);
  }
  return r;
}
function actions(labels,kinds){
  const r=HS(10);
  labels.forEach((lb,i)=>{
    const b=btn(lb,kinds[i]||'ghost');
    b.layoutGrow=1;
    r.appendChild(b);
  });
  return r;
}
function navBar(items,active){
  const bar=figma.createFrame();
  bar.layoutMode='HORIZONTAL'; bar.primaryAxisSizingMode='AUTO'; bar.counterAxisSizingMode='AUTO';
  bar.paddingTop=10; bar.paddingBottom=6; bar.cornerRadius=16; bar.fills=S(C.white); bar.layoutAlign='STRETCH';
  shadow(bar);
  items.forEach((it,i)=>{
    const col=VS(3,0); col.layoutGrow=1; col.primaryAxisAlignItems='CENTER';
    col.appendChild(T(it[0],16,'Regular', i===active?C.blue:C.muted,'CENTER'));
    col.appendChild(T(it[1],10, i===active?'Semi Bold':'Medium', i===active?C.blue:C.muted,'CENTER'));
    bar.appendChild(col);
  });
  return bar;
}
function renderBlock(b){
  switch(b.k){
    case 'topbar': return topbar(b.title);
    case 'map': return mapBox(b.labels);
    case 'route': return routeCard(b.pickup,b.dest);
    case 'card': { const c=card(); c.appendChild(T(b.text,13,'Regular',C.ink)); return c; }
    case 'title': return T(b.text,18,'Bold',C.ink);
    case 'text': return T(b.text,b.size||14,b.weight||'Regular',b.color?C[b.color]:C.ink,b.align);
    case 'mini': return T(b.text,11,'Regular',C.muted,'CENTER');
    case 'btn': return btn(b.label,b.kind);
    case 'opt': return optCard(b);
    case 'driver': return driverCard(b);
    case 'services': return services();
    case 'actions': return actions(b.labels,b.kinds||['ghost','ghost-wine']);
    case 'accept': {
      const m=b.label.match(/Decline\s+(Accept\s+\w+)\s*✓?/);
      const acc=m?m[1]:'Accept';
      return actions(['Decline',acc],['ghost-wine','green']);
    }
    case 'chips': {
      const r=HS(8);
      b.items.forEach(it=>r.appendChild(chip(it,C.softBlue,C.blue)));
      return r;
    }
    case 'chip': return chip(b.text,C.softBlue,C.blue);
    default: return T(b.text||'',13,'Regular',C.ink);
  }
}
function buildScreen(spec){
  const f=figma.createFrame();
  f.name=spec.name;
  f.resize(390,844);
  f.x=spec.x; f.y=spec.y;
  f.layoutMode='VERTICAL'; f.primaryAxisSizingMode='FIXED'; f.counterAxisSizingMode='FIXED'; f.itemSpacing=10;
  f.paddingLeft=f.paddingRight=16; f.paddingTop=14; f.paddingBottom=16;
  f.fills=S(C.bg); f.clipsContent=true;
  figma.currentPage.appendChild(f);
  f.appendChild(statusBar());
  for(const b of spec.blocks){ const n=renderBlock(b); if(n) f.appendChild(n); }
  if(spec.nav){ f.appendChild(spacer()); f.appendChild(navBar(spec.nav.items,spec.nav.active)); }
  return f.id;
}

const SPECS=[{"idx": "D-06", "name": "D-06 — Wallet", "x": 0, "y": 3680, "blocks": [{"k": "topbar", "title": "Wallet"}, {"k": "card", "text": "AVAILABLE BALANCE 12,640 DA Next payout · Monday Withdraw"}, {"k": "text", "text": "Today's trips"}, {"k": "card", "text": "Hydra → Grande Poste 09:12 · Samira B. · Comfort +765 DA El Biar → Hydra 08:20 · Yacine M. · Eco +540 DA Ben Aknoun → Draria 07:35 · Lina K. · Comfort +810 DA Cash-out to CIB ···· 4471 Yesterday · Completed −20,000 DA"}, {"k": "card", "text": "Weekly goal · 45,000 DA 94% 2,700 DA left — about 4 more trips"}], "nav": {"items": [["🏠", "Home"], ["🧭", "Trips"], ["💰", "Earnings"], ["👤", "Profile"]], "active": 2}}, {"idx": "D-07", "name": "D-07 — My Rating", "x": 430, "y": 3680, "blocks": [{"k": "topbar", "title": "My Rating"}, {"k": "text", "text": "4.9"}, {"k": "text", "text": "★★★★★", "size": 22, "weight": "Bold", "align": "CENTER"}, {"k": "mini", "text": "Based on 2,340 trips · last 500 rated"}, {"k": "card", "text": "5★ 92% 4★ 6% 3★ 1% 2★ 0% 1★ 1%"}, {"k": "text", "text": "🏅 Top Driver Alger Clean car ×312 Great music ×98 Polite ×420"}, {"k": "text", "text": "Recent reviews"}, {"k": "card", "text": "S Samira B. ★★★★★ “Very polite, car spotless, arrived in 4 minutes. Best ride in Alger!”"}, {"k": "card", "text": "Y Yacine M. ★★★★★ “Knows every shortcut in El Biar. Highly recommended.”"}], "nav": {"items": [["🏠", "Home"], ["🧭", "Trips"], ["💰", "Earnings"], ["👤", "Profile"]], "active": 3}}, {"idx": "D-08", "name": "D-08 — Driver Profile", "x": 860, "y": 3680, "blocks": [{"k": "text", "text": "KB Karim Benali Driver since 2021 · ID verified ✓ 4.9"}, {"k": "card", "text": "My vehicle 12345 112 16 MODEL Dacia Logan YEAR 2022 COLOR White SEATS 4"}, {"k": "text", "text": "Documents"}, {"k": "card", "text": "Driving licence Verified ✓ Vehicle registration (Carte grise) Verified ✓ Insurance Expires in 24 days Technical inspection Verified ✓"}, {"k": "card", "text": "Payout account · CIB ···· 4471 › Help & support ›"}], "nav": {"items": [["🏠", "Home"], ["🧭", "Trips"], ["💰", "Earnings"], ["👤", "Profile"]], "active": 3}}, {"idx": "D-09", "name": "D-09 — Become a Driver", "x": 1290, "y": 3680, "blocks": [{"k": "topbar", "title": "Become a Driver"}, {"k": "card", "text": "Verification status Pending admin approval 4 of 5 steps complete — insurance check remaining"}, {"k": "card", "text": "Phone + OTP · Personal info · Photo Done ✓ Identity card Uploaded ✓ Driving licence Uploaded ✓ Vehicle — Car / Moto Logan · Photos ✓ Vehicle registration Uploaded ✓"}, {"k": "text", "text": "Car driver Moto driver"}, {"k": "btn", "label": "Submit for Approval", "kind": "wine"}, {"k": "mini", "text": "You can go online only after admin approval"}], "nav": null}, {"idx": "D-10", "name": "D-10 — New Parcel Request", "x": 1720, "y": 3680, "blocks": [{"k": "text", "text": "NEW PARCEL REQUEST 450 DA", "size": 16, "weight": "Bold"}, {"k": "route", "pickup": "Hay Hydra", "dest": "Grande Poste, Alger"}, {"k": "card", "text": "Recipient Amine K. · Bab Ezzouar Parcel Documents · Small · 0.8 kg Handling Fragile You earn 405 DA after 10% fee"}, {"k": "map", "labels": ["Pickup", "Hydra Deliver"]}, {"k": "accept", "label": "Decline Accept Parcel ✓"}, {"k": "card", "text": "After acceptance Step by step Navigate → Confirm collection → In transit → Confirm delivery with recipient PIN 7391"}], "nav": null}, {"idx": "D-11", "name": "D-11 — Offline — Driver", "x": 2150, "y": 3680, "blocks": [{"k": "card", "text": "⚠ Offline — GPS still active Cached profile & vehicle, accepted trip and downloaded maps remain available. New requests need connection."}, {"k": "card", "text": "Trip event: passenger picked up Queued Location pings (12) Queued Rating reply Queued Last payout status Confirmed online"}, {"k": "card", "text": "On reconnect Auto-sync Upload queue → Reconcile trip status → Resolve conflicts → No duplicate operations (idempotency keys)."}, {"k": "card", "text": "MONTHLY EARNINGS 168,400 DA CASH / DIGITAL 104,000 / 64,400 DA AVAILABLE BALANCE 12,640 DA · Withdrawal supported"}, {"k": "btn", "label": "Retry Sync Now", "kind": "wine"}], "nav": {"items": [["🏠", "Home"], ["🧭", "Trips"], ["💰", "Earnings"], ["👤", "Profile"]], "active": 0}}];
const ids=SPECS.map(buildScreen);

return {built:ids.length, ids:ids};