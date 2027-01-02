'use strict';
const ACCENTS=[['#a78bfa','#6d28d9'],['#a3e635','#4d7c0f'],['#fb923c','#c2410c'],['#f472b6','#be185d'],['#60a5fa','#1d4ed8'],['#2dd4bf','#0f766e'],['#f87171','#b91c1c'],['#facc15','#854d0e']];
if(location.hash.length>1){sessionStorage.t=location.hash.slice(1);history.replaceState(null,'','/')}
let S=null,page='home',filter='all',seed='',banner=true,shown='',copiedUntil=0,touch={x:0,y:0},ripples=null;
const seen=new Set();
// the app logo, same coin as the Android icon
const LOGO='<svg class="logo" viewBox="20 20 68 68" role="img" aria-label="SlopArmax" fill="none"><circle cx="54" cy="54" r="34" fill="#FEF3C7"/><circle cx="54" cy="54" r="27" stroke="#B45309" stroke-width="3"/><path d="M38 72L54 34L70 72M45 60h18" stroke="#92400E" stroke-width="7" stroke-linecap="round" stroke-linejoin="round"/></svg>';
const calm=()=>matchMedia('(prefers-reduced-motion: reduce)').matches;
const SPRING='cubic-bezier(.3,1.35,.5,1)';
const ICON={home:'M3 11l9-8 9 8M5 10v10h5v-6h4v6h5V10',history:'M3 12a9 9 0 1 0 3-6.7M3 4v5h5M12 7v5l4 2',mine:'M13 2L5 14h6l-1 8 9-13h-6z',net:'M4 4h16v6H4zM4 14h16v6H4zM8 7h.01M8 17h.01',logs:'M3 4h18v16H3zM7 9l3 3-3 3M13 15h4',settings:'M4 7h10M18 7h2M4 17h2M10 17h10M14 4v6h4V4zM6 14v6h4v-6z',send:'M12 20V5M5 12l7-7 7 7',receive:'M12 4v15M5 12l7 7 7-7',convert:'M4 8h14l-4-4M20 16H6l4 4',copy:'M9 9h11v11H9zM5 15H4V4h11v1',play:'M8 5l11 7-11 7z',close:'M6 6l12 12M18 6L6 18',check:'M4 12l5 5L20 6',eye:'M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12zM9 12a3 3 0 1 0 6 0 3 3 0 1 0-6 0',eyeOff:'M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12zM4 4l16 16'};
const icon=n=>`<svg class="ic" viewBox="0 0 24 24" aria-hidden="true"><path d="${ICON[n]}"/></svg>`;
const iconBtn=(act,name,label)=>`<button class="icon" data-act="${act}" title="${esc(label)}" aria-label="${esc(label)}">${icon(name)}</button>`;
const $=s=>document.querySelector(s);
const esc=v=>String(v??'').replace(/[&<>"']/g,c=>'&#'+c.charCodeAt(0)+';');
const t=k=>{let l=S?.settings.lang;if(!LANGS.includes(l))l=navigator.language.slice(0,2);const i=LANGS.indexOf(l);return WORDS[k]?.[i<0?1:i]??k};
async function api(path,body){
  const r=await fetch('/api/'+path,{method:body?'POST':'GET',headers:{'X-Token':sessionStorage.t||''},body:body&&JSON.stringify(body)});
  const j=await r.json().catch(()=>({}));
  if(!r.ok)throw new Error(j.error||r.statusText||'error');
  return j;
}
function toast(m){const e=$('#toast');e.textContent=m;e.style.display='block';clearTimeout(e.h);e.h=setTimeout(()=>e.style.display='none',5000)}

const coins=a=>{const n=BigInt(Math.trunc(Number(a)||0));return `${n/100000000n}.${String(n%100000000n).padStart(8,'0')}`};
const own=v=>v==null?'—':coins(v); // RPC balances are in Armoids
const rate=h=>h>=1e6?(h/1e6).toFixed(2)+' MH/s':h>=1e3?(h/1e3).toFixed(1)+' kH/s':h.toFixed(0)+' H/s';
const kv=(k,v,h,roll,ic)=>`<div class="kv"><span>${ic?icon(ic):''}${esc(k)}</span><span${roll?` data-roll="${roll}"`:''}>${h?'••••':esc(v)}</span></div>`;
const card=(title,body,cls='')=>`<section class="card ${cls}">${title?`<h2>${esc(title)}</h2>`:''}${body}</section>`;
const btn=(act,label,cls='',arg='',off=false)=>`<button class="${cls}" data-act="${act}" data-arg="${esc(arg)}" ${off?'disabled':''}>${esc(label)}</button>`;
const input=(id,label,value='',type='text',off=false)=>`<label>${esc(label)}<input id="${id}" type="${type}" value="${esc(value)}" autocomplete="off" spellcheck="false" ${off?'disabled':''}></label>`;
const stamp=s=>new Date(s*1000).toLocaleString();

function rewards(max){
  const p=S.live.pool;if(!S.settings.pool||!p)return '';
  const list=[...(p.block_rewards||[])].sort((a,b)=>b.height-a.height).slice(0,max);
  if(!list.length)return card(t('rewards'),t('noRewards'));
  return card(t('rewards'),list.map(r=>{
    const state=r.orphaned?t('orphan'):r.mature?t('mature'):`${t('maturing')} ${r.confirmations}/${p.coinbase_maturity||10}`;
    return kv('#'+r.height,(r.orphaned?'':'+')+coins(r.reward)+' tARMX',false,'','mine')+`<div class="small ${r.orphaned?'err':'accent'}">${esc(state)}</div>`}).join(''));
}
function transactions(max){
  const me=S.settings.address;
  const rows=(S.live.txs||[]).map(r=>({r,x:r.tx||{},k:r.tx?.sender===me?'sent':!String(r.tx?.sender||'').startsWith('armx1')?'mined':'received'}))
    .filter(o=>filter==='all'||o.k===filter).sort((a,b)=>b.r.timestamp-a.r.timestamp).slice(0,max);
  return card(t('txs'),rows.length?rows.map(({r,x,k})=>kv(k==='mined'?'Mined':t(k),coins(x.amount)+' tARMX',false,'',k==='sent'?'send':k==='received'?'receive':'mine')+`<div class="small">${esc(stamp(r.timestamp))} • ${esc(r.status)}</div>`).join(''):t('noTxs'));
}
function spark(h){
  if(h.length<2)return '<svg class="spark"></svg>';
  const top=Math.max(...h,1);
  return `<svg class="spark" viewBox="0 0 100 50" preserveAspectRatio="none"><polyline fill="none" stroke="var(--a)" stroke-width="2" vector-effect="non-scaling-stroke" points="${h.map((v,i)=>`${i*100/(h.length-1)},${48-v/top*46}`).join(' ')}"/></svg>`;
}

// Each page has live(), redrawn every 2 s, and optionally form(), drawn once so typing is not lost.
const PAGES={
home:{live(){
  const {settings:s,live:l}=S,p=l.pool||{},a=l.account||{},h=s.hide;
  const bal=(l.synced&&a.spendable_balance!=null)?a.spendable_balance:(s.lastBalance||null);
  const hero=`<section class="card hero"><div class="between"><h2>${t('spendable')}</h2>${iconBtn('hide',h?'eyeOff':'eye',t('hide'))}</div>
    <div><div class="big" data-roll="spendable">${h?'••••••••':esc(own(bal))}</div>tARMX${l.synced?'':`<div class="small">${t(bal==null?'needNode':'lastSynced')}</div>`}</div><hr>
    <div class="between"><span class="mono small">${esc(s.address)}</span>${iconBtn('copy',Date.now()<copiedUntil?'check':'copy',t('copy'))}</div><hr>`+
    (s.pool?`<div class="small">${t('poolBalance')}</div><div class="mid" data-roll="unpaid">${h?'••••':esc(l.pool?coins(p.pending_balance):'—')}</div>`:'')+
    kv(t('immature'),s.pool?(l.pool?coins(p.immature_balance):'—'):own(a.immature_balance),h)+
    (s.pool?kv(t('paid'),l.pool?coins(p.total_paid):'—',h)+kv('Pool 10m',l.pool?rate(p.hashrate_10m||0):'—')+(l.poolError?`<div class="small">${t('poolFail')}</div>`:''):'')+'</section>';
  const actions=`<div class="actions">${['send','receive','convert','mine'].map(x=>`<button data-act="go" data-arg="${x}"><span>${icon(x)}</span>${esc(t(x))}</button>`).join('')}</div>`;
  return `<div class="grid"><div class="col">${hero}${actions}</div><div class="col">${rewards(5)}${transactions(3)}</div></div>`}},
history:{live(){
  const p=S.live.pool;
  const sum=S.settings.pool&&p?card(t('summary'),kv(t('unpaid'),coins(p.pending_balance)+' tARMX',false,'h-unpaid')+kv(t('paid'),coins(p.total_paid)+' tARMX',false,'h-paid')+kv(t('nextBlock'),coins(p.estimated_reward)+' tARMX',false,'h-next')+kv(t('roundShare'),(p.round_share_pct||0).toFixed(2)+'%',false,'h-round')+['10m','1h','24h'].map(w=>kv('Hashrate '+w,rate(p['hashrate_'+w]||0),false,'h-'+w)).join('')+kv(t('shares'),`${p.valid_shares||0} / ${p.invalid_shares||0}`,false,'h-shares')+kv(t('workers'),p.active_workers||0,false,'h-workers')+`<div class="small">${t('updated')} ${esc(new Date(S.live.poolAt*1000).toLocaleTimeString())}</div>`):'';
  const chips=`<div class="row" style="margin-bottom:16px">${['all','received','sent','mined','pool'].map(f=>btn('filter',f==='mined'?'Mined':f==='pool'?'Pool':t(f),filter===f?'on':'',f)).join('')}</div>`;
  return chips+`<div class="grid">${sum?`<div class="col">${sum}</div>`:''}<div class="col">${filter==='all'||filter==='pool'?rewards(50):''}${filter==='pool'?'':transactions(50)}</div></div>`}},
mine:{live(){
  const {settings:s,live:l}=S;
  const secs=Math.max(0,Math.floor(Date.now()/1000-l.started)),hms=[secs/3600,secs/60%60,secs%60].map(v=>String(Math.floor(v)).padStart(2,'0')).join(':');
  const orb=`<div class="orb ${l.running?'run':''}" data-act="toggle" role="button" tabindex="0"><b>${l.running?(l.hashrate?rate(l.hashrate).split(' ')[0]:'-'):icon('play')}</b>${l.running&&l.hashrate?`<span>${rate(l.hashrate).split(' ')[1]}</span>`:''}<span class="small">${t(l.running?'stop':'start')}</span></div>`+(l.running?`<div class="small" style="text-align:center">${t('running')} ${hms}</div>`:'');
  const stats=card('Mining',`<b class="accent">${t(l.status)}</b>${spark(l.history||[])}<div class="row" style="justify-content:space-between"><span>Thread <b>${l.threads}</b></span><span>${s.pool?'Share':t('blocks')} <b>${s.pool?l.shares:s.blocks}</b></span></div>`);
  return `<div class="grid"><div class="col">${orb}</div><div class="col">${stats}</div></div>`},
 form(){
  const s=S.settings,off=S.live.running,n=S.cpus;
  const presets=[['eco',Math.max(1,Math.round(n/4))],['balanced',Math.max(1,Math.round(n/2))],['high',Math.max(1,n-1)],['max',n]];
  const threads=card(t('threads'),`<div class="between"><b class="count"><span id="tn">${s.threads}</span> / ${n}</b><div class="row">${presets.map(([k,v])=>btn('threads',`${t(k)} (${v})`,s.threads===v?'on':'',v)).join('')}</div></div>
    <input id="threads" type="range" min="1" max="${n}" value="${s.threads}" aria-label="${esc(t('threads'))}">${s.threads>=n&&n>1?`<div class="small err">${t('hot')}</div>`:''}`);
  return threads+card(t('boost'),`<div class="row">${btn('set',t('boost'),s.boost?'on':'','boost='+!s.boost)}</div><div class="small">${t('boostNote')}</div>`)+card(t('poolSet'),`<div class="row">${btn('set','Pool',s.pool?'on':'','pool=true',off)}${btn('set','Solo',s.pool?'':'on','pool=false',off)}</div>`+
    (s.pool?input('poolUrl','Endpoint',s.poolUrl,'text',off)+input('worker','Worker ID',s.worker,'text',off)+input('poolPass','Pool pass',s.poolPass,'text',off):'<div class="row">'+btn('set',t('noDelay'),s.noDelay?'on':'','noDelay='+!s.noDelay,off)+'</div>')+
    (off?`<div class="small">${t('locked')}</div>`:''))}},
net:{live(){
  const s=S.live.stats||{},h=s.height||0,left=1050000-h%1050000,v=k=>s[k]??'—';
  return `<div class="grid">${card(t(S.live.synced?'synced':'notSynced'),kv('Network','ARMX-TESTNET-1')+kv(t('height'),'#'+h)+kv(t('difficulty'),v('difficulty_formatted'))+kv('Hashrate',v('network_hashrate_formatted'))+kv('Algo',v('pow_algo_name'))+kv('Mempool',v('mempool_size'))+kv('Target','120 s / block'),S.live.synced?'live':'')}
  <div class="col">${card('Supply',kv(t('circulating'),v('circulating_supply')+' tARMX')+kv('Max cap','126,000,000'))}${card('Halving',kv(t('reward'),v('block_reward')+' tARMX')+kv(t('toHalving'),left))}${card('P2P',kv(t('activePeers'),v('peers_active'))+kv('Known',v('peers_known')))}</div></div>
  <a class="accent" href="https://testnet.explorer.armax-coin.cloud/explorer" target="_blank" rel="noreferrer">Armaxcoin Explorer ↗</a>`}},
logs:{live(){return card(t('logs'),`<pre>${esc((S.live.logs||[]).join('\n'))}</pre>`)}},
send:{form(){return card(t('send'),input('to',t('recipient'))+input('amount',t('amount'))+input('pw',t('password'),'','password')+`<div class="row">${btn('send',t('send'),'main')}</div><div class="small">${t('sendNote')}</div>`)}},
receive:{form(){return card(t('receive'),`<div class="mono">${esc(S.settings.address)}</div><div class="row">${btn('copy',t('copy'),'main')}</div>`)}},
convert:{form(){return card(t('convert'),t('soon'))}},
settings:{form(){
  const s=S.settings;
  const pick=(key,opts)=>`<div class="row">${opts.map(([v,n])=>btn('set',n,String(s[key])===v?'on':'',key+'='+v)).join('')}</div>`;
  return `<div class="grid"><div class="col">
  ${card(t('profile'),input('name',t('name'),s.name)+`<div class="mono small">${esc(s.address)}</div>`)}
  ${card(t('language'),pick('lang',[['system',t('system')],['en','English'],['es','Español'],['ru','Русский'],['id','Indonesia']]))}
  ${card(t('theme'),pick('theme',[['system',t('system')],['dark',t('dark')],['light',t('light')],['amoled','AMOLED']])+`<label>${t('color')}</label><div class="row">${ACCENTS.map((c,i)=>`<button class="swatch" style="background:${c[0]}" data-act="set" data-arg="accent=${i}" aria-label="${i+1}">${s.accent===i?icon('check'):''}</button>`).join('')}</div>`)}
  </div><div class="col">
  ${card(t('security'),input('pw',t('password'),'','password')+`<div class="row">${btn('seed',t('showSeed'))}${btn('remove',t('remove'),'','',S.live.running)}</div>`+(seed?words(seed)+`<div class="row">${btn('closeSeed',t('hideSeed'))}</div>`:''))}
  ${card(t('credits'),person('armaxcoincore',t('original'))+person('korrb',t('maker')))}
  <div class="row">${btn('quit',t('quit'))}</div></div></div>`}},
};
const words=s=>`<ol class="seed mono">${s.split(' ').map(w=>`<li>${esc(w)}</li>`).join('')}</ol>`;
function person(login,role){
  let c={};try{c=JSON.parse(localStorage.getItem('credit_'+login))||{}}catch{}
  return `<div class="person">${c.photo?`<img src="${esc(c.photo)}" alt="">`:'<i></i>'}<div><b>${esc(c.name||login)}</b><div class="small">${esc(role)}</div></div></div>`;
}
async function refreshCredits(){
  let changed=false;
  for(const login of ['armaxcoincore','korrb']){try{
    const u=await (await fetch('https://api.github.com/users/'+login)).json();
    if(!u.avatar_url)continue;
    const next=JSON.stringify({name:u.name||login,photo:u.avatar_url});
    if(localStorage.getItem('credit_'+login)!==next){localStorage.setItem('credit_'+login,next);changed=true}
  }catch{}}
  if(changed&&page==='settings')render();
}

function paint(){
  const s=S.settings,c=ACCENTS[s.accent]||ACCENTS[2];
  const light=s.theme==='light'||(s.theme==='system'&&matchMedia('(prefers-color-scheme: light)').matches);
  document.body.className=light?'light':s.theme==='amoled'?'amoled':'';
  document.documentElement.style.setProperty('--a',c[light?1:0]);
  document.documentElement.style.setProperty('--a2',c[1]);
}
function welcome(mode){
  shown='welcome';
  const body=!mode?`<div class="row">${btn('welcome',t('create'),'main','create')}${btn('welcome',t('restore'),'','restore')}</div>`:
    (mode==='restore'?input('phrase',t('phrase')):'')+input('p1',t('newPass'),'','password')+input('p2',t('again'),'','password')+`<div class="row">${btn('wallet',t(mode),'main',mode)}${btn('welcome','←')}</div>`;
  $('#app').innerHTML=`<div class="welcome">${LOGO}${card('SlopArmax',`<div class="small">${t('banner')}</div>`+body)}</div>`;
}
// Digits roll only when a value differs from the last one seen; redraws and page visits do not replay it.
function roll(){
  for(const el of document.querySelectorAll('[data-roll]')){
    const key='roll_'+el.dataset.roll,now=el.textContent;
    let old=null;try{old=localStorage.getItem(key)}catch{}
    if(now==='—'){if(old)el.textContent=old;continue}
    if(!/\d/.test(now)||old===now)continue;
    try{localStorage.setItem(key,now)}catch{}
    if(old===null||calm())continue;
    el.innerHTML=[...now].map((c,i)=>/\d/.test(c)&&c!==old[old.length-now.length+i]?`<span class="digit">${c}</span>`:esc(c)).join('');
  }
}
// Runs after every redraw: rolling numbers and a ripple on a new share or block.
function effects(){
  roll();
  const orb=$('.orb');if(!orb)return;
  const n=S.settings.pool?S.live.shares:S.settings.blocks;
  if(ripples!==null&&n>ripples&&!calm())orb.animate([{boxShadow:'0 0 0 0 var(--a)'},{boxShadow:'0 0 0 36px transparent'}],{duration:900,easing:'ease-out'});
  ripples=n;
}
const live=()=>{$('#live').innerHTML=PAGES[page].live?.()||'';effects()};
// Page entrance. The stagger plays once per page while the app is open.
function enter(){
  if(calm())return;
  if(seen.has(page)){$('main').animate([{opacity:0,transform:'translateY(12px)'},{opacity:1,transform:'none'}],{duration:220,easing:'ease-out'});return}
  seen.add(page);
  [...document.querySelectorAll('main .card,main .actions,main .orb')].slice(0,8).forEach((el,i)=>el.animate([{opacity:0,transform:'translateY(28px)'},{opacity:1,transform:'none'}],{duration:380,delay:i*50,easing:SPRING,fill:'backwards'}));
}
function placePill(from){
  const on=$('nav button.on'),pill=$('nav .pill');if(!on||!pill)return;
  const to={left:on.offsetLeft+'px',top:on.offsetTop+'px',width:on.offsetWidth+'px',height:on.offsetHeight+'px'};
  Object.assign(pill.style,to);
  if(from&&!calm()&&(from.left!==to.left||from.top!==to.top))pill.animate([from,to],{duration:380,easing:SPRING});
}
function render(){
  const p=$('nav .pill'),from=p&&{left:p.style.left,top:p.style.top,width:p.style.width,height:p.style.height};
  paint();
  if(seed&&page!=='settings')seed='';
  const tabs=['home','history','mine','net','logs'];
  const P=PAGES[page];
  const navBtn=(x,cls='')=>`<button class="${cls}${page===x?'on':''}" data-act="go" data-arg="${x}">${icon(x)}${esc(t(x))}</button>`;
  $('#app').innerHTML=(banner?`<div class="banner">${t('banner')}${iconBtn('banner','close',t('hideSeed'))}</div>`:'')+
    `<div class="shell"><nav><i class="pill"></i><h1>${LOGO}SlopArmax${S.live.running?'<i class="live-dot"></i>':''}</h1>${tabs.map(x=>navBtn(x)).join('')}${navBtn('settings','end ')}</nav>
    <main><div id="live">${P.live?P.live():''}</div><div id="form">${P.form?P.form():''}</div></main></div>`;
  shown=page+S.live.running;
  placePill(from);effects();
}
let timer;
async function tick(){
  clearTimeout(timer);
  try{
    S=await api('state');
    if(!S.settings.address){if(shown!=='welcome'&&!seed){paint();welcome()}}
    else if(seed&&shown==='welcome'){/* new phrase is on screen */}
    else if(shown!==page+S.live.running){
      // keep a half-typed form when only the mining state changed
      if(shown.startsWith(page)&&document.activeElement?.tagName==='INPUT')live();
      else{const first=shown===''||shown==='welcome';render();if(first&&!seen.has(page))enter()}
    }else if(PAGES[page].live&&!String(getSelection()))live();
  }catch(e){toast(S?e.message:t('closed'))}
  timer=setTimeout(tick,2000);
}

const ACTIONS={
  go:(a,el)=>{
    const from=el?.closest('.actions')&&el.querySelector('span');
    const show=()=>{page=a;scrollTo(0,0);render()};
    if(from&&document.startViewTransition&&!calm()){
      // the round button grows into the orb or the page card
      from.style.viewTransitionName='act';seen.add(a);
      document.startViewTransition(()=>{show();const dest=$(a==='mine'?'.orb':'#form .card');if(dest)dest.style.viewTransitionName='act'})
        .finished.finally(()=>{for(const e of document.querySelectorAll('[style*="view-transition-name"]'))e.style.viewTransitionName=''});
    }else{const changed=a!==page;show();if(changed)enter()}
    if(a==='settings')refreshCredits();
  },
  banner:()=>{banner=false;render()},
  filter:a=>{filter=a;render();if(!calm())$('#live .grid')?.animate([{opacity:0,transform:'translateY(10px)'},{opacity:1,transform:'none'}],{duration:240,easing:'ease-out'})},
  copy:async(_,el)=>{
    await navigator.clipboard.writeText(S.settings.address);toast(t('copied'));
    copiedUntil=Date.now()+1500;
    const before=el.innerHTML;el.innerHTML=icon('check');
    setTimeout(()=>{if(el.isConnected)el.innerHTML=before},1500);
  },
  hide:async()=>{await api('settings',{hide:String(!S.settings.hide)});shown='';await tick()},
  set:async a=>{
    const [k,...v]=a.split('=');await api('settings',{[k]:v.join('=')});S=await api('state');
    if((k!=='theme'&&k!=='accent')||!document.startViewTransition||calm())return render();
    // the new colors spread in a circle from the click
    const root=document.documentElement,{x,y}=touch;
    root.classList.add('reveal');
    const vt=document.startViewTransition(render);
    vt.ready.then(()=>root.animate({clipPath:[`circle(0 at ${x}px ${y}px)`,`circle(${Math.hypot(Math.max(x,innerWidth-x),Math.max(y,innerHeight-y))}px at ${x}px ${y}px)`]},{duration:550,easing:'ease-in-out',pseudoElement:'::view-transition-new(root)'}));
    vt.finished.finally(()=>root.classList.remove('reveal'));
  },
  threads:async a=>{await api('settings',{threads:a});S=await api('state');render()},
  toggle:async()=>{await api(S.live.running?'stop':'start',{});await tick()},
  welcome:a=>welcome(a),
  wallet:async(mode,el)=>{
    const password=$('#p1').value;
    if(password!==$('#p2').value)throw new Error(t('mismatch'));
    el.disabled=true;
    try{
      const r=await api('wallet',{password,phrase:mode==='restore'?$('#phrase').value:''});
      if(r.seed){seed=r.seed;$('#app').innerHTML=`<div class="welcome">${card(t('phrase'),`<div class="err">${t('writeDown')}</div>${words(seed)}<div class="row">${btn('done',t('saved'),'main')}</div>`)}</div>`;return}
      shown='';await tick();
    }finally{el.disabled=false}
  },
  done:async()=>{seed='';shown='';await tick()},
  send:async(_,el)=>{
    el.disabled=true;
    try{const r=await api('send',{to:$('#to').value,amount:$('#amount').value,password:$('#pw').value});$('#pw').value='';$('#amount').value='';toast('TXID '+r.txid);
      const ok=document.createElement('div');ok.className='done';ok.innerHTML=icon('check');document.body.append(ok);setTimeout(()=>ok.remove(),1600)}
    finally{el.disabled=false}
  },
  seed:async()=>{seed=(await api('seed',{password:$('#pw').value})).seed;render()},
  closeSeed:()=>{seed='';render()},
  remove:()=>{
    const password=$('#pw').value,d=document.createElement('dialog');
    d.innerHTML=`<h2>${t('remove')}</h2><p>${t('removeAsk')}</p><button class="hold"><i></i><span>${t('holdRemove')}</span></button><button class="cancel">${t('cancel')}</button>`;
    document.body.append(d);d.showModal();
    const hold=d.querySelector('.hold'),bar=hold.firstChild;
    let run=null;
    const stop=()=>{run?.cancel();run=null};
    const start=()=>{
      if(run)return;
      run=bar.animate([{width:'0%'},{width:'100%'}],{duration:1500,fill:'forwards'});
      run.onfinish=async()=>{d.close();try{await api('remove',{password});page='home';shown='';seen.clear();await tick()}catch(err){toast(err.message)}};
    };
    hold.onpointerdown=start;
    for(const e of ['pointerup','pointerleave','pointercancel','blur','keyup'])hold.addEventListener(e,stop);
    hold.onkeydown=e=>{if((e.key===' '||e.key==='Enter')&&!e.repeat){e.preventDefault();start()}};
    d.querySelector('.cancel').onclick=()=>d.close();
    d.onclose=()=>{if(run?.playState!=='finished')stop();d.remove()};
  },
  quit:async()=>{await api('quit',{});clearTimeout(timer);$('#app').innerHTML=`<div class="welcome">${card('SlopArmax',t('bye'))}</div>`},
};
document.addEventListener('click',async e=>{
  const el=e.target.closest('[data-act]');if(!el)return;
  try{await ACTIONS[el.dataset.act](el.dataset.arg,el)}catch(err){toast(err.message)}
});
addEventListener('pointerdown',e=>{touch={x:e.clientX,y:e.clientY}},true);
addEventListener('resize',()=>placePill());
document.addEventListener('keydown',e=>{if(e.key==='Enter'&&e.target.classList.contains('orb'))e.target.click()});
document.addEventListener('input',e=>{if(e.target.id==='threads')$('#tn').textContent=e.target.value});
document.addEventListener('change',async e=>{
  if(e.target.id==='threads'){try{await ACTIONS.threads(e.target.value)}catch(err){toast(err.message)}return}
  if(!['name','poolUrl','worker','poolPass'].includes(e.target.id))return;
  try{await api('settings',{[e.target.id]:e.target.value})}catch(err){toast(err.message)}
});
tick();
