// Run in the disposable verification stack after journey.cjs.
const assert=require('node:assert/strict');
const {chromium}=require('playwright');
const base=process.env.UNFOLD_URL||'http://frontend';
async function call(ctx,path,data){
 const headers=data===undefined?{}:{'X-XSRF-TOKEN':(await (await ctx.request.get(base+'/api/csrf')).json()).token};
 const response=await ctx.request.fetch(base+'/api'+path,{method:data===undefined?'GET':'POST',headers,data});
 assert.ok(response.ok(),path+' '+await response.text());const text=await response.text();return text?JSON.parse(text):null;
}
(async()=>{
 const browser=await chromium.launch({executablePath:'/usr/bin/chromium',args:['--no-sandbox','--unsafely-treat-insecure-origin-as-secure=http://frontend']});
 try{
  const [studio,admin,ira,nikhil]=await Promise.all(Array.from({length:4},()=>browser.newContext()));
  for(const [c,path] of [[studio,'business/partner'],[admin,'business/demo_admin'],[ira,'dates/Ira'],[nikhil,'dates/Nikhil']])await call(c,'/auth/demo/'+path,{});
  const title='Catalogue inventory check '+Date.now();
  await call(studio,'/business/listings',{title,category:'Art',location:'Bengaluru',description:'Catalogue test',minutes:60,price:70000,payout:40000,limit:50});
  const listing=(await call(studio,'/business/partner')).listings.find(l=>l.title===title);
  await call(admin,'/business/publish/'+listing.id+'?enabled=true',{});
  const tomorrow=Date.now()+86400000;
  const addSlot=async(days,dropPrice)=>call(studio,'/business/listings/'+listing.id+'/slots',{starts:new Date(tomorrow+days*86400000).toISOString(),deadline:new Date(tomorrow+days*86400000-3600000).toISOString(),capacity:1,dropPrice});
  await addSlot(1,50000);await addSlot(2,null);
  const slot=(await call(ira,'/datelab/'+listing.id+'/slots')).find(s=>s.drop_price);
  const price=async()=>(await call(ira,'/datelab')).find(e=>e.id===listing.id).from_price;
  assert.equal(await price(),50000);
  const page=await ira.newPage();await page.goto(base);
  let release;const gate=new Promise(resolve=>release=resolve);
  await page.route('**/api/datelab',async route=>{await gate;await route.continue();});
  await page.getByRole('button',{name:'DateLab',exact:true}).click();
  try{await page.getByRole('status',{name:'Loading Bengaluru experiences'}).waitFor();}finally{release();}
  await page.getByLabel('Search title or area').fill(title);await page.getByRole('button',{name:'View slots',exact:true}).click();
  await page.getByLabel('Available slots (IST)').waitFor();
  const options=await page.getByLabel('Available slots (IST)').locator('option').allTextContents();
  assert.ok(options.some(t=>t.includes('Drop')&&t.includes('1 of 1 available')&&t.includes('book by')));
  const conversation=(await call(ira,'/lists')).lists[0].conversation;
  for(const ctx of [ira,nikhil])await call(ctx,'/datelab/'+listing.id+'/interest/'+conversation,{});
  const id=await call(ira,'/datelab/proposals',{conversation,slot:slot.id,seeds:0,split:false,quotedPrice:50000});
  await call(nikhil,'/datelab/bookings/'+id+'/confirm',{});
  assert.equal(await price(),70000);
  await page.getByText(/^Your bookings ·/).click();await page.getByRole('button',{name:'Refresh bookings'}).click();
  await page.getByText('From ₹700.00 for two',{exact:true}).waitFor();
  await call(ira,'/datelab/bookings/'+id+'/cancel',{});
  assert.equal(await price(),50000);await call(admin,'/business/publish/'+listing.id+'?enabled=false',{});
  console.log('PASS catalogue skeleton, Drop cutoff, capacity, sold-out price exclusion and price restoration');
 }finally{await browser.close();}
})().catch(e=>{console.error(e);process.exitCode=1;});
