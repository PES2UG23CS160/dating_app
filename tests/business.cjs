const assert=require('node:assert/strict');
module.exports=async function business({api,denied,browser,base,pass,author,peer,conversation}){
 const partner=await browser.newContext(),admin=await browser.newContext(),ira=await browser.newContext(),nikhil=await browser.newContext();
 try{
  await api(partner,'/auth/demo/business/partner','POST');
  await api(admin,'/auth/demo/business/demo_admin','POST');
  await denied(partner,'/business/admin');await denied(partner,'/lists');await denied(partner,'/conversations/'+conversation+'/messages');
  const studio=await api(partner,'/business/partner'),desk=await api(admin,'/business/admin');
  assert.ok(studio.listings.length);assert.ok(desk.features.length>=4);
  const dashboard=await admin.newPage();await dashboard.setViewportSize({width:1280,height:900});await dashboard.goto(base);await dashboard.getByRole('heading',{name:'Monetization desk'}).waitFor();await dashboard.getByText('recharge receipts paise').waitFor();await dashboard.screenshot({path:'output/monetization-desk-desktop.png',fullPage:true});
  const inventory=await partner.newPage();await inventory.setViewportSize({width:1280,height:900});await inventory.goto(base);await inventory.getByRole('heading',{name:'Partner studio'}).waitFor();await inventory.screenshot({path:'output/partner-studio-desktop.png',fullPage:true});
  await api(ira,'/auth/demo/dates/Ira','POST');await api(nikhil,'/auth/demo/dates/Nikhil','POST');
  const empty=await api(nikhil,'/seeds');assert.equal(empty.balances.promotional||0,0);
  await denied(nikhil,'/lists/advanced?acceptedSeeds=25','POST');
  const app=await ira.newPage();await app.setViewportSize({width:390,height:844});await app.goto(base);await app.getByRole('button',{name:'DateLab',exact:true}).click();
  await app.getByRole('heading',{name:'Two cups on the wheel'}).waitFor();
  await app.screenshot({path:'output/datelab-mobile.png'});assert.equal(await app.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);
  await app.getByLabel('Search title or area').fill('Two cups');
  await app.getByRole('button',{name:'View slots',exact:true}).click();await app.getByLabel('Available slots (IST)').waitFor();
  await app.getByRole('button',{name:/^\d+ Seeds$/}).click();await app.getByRole('heading',{name:'Wallet activity'}).waitFor();await app.screenshot({path:'output/seed-wallet-mobile.png'});
  pass('Partner and commercial administrator UI, private-data restrictions, catalogue details, wallet and insufficient balance');

  const mine=studio.listings[0],starts=new Date(Date.now()+86400000),deadline=new Date(Date.now()+24000);
  await api(partner,'/business/listings/'+mine.id+'/slots','POST',{starts:starts.toISOString(),deadline:deadline.toISOString(),capacity:1,dropPrice:null});
  const slot=(await api(ira,'/datelab/'+mine.id+'/slots')).find(s=>Math.abs(new Date(s.starts_at)-starts)<1000);
  const pair=(await api(ira,'/lists')).lists[0].conversation;
  async function proposal(a,b,c){
   await api(a,'/datelab/'+mine.id+'/interest/'+c,'POST');await api(b,'/datelab/'+mine.id+'/interest/'+c,'POST');
   return api(a,'/datelab/proposals','POST',{conversation:c,slot:slot.id,quotedPrice:slot.price,seeds:0,split:true});
  }
  const proposals=await Promise.all([proposal(ira,nikhil,pair),proposal(author.ctx,peer.ctx,conversation)]);
  const contenders=[nikhil,peer.ctx];
  const results=await Promise.all(contenders.map(async(ctx,i)=>{const csrf=await api(ctx,'/csrf');const r=await ctx.request.post(base+'/api/datelab/bookings/'+proposals[i]+'/confirm',{headers:{'X-XSRF-TOKEN':csrf.token}});return r.status();}));
  assert.deepEqual([...results].sort(),[200,409]);
  const winner=results.indexOf(200),payer=[ira,author.ctx][winner],booking=proposals[winner];
  await api(payer,'/datelab/bookings/'+booking+'/pay','POST');
  let state;
  for(let n=0;n<35;n++){state=(await api(payer,'/datelab/bookings')).find(b=>b.id===booking);if(state.status==='expired')break;await new Promise(r=>setTimeout(r,1600));}
  assert.equal(state.status,'expired');assert.equal(state.paid,false);
  pass('Two connected pairs race for the last slot. Expiration reverses the first split payment');
  const provider=(await api(admin,'/business/commercial-metrics')).providers.find(p=>p.name==='Paper Fig Studio');
  await api(admin,'/business/funding/'+provider.id,'POST',{budget:provider.issued+5,perVisit:5});
  const visit=new Date(Date.now()+18000);
  await api(partner,'/business/listings/'+mine.id+'/slots','POST',{starts:visit.toISOString(),deadline:new Date(+visit-2000).toISOString(),capacity:1,dropPrice:null});
  const soon=(await api(author.ctx,'/datelab/'+mine.id+'/slots')).find(s=>Math.abs(new Date(s.starts_at)-visit)<1000);
  const id=await api(author.ctx,'/datelab/proposals','POST',{conversation,slot:soon.id,quotedPrice:soon.price,seeds:0,split:false});
  const ref='/datelab/bookings/'+id;await api(peer.ctx,ref+'/confirm','POST');await api(author.ctx,ref+'/pay','POST');
  const confirmed=(await api(author.ctx,'/datelab/bookings')).find(r=>r.id===id);
  await denied(author.ctx,ref+'/review?stars=4','POST');
  await new Promise(resolve=>setTimeout(resolve,Math.max(0,+visit-Date.now()+300)));
  await api(partner,'/business/redeem/'+confirmed.ticket,'POST');await denied(partner,'/business/redeem/'+confirmed.ticket,'POST');
  await api(author.ctx,ref+'/review?stars=4','POST');assert.equal((await api(author.ctx,'/seeds')).balances.partner,5);
  const campStarts=new Date(Date.now()-60000).toISOString(),campEnds=new Date(Date.now()+3600000).toISOString();
  await api(admin,'/business/campaigns','POST',{experience:mine.id,title:'Verified studio promo',starts:campStarts,ends:campEnds,frequency:2,clickPaise:200});
  const createdCamp=(await api(admin,'/business/admin')).campaigns.find(c=>c.title==='Verified studio promo');
  assert.ok(createdCamp);
  await api(admin,'/business/campaigns/'+createdCamp.id+'?enabled=false','POST');
  pass('Full payment, ticket fulfillment, single partner-funded reward, campaign management and completed-visit review');
  const regular=(await api(author.ctx,'/datelab/'+mine.id+'/slots')).find(s=>!s.drop_price&&new Date(s.starts_at)>Date.now()+2*86400000);
  await api(partner,'/planning/groups','POST',{experience:mine.id,threshold:2,price:regular.price-100,deadline:new Date(Date.now()+600000).toISOString()});
  const group=(await api(ira,'/planning/groups')).filter(g=>g.experience===mine.id).sort((a,b)=>b.id-a.id)[0];
  for(const [ctx,c] of [[ira,pair],[nikhil,pair],[author.ctx,conversation],[peer.ctx,conversation]])await api(ctx,'/planning/groups/'+group.id+'/'+c,'POST');
  const quotePath='/datelab/quote/'+regular.id+'?conversation='+conversation;
  assert.equal((await api(author.ctx,quotePath)).price,regular.price-100);
  async function groupBooking(ctx,guest,c,gid,price){
   const id=await api(ctx,'/datelab/proposals','POST',{conversation:c,slot:regular.id,groupId:gid,quotedPrice:price,seeds:1,split:false});
   const path='/datelab/bookings/'+id;
   await api(guest,path+'/confirm','POST');await api(ctx,path+'/pay','POST');await api(ctx,path+'/pay','POST');return id;
  }
  const balance=async ctx=>Object.values((await api(ctx,'/seeds')).balances).reduce((a,b)=>a+b,0);
  const before=await balance(ira);
  const first=await groupBooking(ira,nikhil,pair,group.id,regular.price-100);
  const mineBooking=async(ctx,id)=>(await api(ctx,'/datelab/bookings')).find(b=>b.id===id);
  assert.equal((await mineBooking(ira,first)).status,'group_pending');assert.equal((await mineBooking(ira,first)).ticket,null);
  assert.equal((await api(ira,'/planning/groups')).find(g=>g.id===group.id).pairs,1);
  const second=await groupBooking(author.ctx,peer.ctx,conversation,group.id,regular.price-100);
  assert.ok((await mineBooking(ira,first)).ticket);assert.ok((await mineBooking(author.ctx,second)).ticket);
  await api(partner,'/business/groups/'+group.id+'/cancel','POST');await api(partner,'/business/groups/'+group.id+'/cancel','POST');
  assert.equal((await mineBooking(ira,first)).paid,false);assert.equal((await mineBooking(author.ctx,second)).status,'cancelled');assert.equal(await balance(ira),before);
  pass('Fully paid pairs unlock tickets atomically; cancelling the group reverses payments and Seeds');
  const expiryPrice=regular.price-150;
  await api(partner,'/planning/groups','POST',{experience:mine.id,threshold:3,price:expiryPrice,deadline:new Date(Date.now()+16000).toISOString()});
  const expiring=(await api(ira,'/planning/groups')).filter(g=>g.price===expiryPrice).sort((a,b)=>b.id-a.id)[0];
  for(const ctx of [ira,nikhil])await api(ctx,'/planning/groups/'+expiring.id+'/'+pair,'POST');
  const held=await groupBooking(ira,nikhil,pair,expiring.id,expiryPrice);
  assert.equal((await mineBooking(ira,held)).status,'group_pending');
  for(let n=0;n<32&&(await mineBooking(ira,held)).status==='group_pending';n++)await new Promise(r=>setTimeout(r,1500));
  const expired=await mineBooking(ira,held);assert.equal(expired.status,'expired');assert.equal(expired.paid,false);assert.equal(await balance(ira),before);
  pass('Group deadline automatically releases held inventory, refunds payment and restores the original credit lot');
  const preferred=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Kolkata',year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date(regular.starts_at));
  await api(author.ctx,'/planning/requests','POST',{category:'Pottery',location:'Bengaluru',budget:regular.price,preferred,requirements:'Two seats'});
  const request=(await api(author.ctx,'/planning/requests'))[0];
  await api(partner,'/planning/requests/'+request.id+'/bid','POST',{slot:regular.id,price:regular.price-200,inclusions:'Materials for two'});
  const offer=await api(author.ctx,quotePath);assert.equal(offer.price,regular.price-200);assert.equal(offer.offer,'Provider offer');
  const custom=await api(author.ctx,'/datelab/proposals','POST',{conversation,slot:regular.id,quotedPrice:offer.price,seeds:0,split:false});
  await api(peer.ctx,'/datelab/bookings/'+custom+'/confirm','POST');await api(author.ctx,'/datelab/bookings/'+custom+'/pay','POST');await api(author.ctx,'/datelab/bookings/'+custom+'/cancel','POST');
  pass('Group threshold unlocks a quote, private provider bid wins on price and settles through mutual checkout');
 }finally{await Promise.all([partner,admin,ira,nikhil].map(c=>c.close()));}
};
