from pathlib import Path
import re
p=Path('/private/tmp/chit-build/app/src/main/assets/index.html');s=p.read_text()
s=re.sub(r'<link[^>]+https://fonts[^>]+>','',s)
s=s.replace('const NOW = new Date(2026, 10, 10, 9, 20);','const NOW = new Date();').replace('const MONTH0 = new Date(2026, 10, 1);','const MONTH0 = new Date(NOW.getFullYear(), NOW.getMonth(), 1);').replace('const DAYS_LEFT = 20;','const DAYS_LEFT = new Date(NOW.getFullYear(), NOW.getMonth()+1, 0).getDate()-NOW.getDate()+1;')
s=s.replace("L: seed(), R: seedReview(), budget: 46000, smsOn: true", "L: [], R: [], budget: 46000, smsOn: false")
s=s.replace("if (reduce) setText('250 coffee at blue tokai'); else runIntro('250 coffee at blue tokai');", "setText('');")
s=s.replace("const before = leftNow(), fresh = [], said = input.value.trim();", "const before = leftNow(), fresh = [], said = input.value.trim();")
# Keep the original UI. The native semantic result replaces the rule preview before saving.
s=s.replace("const m = parse(text, S.L);", "const m = parse(text, S.L);")
s=s.replace("S.L.find(x => x.src === 'sms' && x.type === e.type && x.amt === e.amt && sameDay(x.d, e.date))", "S.L.find(x => x.src === 'sms' && x.type === e.type && x.amt === e.amt && sameDay(x.d, e.date) && x.title.toLowerCase() === e.title.toLowerCase())")
s=s.replace("S.smsOn = b.dataset.v === 'allow';", "S.smsOn = false; Device.sms(b.dataset.v === 'allow');")
s=s.replace("S[k] = !S[k];", "if (k === 'smsOn') Device.sms(!S[k]); S[k] = !S[k];")
s=s.replace("a.href = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }));", "Device.export(csv); return; a.href = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }));")
s=s.replace("November so far", "This month so far").replace("November", "This month")
s=s.replace('</style>', '''
/* Android owns system bars and keyboard insets. */
@font-face{font-family:'Material Symbols Rounded';src:url('icons.woff2') format('woff2');font-weight:100 700}
@font-face{font-family:'Google Sans Flex';src:url('sans.woff2') format('woff2');font-weight:100 1000}
.stage{display:block;padding:0;min-height:0}.panel,.decor,.status,.cam,.gest{display:none!important}.phone{width:100%}.phone-body{padding:0;border-radius:0;background:none;box-shadow:none}.screen{height:100dvh;min-height:0;border-radius:0;--sb:0px;--gb:0px}
#ai-status{position:absolute;z-index:10;top:4px;left:50%;transform:translateX(-50%);border:0;border-radius:16px;padding:4px 12px;background:var(--surf);color:var(--on-surf-v);font:11px sans-serif;white-space:nowrap;max-width:95%;overflow:hidden;text-overflow:ellipsis;min-height:28px}
.scroll{padding-top:36px}.field{min-width:0}.composer{padding-bottom:12px}
</style>''')
s=s.replace('<span class="cam"></span>','<span class="cam"></span><button id="ai-status" type="button">Checking Gemini Nano…</button>')
bridge=r'''
// The bundled page is the only origin allowed to call the native bridge.
let seq=0, active=0, timer, aiText='', aiModel=null, running=false, smsRequest=null;
const aiButton=$('#ai-status');
const baseUpdate=update;
function saveState(){store.set('chit-ledger',JSON.stringify({L:S.L,R:S.R,budget:S.budget,uid,tick:S.tick}));}
try { const saved=JSON.parse(store.get('chit-ledger')||'null'); if(saved){S.L=saved.L.map(x=>({...x,d:new Date(x.d)}));S.R=saved.R||[];S.budget=saved.budget;uid=Math.max(saved.uid||0,...S.L.map(x=>x.id));S.tick=saved.tick||0;} }catch(e){snack('Saved ledger could not be loaded.');}
const baseDraw=drawToday;drawToday=function(...a){baseDraw(...a);saveState();};
const baseRedraw=redrawPage;redrawPage=function(...a){baseRedraw(...a);saveState();};
window.nativeNotice=snack;
let statusText='Checking Gemini Nano…';
window.nativeStatus=(message,sms)=>{statusText=message;if(!running)aiButton.textContent=message;S.smsOn=sms;};
aiButton.onclick=()=>{if(statusText.includes('download Gemini'))Device.download();else {aiText='';Device.check();if(input.value.trim())update();}};
window.nativeBack=()=>{if(S.sheet)closeSheet();else if(S.page!=='home')go('home');else {input.blur();snack('Your ledger is saved on this phone.');}};
function launchInference(){
 if(running)return;
 const text=input.value.trim();if(!text)return;
 if(aiText===text&&aiModel)return;
 running=true;active=++seq;aiButton.textContent='Reading on device…';sendBtn.disabled=true;
 Device.infer(active,text,iso(NOW));
}
update=function(){
 baseUpdate();clearTimeout(timer);
 const text=input.value.trim();
 if(!text){aiText='';aiModel=null;sendBtn.disabled=true;return;}
 if(text===aiText&&aiModel){S.model=aiModel;syncLive(liveBox,aiModel,{alts:S.alts});sendBtn.disabled=!(aiModel.kind==='ask'||aiModel.kind==='entry'&&aiModel.entries.every(e=>e.amt!=null));return;}
 sendBtn.disabled=true;timer=setTimeout(launchInference,850);
};
function answerQuery(q){
 const periods=['today','yesterday','week','month','all'];if(!periods.includes(q.period))throw Error('Unknown time period');
 let from=q.period==='all'?new Date(0):MONTH0,to=null;
 if(q.period==='today')from=day0(NOW);
 if(q.period==='yesterday'){from=addDays(-1);to=day0(NOW);}
 if(q.period==='week')from=addDays(-((NOW.getDay()+6)%7));
 const cats=Array.isArray(q.cats)?q.cats.filter(c=>CATS[c]):[];
 const merchant=String(q.merchant||'').toLowerCase();
 const hits=S.L.filter(x=>x.d>=from&&(!to||x.d<to)&&x.type===(q.type==='in'?'in':'out')&&(!cats.length||cats.includes(x.cat))&&(!merchant||x.title.toLowerCase().includes(merchant)));
 const sorted=[...hits].sort((a,b)=>b.amt-a.amt),total=sum(hits);
 if(q.metric==='left')return {head:'Left · this month',big:inr(leftNow()),note:`${inr(Math.max(0,Math.round(leftNow()/DAYS_LEFT)))} a day for ${DAYS_LEFT} days`,rows:[]};
 return {head:`${q.metric==='biggest'?'Biggest':q.type==='in'?'Received':'Spent'} · ${q.period}`,big:q.metric==='count'?String(hits.length):inr(q.metric==='biggest'?(sorted[0]?.amt||0):total),note:`${hits.length} ${hits.length===1?'entry':'entries'} · Calculated from your ledger`,rows:sorted.slice(0,4).map(x=>({label:x.title,val:x.amt,f:x.amt/(sorted[0]?.amt||1)}))};
}
function convert(o){
 if(o.kind==='ask')return {kind:'ask',ask:answerQuery(o.query)};
 if(o.kind!=='entry')return {kind:'hint'};
 if(!Array.isArray(o.entries)||!o.entries.length||o.entries.length>12)throw Error('No valid entries returned');
 return {kind:'entry',entries:o.entries.map(e=>{
  if(e.amt!==null&&(!Number.isFinite(e.amt)||e.amt<=0||e.amt>1e10))throw Error('Check the amount and try again');
  if(!['in','out'].includes(e.type))throw Error('Check whether money came in or went out');
  const date=new Date(e.date+'T00:00:00');if(!Number.isFinite(+date))throw Error('Check the date and try again');
  return {...e,amt:e.amt==null?null:Math.round(e.amt*100)/100,title:String(e.title||'New entry').slice(0,100),cat:CATS[e.cat]?e.cat:'other',date,typeSrc:'typed',catSrc:'guess',dateSrc:'typed',named:true,known:true,acct:e.acct?String(e.acct).slice(0,60):null};
 })};
}
window.nativeResult=(id,raw,ms)=>{
 if(id!==active)return;running=false;
 try{
  const m=convert(JSON.parse(raw));
  if(smsRequest){
   const sms=smsRequest;smsRequest=null;
   if(m.kind==='entry')for(const e of m.entries){if(e.amt==null)continue;
    const found=S.L.find(x=>x.smsId===sms.id);if(found)break;
    const match=S.L.find(x=>x.src==='typed'&&x.type===e.type&&x.amt===e.amt&&sameDay(x.d,e.date)&&x.title.toLowerCase()===e.title.toLowerCase());
    if(match){match.src='both';match.smsId=sms.id;match.smsHtml=esc(sms.text);}else S.L.push({id:++uid,type:e.type,amt:e.amt,title:e.title,cat:e.cat,d:e.date,src:'sms',acct:e.acct,named:true,smsHtml:esc(sms.text),smsId:sms.id});
   }
   saveState();Device.ackSms(sms.id);drawToday();snack('Bank message processed on device.');
  }else if(input.value.trim()===aiTextPending){aiText=aiTextPending;aiModel=m;update();}
  aiButton.textContent=`Gemini Nano · ${(ms/1000).toFixed(1)}s · On device`;
 }catch(e){aiText='';aiModel=null;snack(e.message);sendBtn.disabled=true;aiButton.textContent='Could not read that · Tap to retry';}
 if(input.value.trim()&&input.value.trim()!==aiText){clearTimeout(timer);timer=setTimeout(launchInference,850);}
 else setTimeout(window.drainNativeSms,100);
};
window.nativeFailure=(id,message)=>{if(id!==active)return;running=false;smsRequest=null;aiText='';aiModel=null;aiButton.textContent='Local AI failed · Tap to retry';sendBtn.disabled=true;snack(message);};
let aiTextPending='';
const originalLaunch=launchInference;launchInference=function(){if(!running)aiTextPending=input.value.trim();originalLaunch();};
const baseCommit=commit;commit=function(){if(running||input.value.trim()!==aiText||!aiModel)return;S.model=aiModel;baseCommit();saveState();};
window.drainNativeSms=()=>{if(running||input.value.trim())return;const list=JSON.parse(Device.pendingSms());if(!list.length)return;smsRequest=list[0];running=true;active=++seq;aiButton.textContent='Reading bank SMS on device…';Device.infer(active,smsRequest.text,iso(new Date(smsRequest.date)));};
// Replace demo SMS tools with a clearly marked local test, not an inbox import.
const baseReset=ACT.reset;ACT.reset=function(){baseReset();S.smsOn=false;Device.check();saveState();snack('Sample data loaded. These are demo entries.');};
const oldWipe=ACT.wipe;ACT.wipe=function(){oldWipe();saveState();};
window.addEventListener('pagehide',saveState);
setInterval(()=>{saveState();window.drainNativeSms();},5000);
drawToday();
'''
s=s.replace("$$('[data-slot=\"walls\"]').forEach",bridge+"\n$$('[data-slot=\"walls\"]').forEach")
p.write_text(s)
