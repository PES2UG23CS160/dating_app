import {useEffect,useState,type FormEvent,type ReactNode} from 'react';
import {LogOut} from 'lucide-react';
import {UnfoldMark} from './Logo';
import {api} from './api';
type Row=Record<string,any>;
type Field=[string,string,string?,any?,boolean?];
const fmt=(v:string)=>new Date(v).toLocaleString('en-IN',{dateStyle:'medium',timeStyle:'short',timeZone:'Asia/Kolkata'});
const inr=(paise:number)=>new Intl.NumberFormat('en-IN',{style:'currency',currency:'INR',maximumFractionDigits:2}).format(Number(paise||0)/100);
function Editor({fields,label,save,done,grid=true}:{fields:Field[];label:string;save:(r:Row)=>Promise<void>;done?:string;grid?:boolean}){
 const [busy,setBusy]=useState(false),[error,setError]=useState('');
 async function submit(e:FormEvent<HTMLFormElement>){
  e.preventDefault();const form=e.currentTarget;const data=new FormData(form),r:Row={};
  for(const [key,,type,,optional] of fields){
   if(type==='checkbox'){r[key]=data.get(key)==='on';continue;}
   const raw=data.get(key);
   if(optional&&(raw===null||String(raw).trim()==='')){r[key]=null;continue;}
   r[key]=type==='number'?Number(raw):type==='datetime-local'?new Date(String(raw)).toISOString():String(raw).trim();
  }
  setBusy(true);setError('');
  try{await save(r);setError(done||'Saved.');}catch(e){setError((e as Error).message);}finally{setBusy(false);}
 }
 return <form onSubmit={submit} className="biz-form">
  <div className={grid&&fields.length>1?'biz-form-grid':'biz-form-single'}>
   {fields.map(([k,l,t,v,opt])=>t==='checkbox'?<label className="checkbox biz-span-2" key={k}><input name={k} type="checkbox" defaultChecked={Boolean(v)}/>{l}</label>:<label key={k}>{l}<input required={!opt} name={k} type={t||'text'} defaultValue={v} min={t==='number'?0:undefined}/></label>)}
  </div>
  <div className="biz-form-foot"><button className="secondary" disabled={busy}>{busy?'Saving…':label}</button>{error&&<span className="biz-status" role="status">{error}</span>}</div>
 </form>;
}
export function Business({role,logout}:{role:string;logout?:()=>void}){
 const partner=role==='partner',[data,setData]=useState<Row>({}),[err,setErr]=useState(''),[apps,setApps]=useState<Row[]>([]);
 async function load(){const metrics=await api('/business/'+(partner?'partner':'admin'));if(!partner)Object.assign(metrics,await api('/business/commercial-metrics'));setData(metrics);if(!partner)setApps(await api('/business/applications'));}
 useEffect(()=>{load().catch(e=>setErr(e.message));},[role]);
 async function save(path:string,r?:Row|FormData){await api(path,'POST',r);await load();}
 const action=(path:string)=>void save(path).catch(e=>setErr(e.message));
 const acct=data.accounts||{},wal=data.wallet||{},book=data.bookings||{};
 const content=<section className="commerce biz-shell">
  <header className="biz-banner paper">
   <div>
    <p className="eyebrow">UNFOLD · COMMERCIAL STUDIO</p>
    <h1>{partner?'Partner studio':'Monetization desk'}</h1>
    <p className="muted">Simulated commercial activity · INR amounts below are in paise.</p>
   </div>
   {!logout&&<span className="u-location">{partner?'Partner':'Commercial admin'}</span>}
  </header>
  {err&&<p className="u-alert" role="alert">{err}</p>}
  {partner?<>
   <div className="kpi-grid">
    <div className="kpi-card"><span>Settled payouts</span><strong>{inr(data.settled)}</strong><small>Completed visits (simulated)</small></div>
    <div className="kpi-card"><span>Experiences</span><strong>{data.listings?.length||0}</strong><small>{(data.listings||[]).filter((l:Row)=>l.published).length} published</small></div>
    <div className="kpi-card"><span>Active bookings</span><strong>{(data.bookings||[]).filter((b:Row)=>b.status==='confirmed').length}</strong><small>{data.slots?.length||0} open slots</small></div>
    <div className="kpi-card"><span>Reverse requests</span><strong>{data.requests?.length||0}</strong><small>{data.groupOffers?.length||0} group offers</small></div>
   </div>

   <div className="biz-grid-2">
    <section className="paper">
     <h2>Simulated settlement summary</h2>
     <p className="muted">Completed visit payouts · <strong>{inr(data.settled)}</strong></p>
     {!data.bookings?.length?<p className="muted">No confirmed or completed bookings yet.</p>:data.bookings.map((b:Row)=><div className="ledger-row" key={b.id}>
      <span><strong>{b.title}</strong><small>{fmt(b.starts_at)} IST · {inr(b.payout)}</small></span>
      <span className="biz-row-actions"><span className={`status-pill ${b.status}`}>{b.status}</span>{b.status==='confirmed'&&<button type="button" onClick={()=>action('/business/bookings/'+b.id+'/cancel')}>Cancel &amp; refund</button>}</span>
     </div>)}
     <div className="biz-divider">
      <h3>Validate Date Pass QR</h3>
      <Editor label="Redeem ticket" grid={false} done="Ticket redeemed. Visit marked completed." fields={[['ticket','Ticket UUID']]} save={r=>save('/business/redeem/'+encodeURIComponent(String(r.ticket).trim()))}/>
     </div>
    </section>

    <section className="paper">
     <h2>New experience</h2>
     <p className="muted">Submissions require commercial admin approval before appearing in DateLab.</p>
     <Editor label="Submit for approval" fields={[['title','Title'],['category','Category'],['location','Area in Bengaluru'],['description','Experience description'],['minutes','Duration (minutes)','number'],['price','Exclusive price (paise)','number'],['payout','Provider payout (paise)','number'],['limit','Maximum Seed discount','number'],['accessible','Step-free accessible venue','checkbox',true,true]]} save={r=>save('/business/listings',r)}/>
    </section>
   </div>

   <section className="paper">
    <h2>Your experiences &amp; inventory</h2>
    {data.listings?.map((l:Row)=><details className="biz-subdetail" key={l.id}>
     <summary><span>{l.title}</span><span className={`status-pill ${l.published?'confirmed':'pending'}`}>{l.published?'Published':'Awaiting approval'}</span></summary>
     <div className="biz-detail-body">
      <Editor label="Update listing for reapproval" fields={[...(['title','category','location','description','minutes','price','payout','limit'].map((k,i)=>[k,k,i<4?'text':'number',k==='limit'?l.listing_limit:l[k]]) as Field[]),['accessible','Step-free accessible venue','checkbox',l.accessible,true]]} save={r=>save('/business/listings/'+l.id+'/edit',r)}/>
      <div className="biz-grid-2">
       <div className="biz-subbox">
        <h3>Add slot or Unfold Drop</h3>
        <Editor label="Add slot or Drop" fields={[['starts','Visit starts (local time)','datetime-local'],['deadline','Book before (local time)','datetime-local'],['capacity','Available pairs','number',2],['dropPrice','Drop price in paise (0 for standard)','number',0]]} save={r=>save('/business/listings/'+l.id+'/slots',{...r,dropPrice:r.dropPrice||null})}/>
       </div>
       <div className="biz-subbox">
        <h3>Group Unlock offer</h3>
        <Editor label="Create group offer" fields={[['threshold','Minimum pairs','number',5],['price','Group price in paise','number'],['deadline','Commit by','datetime-local']]} save={r=>save('/planning/groups',{...r,experience:l.id})}/>
       </div>
      </div>
      <div className="biz-row-actions">
       <label className="biz-upload">Upload image (JPEG/PNG)<input type="file" accept="image/png,image/jpeg" onChange={e=>{const file=e.target.files?.[0];if(file){const f=new FormData();f.set('file',file);void save('/business/listings/'+l.id+'/image',f).catch(e=>setErr(e.message));}}}/></label>
       <button type="button" onClick={()=>action('/business/listings/'+l.id+'/sponsor')}>Request sponsored placement</button>
      </div>
     </div>
    </details>)}
   </section>

   {data.groupOffers?.length>0&&<details className="paper"><summary>Active group offers · {data.groupOffers.length}</summary>{data.groupOffers.map((g:Row)=><div className="ledger-row" key={g.id}><span>{g.title}<small>{g.pairs}/{g.threshold} paid pairs · {g.state} · closes {fmt(g.deadline)} IST</small></span><strong>{inr(g.price)}</strong><button type="button" onClick={()=>{if(confirm('Cancel this group and refund every outstanding booking?'))action('/business/groups/'+g.id+'/cancel');}}>Cancel group &amp; refund</button></div>)}</details>}
   <details className="paper"><summary>Available slot IDs · {data.slots?.length||0}</summary>{data.slots?.map((s:Row)=><div className="ledger-row" key={s.id}><span>#{s.id} · {s.title}</span><small>{fmt(s.starts_at)} IST</small></div>)}</details>
   {data.requests?.length>0&&<section className="paper"><h2>Reverse booking requests</h2>{data.requests.map((r:Row)=><details className="biz-subdetail" key={r.id}><summary><span>{r.category} · {r.location} · {r.preferred}</span><strong>Budget {inr(r.budget)}</strong></summary><div className="biz-detail-body"><p className="muted">{r.requirements}</p><Editor label="Submit offer" fields={[['slot','Available slot ID','number'],['price','Offer in paise','number'],['inclusions','Package inclusions']]} save={v=>save('/planning/requests/'+r.id+'/bid',v)}/></div></details>)}</section>}
  </>:<>
   <div className="kpi-grid">
    <div className="kpi-card"><span>Verified members</span><strong>{acct.email_verified||0} / {acct.registered||0}</strong><small>{acct.mobile_verified||0} OneID mobile verified</small></div>
    <div className="kpi-card"><span>Outstanding Seeds</span><strong>{wal.outstanding||0}</strong><small>{wal.welcome_issued||0} welcome · {wal.purchased||0} purchased</small></div>
    <div className="kpi-card"><span>Gross DateLab value</span><strong>{inr(book.gross_value_paise)}</strong><small>Commission {inr(book.commissions_paise)}</small></div>
    <div className="kpi-card"><span>Net contribution</span><strong>{inr(book.contribution_paise)}</strong><small>Recharges {inr(wal.recharge_receipts_paise)}</small></div>
   </div>

   <div className="biz-metrics-grid">
    {[['accounts','Accounts'],['wallet','Wallet'],['bookings','Bookings']].map(([k,title])=><section className="paper biz-metric-card" key={k}>
     <h2>{title}</h2>
     {Object.entries(data[k]||{}).map(([label,value])=><div className="ledger-row" key={label}>
      <span>{label.replaceAll('_',' ')}</span>
      <strong>{label.endsWith('_paise')?`${String(value)} (${inr(Number(value))})`:String(value)}</strong>
     </div>)}
    </section>)}
   </div>

   <details className="paper"><summary>Prices &amp; contribution limits</summary>
    <div className="biz-grid-2">
     <div><h3>Feature pricing (Seeds)</h3>{data.features?.map((f:Row)=><Editor key={f.feature} grid={false} label="Update cost" fields={[['seeds',f.feature.replaceAll('_',' ')+' · '+f.uses+' uses','number',f.seeds]]} save={r=>save('/business/prices/'+f.feature,r)}/>)}</div>
     <div><h3>Recharge packages</h3>{data.packages?.map((p:Row)=><Editor key={p.name} label={'Update '+p.name} fields={[['seeds','Seeds','number',p.seeds],['paise','Price (paise)','number',p.paise]]} save={r=>save('/business/packages/'+p.name,r)}/>)}</div>
    </div>
    {data.rules&&<div className="biz-divider"><h3>Discount &amp; margin rules</h3><Editor label="Update redemption limits" fields={['percent','minimum','contribution','fees','promo_days','partner_allowance'].map(k=>[k,k.replaceAll('_',' '),'number',data.rules[k]])} save={r=>save('/business/rules',{...r,promoDays:r.promo_days,partnerAllowance:r.partner_allowance})}/></div>}
   </details>

   <details className="paper"><summary>Approvals, listings &amp; risk signals</summary>
    {apps.length>0&&<div className="biz-subbox"><h3>Partner applications</h3>{apps.map(a=><div className="ledger-row" key={a.owner}><span>{a.studio}</span><button type="button" onClick={()=>action('/business/applications/'+a.owner)}>Approve partner</button></div>)}</div>}
    {data.reviews?.length>0&&<div className="biz-subbox"><h3>Verification review requests</h3>{data.reviews.map((r:Row)=><div className="ledger-row" key={r.owner}><span>Account #{r.owner}</span><button type="button" onClick={()=>action('/business/review/'+r.owner)}>Mark reviewed</button></div>)}</div>}
    {data.risk?.length>0&&<div className="biz-subbox"><h3>Risk signal counts</h3>{data.risk.map((r:Row)=><div className="ledger-row" key={r.reason}><span>{r.reason}</span><strong>{r.count}</strong></div>)}</div>}
    {data.recentRisk?.length>0&&<div className="biz-subbox"><h3>Recent risk signals</h3>{data.recentRisk.map((r:Row,i:number)=><div className="ledger-row" key={i}><span>Account #{r.owner??'deleted'} · {r.reason}</span><small>{fmt(r.created_at)} IST</small></div>)}</div>}
    <h3>DateLab listings ({data.listings?.length||0})</h3>
    {data.listings?.map((l:Row)=><div className="ledger-row" key={l.id}><span>#{l.id} {l.title}</span><span className="biz-row-actions"><span className={`status-pill ${l.published?'confirmed':'pending'}`}>{l.published?'Published':'Draft'}</span><button type="button" onClick={()=>action('/business/publish/'+l.id+'?enabled='+!l.published)}>{l.published?'Unpublish':'Approve listing'}</button></span></div>)}
   </details>

   <div className="biz-grid-2">
    <section className="paper">
     <h2>Acquisition &amp; referrals</h2>
     <p className="muted">{data.referrals?.referred||0} referred signups · {data.referrals?.activated||0} rewarded activations</p>
     {data.sources?.map((s:Row)=><div className="ledger-row" key={s.campaign}><span>{s.campaign}</span><small>{s.signups} signups · {s.verified} verified · {s.converted} booked</small></div>)}
     {data.referralPolicy&&<div className="biz-divider"><Editor label="Set referral rewards" fields={[['seeds','Reward in Seeds','number',data.referralPolicy.seeds],['maximum','Maximum rewards per inviter','number',data.referralPolicy.maximum]]} save={r=>save('/business/referral-policy',r)}/></div>}
    </section>

    <section className="paper">
     <h2>Sponsored experiences</h2>
     {data.sponsorship?.map((r:Row)=><div className="ledger-row" key={r.id}><span>Placement requested · #{r.id} {r.title}</span><small>{r.name}</small></div>)}
     {data.campaigns?.map((c:Row)=><div className="ledger-row" key={c.id}>
      <span><strong>{c.title}</strong><small>{fmt(c.starts_at)} – {fmt(c.ends_at)} IST · {c.impressions} views · {c.clicks} clicks · {c.impressions?(c.clicks*100/c.impressions).toFixed(1):0}% CTR · {c.bookings} bookings · {inr(c.revenue_paise)}</small></span>
      <button type="button" onClick={()=>action('/business/campaigns/'+c.id+'?enabled='+!c.enabled)}>{c.enabled?'Pause campaign':'Resume campaign'}</button>
     </div>)}
     <div className="biz-divider"><h3>Create campaign</h3><Editor label="Create campaign" fields={[['experience','Listing ID','number'],['title','Campaign title'],['starts','Starts','datetime-local'],['ends','Ends','datetime-local'],['frequency','Daily cap','number',2],['clickPaise','Demo paise per click','number',150]]} save={r=>save('/business/campaigns',r)}/></div>
    </section>
   </div>

   <details className="paper"><summary>Simulated partner-funded visit rewards</summary><div className="biz-grid-2">{data.providers?.map((p:Row)=><div className="biz-subbox" key={p.id}><h3>{p.name}</h3><Editor label={'Set funding for '+p.name} fields={[['budget','Funded Seed budget ('+p.issued+' already issued)','number',p.budget],['perVisit','Seed reward per completed visit','number',p.per_visit]]} save={r=>save('/business/funding/'+p.id,r)}/></div>)}</div></details>
   <details className="paper"><summary>Verify a matching public package</summary><Editor label="Save comparison" fields={[['id','Experience ID','number'],['price','Verified public price in paise','number'],['source','Comparison source'],['details','Matching dates, inclusions and package details']]} save={r=>save('/business/listings/'+r.id+'/comparison',r)}/></details>
  </>}
 </section>;

 if(!logout)return content;
 return <div className="unfold-app">
  <header className="u-header">
   <span className="u-brand"><UnfoldMark size={28}/>unfold<span>.</span></span>
   <div className="u-header-right">
    <span className="u-location">{partner?'Partner studio':'Monetization desk'}</span>
    <button type="button" className="secondary biz-signout" onClick={logout}><LogOut size={16}/> Sign out</button>
   </div>
  </header>
  <main className="u-main">{content as ReactNode}</main>
  <footer className="u-footer"><span className="u-brand"><UnfoldMark size={22}/>unfold<span>.</span></span><p>Find someone. Experience together. Remember forever.</p><span>Bengaluru · Commercial Demo</span></footer>
 </div>;
}
export function PlanningTools({pair,onOpenExperience}:{pair:number;onOpenExperience?:(experienceId:number)=>void}){
 const [recommend,setRecommend]=useState<Row[]>([]),[groups,setGroups]=useState<Row[]>([]),[requests,setRequests]=useState<Row[]>([]),[note,setNote]=useState('');
 async function load(){setGroups(await api('/planning/groups'+(pair>0?'?conversation='+pair:'')));setRequests(await api('/planning/requests'));}
 useEffect(()=>{setRecommend([]);load().catch(e=>setNote(e.message));},[pair]);
 return <details className="paper"><summary>Mutual preferences, group dates &amp; custom offers</summary>
 {pair>0&&<><h2>Private preferences</h2><p>Both budgets, categories, areas, dates and step-free needs must fit. Only matching experiences are revealed.</p>
 <Editor label="Save & find overlaps" fields={[['category','Category (Any for all)','text','Any'],['area','Area (Any for all)','text','Any'],['budget','Maximum budget in ₹ (0 for any)','number',0],['day','Preferred date (optional)','date','',true],['access','Access preference (step-free or any)','text','any'],['hourStart','Earliest hour (IST)','number',0],['hourEnd','Latest hour (IST)','number',23],['travelKm','Maximum km from central Bengaluru','number',40],['activity','Activity keyword or Any','text','Any'],['venue','Venue preference (public or any)','text','public']]} save={async r=>{await api('/planning/'+pair+'/preferences','POST',{...r,budget:r.budget*100,category:r.category==='Any'?'':r.category,area:r.area==='Any'?'':r.area,stepFree:r.access==='step-free',publicOnly:r.venue==='public',activity:r.activity==='Any'?'':r.activity});const recs=await api('/planning/'+pair+'/recommendations');setRecommend(recs);setNote(recs.length?`Found ${recs.length} overlapping experience${recs.length>1?'s':''}.`:'Preferences saved. Matches appear once both people enter overlapping preferences.');}}/>{recommend.map(r=><div className="ledger-row" key={r.id}><span>{r.title}</span>{onOpenExperience&&<button type="button" onClick={()=>onOpenExperience(r.id)}>Open in DateLab</button>}</div>)}</>}
 <h2>Name your date</h2><p>Compare replies below. When you and your connection like the offered experience, select its offered slot. Checkout applies your eligible price.</p><Editor label="Request provider offers" fields={[['category','Activity category'],['location','Area'],['budget','Budget for two (₹)','number'],['preferred','Preferred day','date'],['requirements','Requirements visible to providers']]} save={async r=>{await api('/planning/requests','POST',{...r,budget:r.budget*100});await load();}}/>
 {requests.map(r=><div className="ledger-row-block" key={r.id}><strong>{r.category} · {r.preferred}</strong>{!r.offers.length&&<p>Awaiting offers.</p>}{r.offers.map((o:Row)=><div className="ledger-row" key={o.name}><span>{o.name} · {o.title} · ₹{o.price/100} · {o.inclusions} · {o.location} · {fmt(o.starts_at)} IST</span>{onOpenExperience&&<button type="button" onClick={()=>onOpenExperience(o.experience)}>View slots</button>}</div>)}</div>)}
 <h2>Group Unlock</h2><p>Both people first select the offer, then book an eligible slot. Each fully paid booking counts as one pair. Tickets are issued when the minimum is reached. If the deadline passes first, all payments and Seeds are returned.</p>{!groups.length&&<p>No open group offers.</p>}{groups.map(g=><div className="ledger-row" key={g.id}><span>{g.title} · ₹{g.price/100} · {g.pairs}/{g.threshold} paid pairs{g.state==='unlocked'?' · Unlocked':''} · closes {fmt(g.deadline)} IST</span><span>{pair>0&&(g.committed?<button type="button" onClick={()=>onOpenExperience?.(g.experience)}>View experience</button>:<button type="button" onClick={()=>void api('/planning/groups/'+g.id+'/'+pair,'POST').then(load).catch(e=>setNote(e.message))}>Select group offer</button>)}</span></div>)}<p role="status">{note}</p></details>;
}
