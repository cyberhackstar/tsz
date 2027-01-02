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
await send(null,'business',null,'GET',[401]);
const owner = await login(process.env.ADMIN_PHONE, process.env.ADMIN_PASSWORD);
const coach = await send(owner,'trainers',{name:'CI Coach', phone:'9999999982'});
const trainer = await activate(coach);
const today = (await send(owner,'business')).today;
const day = new Date(Date.parse(today)+86400000).toISOString().slice(0,10);
await send(trainer,'training/slots',{date:day,hour:10});
const members=[];
for (const phone of ['9999999983','9999999984']) {
  await send(null,'public/leads',{name:'CI visitor',phone,goal:'Strength'});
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
console.log('Production containers passed the exercise with synthetic club records.');
