// Run against a brand new CI database on the same runner. Never log credentials.
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';

const root = 'http://127.0.0.1:18488';
assert.equal(process.env.GITHUB_ACTIONS, 'true');
const send = async (token, path, body, method = body ? 'POST' : 'GET', allowed = [200]) => {
  const response = await fetch(root + '/api/' + path, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token ? {Authorization: 'Bearer ' + token} : {}) },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(15000)
  });
  assert(allowed.includes(response.status), method+' '+path+' returned '+response.status);
  if (response.status !== 200) return response.status;
  const text = await response.text();
  return text ? JSON.parse(text) : true;
};
const login = async (phone, password) => (await send(null,'auth/login',{phone,password})).token;
async function activate(record) {
  const temporary = await login(record.user.phone, record.temporaryPassword);
  return (await send(temporary,'auth/password',{current:record.temporaryPassword,password:randomUUID()})).token;
}

const shell = await fetch(root+'/app/home');
assert.match(shell.headers.get('content-security-policy') || '', /frame-ancestors 'none'/);
const html = await shell.text();
assert(html.includes('<app-root>'));
const script = html.match(/src="(main-[^"]+\.js)"/)?.[1];
assert(script);
assert.match((await fetch(root+'/'+script)).headers.get('content-type'), /javascript/);
assert.equal((await (await fetch(root+'/club.webmanifest')).json()).short_name,'TSZ');
assert.equal((await (await fetch(root+'/api/public/manifest.webmanifest')).json()).short_name,'TSZ');
await send(null,'business',null,'GET',[401]);
const owner = await login(process.env.ADMIN_PHONE, process.env.ADMIN_PASSWORD);
const coach = await send(owner,'trainers',{name:'CI Coach', phone:'9999999982'});
const trainer = await activate(coach);
const today = (await send(owner,'business')).today;
const day = new Date(Date.parse(today)+86400000).toISOString().slice(0,10);
await send(trainer,'training/slots',{date:day,hour:10});
const policy=(await send(owner,'benefits/desk')).rules;
assert.equal(policy.pauseDays,0);
assert.equal(policy.referralDays,0);
await send(owner,'benefits/rules',{pauseDays:14,referralDays:7,version:policy.version},'PUT');
const members=[];
let invite;
for (const phone of ['9999999983','9999999984']) {
  if (members.length===1) invite=(await send(members[0],'benefits/invite',{})).code;
  await send(null,'public/leads',{name:'CI visitor',phone,goal:'Strength',invite});
  const lead=(await send(owner,'leads')).find(l=>l.phone===phone);
  const member=await send(owner,'leads/'+lead.id+'/enrol',{trainerId:coach.user.id});
  members.push(await activate(member));
  const receipt={mode:'UPI',membershipId:1,requestId:randomUUID()};
  const payments=await Promise.all([1,2].map(()=>send(owner,'members/'+member.user.id+'/payments',receipt)));
  assert.equal(payments[0].id,payments[1].id);
}
const first=(await send(owner,'members')).find(m=>m.phone==='9999999983');
const sale={count:5,mode:'Cash',amount:3000,requestId:randomUUID(),expiresOn:day};
const packs=await Promise.all([1,2].map(()=>send(owner,'training/packs/'+first.id,sale)));
assert.equal(packs[0].paymentId,packs[1].paymentId);
const slot=(await send(members[0],'training')).slots[0];
const url='training/slots/'+slot.id;
await send(members[1],url,{},'PUT',[400]);
await Promise.all([1,2].map(()=>send(members[0],url,{},'PUT')));
const view=await send(members[0],'training');
assert.equal(view.packs[0].remaining,4);
const cancels=await Promise.all([1,2].map(()=>send(members[0],url+'?revision='+view.slots[0].revision,null,'DELETE',[200,400,404])));
assert.equal(cancels.filter(x=>x===true).length,1);
assert.equal((await send(members[0],'training')).packs[0].remaining,5);
assert.equal((await send(owner,'business')).locations[0].collected,5400);
// Two members compete for one actual PostgreSQL seat. The winner may vary.
const classDate=new Date(Date.parse(today)+3*86400000).toISOString().slice(0,10);
const dayOfWeek=new Date(classDate+'T12:00Z').toLocaleString('en-US',{weekday:'long',timeZone:'UTC'}).toUpperCase();
const group=await send(owner,'classes',{name:'CI Conditioning',dayOfWeek,startTime:'14:30',capacity:1,trainerId:coach.user.id});
const key='classes/'+group.id, seat=key+'/booking?date='+classDate;
const results=await Promise.all(members.map(m=>send(m,seat,{},'PUT',[200,400])));
assert.equal(results.filter(v=>v===true).length,1);
const winner=members[results.indexOf(true)],next=members[results.indexOf(400)];
await send(next,seat+'&waitlist=true',{},'PUT');
assert.equal((await send(next,'classes'))[0].waitPosition,1);
assert.equal((await send(next,'classes'))[0].roster.length,0);
await Promise.all([1,2].map(()=>send(winner,seat,null,'DELETE')));
assert.equal((await send(next,'classes'))[0].waitPosition,0);
const promoted=(await send(next,'alerts')).filter(n=>n.title.includes('off the waitlist'));
assert.equal(promoted.length,1);
await send(winner,'alerts/read',{ids:[promoted[0].id]},'PUT');
assert.equal((await send(next,'alerts')).find(n=>n.id===promoted[0].id).seen,false);
const payload={date:classDate,reason:'Studio maintenance',series:false};
await send(trainer,key+'/cancel',payload,'POST',[403]);
await Promise.all([1,2].map(()=>send(owner,key+'/cancel',payload)));
assert.equal((await send(next,'alerts')).filter(n=>n.title==='Class cancelled').length,1);
assert.equal((await send(trainer,'classes/history')).changes[0].affected,1);
assert.equal((await send(next,'classes/history')).changes.length,0);
assert.equal((await send(null,'public/club')).sessions[0].date,new Date(Date.parse(classDate)+7*86400000).toISOString().slice(0,10));
await send(next,seat,{},'PUT',[400]);
console.log('One last seat, one promotion, one cancellation. The next weekly date is open.');

