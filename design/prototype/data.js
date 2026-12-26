/* Sample ledger, built relative to today's date. Nothing here is real. */
const CATS = {coffee:['Coffee','local_cafe'],eat:['Food & dining','restaurant'],groc:['Groceries','shopping_basket'],ride:['Transport','directions_car'],fuel:['Fuel','local_gas_station'],park:['Parking','local_parking'],rent:['Rent','home'],bill:['Bills','receipt_long'],fun:['Fun','movie'],shop:['Shopping','shopping_bag'],health:['Health','favorite'],people:['People','group'],salary:['Salary','payments'],refund:['Refund','replay'],income:['Income','payments'],other:['Other','category']};
const pad = n => String(n).padStart(2,'0');
const iso = d => d.getFullYear()+'-'+pad(d.getMonth()+1)+'-'+pad(d.getDate());
const day = s => { const [y,m,d]=s.split('-').map(Number); return new Date(y,m-1,d); };
const plus = (s,n) => { const d=day(s); d.setDate(d.getDate()+n); return iso(d); };
const TODAY = iso(new Date());

function sampleLedger(){
  const T=[['Blue Tokai','coffee',180,320,.45,'08:50'],['Namma Yatri','ride',80,220,.6,'09:35'],['Sangeetha Veg','eat',140,380,.5,'13:20'],['Saravana Stores','groc',300,1300,.28,'18:40'],['Indian Oil','fuel',500,900,.1,'19:10'],['Apollo Pharmacy','health',150,700,.09,'20:05'],['PVR Cinemas','fun',350,900,.08,'21:15'],['Airtel','bill',399,799,.05,'11:00'],['Mall parking','park',40,80,.1,'17:30']];
  const E=[]; let id=1;
  const add=(date,time,title,cat,amt,x={})=>E.push({id:id++,date,time,title,cat,amt,dir:'out',status:'posted',src:'sms',note:'',pay:'UPI',...x});
  for(let k=100;k>0;k--){
    const d=plus(TODAY,-k); let s=(day(d).getTime()/864e5|0)*9301%233280;
    const r=()=>(s=(s*9301+49297)%233280)/233280; r();
    for(const [t,c,a,b,p,h] of T) if(r()<p) add(d,h,t,c,Math.round(a+r()*(b-a)));
    if(day(d).getDate()===1) add(d,'10:02','Salary','salary',85000,{dir:'in',pay:'NEFT'});
  }
  add(TODAY,'09:12','Blue Tokai','coffee',250,{src:'typed',text:'250 coffee at blue tokai'});
  add(TODAY,'10:40','Namma Yatri','ride',126);
  const y=plus(TODAY,-1);
  add(y,'19:22','Sri Krishna Traders','groc',842,{status:'review',why:'shop',opts:['groc','shop','health','eat'],from:'AX-BANKXX',sms:'Rs.842.00 debited from A/c XX0000 to SRI KRISHNA TRADERS on UPI. Avl Bal Rs.41,208.10'});
  add(y,'20:47','Murugan K','people',1200,{status:'review',why:'person',opts:['people','eat','ride','rent'],from:'AX-BANKXX',sms:'Sent Rs.1200.00 from A/c XX0000 to MURUGAN K via UPI. Not you? Call your bank.'});
  add(TODAY,'09:13','Blue Tokai Coffee','coffee',250,{status:'review',why:'dup',from:'AX-BANKXX',sms:'Rs.250.00 spent on your card XX0000 at BLUE TOKAI COFFEE.'});
  return E;
}

/* Stand-in for Gemini Nano. In the app, Nano picks from amounts that code has already found. */
const KEYS=[['coffee',/coffee|tokai|latte|chai|\btea\b/i],['groc',/grocer|vegetable|milk|supermarket|provision/i],['ride',/\bauto\b|cab|uber|ola\b|metro|bus\b|train|yatri/i],['fuel',/petrol|diesel|fuel/i],['park',/parking/i],['rent',/\brent\b/i],['bill',/\bbill|electricity|wifi|recharge|airtel|jio/i],['fun',/movie|cinema|game|concert/i],['health',/medicine|pharmacy|doctor|hospital|clinic/i],['eat',/lunch|dinner|breakfast|food|snack|biryani|dosa|restaurant|sweets?/i],['shop',/shirt|shoes|clothes|amazon|shopping/i],['salary',/salary/i],['refund',/refund/i]];
const MON='jan feb mar apr may jun jul aug sep oct nov dec'.split(' '), DOW='sun mon tue wed thu fri sat'.split(' ');
function findDate(t){
  let m;
  if(m=/\bday before yesterday\b/i.exec(t)) return [plus(TODAY,-2),m[0]];
  if(m=/\byesterday\b/i.exec(t)) return [plus(TODAY,-1),m[0]];
  if(m=/\b(today|tonight|this morning)\b/i.exec(t)) return [TODAY,m[0]];
  if((m=/\b(?:on\s+)?(\d{1,2})(?:st|nd|rd|th)?\s+(?:of\s+)?(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\b/i.exec(t))){
    const now=day(TODAY), mo=MON.indexOf(m[2].toLowerCase()); let d=new Date(now.getFullYear(),mo,+m[1]);
    if(d>now) d=new Date(now.getFullYear()-1,mo,+m[1]);
    if(d.getMonth()===mo) return [iso(d),m[0]];
  }
  if(m=/\b(?:on\s+|last\s+)?(sun|mon|tues?|wed(?:nes)?|thu(?:rs)?|fri|sat(?:ur)?)day\b/i.exec(t)){
    const back=(day(TODAY).getDay()-DOW.indexOf(m[1].slice(0,3).toLowerCase())+7)%7||7; return [plus(TODAY,-back),m[0]];
  }
  return null;
}
function readEntries(text){
  const parts=text.split(/\n|;|,\s+|\s+and\s+|\s+&\s+/i).filter(x=>x.trim()), out=[];
  for(const p of parts){
    const dt=findDate(p); let t=dt?p.replace(dt[1],' '):p, time='';
    const tm=/\b(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b/i.exec(t);
    if(tm){ time=pad(+tm[1]%12+(/pm/i.test(tm[3])?12:0))+':'+(tm[2]||'00'); t=t.replace(tm[0],' '); }
    const a=/(?:₹|\brs\.?\s*|\binr\s*)?(\d[\d,]*(?:\.\d{1,2})?)\s*(k|lakhs?)?(?![\w])/i.exec(t); if(!a) continue;
    const amt=+a[1].replace(/,/g,'')*(!a[2]?1:/^k/i.test(a[2])?1000:1e5); if(!(amt>0)) continue;
    const cat=(KEYS.find(k=>k[1].test(p))||[/\bto\s+[a-z]/i.test(p)?'people':'other'])[0];
    const dir=/\b(salary|received|refund|got|credited)\b/i.test(p)?'in':'out';
    let rest=t.replace(a[0],' ').replace(/\b(spent|paid|pay|bought|received|got|rupees)\b/ig,' ').replace(/\s+/g,' ').trim();
    const at=/\b(?:at|to|from)\s+(.+)$/i.exec(rest); if(at) rest=at[1];
    rest=rest.replace(/^(for|on|at|a|the)\s+/i,'').replace(/\s+(for|on|at)$/i,'').trim();
    out.push({amt,cat,dir,date:dt&&dt[0],time,title:(rest||CATS[cat][0]).replace(/(^|\s)\S/g,c=>c.toUpperCase()).slice(0,60)});
  }
  const only=out.filter(x=>x.date); for(const x of out) x.date=x.date||(only.length===1?only[0].date:TODAY);
  return out;
}
