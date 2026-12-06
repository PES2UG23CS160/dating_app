const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const base=process.env.UNFOLD_URL||'http://localhost:5173';
const mail=process.env.MAIL_URL||'http://localhost:8025';
const results=[];
function pass(name){results.push(name);console.log('PASS '+name);}
const uuid=()=>crypto.randomUUID();
const entry=(item,note='')=>({item,note,clientId:uuid(),acceptedSeeds:20});
async function api(ctx,path,method='GET',data,expected=200){
 if(path==='/lists/invitations'&&method==='POST')data={acceptedSeeds:30,clientId:uuid(),...data};
 await new Promise(r=>setTimeout(r,300));
 const csrf=method==='GET'?null:await (await ctx.request.get(base+'/api/csrf')).json();
 const r=await ctx.request.fetch(base+'/api'+path,{method,data,headers:csrf?{'X-XSRF-TOKEN':csrf.token}:{}});
 const text=await r.text();assert.equal(r.status(),expected,`${method} ${path}: ${text}`);return text?JSON.parse(text):{};
}
async function denied(ctx,path,method='GET',data){await new Promise(r=>setTimeout(r,300));const csrf=method==='GET'?null:await(await ctx.request.get(base+'/api/csrf')).json();const r=await ctx.request.fetch(base+'/api'+path,{method,data,headers:csrf?{'X-XSRF-TOKEN':csrf.token}:{}});assert.ok([401,403,404,409,410].includes(r.status()),`${path} should deny, got ${r.status()}: ${await r.text()}`);}
(async()=>{
 fs.mkdirSync('output',{recursive:true});
 const browser=await chromium.launch({executablePath:'/usr/bin/chromium',slowMo:180,args:['--no-sandbox','--unsafely-treat-insecure-origin-as-secure=http://frontend']});
 const errors=[];
 const a=await browser.newContext({viewport:{width:390,height:844}}),d=await browser.newContext({viewport:{width:390,height:844}});
 const ap=await a.newPage(),dp=await d.newPage();for(const p of [ap,dp])p.on('pageerror',e=>errors.push(e.message));
 const normal=[];
 try{
 await ap.goto(base);await ap.screenshot({path:'output/welcome-mobile.png',fullPage:true});await ap.getByRole('button',{name:'Try as Ananya',exact:true}).click();await ap.getByRole('button',{name:'Reset demo',exact:true}).waitFor();
 await api(a,'/demo/reset','POST',{});await ap.reload();
 async function fundDemoIfNeeded(ctx){const w=await api(ctx,'/seeds');if(Object.values(w.balances).reduce((a,b)=>a+b,0)<100){const o=await api(ctx,'/seeds/orders','POST',{pack:'Growth',requestId:uuid()});await api(ctx,'/seeds/orders/'+o.id+'/simulate?success=true','POST');}}
 await fundDemoIfNeeded(a);
 await dp.goto(base);await dp.getByRole('button',{name:'Try as Dev',exact:true}).click();await dp.getByRole('button',{name:'Reset demo',exact:true}).waitFor();
 await fundDemoIfNeeded(d);
 await ap.getByRole('button',{name:'My invitations',exact:true}).click();await ap.getByRole('button',{name:/Post invitation/}).click();await ap.getByText('Private replies · 0').waitFor();
 await dp.getByRole('button',{name:'Refresh invitations',exact:false}).click();await dp.getByRole('button',{name:'Add the first track',exact:true}).waitFor();
 await dp.screenshot({path:'output/discovery-mobile.png',fullPage:true});
 assert.equal(await dp.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);
 await dp.getByRole('button',{name:'Add the first track',exact:true}).click();await dp.getByLabel('Track',{exact:true}).fill('Iktara');await dp.getByLabel('A little note',{exact:false}).fill('For the bus window just after it stops raining.');await dp.getByRole('button',{name:'Send the first track',exact:true}).click();await dp.getByText('Your contribution is sent, privately.',{exact:false}).waitFor();
 await ap.getByRole('button',{name:'My invitations',exact:true}).click();await ap.getByRole('button',{name:'Add track two & match',exact:true}).click();await ap.getByLabel('Track',{exact:true}).fill('Mungaru Maleye');await ap.getByLabel('A little note',{exact:false}).fill('I’m keeping the clouds for one more track.');await ap.getByRole('button',{name:/Add track two & match · 20 Seeds/}).click();await ap.getByRole('button',{name:'Open our list',exact:false}).waitFor();
 await dp.getByRole('button',{name:'Our lists',exact:true}).click();await dp.getByRole('button',{name:'Open our list',exact:false}).click();await dp.getByRole('heading',{name:'Iktara',exact:true}).waitFor();await dp.getByRole('heading',{name:'Mungaru Maleye',exact:true}).waitFor();
 const shared=(await api(d,'/lists')).lists[0];const list=await api(d,'/lists/'+shared.id);const aid=(await api(a,'/me')).id,did=(await api(d,'/me')).id;
 assert.deepEqual(list.entries.map(e=>[e.item,e.author]),[['Iktara',did],['Mungaru Maleye',aid]]);
 assert.equal(list.entries[0].note,'For the bus window just after it stops raining.');assert.equal(list.entries[1].note,'I’m keeping the clouds for one more track.');
 await dp.getByLabel('Track',{exact:true}).fill('Baarishein');await dp.getByLabel('A little note',{exact:false}).fill('For the walk home.');await dp.getByRole('button',{name:'Add track 3',exact:true}).click();await dp.getByRole('heading',{name:'Baarishein',exact:true}).waitFor();
 await dp.getByRole('button',{name:/Unlock chat for both/}).click();
 await dp.getByLabel('Message',{exact:true}).fill('What does Mungaru Maleye remind you of?');await dp.getByRole('button',{name:'Send message',exact:false}).click();await dp.getByText('What does Mungaru Maleye remind you of?',{exact:true}).waitFor();
 assert.equal(Number((await api(d,'/lists')).lists[0].unread_count),0);
 const unread=(await api(a,'/lists')).lists[0];assert.equal(Number(unread.unread_count),1);assert.equal(unread.last_message,'What does Mungaru Maleye remind you of?');
 await ap.reload();await ap.getByRole('button',{name:'Our lists',exact:true}).click();await ap.getByRole('button',{name:'Open our list',exact:false}).click();await ap.getByRole('heading',{name:'Baarishein',exact:true}).waitFor();await ap.getByText('What does Mungaru Maleye remind you of?',{exact:true}).waitFor();
 assert.equal(Number((await api(a,'/lists')).lists[0].unread_count),0);
 await ap.screenshot({path:'output/shared-list-mobile.png',fullPage:true});await ap.setViewportSize({width:1440,height:1000});await ap.screenshot({path:'output/shared-list-desktop.png',fullPage:true});assert.equal(await ap.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);
 ap.once('dialog',dialog=>dialog.accept());await ap.getByRole('button',{name:'Unmatch',exact:true}).click();await ap.getByText('CONNECTION ENDED',{exact:true}).waitFor();await denied(d,'/lists/'+shared.id);await denied(a,'/conversations/'+shared.conversation+'/messages');
 pass('Two independent Chromium sessions: post → reply → two attributed entries → third track → chat → refresh → unmatch closes list and chat; mobile and desktop overflow checks');
 async function member(name,gender,interestedIn,fixedEmail,referral=null,fixedPhone=null){const ctx=await browser.newContext();normal.push(ctx);const email=fixedEmail||`${name.toLowerCase()}-${Date.now()}-${Math.random().toString(16).slice(2)}@example.test`;await api(ctx,'/auth/register','POST',{email,password:'Test-only-password-912!',birthDate:'2000-01-01',referral},201);await denied(ctx,'/lists/invitations','POST',{theme:'music',description:'Must verify first'});
 let token;for(let retry=0;retry<20&&!token;retry++){const box=await(await fetch(mail+'/api/v1/messages')).json();const msg=box.messages.find(m=>m.To.some(t=>t.Address===email));if(msg){const body=await(await fetch(mail+'/api/v1/message/'+msg.ID)).json();token=(body.Text||'').match(/verify=([a-f0-9-]+)/)?.[1];}if(!token)await new Promise(r=>setTimeout(r,250));}assert.ok(token,'verification email delivered');await api(ctx,'/auth/verify','POST',{token});await api(ctx,'/me/consent','POST',{adult:true,accepted:true,version:'pilot-v1'});
 const profile={name,birthDate:'2000-01-01',city:'Bengaluru',gender,interestedIn,minAge:22,maxAge:32,bio:'A fictional integration test profile.',prompt:'A walk',interests:'Music, food',photoUrl:'https://images.unsplash.com/photo-1500648767791-00dcc994a43e?w=200'};await api(ctx,'/me/profile','PUT',profile);const phone=fixedPhone||'+91'+String(Math.floor(Math.random()*9e9+1e9));const challenge=await api(ctx,'/seeds/challenge','POST',{phone});await api(ctx,'/seeds/verify','POST',{code:challenge.demoCode});return {ctx,profile,email,phone,id:(await api(ctx,'/me')).id};}
 const outsider=await member('TestOutsider','Nonbinary','Everyone');const referral=(await api(outsider.ctx,'/seeds')).referral;
 const author=await member('TestAuthor','Woman','Man',null,referral),first=await member('TestFirst','Man','Man'),second=await member('TestSecond','Man','Woman');
 assert.equal((await api(outsider.ctx,'/seeds')).balances.promotional,500);
 pass('Normal sign-up delivers email to Mailpit; unverified access denied; email verification and explicit dating consent work');
 await api(author.ctx,'/me/profile','PUT',{...author.profile,birthDate:'2015-01-01'},400);await denied(author.ctx,'/admin');await denied(outsider.ctx,'/lists/'+shared.id);await denied(outsider.ctx,'/demo/reset','POST',{});pass('Under-18 profile rejected; normal account cannot moderate, open unrelated private list, or reset demo');
 const inv=await api(author.ctx,'/lists/invitations','POST',{theme:'music',description:'Six songs for testing mutual preferences'});
 assert.ok(!(await api(first.ctx,'/lists/discover')).some(i=>i.id===inv.id));await denied(first.ctx,'/lists/invitations/'+inv.id+'/reply','POST',entry('One sided'));
 first.profile.interestedIn='Woman';await api(first.ctx,'/me/profile','PUT',first.profile);assert.ok((await api(first.ctx,'/lists/discover')).some(i=>i.id===inv.id));assert.ok(!(await api(d,'/lists/discover')).some(i=>i.id===inv.id));pass('One-sided preferences excluded and rejected server-side; compatible profiles included; demo and normal pools isolated');
 const r=await api(first.ctx,'/lists/invitations/'+inv.id+'/reply','POST',entry('Withdraw me'));await api(first.ctx,'/lists/replies/'+r.id+'/withdraw','POST',{});await denied(author.ctx,'/lists/replies/'+r.id+'/accept','POST',entry('Too late'));await api(author.ctx,'/lists/invitations/'+inv.id+'/close','POST',{});pass('Withdrawal before acceptance prevents a match');
 const race=await api(author.ctx,'/lists/invitations','POST',{theme:'food',description:'Six dishes for a Bengaluru Sunday'});const r1=await api(first.ctx,'/lists/invitations/'+race.id+'/reply','POST',entry('Dosa')),r2=await api(second.ctx,'/lists/invitations/'+race.id+'/reply','POST',entry('Idli'));const e1=entry('Filter coffee'),e2=entry('Bisi bele bath');const csrf=await api(author.ctx,'/csrf');
 const accepted=await Promise.all([[r1,e1],[r2,e2]].map(async([r,e])=>{const response=await author.ctx.request.post(base+'/api/lists/replies/'+r.id+'/accept',{data:e,headers:{'X-XSRF-TOKEN':csrf.token}});return {status:response.status(),body:await response.json(),r,e};}));assert.deepEqual(accepted.map(x=>x.status).sort(),[200,409]);const win=accepted.find(x=>x.status===200),winner=win.r.id===r1.id?first:second;
 assert.equal((await api(author.ctx,'/lists')).lists.length,1);assert.equal((await api(author.ctx,'/lists/'+win.body.id)).entries.length,2);await api(author.ctx,'/lists/replies/'+win.r.id+'/accept','POST',win.e);assert.equal((await api(author.ctx,'/lists/'+win.body.id)).entries.length,2);pass('Simultaneous acceptance yields exactly one match; retry does not duplicate either initial entry');
 assert.equal((await api(outsider.ctx,'/seeds')).balances.promotional,515);
 await require('./commerce.cjs')({api,denied,author,peer:winner,outsider,connection:win.body.conversation,pass});
 await require('./business.cjs')({api,denied,browser,base,pass,author,peer:winner,conversation:win.body.conversation});
 await denied(outsider.ctx,'/lists/'+win.body.id);await denied(outsider.ctx,'/conversations/'+win.body.conversation+'/messages');await denied(author.ctx,'/lists/'+win.body.id+'/entries','POST',entry('Out of turn'));const third=entry('Ragi mudde');await api(winner.ctx,'/lists/'+win.body.id+'/entries','POST',third);await api(winner.ctx,'/lists/'+win.body.id+'/entries','POST',third);assert.equal((await api(winner.ctx,'/lists/'+win.body.id)).entries.length,3);await api(author.ctx,'/lists/'+win.body.id+'/entries','POST',entry('Pongal'));await api(winner.ctx,'/lists/'+win.body.id+'/entries','POST',entry('Vada'));await api(author.ctx,'/lists/'+win.body.id+'/entries','POST',entry('Payasam'));await denied(winner.ctx,'/lists/'+win.body.id+'/entries','POST',entry('Seventh'));await api(winner.ctx,'/conversations/'+win.body.conversation+'/unlock?acceptedSeeds=50','POST');await api(winner.ctx,'/conversations/'+win.body.conversation+'/messages','POST',{clientId:uuid(),body:'Chat still works after six.'});pass('Private list and chat reject unrelated account; alternating turns, entry retries, six-item limit and continued chat verified');
 await denied(outsider.ctx,'/conversations/'+win.body.conversation+'/read','POST',{});assert.equal(Number((await api(author.ctx,'/lists')).lists[0].unread_count),1);await api(author.ctx,'/conversations/'+win.body.conversation+'/read','POST',{});assert.equal(Number((await api(author.ctx,'/lists')).lists[0].unread_count),0);pass('Unread messages persist until opened and only a participant can mark them read');
 await api(author.ctx,'/conversations/'+win.body.conversation+'/sharing','POST',{enabled:true});await denied(winner.ctx,'/conversations/'+win.body.conversation+'/messages','POST',{clientId:uuid(),body:'Reach me at +91 98765 43210'});await api(winner.ctx,'/conversations/'+win.body.conversation+'/sharing','POST',{enabled:true});await api(winner.ctx,'/conversations/'+win.body.conversation+'/messages','POST',{clientId:uuid(),body:'Consented contact +91 98765 43210'});pass('Mutual-consent contact sharing requires both consents and lifts ContactGuard without extra charge');
 await api(winner.ctx,'/profiles/'+author.id+'/block','POST',{});await denied(author.ctx,'/lists/'+win.body.id);await denied(author.ctx,'/conversations/'+win.body.conversation+'/messages');const after=await api(author.ctx,'/lists/invitations','POST',{theme:'music',description:'After block'});assert.ok(!(await api(winner.ctx,'/lists/discover')).some(i=>i.id===after.id));await denied(winner.ctx,'/lists/invitations/'+after.id+'/reply','POST',entry('Blocked reply'));await api(winner.ctx,'/profiles/'+author.id+'/report','POST',{reason:'Test report after connection ended',messageId:null});pass('Blocking closes private access and future discovery/contact; reporting after connection ends works');
 await api(author.ctx,'/lists/pause','POST',{paused:true});assert.ok(!(await api((winner===first?second:first).ctx,'/lists/discover')).some(i=>i.id===after.id));await api(author.ctx,'/lists/pause','POST',{paused:false});pass('Paused author excluded from discovery');
 const mod=await member('TestModerator','Nonbinary','Everyone','unfold-moderator@example.test');
 await api(second.ctx,'/invitations/'+after.id+'/report','POST',{reason:'Test invitation moderation'});
 let queue=await api(mod.ctx,'/admin');const report=queue.reports.find(r=>r.invitation===after.id);assert.ok(report);
 await api(mod.ctx,'/admin/reports/'+report.id+'/hide','POST',{});assert.equal((await api(author.ctx,'/lists/mine')).invitations.find(i=>i.id===after.id).description,'[Hidden by moderator]');
 await api(mod.ctx,'/admin/accounts/'+author.id+'/suspend','POST',{enabled:true});await denied(author.ctx,'/me');await api(mod.ctx,'/admin/accounts/'+author.id+'/suspend','POST',{enabled:false});await api(author.ctx,'/auth/login','POST',{email:author.email,password:'Test-only-password-912!'});
 queue=await api(mod.ctx,'/admin');const safetyReport=queue.reports.find(r=>r.reason==='Test report after connection ended');assert.ok(safetyReport);await api(mod.ctx,'/admin/reports/'+safetyReport.id+'/resolve','POST',{});
 pass('Verified moderator reviews and hides reported content, dismisses report, suspends/restores account; suspension revokes sessions');
 assert.deepEqual(errors,[]);
pass('No browser JavaScript errors');
 await api(a,'/demo/reset','POST',{});assert.ok((await api(author.ctx,'/lists/mine')).invitations.length>0);pass('Demo reset preserves normal account invitations');
 for(const extraTheme of ['quiet','books','movies','games']){const tInv=await api(outsider.ctx,'/lists/invitations','POST',{theme:extraTheme,description:`Six picks for ${extraTheme}`});assert.equal(tInv.theme,extraTheme);await api(outsider.ctx,'/lists/invitations/'+tInv.id+'/close','POST',{});}pass('Introvert-friendly and expanded themes (quiet, books, movies, games) supported');
 const u1=`handle_${Date.now()}`,u2=`other_${Date.now()}`,peer=(winner===first?second:first);await api(author.ctx,'/me/profile','PUT',{...author.profile,username:u1});await api(peer.ctx,'/me/profile','PUT',{...peer.profile,username:u1},409);await api(peer.ctx,'/me/profile','PUT',{...peer.profile,username:u2});
 const found=await api(peer.ctx,'/lists/search?q=@'+u1);assert.equal(found.length,1);assert.equal(found[0].username,u1);assert.equal(found[0].email,undefined);assert.equal(found[0].birth_date,undefined);assert.equal((await api(winner.ctx,'/lists/search?q=@'+u1)).length,0);assert.equal((await api(peer.ctx,'/lists/search?q=ananya')).length,0);pass('Instagram-style @username search enforces uniqueness, blocks, pool isolation, and email/birth-date privacy');
 const prior=await member('ClaimOnce','Nonbinary','Everyone');await api(prior.ctx,'/me','DELETE');normal.splice(normal.indexOf(prior.ctx),1);await prior.ctx.close();
 const again=await member('ClaimAgain','Nonbinary','Everyone',null,referral,prior.phone);
 assert.equal((await api(again.ctx,'/seeds')).balances.promotional||0,0);assert.equal((await api(outsider.ctx,'/seeds')).balances.promotional,395);
 pass('Verified referral requires a real first match. Re-registering a deleted account phone cannot mint another welcome reward');
 }catch(e){await ap.screenshot({path:"output/failure-ananya.png",fullPage:true});await dp.screenshot({path:"output/failure-dev.png",fullPage:true});console.error(await ap.locator("body").innerText());throw e;}finally{
 for(const c of normal){try{await api(c,'/me','DELETE');}catch(e){console.error('Cleanup:',e.message);}}
 fs.writeFileSync('output/results.json',JSON.stringify({at:new Date().toISOString(),passed:results},null,2));await browser.close();
 }
})().catch(e=>{console.error(e);process.exit(1)});