// Replaying a credit and racing two approval requests must not stack free days.
const referral=(await send(owner,'benefits/desk')).referrals[0];
assert.equal(referral.state,'PAID');
const award='benefits/referrals/'+referral.leadId+'/credit';
const credits=await Promise.all([1,2].map(()=>send(owner,award,{})));
assert.equal(credits[0],credits[1]);
const after=async()=>await send(members[0],'benefits/mine');
const shifted=n=>new Date(Date.parse(first.validUntil)+86400000*n).toISOString().slice(0,10);
const earned=await after();
assert.equal(earned.earned,7);
assert.equal(earned.validUntil,shifted(7));
const req=await send(members[0],'benefits/pauses',{startsOn:day,endsOn:day});
const review='benefits/pauses/'+req.id+'/review';
await send(trainer,review,{state:'APPROVED'},'POST',[403]);
const reviews=await Promise.all([1,2].map(()=>send(owner,review,{state:'APPROVED'},'POST',[200,400])));
assert.equal(reviews.filter(x=>x===true).length,1);
assert.equal((await after()).validUntil,shifted(8));
await send(members[0],url,{},'PUT',[400]);
assert.equal((await send(members[0],'training')).packs[0].remaining,5);
assert.equal((await send(owner,'business')).locations[0].collected,5400);
// Save conflicts must not double-count lifts or send duplicate feedback.
const template=await send(trainer,'plans',{memberId:first.id,title:'Strength rotation',type:'WORKOUT',
  items:[{day:'Daily',name:'Plank',sets:1,reps:'30 sec'},{day:'Tuesday',name:'Goblet squat',sets:3,reps:'8'}]});
const parallel=async (who,path,payload,method='PUT')=>{
  const responses=await Promise.all([1,2].map(()=>send(who,path,payload,method,[200,409])));
  assert.equal(responses.filter(v=>v===409).length,1);
  return responses.find(v=>v!==409);
};
const run=await parallel(members[0],'workouts',{planId:template.id,day:'Tuesday'},'POST');
assert.equal(run.targetSets,4);
const route='workouts/'+run.id;
await send(trainer,route,null,'GET',[404]);
await send(members[1],route,null,'GET',[404]);
const saved=await parallel(members[0],route+'/sets',{revision:run.revision,moveIndex:1,reps:8,weightKg:22.5});
assert.equal(saved.setCount,1);
assert.equal((await send(members[0],'workouts')).active.sets.length,1);
const done=await parallel(members[0],route+'/finish',{revision:saved.revision,effort:6,reflection:'Good control'});
assert.equal(done.volumeKg,180);
assert.equal((await send(members[0],'members/'+first.id+'/lifts')).length,1);
assert.equal((await send(trainer,'workouts?pending=true')).stats.pending,1);
const evaluated=await parallel(trainer,route+'/review',{revision:done.revision,feedback:'Keep the same tempo.'});
assert.equal(evaluated.reviewer,'CI Coach');
assert.equal((await send(owner,'workouts')).stats.pending,0);
assert.equal((await send(members[0],'alerts')).filter(n=>n.destination==='workouts').length,1);
const draft=await send(members[0],'workouts',{planId:template.id,day:'Tuesday'});
const extra='workouts/'+draft.id;
const timed=await send(members[0],extra+'/sets',{revision:draft.revision,moveIndex:0,seconds:30,weightKg:0},'PUT');
await send(members[0],extra+'?revision='+timed.revision,null,'DELETE');
assert.equal((await send(members[0],'workouts')).active,null);
console.log('Concurrent workout starts, saves, completions and reviews produced one lift and one review.');
console.log('Production containers passed the exercise with synthetic club records.');

