{
const $=s=>document.querySelector(s), esc=s=>String(s).replace(/[&<>"']/g,c=>'&#'+c.charCodeAt(0)+';');
const ic=n=>`<span class="i" aria-hidden="true">${n}</span>`;
const inr=n=>'₹'+n.toLocaleString('en-IN',{maximumFractionDigits:n%1?2:0,minimumFractionDigits:n%1?2:0});
const whole=n=>inr(Math.round(n));
const fmt=(s,o)=>day(s).toLocaleDateString('en-IN',o);
const when=s=>s===TODAY?'Today':s===plus(TODAY,-1)?'Yesterday':fmt(s,{weekday:'short',day:'numeric',month:'short'});
const clock=t=>{if(!t)return'';const[h,m]=t.split(':');return (h%12||12)+':'+m+(h<12?' am':' pm')};
const still=matchMedia('(prefers-reduced-motion: reduce)');
let S={v:'today',day:TODAY,mon:TODAY.slice(0,7),by:'cat',open:'',E:sampleLedger(),budget:32000,cats:{},sms:true,theme:'system',name:'Podhum',over:null,text:'',edits:{},pick:{},done:0};
let undo=null, last=null, timer, drafts=[], tSnack;

const paid=e=>e.whole||e.amt, paise=n=>Math.round(n*100)/100;
const label=c=>S.cats[c]||CATS[c]?.[0]||'Other', icon=c=>CATS[c]?.[1]||'category';
const allCats=()=>[...new Set([...Object.keys(CATS),...Object.keys(S.cats)])];
const posted=()=>S.E.filter(e=>e.status==='posted'), queue=()=>S.E.filter(e=>e.status==='review');
const sum=(L,d='out')=>L.reduce((a,e)=>a+(e.dir===d?e.amt:0),0);
const opts=c=>allCats().map(k=>`<option value="${esc(k)}"${k===c?' selected':''}>${esc(label(k))}</option>`).join('');
function money(){
  const m=TODAY.slice(0,7), d=day(TODAY), n=new Date(d.getFullYear(),d.getMonth()+1,0).getDate(), L=posted().filter(e=>e.date.startsWith(m)&&e.date<=TODAY);
  const spent=sum(L), today=sum(L.filter(e=>e.date===TODAY)), days=n-d.getDate()+1, month=S.budget-spent;
  return {month,days,today,left:(S.budget-spent+today)/days-today};
}
const row=e=>`<li><button class="row" data-a="${e.status==='review'?'go:check':'edit:'+e.id}">${ic(icon(e.cat))}<span><b>${esc(e.title)}</b><small>${e.status==='review'?'Not counted until you check it':esc(label(e.cat))+(e.whole?', part of '+inr(e.whole):e.time?', '+clock(e.time):'')}</small></span><em class="${e.status==='review'?'wait':e.dir}">${e.dir==='in'?'+':''}${inr(e.amt)}</em></button></li>`;
const big=(t,c='')=>`<p class="big ${t.length>7?'long':''} ${c}">${t}</p>`;

function today(){
  const m=money(), q=queue(), now=S.day===TODAY, start=plus(S.day,-((day(S.day).getDay()+6)%7));
  const L=S.E.filter(e=>e.date===S.day&&e.status!=='excluded').sort((a,b)=>(b.time||'').localeCompare(a.time||''));
  const week=[0,1,2,3,4,5,6].map(i=>{const d=plus(start,i);return `<button data-a="day:${d}" ${d===S.day?'aria-current="date"':''} ${d>TODAY?'disabled':''} aria-label="${fmt(d,{weekday:'long',day:'numeric',month:'long'})}"><span>${fmt(d,{weekday:'short'})}</span><b>${day(d).getDate()}</b></button>`}).join('');
  const mon=fmt(TODAY,{month:'long'}), spent=sum(posted().filter(e=>e.date===S.day));
  const head=now?(m.left>=0?big(whole(m.left))+'<p>left for today</p>':big(whole(-m.left),'over')+'<p>over for today</p>')
    +`<p class="sub">${m.month>=0?whole(m.month)+' left in '+mon:whole(-m.month)+' over in '+mon}, ${m.days===1?'last day':m.days+' days to go'}</p>`
    :big(whole(spent))+`<p>spent on ${fmt(S.day,{weekday:'long'})}</p><p class="sub"><button class="alt" style="text-align:start;margin:0" data-a="day:${TODAY}">Back to today</button></p>`;
  return `<div class="board"><div class="top"><button class="ib" data-a="day:${plus(start,-1)}" aria-label="Previous week">${ic('chevron_left')}</button><h1>${fmt(S.day,{day:'numeric',month:'long'})}</h1><button class="ib" data-a="day:${plus(start,7)>TODAY?TODAY:plus(start,7)}" ${plus(start,7)>TODAY?'disabled':''} aria-label="Next week">${ic('chevron_right')}</button><button class="ib" data-a="settings" aria-label="Settings">${ic('settings')}</button></div><div class="week">${week}</div></div>
  <div class="sheet" id="sheet">${head}${now&&q.length?`<button class="call" data-a="go:check"><span>${q.length} to check<small>${inr(sum(q))} not counted yet</small></span>${ic('chevron_right')}</button>`:''}
  <h2>${now?'Spent today':'That day'}</h2>${L.length?`<ul>${L.map(row).join('')}</ul>`:`<p class="none">${now?'Nothing yet. Type your first one below.':'Nothing recorded.'}</p>`}</div>`;
}

const WHY={shop:'What kind of shop was this?',person:'You sent money to a person. What was it for?',dup:'Is this the same payment?'};
function check(){
  const q=queue(), e=q[0];
  const top=`<div class="board"><div class="top"><h1>${e?q.length+' to check':'Check'}</h1></div></div>`;
  if(!e){const m=money();return top+`<div class="pad"><div class="slip"><h2>${S.done?'All checked':'Nothing to check'}</h2>${big(whole(Math.abs(m.left)),m.left<0?'over':'')}<p style="font-size:20px;font-weight:600;margin-top:4px">${m.left<0?'over':'left'} for today</p><p class="sub" style="margin-bottom:20px">New bank messages that need you will show up here.</p><button class="go" data-a="go:today">Back to today</button></div></div>`}
  const c=S.pick[e.id]||e.cat, msg=esc(e.sms).replace(/Rs\.?[\d,.]*\d/,'<mark>$&</mark>');
  const sms=`<div class="sms"><small>Message from ${esc(e.from)}</small>${msg}</div>`, x=e.why==='dup'&&posted().find(o=>paid(o)===e.amt&&o.date===e.date);
  return top+`<div class="pad"><div class="slip" id="slip"><h2>${x?WHY.dup:WHY[e.why]==WHY.dup?WHY.shop:WHY[e.why]}</h2>${big(inr(e.amt))}${x
  ?`<div class="two"><p><small>You typed</small><b>${esc(x.title)}</b><small>${when(x.date)}, ${clock(x.time)}</small></p><p><small>Bank message</small><b>${esc(e.title)}</b><small>${when(e.date)}, ${clock(e.time)}</small></p></div><button class="go" data-a="same:${e.id}">Same payment</button><button class="alt" data-a="count:${e.id}">Two payments, count both</button>${sms}`
  :`<p style="font-size:20px;font-weight:600;margin-top:4px">${esc(e.title)}</p><p class="sub">${when(e.date)}, ${clock(e.time)}</p>${sms}<div class="chips" role="group" aria-label="Category">${[...new Set([...(e.opts||[]),c])].map(k=>`<button class="chip" data-a="pick:${e.id}:${esc(k)}" aria-pressed="${k===c}">${esc(label(k))}</button>`).join('')}<select class="chip" id="more" data-pick="${e.id}" aria-label="Another category"><option value="">More</option>${opts('')}</select></div><button class="go" data-a="count:${e.id}">Count as ${esc(label(c))}</button><button class="alt" data-a="split:${e.id}">Split into two</button><button class="alt" style="margin:0" data-a="skip:${e.id}">Don’t count this</button>`}</div></div>`;
}

function month(){
  const [y,mo]=S.mon.split('-').map(Number), n=new Date(y,mo,0).getDate(), cur=S.mon===TODAY.slice(0,7);
  const L=posted().filter(e=>e.date.startsWith(S.mon)&&e.date<=TODAY), O=L.filter(e=>e.dir==='out'), per={}; for(const e of O) per[e.date]=(per[e.date]||0)+e.amt;
  const max=Math.max(1,...Object.values(per)), first=(new Date(y,mo-1,1).getDay()+6)%7;
  const cells=Array.from({length:n},(_,i)=>{const d=S.mon+'-'+pad(i+1),v=per[d]||0;return `<button data-a="day:${d}" class="${v?'l'+Math.min(3,Math.ceil(v/max*3)):''} ${d===TODAY?'now':''}" ${i?'':`style="grid-column:${first+1}"`} ${d>TODAY?'disabled':''} aria-label="${fmt(d,{day:'numeric',month:'long'})}, ${whole(v)} spent">${i+1}</button>`}).join('');
  const prevKey=iso(new Date(y,mo-2,1)).slice(0,7), nextKey=iso(new Date(y,mo,1)).slice(0,7), upto=cur?day(TODAY).getDate()-1:n;
  const P=sum(posted().filter(e=>e.date.startsWith(prevKey)&&+e.date.slice(8)<=upto)), C=sum(O.filter(e=>+e.date.slice(8)<=upto)), oldest=S.E.reduce((a,e)=>e.date<a?e.date:a,TODAY);
  const diff=upto&&prevKey+'-01'>=oldest?`${whole(Math.abs(C-P))} ${C<=P?'less':'more'} than ${cur?'by this point in':'in'} ${fmt(prevKey+'-01',{month:'long'})}`:'';
  const G={}; for(const e of O){const k=S.by==='cat'?e.cat:e.title;(G[k]=G[k]||[]).push(e)}
  const R=Object.entries(G).map(([k,v])=>[k,sum(v),v]).sort((a,b)=>b[1]-a[1]).slice(0,10), top=R[0]?.[1]||1;
  return `<div class="board"><div class="top"><button class="ib" data-a="mon:${prevKey}" ${S.mon<=oldest.slice(0,7)?'disabled':''} aria-label="Previous month">${ic('chevron_left')}</button><h1>${fmt(S.mon+'-01',{month:'long',year:'numeric'})}</h1><button class="ib" data-a="mon:${nextKey}" ${cur?'disabled':''} aria-label="Next month">${ic('chevron_right')}</button></div>${big(whole(sum(O)))}<p>spent${sum(L,'in')?`, ${whole(sum(L,'in'))} received`:''}</p></div>
  <div class="sheet"><div class="cal">${'Mon Tue Wed Thu Fri Sat Sun'.split(' ').map(d=>`<span>${d}</span>`).join('')}${cells}</div><p class="sub" style="margin-top:12px">${diff?`<b style="color:var(--ink);font-weight:600">${diff}.</b> `:''}Stronger colour means more spent.</p>
  <div class="seg" role="group" aria-label="Group by"><button data-a="by:cat" aria-pressed="${S.by==='cat'}">Categories</button><button data-a="by:who" aria-pressed="${S.by==='who'}">Payees</button></div>
  ${R.map(([k,v,E],i)=>`<button class="br" data-a="open:${i}" aria-expanded="${S.open===String(i)}"><span>${esc(S.by==='cat'?label(k):k)}</span><em>${whole(v)}</em><i style="--w:${v/top*100}%"></i></button>${S.open===String(i)?`<ul class="in-br">${E.slice().sort((a,b)=>b.date.localeCompare(a.date)).map(e=>row(e).replace(/<small>.*?<\/small>/,`<small>${when(e.date)}</small>`)).join('')}</ul>`:''}`).join('')||'<p class="none">Nothing spent this month.</p>'}</div>`;
}

/* layers */
const bar=(t,x='')=>`<div class="top"><button class="ib" data-a="close" aria-label="Close">${ic(x||'close')}</button><h1 id="ot">${t}</h1></div>`;
const EX=['250 coffee at Blue Tokai','90 auto and 140 lunch yesterday','salary 85k','how much on coffee this month?'];
function add(){return `<div class="full" role="dialog" aria-modal="true" aria-labelledby="ot">${bar('Add or ask')}<label><span hidden>Describe it</span><textarea class="say" id="say" rows="2" enterkeyhint="done" aria-label="What did you spend?" placeholder="What did you spend?">${esc(S.text)}</textarea></label><div id="out" aria-live="polite"></div></div>`}
function ask(t){
  const now=day(TODAY); let a=TODAY.slice(0,7)+'-01', b=TODAY, p='this month';
  if(/today/i.test(t)){a=TODAY;p='today'} else if(/yesterday/i.test(t)){a=b=plus(TODAY,-1);p='yesterday'} else if(/week/i.test(t)){a=plus(TODAY,-((now.getDay()+6)%7));p='this week'} else if(/last month/i.test(t)){a=iso(new Date(now.getFullYear(),now.getMonth()-1,1));b=iso(new Date(now.getFullYear(),now.getMonth(),0));p='last month'}
  if(/\bleft\b|can i spend/i.test(t)){const m=money();return [whole(m.month),'left this month',[]]}
  let L=posted().filter(e=>e.dir==='out'&&e.date>=a&&e.date<=b), what='';
  const who=[...new Set(L.map(e=>e.title))].find(x=>t.toLowerCase().includes(x.toLowerCase())), c=allCats().find(k=>t.toLowerCase().includes(label(k).toLowerCase().split(' ')[0]))||(KEYS.find(k=>k[1].test(t))||[])[0];
  if(who){L=L.filter(e=>e.title===who);what=' at '+who} else if(c){L=L.filter(e=>e.cat===c);what=' on '+label(c).toLowerCase()}
  L.sort((x,y)=>/biggest|most/i.test(t)?y.amt-x.amt:y.date.localeCompare(x.date));
  if(/biggest|most/i.test(t)&&L[0]) return [inr(L[0].amt),`biggest payment ${p}${what}`,L.slice(0,3)];
  return [whole(sum(L)),`spent${what} ${p}, ${L.length} ${L.length===1?'payment':'payments'}`,L.slice(0,5)];
}
const isAsk=t=>/\?\s*$|^\s*(how|what|where|show|which|biggest)\b/i.test(t);
function read(){
  const t=S.text; drafts=isAsk(t)?[]:readEntries(t).map((d,i)=>({...d,...S.edits[i]}));
  for(const d of drafts) d.dup=posted().find(e=>paid(e)===d.amt&&e.date===d.date&&e.dir===d.dir);
}
function out(){
  const o=$('#out'); if(!o) return; const t=S.text.trim(), f=document.activeElement?.id;
  if(!t) o.innerHTML=`<p class="hint">Try one of these</p>${EX.map((x,i)=>`<button class="ex" data-a="ex:${i}">${esc(x)}</button>`).join('')}<button class="alt" data-a="hand">Fill in by hand</button>`;
  else if(isAsk(t)){const[n,l,L]=ask(t);o.innerHTML=`<div class="draft">${big(n)}<p>${esc(l)}</p></div><ul>${L.map(e=>row(e).replace(/<small>.*?<\/small>/,`<small>${when(e.date)}</small>`)).join('')}</ul>`}
  else if(!drafts.length) o.innerHTML=`<p class="hint">Add an amount, like “250 coffee”.</p><button class="alt" data-a="hand">Fill in by hand</button>`;
  else {
    const n=drafts.filter(d=>!d.dup||d.both).length;
    o.innerHTML=drafts.map((d,i)=>`<div class="draft"><div class="line"><label class="amt">₹<input id="a${i}" data-d="${i}:amt" inputmode="decimal" value="${d.amt}" aria-label="Amount"></label><input class="name" id="t${i}" data-d="${i}:title" value="${esc(d.title)}" aria-label="Paid to"></div><div class="chips"><select class="chip" id="c${i}" data-d="${i}:cat" aria-label="Category">${opts(d.cat)}</select><input class="chip" type="date" id="d${i}" data-d="${i}:date" value="${d.date}" aria-label="Date"><button class="chip" id="r${i}" data-a="dir:${i}">${d.dir==='out'?'Money out':'Money in'}</button></div>${d.dup?`<div class="note">${d.both?'Saving this as a separate payment.':`Already recorded: ${esc(d.dup.title)}, ${inr(paid(d.dup))}, ${when(d.dup.date).toLowerCase()}.`}<button data-a="both:${i}">${d.both?'It’s the same one':'This is a separate payment'}</button></div>`:''}</div>`).join('')+`<button class="go" data-a="save" ${n?'':'disabled'}>${!n?'Nothing new to save':n>1?`Save ${n} entries`:'Save '+inr(drafts.find(d=>!d.dup||d.both).amt)}</button>`;
  }
  if(f&&f!=='say') document.getElementById(f)?.focus();
}
const F=(l,x)=>`<label class="f"><span>${l}</span>${x}</label>`;
function edit(id){
  const e=id==='new'?{id:'new',amt:'',title:'',cat:'other',date:S.day,time:'',dir:'out',pay:'',note:''}:S.E.find(x=>x.id==id);
  return `<div class="low" role="dialog" aria-modal="true" aria-labelledby="ot">${bar(id==='new'?'New entry':'Edit entry')}<form id="ef" data-id="${e.id}" novalidate>${F('Amount',`<input id="e-amt" name="amt" inputmode="decimal" value="${e.amt}" ${e.whole?'disabled':''}>`)}${e.whole?`<div class="note" style="margin:0 0 14px">Part of one ${inr(e.whole)} payment.<div class="fs"><button type="button" data-a="split:${e.id}">Change split</button><button type="button" data-a="join:${e.id}">Join back into one</button></div></div>`:''}<p id="err" role="alert" style="color:var(--red)"></p>${F('Paid to',`<input id="e-title" name="title" value="${esc(e.title)}">`)}<div class="fs">${F('Category',`<select id="e-cat" name="cat">${opts(e.cat)}</select>`)}${F('Direction',`<select id="e-dir" name="dir"><option value="out">Money out</option><option value="in"${e.dir==='in'?' selected':''}>Money in</option></select>`)}${F('Date',`<input id="e-date" name="date" type="date" value="${e.date}">`)}${F('Time',`<input id="e-time" name="time" type="time" value="${e.time}">`)}</div><details><summary>Payment method and note</summary>${F('Payment method',`<input id="e-pay" name="pay" value="${esc(e.pay)}">`)}${F('Note',`<input id="e-note" name="note" value="${esc(e.note)}">`)}</details>${e.text?`<div class="sms"><small>You typed</small>${esc(e.text)}</div>`:''}<button class="go">${id==='new'?'Save entry':'Save changes'}</button>${id==='new'||e.whole?'':`<button type="button" class="alt" data-a="split:${e.id}">Split into two</button>`}${id==='new'?'':`<div class="fs"><button type="button" class="alt" data-a="skip:${e.id}">Don’t count</button>${e.whole?'':`<button type="button" class="alt bad" data-a="del:${e.id}">Delete</button>`}</div>`}</form></div>`;
}
const parts=e=>e.whole?S.E.filter(x=>x.group===e.group).sort((a,b)=>a.id-b.id):[e];
function split(id){
  const e=S.E.find(x=>x.id==id),[a,b]=parts(e),w=paid(e);
  const P=(n,x,amt)=>`<fieldset class="part"><legend>${n===1?'First part':'Second part'}</legend><div class="line"><label class="amt">₹<input id="p${n}" name="p${n}" inputmode="decimal" value="${amt}" placeholder="0" aria-label="Amount, ${n===1?'first':'second'} part"></label><input class="name" id="n${n}" name="n${n}" value="${esc(x?x.title:a.title)}" aria-label="Description, ${n===1?'first':'second'} part"></div><select class="chip" id="k${n}" name="k${n}" aria-label="Category, ${n===1?'first':'second'} part">${x?'':'<option value="">Choose category</option>'}${opts(x?(n===1&&S.pick[x.id])||x.cat:'')}</select></fieldset>`;
  return `<div class="low" role="dialog" aria-modal="true" aria-labelledby="ot">${bar('Split '+inr(w))}<form id="sf" data-id="${a.id}" data-w="${w}" novalidate><p class="sub">Change one amount and the other follows.</p>${P(1,a,a.amt)}${P(2,b,b?b.amt:'')}<button type="button" class="alt" data-a="half">Half each</button><p id="err" role="alert" style="color:var(--red)"></p><button class="go">Save both parts</button></form></div>`;
}
const set=(a,i,t,s='')=>`<li><button class="row" data-a="${a}">${ic(i)}<span><b>${t}</b>${s?`<small>${s}</small>`:''}</span></button></li>`;
function settings(){const ex=S.E.filter(e=>e.status==='excluded').length;
  return `<div class="full" role="dialog" aria-modal="true" aria-labelledby="ot">${bar('Settings','arrow_back')}<ul>${set('layer:budget','payments','Monthly budget',inr(S.budget))}${set('layer:cats','category','Categories',allCats().length+' categories')}<li><button class="row" role="switch" aria-checked="${S.sms}" data-a="sms">${ic('inbox')}<span><b>Read bank messages</b><small>One-time passcodes are never kept</small></span><span class="sw" style="flex:none"></span></button></li>${set('layer:gone','visibility_off','Not counted',ex?ex+(ex===1?' entry':' entries'):'None')}${set('export','download','Export as CSV')}</ul><h2>Appearance</h2><div class="seg" style="margin-top:8px" role="group" aria-label="Appearance">${['system','light','dark'].map(t=>`<button data-a="theme:${t}" aria-pressed="${S.theme===t}">${t[0].toUpperCase()+t.slice(1)}</button>`).join('')}</div><p class="hint">${esc(S.name)} keeps everything on this phone. It has no internet access.</p><button class="alt" data-a="layer:guide">About this prototype</button></div>`}
const budget=()=>`<div class="low" role="dialog" aria-modal="true" aria-labelledby="ot">${bar('Monthly budget')}<form id="bf" novalidate>${F('Amount for each month',`<input id="b" name="b" inputmode="numeric" value="${S.budget}">`)}<p id="err" role="alert" style="color:var(--red)"></p><button class="go">Save budget</button></form></div>`;
const cats=()=>`<div class="full" role="dialog" aria-modal="true" aria-labelledby="ot">${bar('Categories','arrow_back')}<form id="cf" novalidate>${F('New category','<input id="cn" name="cn" maxlength="40" placeholder="Board games">')}<button class="go" style="margin:0 0 16px">Add category</button></form><ul>${allCats().map(k=>`<li><div class="row">${ic(icon(k))}<span><b>${esc(label(k))}</b></span></div></li>`).join('')}</ul></div>`;
const gone=()=>{const L=S.E.filter(e=>e.status==='excluded');return `<div class="full" role="dialog" aria-modal="true" aria-labelledby="ot">${bar('Not counted','arrow_back')}${L.length?`<ul>${L.map(e=>`<li><button class="row" data-a="back:${e.id}">${ic(icon(e.cat))}<span><b>${esc(e.title)}</b><small>${when(e.date)}. Tap to count it again</small></span><em class="wait">${inr(e.amt)}</em></button></li>`).join('')}</ul>`:'<p class="none">Entries you choose not to count are kept here.</p>'}</div>`};
const NAMES=[['Podhum','enough'],['Kanakku','accounts'],['Naal','day']];
const FLOWS=[['type','Type a sentence','One line in, one tap to save. Two payments in a sentence become two entries.'],['ask','Ask a question','The same box answers “how much on coffee this month?”'],['go:check','Check bank messages','One at a time. Confirm, change the category, or leave it out.'],['dupe','Catch a repeat','Typing something already recorded warns you before saving.'],['fix','Fix an entry','Tap any payment. Leaving out and deleting can be undone.'],['cut','Split a payment','One shop, two categories. The two parts always add up to the total.'],['go:month','Look back at a month','The calendar is the chart. Tap a day to open it.']];
const guide=()=>`<div class="g"><h1>What’s left for today, first.</h1><p>A redesign of Chit. Every screen works; the ledger is sample data, and a small script stands in for Gemini Nano.</p><h2>Seven things to try</h2><ul>${FLOWS.map(f=>`<li><button data-a="${f[0]}"><b>${f[1]}</b><small>${f[2]}</small>${ic('chevron_right')}</button></li>`).join('')}</ul><h2>Name</h2><div class="chips" role="group" aria-label="Name">${NAMES.map(n=>`<button class="chip" data-a="name:${n[0]}" aria-pressed="${S.name===n[0]}">${n[0]}, “${n[1]}”</button>`).join('')}</div><button class="alt" style="text-align:start" data-a="reset">Reset sample data</button></div>`;

const LAY={add,settings,budget,cats,gone,guide:()=>`<div class="full" role="dialog" aria-modal="true" aria-labelledby="ot">${bar('Prototype','arrow_back')}${guide()}</div>`};
function draw(keep){
  const v=$('#view'), y=v.scrollTop, f=document.activeElement?.id;
  $('#phone').style.colorScheme=S.theme==='system'?'':S.theme;
  v.innerHTML={today,check,month}[S.v](); v.scrollTop=keep?y:0;
  $('#bar').innerHTML=S.v==='check'?'':`<button data-a="type">${ic('edit')}${S.v==='month'?'Ask about your spending':'What did you spend?'}</button>`;
  const n=queue().length;
  $('#nav').innerHTML=[['today','today','Today'],['check','inbox','Check'],['month','calendar_month','Month']].map(([k,i,t])=>`<button data-a="go:${k}" ${S.v===k?'aria-current="page"':''}><span class="p">${ic(i)}${k==='check'&&n?`<span class="n">${n}</span>`:''}</span>${t}</button>`).join('');
  $('#guide').innerHTML=guide();
  if(f&&!S.over) document.getElementById(f)?.focus();
}
function layer(k){
  const o=$('#over'), was=S.over; if(k)$('#snack').innerHTML=''; if(k&&!was) last=document.activeElement; S.over=k;
  for(const s of ['#view','#bar','#nav']) $(s).inert=!!k;
  o.className=k&&/^(budget|edit|split)/.test(k)?'dim':'';
  o.innerHTML=!k?'':k.startsWith('edit:')?edit(k.slice(5)):k.startsWith('split:')?split(k.slice(6)):LAY[k]();
  if(k==='add'){read();out();const s=$('#say');s.focus();s.setSelectionRange(s.value.length,s.value.length)} else if(k){const d=o.firstElementChild;d.tabIndex=-1;d.focus()} else last?.isConnected&&last.focus();
}
function snack(t,u){clearTimeout(tSnack);$('#snack').innerHTML=`<span>${esc(t)}</span>${u?'<button data-a="undo">Undo</button>':''}`;tSnack=setTimeout(()=>$('#snack').innerHTML='',6000)}
const mark=()=>undo=JSON.stringify([S.E,S.done]);
function tear(){const s=$('#slip');if(!s||still.matches)return;const c=s.cloneNode(true),r=s.getBoundingClientRect(),p=$('#phone').getBoundingClientRect();c.removeAttribute('id');c.inert=true;c.ariaHidden='true';Object.assign(c.style,{position:'absolute',zIndex:4,left:r.left-p.left+'px',top:r.top-p.top+'px',width:r.width+'px'});$('#phone').append(c);c.animate([{transform:'none'},{transform:'translateY(18px) rotate(1.5deg)',offset:.25},{transform:'translate(-30px,-115%) rotate(-9deg)'}],{duration:420,easing:'cubic-bezier(.3,0,.2,1)'}).onfinish=()=>c.remove()}
function settle(id,fn,msg){const e=S.E.find(x=>x.id==id),q=e.status==='review';mark();if(q&&S.v==='check'&&!S.over){tear();S.done++}fn(e);layer(null);draw(!q);snack(msg(e),true)}
function type(t){S.text=t;S.edits={};layer('add')}

const A={
  go:v=>{layer(null);S.v=v;if(v==='check')S.done=0;draw()}, day:d=>{S.day=d;S.v='today';draw()}, mon:m=>{S.mon=m;S.open='';draw()}, by:b=>{S.by=b;S.open='';draw(1)}, open:i=>{S.open=S.open===i?'':i;draw(1)},
  settings:()=>layer('settings'), layer:k=>layer(k), close:()=>{const k=S.over;layer(['budget','cats','gone','guide'].includes(k)?'settings':null)},
  type:()=>type(''), ask:()=>type('how much on coffee this month?'), dupe:()=>type('250 coffee at Blue Tokai'), ex:i=>type(EX[i]), hand:()=>layer('edit:new'),
  fix:()=>{layer(null);S.v='today';S.day=TODAY;draw();const e=posted().filter(x=>x.date===TODAY)[0]||posted().at(-1);layer('edit:'+e.id)}, edit:id=>layer('edit:'+id),
  dir:i=>{const d=drafts[i];(S.edits[i]=S.edits[i]||{}).dir=d.dir==='out'?'in':'out';read();out()}, both:i=>{(S.edits[i]=S.edits[i]||{}).both=!drafts[i].both;read();out()},
  save:()=>{const L=drafts.filter(d=>!d.dup||d.both);if(!L.length)return;mark();let id=Math.max(0,...S.E.map(e=>e.id));const now=new Date();for(const{dup,both,...d}of L)S.E.push({...d,id:++id,time:d.time||(d.date===TODAY?pad(now.getHours())+':'+pad(now.getMinutes()):''),status:'posted',src:'typed',text:S.text,note:'',pay:''});S.text='';S.edits={};S.day=L[0].date>TODAY?TODAY:L[0].date;S.v='today';layer(null);draw();snack(L.length>1?L.length+' entries saved':`${inr(L[0].amt)} saved`,true)},
  split:id=>{layer('split:'+id);$(S.E.find(e=>e.id==id).whole?'#p1':'#p2').focus()}, half:()=>{const w=+$('#sf').dataset.w,h=Math.floor(w*50)/100;$('#p2').value=h;$('#p1').value=paise(w-h);$('#err').textContent=''},
  join:id=>{const[a,b]=parts(S.E.find(e=>e.id==id));mark();Object.assign(a,{amt:a.whole,title:a.was.title,cat:a.was.cat,status:'posted'});delete a.whole;delete a.group;delete a.was;S.E=S.E.filter(e=>e!==b);layer(null);draw(1);snack(`Back to one ${inr(a.amt)} payment`,true)},
  cut:()=>{layer(null);const e=queue().find(x=>x.why==='shop')||posted().find(x=>!x.whole&&x.date===TODAY)||posted().at(-1);S.v=e.status==='review'?'check':'today';S.day=e.date;draw();A.split(e.id)},
  pick:(id,c)=>{S.pick[id]=c;draw(1)},
  count:id=>settle(id,e=>{e.cat=S.pick[id]||e.cat;e.status='posted'},e=>`${inr(e.amt)} counted as ${label(e.cat)}`), same:id=>settle(id,e=>{e.status='excluded'},()=>'Kept the one you typed'),
  skip:id=>settle(id,e=>{e.status='excluded'},()=>'Left out of your budget'), del:id=>settle(id,e=>{S.E=S.E.filter(x=>x!==e)},()=>'Entry deleted'), back:id=>{mark();S.E.find(e=>e.id==id).status='posted';layer('gone');draw();snack('Counted again',true)},
  undo:()=>{[S.E,S.done]=JSON.parse(undo);$('#snack').innerHTML='';if(S.over)layer(S.over);draw(1)}, sms:()=>{S.sms=!S.sms;layer('settings')}, theme:t=>{S.theme=t;draw(1);layer('settings')}, export:()=>snack('Export isn’t part of the prototype'),
  name:n=>{S.name=n;draw(1);if(S.over==='guide'||S.over==='settings')layer(S.over)}, reset:()=>{S.E=sampleLedger();S.pick={};S.cats={};S.budget=32000;S.day=TODAY;S.v='today';layer(null);draw();snack('Sample data reset')}
};
function num(s){const n=+String(s).replace(/[,\s₹]/g,'');return n>0&&/^\d+(\.\d{1,2})?$/.test(String(n))?n:0}

document.addEventListener('click',e=>{const b=e.target.closest('[data-a]');if(b&&!b.disabled){const[k,...r]=b.dataset.a.split(':');A[k](...r)}else if(e.target.id==='over')A.close()});
document.addEventListener('input',e=>{const t=e.target;if(t.id==='say'){S.text=t.value;S.edits={};clearTimeout(timer);if(!t.value.trim()){read();out()}else{if(!$('#out .draft'))$('#out').innerHTML='<p class="hint">Reading…</p>';timer=setTimeout(()=>{read();out()},450)}}});
document.addEventListener('input',e=>{const t=e.target;if(t.id!=='p1'&&t.id!=='p2')return;const w=+$('#sf').dataset.w,v=num(t.value),o=$(t.id==='p1'?'#p2':'#p1');o.value=v&&v<w?paise(w-v):'';$('#err').textContent=v>=w?`Each part must be less than ${inr(w)}.`:''});
document.addEventListener('change',e=>{const t=e.target;if(t.dataset.d){const[i,k]=t.dataset.d.split(':');const v=k==='amt'?num(t.value):t.value.trim();if(v)(S.edits[i]=S.edits[i]||{})[k]=v;setTimeout(()=>{read();out()})}else if(t.dataset.pick&&t.value)A.pick(t.dataset.pick,t.value)});
document.addEventListener('keydown',e=>{if(e.key==='Escape'&&S.over)A.close();if(e.key==='Enter'&&e.target.id==='say'&&!e.shiftKey){e.preventDefault();clearTimeout(timer);read();out();if(drafts.length)A.save()}
  if(e.key==='Tab'&&S.over){const L=[...$('#over').querySelectorAll('button:not(:disabled),input,select,textarea,summary')];if(!e.shiftKey&&document.activeElement===L.at(-1)){e.preventDefault();L[0].focus()}else if(e.shiftKey&&document.activeElement===L[0]){e.preventDefault();L.at(-1).focus()}}});
document.addEventListener('submit',e=>{e.preventDefault();const f=e.target,d=Object.fromEntries(new FormData(f)),bad=t=>f.querySelector('#err').textContent=t;
  if(f.id==='ef'){const cur=S.E.find(x=>x.id==f.dataset.id),amt=cur?.whole?cur.amt:num(d.amt);if(!amt)return bad('Enter an amount above zero, with up to 2 decimals.');if(!d.date)return bad('Choose a date.');mark();d.title=d.title.trim()||label(d.cat);const id=f.dataset.id;if(id==='new')S.E.push({...d,amt,id:Math.max(0,...S.E.map(e=>e.id))+1,status:'posted',src:'typed'});else Object.assign(S.E.find(x=>x.id==id),d,{amt});S.text='';layer(null);draw(1);snack(id==='new'?`${inr(amt)} saved`:'Changes saved',true)}
  if(f.id==='sf'){const w=+f.dataset.w,x=num(d.p1),y=num(d.p2);if(!x||!y||paise(x+y)!==w)return bad(`Enter two amounts that add up to ${inr(w)}.`);if(!d.k2)return bad('Choose a category for the second part.');
    const a=S.E.find(e=>e.id==f.dataset.id),q=a.status==='review';let b=parts(a)[1];mark();if(q&&S.v==='check'){tear();S.done++}
    if(!b){b={...a,id:Math.max(0,...S.E.map(e=>e.id))+1};S.E.push(b);Object.assign(a,{was:{title:a.title,cat:a.cat}});a.whole=b.whole=w;a.group=b.group='s'+a.id;b.status='posted';if(q||a.status==='excluded')a.status='posted'}
    Object.assign(a,{amt:x,title:d.n1.trim()||label(d.k1),cat:d.k1});Object.assign(b,{amt:y,title:d.n2.trim()||label(d.k2),cat:d.k2});layer(null);draw(!q);snack(`Split into ${inr(x)} and ${inr(y)}`,true)}
  if(f.id==='bf'){const n=num(d.b);if(!n)return bad('Enter an amount above zero.');S.budget=n;draw(1);layer('settings')}
  if(f.id==='cf'){const n=d.cn.trim();if(!n)return;if(allCats().some(k=>label(k).toLowerCase()===n.toLowerCase()))return snack('You already have that category');S.cats['custom-'+n.toLowerCase().replace(/[^\p{L}\p{N}]+/gu,'-')]=n;layer('cats');draw(1);snack(n+' added')}});
let sx,sy;const V=$('#view');V.addEventListener('touchstart',e=>{sx=e.touches[0].clientX;sy=e.touches[0].clientY},{passive:true});V.addEventListener('touchend',e=>{if(S.v!=='today')return;const dx=e.changedTouches[0].clientX-sx,dy=e.changedTouches[0].clientY-sy;if(Math.abs(dx)>70&&Math.abs(dx)>2*Math.abs(dy)){const d=plus(S.day,dx>0?-1:1);if(d<=TODAY)A.day(d)}},{passive:true});
const hot=window.claude?.hot; hot?.snapshot?.(()=>S);
const start=d=>{if(d&&d.E)S={...S,...d};const o=S.over;S.over=null;draw();if(o)layer(o)};
hot?.ready?hot.ready(start):start(hot?.data);
}
