import {useEffect,useRef,useState,type CSSProperties,type FormEvent} from 'react';
import {ArrowUpRight,ArrowRight,RefreshCw,Search,X,Compass,Heart,Plus,UserRound,LogOut,ArrowLeft,Send,ShieldCheck,Sparkles,MapPin,Moon,ListMusic,MessageCircleHeart,Sprout} from 'lucide-react';
import {UnfoldMark} from './Logo';
import {SharedActivity} from './Conversation';
import {Business} from './Business';
import {Wallet,Marketplace,Sponsored,balance} from './Commerce';
import {api} from './api';
import {ProfileEditor} from './ProfileEditor';
import {AccountControls,Admin,SafetyActions} from './Pilot';
import {getTheme,THEME_LIST,type ThemeId} from './themes';

type Row=Record<string,any>;

function Portrait({src,name,className}:{src?:string;name:string;className?:string}){
 const [broken,setBroken]=useState(false);
 useEffect(()=>{setBroken(false);},[src]);
 if(!src||broken){
  return <div className={`portrait-monogram ${className||''}`} aria-label={name}><span>{name.slice(0,1).toUpperCase()}</span></div>;
 }
 return <img src={src} alt={name} className={className} onError={()=>setBroken(true)}/>;
}

export default function App(){
 const [me,setMe]=useState<Row|null>(null);
 const [loading,setLoading]=useState(true);
 const [busy,setBusy]=useState(false);
 const [error,setError]=useState('');
 const [notice,setNotice]=useState('');
 const [businessDemo,setBusinessDemo]=useState(false);
 const [wallet,setWallet]=useState<Row>({});
 const [ad,setAd]=useState<Row|null>(null);
 const [tab,setTab]=useState(new URLSearchParams(location.search).has('deal')?'datelab':'discover');
 const [auth,setAuth]=useState('');
 const [cards,setCards]=useState<Row[]>([]);
 const [mine,setMine]=useState<Row>({invitations:[],replies:[]});
 const [matches,setMatches]=useState<Row[]>([]);
 const [selected,setSelected]=useState<Row|null>(null);
 const [space,setSpace]=useState<Row|null>(null);
 const [messages,setMessages]=useState<Row[]>([]);
 const lastRead=useRef(0);
 const [mode,setMode]=useState('demo');
 const [respond,setRespond]=useState<Row|null>(null);
 const [accept,setAccept]=useState<Row|null>(null);
 const [theme,setTheme]=useState<ThemeId>('music');
 const [description,setDescription]=useState(getTheme('music').prompts[0]);
 const [discoverFilter,setDiscoverFilter]=useState<'all'|ThemeId>('all');
 const [searchQuery,setSearchQuery]=useState('');
 const [searchResults,setSearchResults]=useState<Row[]|null>(null);
 const [searching,setSearching]=useState(false);

 async function account(){const m=await api('/me');m.role=(await api('/business/role')).role;setMe(m);return m;}
 async function refresh(){
  const m=await account();
  if(['partner','demo_admin'].includes(m.role))return;
  const [own,shared,w]=await Promise.all([api('/lists/mine'),api('/lists'),api('/seeds')]);setWallet(w);
  if(w.simulated&&!ad)api('/business/placement','POST').then(setAd).catch(()=>{});
  setMine(own);setMatches(shared.lists);
  if(m.profile.name&&m.account.verified&&m.consented&&!m.account.paused)setCards(await api('/lists/discover'));
  else setCards([]);
 }
 async function run(fn:()=>Promise<void>){setBusy(true);setError('');setNotice('');try{await fn();}catch(e){setError((e as Error).message);}finally{setBusy(false);}}

 useEffect(()=>{void (async()=>{
  try{
   const config=await api('/config');setMode(config.mode);setBusinessDemo(config.businessDemo);
   const token=new URLSearchParams(location.search).get('verify');
   if(token){await api('/auth/verify','POST',{token});history.replaceState({},'',location.pathname);setNotice('Email verified. You can now discover invitations.');}
   await refresh();
  }catch{}finally{if(new URLSearchParams(location.search).has('recovery'))setAuth('reset');setLoading(false);}
 })();},[]);

 async function open(s:Row){
  setSelected(s);setSpace(null);lastRead.current=0;
  const [l,m]=await Promise.all([api('/lists/'+s.id),api('/conversations/'+s.conversation+'/messages')]);
  setSpace(l);setMessages(m.reverse());
  await api('/conversations/'+s.conversation+'/read','POST',{});
  lastRead.current=Math.max(0,...m.map((message:Row)=>Number(message.id)));
  setMatches(current=>current.map(row=>row.id===s.id?{...row,unread_count:0}:row));
 }

 useEffect(()=>{
  if(!selected)return;
  const timer=setInterval(()=>{
   Promise.all([api('/lists/'+selected.id),api('/conversations/'+selected.conversation+'/messages')])
    .then(async([l,m])=>{setSpace(l);setMessages(m.reverse());if(m.some((message:Row)=>message.sender!==me?.id&&Number(message.id)>lastRead.current)){await api('/conversations/'+selected.conversation+'/read','POST',{});lastRead.current=Math.max(0,...m.map((message:Row)=>Number(message.id)));setMatches(current=>current.map(row=>row.id===selected.id?{...row,unread_count:0}:row));}})
    .catch(e=>{setSpace(null);setSelected(null);setError(e.message);void refresh();});
  },4000);
  return()=>clearInterval(timer);
 },[selected?.id,me?.id]);

 useEffect(()=>{
  if(!me||selected||['partner','demo_admin'].includes(me.role))return;
  const timer=setInterval(()=>{api('/lists').then(shared=>setMatches(shared.lists)).catch(()=>{});},10000);
  return()=>clearInterval(timer);
 },[me?.id,selected?.id]);

 async function entry(e:FormEvent<HTMLFormElement>,path:string,done:()=>Promise<void>){
  e.preventDefault();
  const f=new FormData(e.currentTarget);
  const form=e.currentTarget;
  await run(async()=>{await api(path,'POST',{item:f.get('item'),note:f.get('note')||'',clientId:crypto.randomUUID(),acceptedSeeds:path.endsWith('/accept')?wallet.prices?.shared_list:undefined});form.reset();await done();});
 }

 function entryForm(label:string,path:string,done:()=>Promise<void>,itemTheme:string=theme){
  const t=getTheme(itemTheme);
  return <form className="entry-form" onSubmit={e=>void entry(e,path,done)}>
   <label>{t.inputLabel}<input name="item" required maxLength={160} placeholder={t.placeholder}/></label>
   <label>A little note <span>(optional)</span><textarea name="note" rows={2} maxLength={500} placeholder="Why this one?"/></label>
   <button className="primary" disabled={busy}>{busy?'Saving…':label+(wallet.simulated&&path.endsWith('/accept')?' · '+wallet.prices?.shared_list+' Seeds':'')}<ArrowUpRight size={17}/></button>
  </form>;
 }

 useEffect(()=>{
  if(!me)return;
  const expired=()=>{setMe(null);setSelected(null);setSpace(null);setAuth('login');};
  window.addEventListener('unfold-expired',expired);
  return()=>window.removeEventListener('unfold-expired',expired);
 },[me]);

 useEffect(()=>{
  const q=searchQuery.trim().replace(/^@+/,'');
  if(tab!=='discover'||!me?.account?.verified||!me?.consented||me?.account?.paused||!p?.name||q.length<2){
   setSearchResults(null);
   setSearching(false);
   return;
  }
  let cancelled=false;
  setSearching(true);
  const timer=setTimeout(()=>{
   api('/lists/search?q='+encodeURIComponent(q))
    .then(rows=>{if(!cancelled)setSearchResults(rows);})
    .catch(()=>{if(!cancelled)setSearchResults([]);})
    .finally(()=>{if(!cancelled)setSearching(false);});
  },220);
  return()=>{cancelled=true;clearTimeout(timer);};
 },[searchQuery,tab,me?.id,me?.account?.paused]);

 function chooseTheme(next:ThemeId){
  const allDefaults=THEME_LIST.flatMap(t=>t.prompts);
  setTheme(next);
  if(!description.trim()||allDefaults.includes(description)){
   setDescription(getTheme(next).prompts[0]);
  }
 }

 if(me&&['partner','demo_admin'].includes(me.role))return <Business role={me.role} logout={()=>void run(async()=>{await api('/auth/logout','POST');setMe(null);setWallet({});setAd(null);setAuth('');})}/>;
 const p=me?.profile;
 const filteredCards=discoverFilter==='all'?cards:cards.filter(c=>c.theme===discoverFilter);
 const active=filteredCards[0];
 const needsProfile=me&&(!p?.name||!me.consented);
 const pendingRepliesCount=mine.invitations.reduce((acc:number,i:Row)=>acc+(i.replies?.length||0),0);
 const unreadTotal=matches.reduce((sum:number,m:Row)=>sum+(m.closed?0:Number(m.unread_count||0)),0);

 return <div className="unfold-app">
  <header className="u-header">
   <a className="u-brand" href="/" aria-label="Unfold home"><UnfoldMark size={28}/>unfold<span>.</span></a>

   {me&&<nav className="u-nav-desktop" aria-label="Main navigation">
    {[
     ['discover','Discover',Compass,cards.length>0],
     ['mine','My invitations',Plus,pendingRepliesCount>0],
     ['matches','Our lists',Heart,unreadTotal],
     ...(wallet.simulated?[['datelab','DateLab',Sparkles,false]]:[]),
     ['profile','Profile',UserRound,false]
    ].map(([key,label,Icon,indicator]:any)=><button key={key} className={tab===key&&!selected?'chosen':''} onClick={()=>{setTab(key);setSelected(null);setRespond(null);setAccept(null);void run(refresh);}}>
     <Icon size={16}/><span>{label}</span>{typeof indicator==='number'?(indicator>0&&<span className="nav-badge" aria-hidden="true">{indicator>9?'9+':indicator}</span>):(indicator&&<span className="nav-dot" aria-hidden="true"/>)}
    </button>)}
    {me.admin&&<button className={tab==='admin'&&!selected?'chosen':''} onClick={()=>{setTab('admin');setSelected(null);}}>Moderation</button>}
   </nav>}

   <div className="u-header-right">
    <span className="u-location">Bengaluru · 18+</span>
    {me?<>
     {wallet.simulated&&<button className="quiet wallet-link" onClick={()=>{setTab('wallet');setSelected(null);void run(refresh);}}><Sprout size={14} aria-hidden="true"/><span key={balance(wallet)} className="seed-count">{balance(wallet)} Seeds</span></button>}
     {p?.name&&<span className="u-avatar" title={p.name}>{p.name.slice(0,1)}</span>}
     <button className="quiet signout-btn" aria-label="Sign out" onClick={()=>void run(async()=>{await api('/auth/logout','POST',{});setMe(null);setWallet({});setAd(null);setSelected(null);setAuth('');})}><LogOut size={18}/></button>
    </>:<button className="quiet login-btn" onClick={()=>setAuth('login')}>Log in <ArrowUpRight size={16}/></button>}
   </div>
  </header>

  {me&&<nav className="u-nav-mobile" aria-label="Mobile navigation">
   {[
    ['discover','Discover',Compass,cards.length>0],
    ['mine','My invitations',Plus,pendingRepliesCount>0],
    ['matches','Our lists',Heart,unreadTotal],
    ...(wallet.simulated?[['datelab','DateLab',Sparkles,false]]:[]),
     ['profile','Profile',UserRound,false]
   ].map(([key,label,Icon,indicator]:any)=><button key={key} className={tab===key&&!selected?'chosen':''} onClick={()=>{setTab(key);setSelected(null);setRespond(null);setAccept(null);void run(refresh);}}>
    <Icon size={18}/><span>{label}</span>{typeof indicator==='number'?(indicator>0&&<span className="nav-badge" aria-hidden="true">{indicator>9?'9+':indicator}</span>):(indicator&&<span className="nav-dot" aria-hidden="true"/>)}
   </button>)}
   {me.admin&&<button className={tab==='admin'&&!selected?'chosen':''} onClick={()=>{setTab('admin');setSelected(null);}}>Moderation</button>}
  </nav>}

  <main className="u-main">
   {error&&<div className="u-alert" role="alert"><span>{error}</span>{error.includes('eligible Seeds')&&<div className="insufficient-panel"><p>Current balance: <strong>{balance(wallet)} Seeds</strong>. Your draft and connections remain preserved.</p>{!wallet.verified&&<p>Verify your mobile number in Seed wallet to claim <strong>500 complimentary Seeds</strong>.</p>}<button type="button" className="secondary" onClick={()=>{setTab('wallet');setSelected(null);setError('');void run(refresh);}}>View balance &amp; recharge</button></div>}<button onClick={()=>setError('')}>Dismiss</button></div>}
   {notice&&<p className="u-notice" role="status">{notice}</p>}

   {loading?<div className="u-empty paper" role="status"><UnfoldMark size={40} spin/><h2>Opening a new chapter…</h2></div>:!me?<>
    {auth?<section className="u-auth paper">
     <button className="quiet" onClick={()=>setAuth('')}><ArrowLeft size={16}/>Back</button>
     <p className="eyebrow">A MEANINGFUL BEGINNING</p>
     <h1>{auth==='recover'?'Recover your account':auth==='reset'?'Choose a new password':auth==='login'?'Welcome back.':'A little about you.'}</h1>
     <form onSubmit={e=>{e.preventDefault();const f=new FormData(e.currentTarget);const rawRef=new URLSearchParams(location.search).get('ref');const referral=rawRef&&/^[0-9a-f-]{36}$/i.test(rawRef)?rawRef:null;void run(async()=>{await api('/auth/'+auth,'POST',{email:f.get('email'),password:f.get('password'),referral,token:new URLSearchParams(location.search).get('recovery'),campaign:new URLSearchParams(location.search).get('utm_campaign'),birthDate:f.get('birthDate')});if(auth==='recover'||auth==='reset'){setNotice(auth==='recover'?'If eligible, your address will receive a reset link.':'Password updated. Sign in again.');history.replaceState({},'',location.pathname);setAuth('login');return;}if(auth==='register')setNotice('Check your email to verify your address. Local evaluator mail is at localhost:8025.');await refresh();setTab('profile');});}}>
      {auth==='register'&&<label>Date of birth<input required type="date" name="birthDate"/></label>}
      {auth!=='reset'&&<label>Email<input name="email" required type="email" autoComplete="email"/></label>}
      {auth!=='recover'&&<label>Password<input name="password" required type="password" minLength={10} maxLength={72} autoComplete={auth==='login'?'current-password':'new-password'}/></label>}
      <button className="primary full" disabled={busy}>{auth==='recover'?'Send reset link':auth==='reset'?'Save password':auth==='login'?'Log in':'Create account'}</button>
     </form>
     {auth==='login'&&<button className="quiet" onClick={()=>setAuth('recover')}>Forgot password?</button>}
     <button className="quiet" onClick={()=>setAuth(auth==='login'?'register':'login')}>{auth==='login'?'New here? Join Unfold':'Already joined? Log in'}</button>
    </section>:<section className="u-hero">
     <div className="hero-copy">
      <p className="eyebrow"><Sparkles size={13}/> LESS SCROLLING. MORE SOMETHING.</p>
      <h1>Not another hello.<br/>A little <em>something<br/>together.</em></h1>
      <p className="lead">No loud rooms or forced small talk. Meet someone through a calm invitation to make a list of six — playlists, late-night books, comfort films, food, or quiet nights in.</p>
      <div className="hero-themes" aria-label="Available list themes">
       {THEME_LIST.map(t=>{const Icon=t.icon;return <span className="hero-theme-chip" key={t.id} style={{background:t.tint,color:t.accent}}><Icon size={13}/>{t.title}</span>;})}
      </div>
      <div className="hero-cta-row">
       <button className="primary" onClick={()=>setAuth('register')}>Make a beginning <ArrowUpRight size={18}/></button>
      </div>
      {mode==='demo'&&<p>Start with 500 complimentary Seeds after eligible email, adult-profile and demo mobile verification. One welcome reward per eligible identity.</p>}
      <p className="fine"><ShieldCheck size={14}/> Built for introverts &amp; intentional adults 18+.</p>
     </div>

     <div className="hero-art">
      <div className="orbit"/>
      <div className="orbit orbit-two"/>
      <div className="floating-label top-label"><Sparkles size={14}/><span>A little curiosity goes a long way</span></div>
      <div className="arch-card">
       <img src="/images/ananya.jpg" alt="Ananya by a rainy Bengaluru cafe window"/>
       <div className="arch-shade"/>
       <div className="arch-caption">
        <span className="eyebrow">AN INVITATION FROM ANANYA, 24</span>
        <p><MapPin size={12}/> Bengaluru</p>
       </div>
      </div>
      <div className="prompt-float">
       <span className="quote-mark">“</span>
       <div>
        <span className="eyebrow">MUSIC · SIX TRACKS</span>
        <p>Build a six-song playlist with me for a rainy Bengaluru evening.</p>
       </div>
      </div>
      <div className="heart-float" aria-hidden="true"><UnfoldMark size={32} tone="light"/></div>
     </div>
    </section>}

    {mode==='demo'&&<section className="demo-bar paper">
     <div><strong>Try the whole story.</strong><p>Two fictional people. Separate browser sessions. One shared beginning.</p></div>
     <div className="demo-actions">
      <button className="secondary demo-pill" disabled={busy} onClick={()=>void run(async()=>{await api('/auth/demo/Ananya','POST',{});await refresh();})}><span className="demo-dot" aria-hidden="true">A</span>Try as Ananya</button>
      <button className="secondary demo-pill" disabled={busy} onClick={()=>void run(async()=>{await api('/auth/demo/Dev','POST',{});await refresh();})}><span className="demo-dot dev" aria-hidden="true">D</span>Try as Dev</button>
      <details><summary>DateLab demo accounts</summary>{['Ira','Nikhil','Fern'].map(name=><button key={name} className="secondary" onClick={()=>void run(async()=>{await api('/auth/demo/dates/'+name,'POST');await refresh();setTab('datelab');})}>{name} · {name==='Ira'?'connected, partly spent':name==='Nikhil'?'connected, empty wallet':'fresh wallet'}</button>)}</details>
      {businessDemo&&['partner','demo_admin'].map(role=><button key={role} className="secondary" onClick={()=>void run(async()=>{await api('/auth/demo/business/'+role,'POST');await refresh();})}>{role==='partner'?'Demo partner studio':'Demo monetization desk'}</button>)}
     </div>
    </section>}

    <div className="u-steps">
     {[
      ['01','Choose your kind of quiet','Music, food, books, comfort films, games, or quiet-night rituals.',Moon,'sage'],
      ['02','Start with item one','Skip small talk — reply privately with one pick and a short note.',ListMusic,'plum'],
      ['03','Make it yours together','They add item two to match. Your private list and chat open gently.',MessageCircleHeart,'amber']
     ].map(([n,t,d,StepIcon,tone]:any)=><div key={n} className="u-step-card">
      <div className="step-head"><span className={`step-badge ${tone}`}><StepIcon size={17}/></span><span className="step-num">{n}</span></div>
      <h3>{t}</h3>
      <p>{d}</p>
     </div>)}
    </div>
   </>:<>
    {me.account.demo_pool&&['Ananya','Dev'].includes(p.name)&&<div className="demo-note">FICTIONAL DEMO POOL <span>You’re {p.name}. Use another browser session for {p.name==='Ananya'?'Dev':'Ananya'}.</span><button disabled={busy} onClick={()=>{if(confirm('Reset only the fictional demo invitations, matches and blocks?'))void run(async()=>{await api('/demo/reset','POST',{});setSelected(null);setRespond(null);setAccept(null);await refresh();setNotice('Demo reset. Ananya can post a fresh invitation.');});}}>Reset demo</button></div>}
    {!me.account.verified&&<div className="u-notice">Verify your email before discovering or connecting. For local testing, open <a href="http://localhost:8025" target="_blank" rel="noreferrer">the email inbox</a>.</div>}
    {me.account.verified&&me.consented&&p?.name&&wallet.simulated&&!wallet.verified&&<div className="u-notice">Complete OneID mobile verification in your <button type="button" className="quiet" onClick={()=>{setTab('wallet');setSelected(null);}}>Seed wallet</button> to claim 500 complimentary Seeds.</div>}

    {!me.consented?<section className="paper u-auth">
     <h1>A thoughtful start.</h1>
     <p>Your email and full birth date stay private. Eligible people see your profile and invitations. Shared lists and chat are private to a matched pair. Reports are reviewed by moderators.</p>
     <form onSubmit={e=>{e.preventDefault();void run(async()=>{await api('/me/consent','POST',{adult:true,accepted:true,version:'pilot-v1'});await refresh();});}}>
      <label className="checkbox"><input type="checkbox" required/>I am 18 or older.</label>
      <label className="checkbox"><input type="checkbox" required/>I explicitly opt in to dating and having my profile shown to mutually eligible adults in Bengaluru.</label>
      <button className="primary full" disabled={busy}>Opt in &amp; continue</button>
     </form>
    </section>:needsProfile||tab==='profile'?<>
     <div className="section-title"><p className="eyebrow">YOUR OWN LITTLE CORNER</p><h1>Let the real you <em>unfold.</em></h1></div>
     <ProfileEditor key={p.name||'new'} profile={p.name?{name:p.name,username:p.username||'',birthDate:p.birth_date,city:p.city,gender:p.gender,interestedIn:p.interested_in,minAge:p.min_age,maxAge:p.max_age,bio:p.bio,prompt:p.prompt,interests:p.interests,photoUrl:p.photo_url}:null} busy={busy} pilot={true} onSave={profile=>void run(async()=>{await api('/me/profile','PUT',profile);await refresh();setTab('discover');})}/>
     <section className="paper controls">
      <h2>Your pace. Your choice.</h2>
      <p>Low social battery? Pausing hides you from discovery and stops new replies and matches, while keeping your existing chats open.</p>
      <button className="secondary" onClick={()=>void run(async()=>{await api('/lists/pause','POST',{paused:!me.account.paused});await refresh();})}>{me.account.paused?'Resume discovery':'Pause discovery'}</button>
      {wallet.simulated&&<button onClick={()=>setTab('wallet')}>Open Seed wallet</button>}
      <AccountControls onDeleted={()=>setMe(null)}/>
     </section>
    </>:tab==='wallet'?<Wallet wallet={wallet} run={run} refresh={refresh} busy={busy}/>:tab==='datelab'?<Marketplace wallet={wallet} user={me.id} matches={matches} run={run} refresh={refresh} busy={busy} ad={ad}/>:selected?(()=>{
     const t=space?getTheme(space.theme):getTheme(selected.theme);
     const ThemeIcon=t.icon;
     return <>
      <div className="convo-topbar">
       <button className="quiet" onClick={()=>{setSelected(null);void run(refresh);}}><ArrowLeft size={16}/>Our lists</button>
       <button className="quiet danger" onClick={()=>{if(confirm('End this connection? Both of you lose access to the list and chat.'))void run(async()=>{await api('/conversations/'+selected.conversation+'/unmatch','POST',{});setSelected(null);await refresh();setTab('matches');});}}>Unmatch</button>
      </div>
      {space?<>
       <div className="section-title">
        <p className="eyebrow">A LITTLE WORLD FOR TWO · {t.title.toUpperCase()}</p>
        <h1>You, {selected.person.name}, and <em>six little things.</em></h1>
        <p>{space.description}</p>
       </div>
       <div className="shared-layout">
        <section className="shared-sheet" style={{'--theme-accent':t.accent,'--theme-tint':t.tint} as CSSProperties}>
         <div className="sheet-top"><span className="sheet-badge"><ThemeIcon size={16}/> {t.title.toUpperCase()}</span><span>OUR LIST / {space.entries.length} OF 6</span></div>
         {Array.from({length:6},(_,i)=>{
          const e=space.entries[i];
          return <div className={'list-item '+(!e?'unwritten':'filled')} key={i}>
           <span className="item-number">0{i+1}</span>
           <div>
            <h3>{e?e.item:'A little room for what’s next'}</h3>
            {e&&<><p>{e.note}</p><span className="eyebrow attribution">ADDED BY {e.name}</span></>}
           </div>
          </div>;
         })}
         <p className="turn-note">{space.entries.length===6?'Six things, one beginning. Keep the conversation going.':space.entries.at(-1).author===me.id?`${selected.person.name} adds the next ${t.noun}.`:`Your turn to add ${t.noun} ${space.entries.length+1}.`}</p>
         {space.entries.length===6&&<div className="memory-keepsake"><UnfoldMark size={16}/><span>Six of six · Remember forever</span></div>}
         {space.entries.length<6&&space.entries.at(-1).author!==me.id&&entryForm(`Add ${t.noun} ${space.entries.length+1}`,'/lists/'+space.id+'/entries',()=>open(selected),space.theme)}
        </section>
        <aside className="chat-paper paper">
         <div className="chat-header">
          <Portrait src={selected.person.photo_url} name={selected.person.name} className="chat-avatar"/>
          <div>
           <p className="eyebrow">BETWEEN YOU TWO</p>
           <h2>A conversation with {selected.person.name}</h2>
          </div>
         </div>
         <div className="chat-messages" aria-live="polite">
          {messages.length===0?<p className="muted chat-placeholder">No pressure to perform — ask about their choice, or share why yours felt right.</p>:messages.map(m=><div className={'chat-bubble '+(m.sender===me.id?'from-me':'')} key={m.id}>
           <div className="chat-meta"><span>{m.sender===me.id?'You':selected.person.name}</span>{m.created_at&&<time>{new Date(m.created_at).toLocaleTimeString([],{hour:'2-digit',minute:'2-digit'})}</time>}</div>
           <p>{m.body}</p>
          </div>)}
         </div>
         <div className="sharing-row">
          <button type="button" className="secondary" onClick={()=>void run(async()=>{await api('/conversations/'+selected.conversation+'/sharing','POST',{enabled:!space.consented});await open(selected);})}>{space.consented?'Withdraw contact-sharing consent':'Allow mutual contact sharing'}</button>
          {space.sharing&&<p className="muted">You both allow contact sharing here.</p>}
         </div>
         {!space.unlocked?<button className="primary" disabled={busy} onClick={()=>void run(async()=>{await api('/conversations/'+selected.conversation+'/unlock?acceptedSeeds='+wallet.prices.conversation,'POST');await open(selected);await refresh();})}>Unlock chat for both · {wallet.prices?.conversation} Seeds</button>:<form className="chat-composer" onSubmit={e=>{e.preventDefault();const form=e.currentTarget;const body=new FormData(form).get('message');void run(async()=>{await api('/conversations/'+selected.conversation+'/messages','POST',{body,clientId:crypto.randomUUID()});form.reset();await open(selected);});}}>
          <label>Message<textarea name="message" rows={2} maxLength={2000} required placeholder="Something on your mind?"/></label>
          <button className="primary full" disabled={busy}>Send message <Send size={16}/></button>
         </form>}
         <details><summary>Optional shared question cards</summary><SharedActivity conversation={selected.conversation} me={me.id} person={{name:selected.person.name}} cost={wallet.simulated?wallet.prices?.activity:undefined} onCharged={refresh} onOpenWallet={()=>{setTab('wallet');setSelected(null);setError('');void run(refresh);}}/></details>
         <SafetyActions target={selected.other} onDone={()=>{setSelected(null);void run(refresh);}} messageId={messages.filter(m=>m.sender!==me.id).at(-1)?.id}/>
        </aside>
       </div>
      </>:<p role="status">Opening your shared list…</p>}
     </>;
    })():tab==='admin'?<><Admin/><Business role="admin"/></>:tab==='matches'?<>
     <div className="section-title"><p className="eyebrow">THE THINGS WE MAKE TOGETHER</p><h1>Your shared <em>beginnings.</em></h1><p>Either person can unlock chat for both. There’s no rush to finish six.</p></div>
     {matches.length===0?<Empty title="A little space for someone new." text="When you add item two to a reply, your private list will appear here." action={()=>setTab('discover')} label="Discover invitations"/>:<div className="match-grid-cards">
      {matches.map(s=>{
       const t=getTheme(s.theme);const ThemeIcon=t.icon;
       return <article className="paper match-card" key={s.id}>
        <div className="match-photo">
         <Portrait src={s.person.photo_url} name={s.person.name}/>
         <span className="theme-pill" style={{background:t.tint,color:t.accent}}><ThemeIcon size={12}/> {t.title}</span>
        </div>
        <div className="match-body">
         <span className="eyebrow">{s.closed?'CONNECTION ENDED':'YOUR PRIVATE LIST'}</span>
         <h2>{s.person.name}, {s.person.age}</h2>
         {s.person.username&&<p className="handle-text">@{s.person.username}</p>}
         <p>{s.description}</p>
         {!s.closed&&<div className={'message-preview '+(Number(s.unread_count)>0?'has-unread':'')}><MessageCircleHeart size={16}/><span>{s.last_message?`${s.last_sender===me.id?'You':s.person.name}: ${s.last_message}`:'Your list and chat are ready.'}</span>{Number(s.unread_count)>0&&<strong>{s.unread_count} new</strong>}</div>}
         {!s.closed&&<button className="primary" onClick={()=>{setTheme(t.id);void run(()=>open(s));}}>Open our list <ArrowUpRight size={17}/></button>}
         <SafetyActions target={s.other} onDone={()=>void run(refresh)}/>
        </div>
       </article>;
      })}
     </div>}
    </>:tab==='mine'?<>
     <div className="section-title"><p className="eyebrow">AN INVITATION, IN YOUR WORDS</p><h1>Make room for <em>someone.</em></h1><p>Pick what feels natural — playlists, comfort food, quiet nights in, books, films, or cozy games.</p></div>
     {!mine.invitations.some((i:Row)=>i.status==='open')&&<section className="paper create-card">
      <div className="create-head">
       <h2>Build a list of six with me.</h2>
       <span className="muted">One open invitation at a time</span>
      </div>
      <form onSubmit={e=>{e.preventDefault();void run(async()=>{await api('/lists/invitations','POST',{theme,description,clientId:crypto.randomUUID(),acceptedSeeds:wallet.prices?.invitation});await refresh();});}}>
       <div className="theme-picker" role="group" aria-label="What are we collecting?">
        {THEME_LIST.map(t=>{
         const Icon=t.icon;
         const picked=theme===t.id;
         return <button type="button" key={t.id} aria-pressed={picked} className={'theme-tile '+(picked?'picked':'')} style={picked?{'--tile-accent':t.accent,'--tile-tint':t.tint} as CSSProperties:undefined} onClick={()=>chooseTheme(t.id)}>
          <span className="tile-icon"><Icon size={18}/></span>
          <div><strong>{t.title}</strong><span>{t.shortLabel}</span></div>
         </button>;
        })}
       </div>
       <p className="theme-hint">{getTheme(theme).tagline}</p>
       <label>Your invitation
        <textarea name="description" required maxLength={240} rows={3} value={description} onChange={e=>setDescription(e.target.value)}/>
       </label>
       <div className="starter-row">
        <span className="eyebrow"><Sparkles size={12}/> Starter ideas</span>
        <div className="starter-chips">
         {getTheme(theme).prompts.map(prompt=><button type="button" key={prompt} className={'starter-chip '+(description===prompt?'active':'')} onClick={()=>setDescription(prompt)}>{prompt}</button>)}
        </div>
       </div>
       <button className="primary" disabled={busy}>Post invitation {wallet.simulated&&'· '+wallet.prices?.invitation+' Seeds'} <ArrowUpRight size={17}/></button>
      </form>
     </section>}
     {mine.invitations.map((i:Row)=>{
      const t=getTheme(i.theme);const ThemeIcon=t.icon;
      return <article className="paper own-card" key={i.id}>
       <div className="own-head">
        <span className="theme-pill" style={{background:t.tint,color:t.accent}}><ThemeIcon size={13}/> {t.title} · {i.status}</span>
        {i.status==='open'&&<button className="quiet" disabled={busy} onClick={()=>void run(async()=>{await api('/lists/invitations/'+i.id+'/close','POST',{});await refresh();})}>Close invitation</button>}
       </div>
       <h2>{i.description}</h2>
       {i.status==='open'&&<>
        <h3>Private replies · {i.replies.length}</h3>
        {!i.replies.length&&<p className="muted">The first contribution is still to come. Replies are visible only to you.</p>}
        {i.replies.map((r:Row)=><div className="reply-card" key={r.id}>
         <div className="mini-person">
          <Portrait src={r.person.photo_url} name={r.person.name}/>
          <div><h3>{r.person.name}, {r.person.age} {r.person.username&&<span className="handle-inline">@{r.person.username}</span>}</h3><p>{r.person.city} · {r.person.bio}</p></div>
         </div>
         <blockquote style={{borderLeft:`3px solid ${t.accent}`}}><strong>{r.item}</strong><p>{r.note}</p></blockquote>
         {accept?.id===r.id?entryForm(`Add ${t.noun} two & match`,'/lists/replies/'+r.id+'/accept',async()=>{setAccept(null);await refresh();setTab('matches');},i.theme):<button className="primary" onClick={()=>{setTheme(t.id);setAccept(r);}}>Add {t.noun} two &amp; match</button>}
         <button className="quiet" disabled={busy} onClick={()=>void run(async()=>{await api('/lists/replies/'+r.id+'/pass','POST',{});await refresh();})}>Pass on this reply</button>
        </div>)}
       </>}
      </article>;
     })}
     {mine.replies.length>0&&<section className="paper own-card">
      <h2>Your contributions</h2>
      {mine.replies.map((r:Row)=><div className="reply-card" key={r.id}>
       <p className="muted">{r.description}</p>
       <h3>{r.item}</h3>
       <p>{r.note?`${r.note} · `:''}<span className="eyebrow">{r.status}</span></p>
       {r.status==='pending'&&<button className="secondary" disabled={busy} onClick={()=>void run(async()=>{await api('/lists/replies/'+r.id+'/withdraw','POST',{});await refresh();})}>Withdraw contribution</button>}
      </div>)}
     </section>}
    </>:<>
     <div className="section-title discovery-title">
      <div>
       <p className="eyebrow">LESS SCROLLING. MORE SOMETHING.</p>
       <h1>A small invitation.<br/><em>A real beginning.</em></h1>
       <p>Someone brings the idea. You bring the first little thing — no small talk required.</p>
      </div>
      <button className="secondary refresh-pill" disabled={busy} onClick={()=>void run(refresh)}><RefreshCw size={14}/> Refresh invitations</button>
     </div>

     {wallet.simulated&&<details className="paper"><summary>Advanced discovery filters</summary>{!wallet.advanced?<button disabled={busy} onClick={()=>void run(async()=>{await api('/lists/advanced?acceptedSeeds='+wallet.prices.advanced_discovery,'POST');await refresh();})}>Unlock age and theme filters · {wallet.prices?.advanced_discovery} Seeds once</button>:<form onSubmit={e=>{e.preventDefault();const f=new FormData(e.currentTarget);void run(async()=>{setCards(await api('/lists/advanced?'+new URLSearchParams({minAge:String(f.get('min')),maxAge:String(f.get('max')),theme:String(f.get('theme'))})));setDiscoverFilter('all');});}}><label>Minimum age<input name="min" type="number" min={18} max={100} defaultValue={18}/></label><label>Maximum age<input name="max" type="number" min={18} max={100} defaultValue={100}/></label><label>Theme<select name="theme"><option value="">All themes</option>{THEME_LIST.map(t=><option key={t.id} value={t.id}>{t.title}</option>)}</select></label><button disabled={busy}>Apply filters</button><button type="button" onClick={()=>void run(refresh)}>Clear filters</button></form>}</details>}
     <div className="search-bar-wrap">
      <label className="search-box" aria-label="Search people by username or name">
       <Search size={16}/>
       <input type="search" value={searchQuery} onChange={e=>setSearchQuery(e.target.value)} placeholder="Search by @username or name (e.g. @ananya)…"/>
       {searchQuery&&<button type="button" className="search-clear" aria-label="Clear search" onClick={()=>{setSearchQuery('');setSearchResults(null);}}><X size={15}/></button>}
      </label>
      <span className="search-hint">Only mutually eligible, unblocked profiles in Bengaluru appear.</span>
     </div>

     {searchQuery.trim().replace(/^@+/,'').length>=2&&<section className="search-results paper" aria-live="polite">
      <div className="search-results-head">
       <span className="eyebrow">PEOPLE MATCHING “{searchQuery.trim()}”</span>
       {searching&&<span className="muted">Searching…</span>}
      </div>
      {!searching&&searchResults&&searchResults.length===0?<p className="muted">No eligible people match that handle or name in Bengaluru right now.</p>:searchResults&&<div className="search-grid">
       {searchResults.map(person=>{
        const inv=person.invitation;
        const t=inv?getTheme(inv.theme):null;
        const Icon=t?.icon;
        return <article className="search-person" key={person.id}>
         <Portrait src={person.photo_url} name={person.name} className="search-avatar"/>
         <div className="search-person-body">
          <div className="search-person-top">
           <h3>{person.name}, {person.age}</h3>
           <span className="handle-pill">@{person.username}</span>
          </div>
          <p className="muted">{person.bio}</p>
          {inv&&t&&Icon?<>
           <div className="search-invite-preview">
            <span className="theme-pill" style={{background:t.tint,color:t.accent}}><Icon size={12}/> {t.title}</span>
            <p>{inv.description}</p>
           </div>
           {inv.replied?<span className="muted">Already replied · check My invitations</span>:<button type="button" className="primary search-open-btn" onClick={()=>{
            const card={...inv,person:{id:person.id,username:person.username,name:person.name,age:person.age,city:person.city,bio:person.bio,photo_url:person.photo_url}};
            setCards(prev=>[card,...prev.filter(c=>c.id!==inv.id)]);
            setDiscoverFilter('all');
            setRespond(card);
            setTheme(t.id);
            setSearchQuery('');
            setSearchResults(null);
           }}>Open invitation <ArrowUpRight size={15}/></button>}
          </>:<p className="muted search-no-invite">No open invitation posted yet.</p>}
         </div>
        </article>;
       })}
      </div>}
     </section>}

     {cards.length>1&&<div className="filter-bar" role="group" aria-label="Filter invitations by theme">
      <button className={discoverFilter==='all'?'active':''} onClick={()=>{setDiscoverFilter('all');setRespond(null);}}>All ({cards.length})</button>
      {THEME_LIST.filter(t=>cards.some(c=>c.theme===t.id)).map(t=>{
       const Icon=t.icon;
       return <button key={t.id} className={discoverFilter===t.id?'active':''} onClick={()=>{setDiscoverFilter(t.id);setRespond(null);}}><Icon size={14}/>{t.title}</button>;
      })}
     </div>}

     {active?(()=>{
      const t=getTheme(active.theme);const ThemeIcon=t.icon;
      return <div className="invitation-layout">
       <article className="discovery-invite paper">
        <div className="discovery-portrait">
         <Portrait src={active.person.photo_url} name={active.person.name}/>
         <div className="portrait-scrim"/>
         <div className="portrait-overlay">
          <span className="eyebrow">AN INVITATION FROM</span>
          <h2>{active.person.name}, {active.person.age}</h2>
          <p>{active.person.username&&<>@{active.person.username} · </>}<MapPin size={13}/> {active.person.city}</p>
         </div>
        </div>
        <div className="invite-content">
         <span className="theme-pill" style={{background:t.tint,color:t.accent}}><ThemeIcon size={14}/> {t.badge} · TWO PEOPLE</span>
         <h2 className="invite-title">{active.description}</h2>
         <p className="author-bio">{active.person.bio}</p>
         <div className="six-dots" aria-label="Step 1 of 6">{['01','02','03','04','05','06'].map(n=><span key={n}>{n}</span>)}</div>
         {respond?.id===active.id?entryForm(`Send the first ${t.noun}`,'/lists/invitations/'+active.id+'/reply',async()=>{setRespond(null);await refresh();setNotice('Your contribution is sent, privately. You can withdraw it in My invitations.');},active.theme):<button className="primary full" onClick={()=>{setRespond(active);setTheme(t.id);}}>Add the first {t.noun} <ArrowUpRight size={18}/></button>}
         <p className="fine">They add item two to match. Your list and chat open together.</p>
         <div className="invite-secondary-row">
          <button className="quiet" onClick={()=>void run(async()=>{await api('/lists/invitations/'+active.id+'/seen','POST',{});setCards(cards.filter(c=>c.id!==active.id));setRespond(null);})}>Maybe another invitation <ArrowRight size={14}/></button>
         </div>
         <details className="safety-actions"><summary>Report this invitation</summary><form onSubmit={e=>{e.preventDefault();const reason=new FormData(e.currentTarget).get('reason');void run(async()=>{await api('/invitations/'+active.id+'/report','POST',{reason});setNotice('Report sent for review.');});}}><label>Reason<textarea name="reason" required maxLength={1000}/></label><button className="secondary">Send invitation report</button></form></details>
         <SafetyActions target={active.author} onDone={()=>void run(refresh)}/>
        </div>
       </article>
       <aside className="discovery-aside">
        <div className="aside-card">
         <UnfoldMark size={34}/>
         <p className="eyebrow">QUIET DEPTH, NOT NOISE</p>
         <h2>Good chemistry doesn’t need <em>a loud room.</em></h2>
         <p>Introverted, low-battery, or tired of small talk? Start with a song, a comfort book, a film, a dish, or a quiet night-in ritual.</p>
        </div>
        <div className="aside-note">
         <ShieldCheck size={18}/>
         <div>
          <h3>Your pace. Always.</h3>
          <p>One invitation. A private reply. A mutual choice before chat opens.</p>
         </div>
        </div>
        <button className="secondary full" onClick={()=>setTab('mine')}>Write your own invitation <Plus size={16}/></button>
        {wallet.simulated&&ad?.token&&<Sponsored ad={ad} open={()=>void run(async()=>{await api('/business/placement/'+ad.token+'/click','POST');setTab('datelab');})}/>}
       </aside>
      </div>;
     })():discoverFilter!=='all'&&cards.length>0?<Empty title={`No ${getTheme(discoverFilter).title.toLowerCase()} invitations right now.`} text="Try switching back to all themes, or create one yourself." action={()=>setDiscoverFilter('all')} label="Show all invitations"/>:<Empty title={me.account.paused?'A little breathing room.':'No invitations just yet.'} text={me.account.paused?'Your discovery is paused. Resume from your profile whenever you’re ready.':'There are no open invitations that fit both people’s preferences in Bengaluru right now.'} action={()=>setTab(me.account.paused?'profile':'mine')} label={me.account.paused?'Manage discovery':'Create an invitation'}/>}
    </>}
   </>}
  </main>

  <footer className="u-footer"><span className="u-brand"><UnfoldMark size={22}/>unfold<span>.</span></span><p>Find someone. Experience together. Remember forever.</p><span>Made with intention · Bengaluru</span></footer>
 </div>;
}

function Empty({title,text,action,label}:{title:string;text:string;action:()=>void;label:string}){
 return <section className="u-empty paper"><UnfoldMark size={42}/><h2>{title}</h2><p>{text}</p><button className="primary" onClick={action}>{label}</button></section>;
}