// Retain the referral account's pause and expiry. Exercise a concurrent update on the other account.
const target=(await send(owner,'members')).find(m=>m.phone==='9999999984');
const accessPath='membership-desk/trainers/'+coach.user.id;
const datesPath='membership-desk/members/'+target.id;
const dates={revision:target.membershipRevision,start:today,end:new Date(Date.parse(target.validUntil)+86400000).toISOString().slice(0,10),reason:'Update the register'};
await send(trainer,datesPath,dates,'PUT',[403]);
await send(owner,accessPath,{revision:0,editDates:true,takePayments:false},'PUT');
const updated=await parallel(trainer,datesPath,dates);
assert.equal(updated.validUntil,dates.end);
await send(owner,accessPath,{revision:1,editDates:false,takePayments:false},'PUT');
await send(trainer,datesPath,dates,'PUT',[403]);
const timeline=await send(owner,'membership-desk/history?target='+target.id);
assert.equal(timeline.rows[0].actorName,'CI Coach');
assert.equal(timeline.rows[0].beforeEnd,target.validUntil);
const notice={channel:'IN_APP',recipients:[{memberId:target.id,expiry:dates.end}]};
const posted=await Promise.all([0,1].map(()=>send(owner,'renewal-notices',notice)));
assert.equal(posted.reduce((sum,n)=>sum+n.accepted,0),1);
const profile='members/'+target.id;
const intake={foodChoice:'VEGAN',experience:'NEW',starterDays:3,starterState:'AUTO'};
await Promise.all([0,1].map(()=>send(members[1],profile+'/intake',intake,'PUT')));
assert.equal((await send(trainer,profile+'/plans')).length,2);
console.log('Verified trainer access, membership history, renewal deduplication and starter plans.');

// Growth tools against real PostgreSQL: forecast, performance, a reader event, a photo and journeys.
assert.equal((await send(owner,'insights')).forecast.length, 3);
assert.equal((await send(owner,'performance')).trainers.length, 1);
const reader = await send(owner,'devices',{name:'CI reader',kind:'FINGERPRINT',branchId:1});
await send(owner,'devices/'+reader.id+'/enrolments',{memberId:first.id,externalId:'7',consent:true});
const match = await fetch(root+'/api/public/devices/events', {method:'POST',
  headers:{'Content-Type':'application/json','X-TSZ-Device':reader.key},
  body:JSON.stringify({eventId:randomUUID(),userId:'7'})});
assert.equal(match.status, 200);
assert.equal(typeof (await match.json()).admitted, 'boolean');
// A 1×1 JPEG.
const pixel = Buffer.from('/9j/4AAQSkZJRgABAQEAYABgAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0aHBwgJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPC4zNDL/wAALCAABAAEBAREA/8QAFAABAAAAAAAAAAAAAAAAAAAACf/EABQQAQAAAAAAAAAAAAAAAAAAAAD/2gAIAQEAAD8AKp//2Q==','base64');
const photos = root+'/api/members/'+first.id+'/photos';
const bearer = {Authorization:'Bearer '+members[0]};
const upload = await fetch(photos+'?pose=FRONT', {method:'POST', headers:{...bearer,'Content-Type':'image/jpeg'}, body:pixel});
assert.equal(upload.status, 200, 'photo upload');
const gallery = await (await fetch(photos,{headers:bearer})).json();
assert.equal((await fetch(photos+'/'+gallery.photos[0].id,{headers:bearer})).status, 200);
await send(owner,'journeys/RENEWAL',{enabled:true,days:90},'PUT');
const sent = (await send(owner,'journeys/run',{})).sent;
assert(sent >= 1);
assert.equal((await send(owner,'journeys/run',{})).sent, 0);
await send(owner,'brand',{name:'CI Club',shortName:'CI',tagline:'',accent:'#7ee0c3'},'PUT');
assert.equal((await (await fetch(root+'/api/public/manifest.webmanifest')).json()).short_name, 'CI');
console.log('Growth tools verified on PostgreSQL.');
