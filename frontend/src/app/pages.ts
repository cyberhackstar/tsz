import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, GymClass, Membership, Payment, PlanType, Toast, Trainer, User, daysLeft, money, today } from './core';
import { Plans } from './plans';
import { Bar, Bars, Barbell } from './widgets';

interface Dashboard {
  activeMembers: number; expiringSoon: number; expired: number; newLeads: number; checkInsToday: number;
  week: { date: string; visits: number }[]; months: { month: string; income: number; expense: number }[];
}
interface Notice { id: number; title: string; body: string; createdOn: string }
type Form = { value: any; reset(): void };
const monthName = (m: string) => new Date(m + '-15').toLocaleDateString('en-IN', { month: 'short' });
const dayName = (d: string) => new Date(d + 'T12:00').toLocaleDateString('en-IN', { weekday: 'short' });

@Component({
  imports: [RouterLink, Bars, Barbell],
  template: `
  <div class="head"><h1>{{ api.user()?.role === 'ADMIN' ? 'Overview' : 'Hello, ' + api.user()?.name?.split(' ')?.[0] }}</h1></div>
  @if (data(); as d) {
    <div class="stats">
      <div><span class="num">{{ d.activeMembers }}</span>Active members</div>
      <div><span class="num gold">{{ d.expiringSoon }}</span>Ending within 7 days</div>
      <div><span class="num bad">{{ d.expired }}</span>Not active</div>
      <div><span class="num">{{ d.checkInsToday }}</span>Check-ins today</div>
      <a routerLink="/app/leads"><span class="num">{{ d.newLeads }}</span>New enquiries</a>
    </div>
    <div class="cols">
      <div class="panel"><div class="between"><h2>Money</h2><span class="mute">Gold: collected. Grey: spent.</span></div><tsz-bars [data]="months()" /></div>
      <div class="panel"><h2>Visits this week</h2><tsz-bars [data]="week()" /></div>
    </div>
  }
  @if (api.user()?.role === 'MEMBER') {
    <div class="panel"><tsz-barbell [plates]="visits()" [label]="visits() + ' of 7 days'" />
      <p style="text-align:center;margin-top:16px"><a class="btn" routerLink="/app/me/overview">Check in</a></p></div>
  }
  @if (api.user()?.role === 'TRAINER') {
    <div class="panel"><h2>My members</h2><ul class="list">@for (m of members(); track m.id) {
      <li class="between"><a [routerLink]="['/app/members', m.id]"><b>{{ m.name }}</b></a><span class="mute">{{ m.goal }}</span></li>
    } @empty { <li class="mute">No members are assigned to you yet.</li> }</ul></div>
  }
  <div class="panel"><h2>Notices</h2><ul class="list">@for (n of notices(); track n.id) { <li><b>{{ n.title }}</b><br>{{ n.body }}</li> } @empty { <li class="mute">No notices.</li> }</ul></div>`,
})
export class Home {
  api = inject(Api);
  data = signal<Dashboard | null>(null);
  notices = signal<Notice[]>([]);
  members = signal<User[]>([]);
  visits = signal(0);
  months = computed<Bar[]>(() => this.data()?.months.map(m => ({ label: monthName(m.month), value: m.income, other: m.expense })) ?? []);
  week = computed<Bar[]>(() => this.data()?.week.map(d => ({ label: dayName(d.date), value: d.visits })) ?? []);
  constructor() { this.load(); }
  async load() {
    const u = this.api.user()!;
    this.notices.set(await this.api.get<Notice[]>('/announcements'));
    if (u.role === 'ADMIN') this.data.set(await this.api.get<Dashboard>('/dashboard'));
    if (u.role === 'TRAINER') this.members.set(await this.api.get<User[]>('/members'));
    if (u.role === 'MEMBER') {
      const list = await this.api.get<{ date: string }[]>(`/members/${u.id}/attendance`);
      this.visits.set(list.filter(v => (Date.parse(today()) - Date.parse(v.date)) / 864e5 < 7).length);
    }
  }
}

/** Members list for owner and trainers; the same component lists trainers for the owner. */
@Component({
  imports: [FormsModule, RouterLink],
  template: `
  <div class="head"><h1>{{ trainersPage ? 'Trainers' : 'Members' }}</h1>
    @if (admin) { <button class="btn" (click)="adding.set(!adding())">{{ adding() ? 'Close' : trainersPage ? 'Add trainer' : 'Add member' }}</button> }</div>
  @if (created(); as c) { <p class="panel gold">{{ c.user.name }} can sign in with {{ c.user.phone }} and temporary password <b>{{ c.temporaryPassword }}</b>. Share it now; it is shown only once.</p> }
  @if (adding()) {
    <form class="panel" #f="ngForm" (ngSubmit)="add(f)"><div class="fields">
      <label>Name<input name="name" ngModel required></label>
      <label>Mobile<input name="phone" ngModel required pattern="[6-9][0-9]{9}" inputmode="numeric"></label>
      @if (!trainersPage) {
        <label>Trainer<select name="trainerId" [ngModel]="null"><option [ngValue]="null">None</option>@for (t of trainers(); track t.id) { <option [ngValue]="t.id">{{ t.name }}</option> }</select></label>
        <label>Goal<input name="goal" ngModel></label>
      }
      <button class="btn" [disabled]="f.invalid">Create account</button></div></form>
  }
  @if (trainersPage) {
    <div class="panel scroll"><table><thead><tr><th>Name</th><th>Mobile</th><th>Members</th><th>Account</th><th></th></tr></thead><tbody>
      @for (t of trainers(); track t.id) { <tr><td><b>{{ t.name }}</b></td><td>{{ t.phone }}</td><td>{{ t.members }}</td><td>{{ t.active ? 'Active' : 'Blocked' }}</td>
        <td><button class="btn ghost small" (click)="toggle(t)">{{ t.active ? 'Block' : 'Unblock' }}</button> <button class="btn ghost small" (click)="reset(t)">Reset password</button></td></tr> }
      @empty { <tr><td colspan="5" class="mute">No trainers yet.</td></tr> }</tbody></table></div>
  } @else {
    <div class="row" style="margin-bottom:16px;flex-wrap:nowrap">
      <input placeholder="Search name or mobile" aria-label="Search members" [ngModel]="query()" (ngModelChange)="query.set($event)">
      <select aria-label="Filter" style="width:170px" [ngModel]="filter()" (ngModelChange)="filter.set($event)"><option value="all">Everyone</option><option value="active">Active</option><option value="soon">Ending soon</option><option value="due">Not active</option></select></div>
    <div class="panel scroll"><table><thead><tr><th>Name</th><th>Mobile</th><th>Goal</th><th>Valid until</th>@if (admin) {<th></th>}</tr></thead><tbody>
      @for (m of shown(); track m.id) { <tr><td><a [routerLink]="['/app/members', m.id]"><b>{{ m.name }}</b></a></td><td>{{ m.phone }}</td><td>{{ m.goal }}</td>
        <td [class.bad]="days(m) < 0" [class.gold]="days(m) >= 0 && days(m) <= 7">{{ m.validUntil || 'Not paid yet' }}</td>
        @if (admin) { <td><a class="btn ghost small" target="_blank" rel="noopener" [href]="remind(m)">WhatsApp</a></td> }</tr> }
      @empty { <tr><td colspan="5" class="mute">No members to show.</td></tr> }</tbody></table></div>
  }`,
})
export class People {
  private api = inject(Api);
  private toast = inject(Toast);
  admin = this.api.user()!.role === 'ADMIN';
  trainersPage = inject(Router).url.includes('trainers');
  members = signal<User[]>([]);
  trainers = signal<Trainer[]>([]);
  adding = signal(false);
  created = signal<{ user: User; temporaryPassword: string } | null>(null);
  query = signal('');
  filter = signal('all');
  days = (m: User) => daysLeft(m.validUntil);
  shown = computed(() => this.members().filter(m => {
    const d = daysLeft(m.validUntil), f = this.filter();
    return (f === 'all' || (f === 'due' ? d < 0 : f === 'soon' ? d >= 0 && d <= 7 : d >= 0))
      && (m.name + m.phone).toLowerCase().includes(this.query().toLowerCase());
  }));
  constructor() { this.load(); }
  async load() {
    this.trainers.set(await this.api.get<Trainer[]>('/trainers'));
    if (!this.trainersPage) this.members.set(await this.api.get<User[]>('/members'));
  }
  async add(f: Form) {
    this.created.set(await this.api.post(this.trainersPage ? '/trainers' : '/members', f.value));
    this.adding.set(false);
    await this.load();
  }
  async toggle(t: Trainer) {
    await this.api.put(`/users/${t.id}`, { name: t.name, phone: t.phone, active: !t.active });
    await this.load();
  }
  async reset(t: Trainer) {
    if (!confirm(`Reset the password for ${t.name}?`)) return;
    this.created.set(await this.api.post(`/users/${t.id}/reset-password`));
    this.toast.show('Password reset.');
  }
  remind(m: User) {
    const text = daysLeft(m.validUntil) < 0 ? 'your Sweat Zone membership is not active. Renew to keep training.' : `your Sweat Zone membership is valid until ${m.validUntil}.`;
    return `https://wa.me/91${m.phone}?text=${encodeURIComponent(`Hi ${m.name}, ${text}`)}`;
  }
}

@Component({
  imports: [Plans],
  template: `<div class="head"><h1>Plan library</h1></div>
  <div class="tabs"><button [class.on]="type() === 'WORKOUT'" (click)="type.set('WORKOUT')">Workout</button><button [class.on]="type() === 'DIET'" (click)="type.set('DIET')">Diet</button></div>
  <tsz-plans [type]="type()" [editable]="true" />`,
})
export class Templates { type = signal<PlanType>('WORKOUT'); }

@Component({
  imports: [FormsModule],
  template: `
  <div class="head"><h1>Classes</h1></div>
  @if (role === 'ADMIN') {
    <form class="panel" #f="ngForm" (ngSubmit)="add(f)"><div class="fields">
      <label>Class<input name="name" ngModel required></label>
      <label>Day<select name="dayOfWeek" ngModel required>@for (d of days; track d) { <option [value]="d">{{ d.toLowerCase() }}</option> }</select></label>
      <label>Starts<input name="startTime" type="time" ngModel required></label>
      <label>Spots<input name="capacity" type="number" ngModel required min="1" max="200"></label>
      <label>Trainer<select name="trainerId" [ngModel]="null"><option [ngValue]="null">None</option>@for (t of trainers(); track t.id) { <option [ngValue]="t.id">{{ t.name }}</option> }</select></label>
      <button class="btn" [disabled]="f.invalid">Add class</button></div></form>
  }
  <div class="cols">@for (c of classes(); track c.id) {
    <div class="panel"><div class="between"><h2 style="margin:0">{{ c.name }}</h2><span class="num gold" style="font-size:34px">{{ c.startTime.slice(0, 5) }}</span></div>
      <p class="mute">{{ c.date }}, {{ c.dayOfWeek.toLowerCase() }}. {{ c.capacity - c.booked }} of {{ c.capacity }} spots left.</p>
      @if (c.roster.length) { <p>Booked: {{ c.roster.join(', ') }}</p> }
      @if (role === 'MEMBER') { <button class="btn" [class.ghost]="c.mine" (click)="book(c)">{{ c.mine ? 'Cancel booking' : 'Book spot' }}</button> }
      @if (role === 'ADMIN') { <button class="btn ghost small" (click)="remove(c)">Remove class</button> }
    </div>
  } @empty { <p class="panel mute">No classes scheduled yet.</p> }</div>`,
})
export class Classes {
  private api = inject(Api);
  private toast = inject(Toast);
  role = this.api.user()!.role;
  days = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];
  classes = signal<GymClass[]>([]);
  trainers = signal<Trainer[]>([]);
  constructor() { this.load(); }
  async load() {
    this.classes.set(await this.api.get<GymClass[]>('/classes'));
    if (this.role === 'ADMIN') this.trainers.set(await this.api.get<Trainer[]>('/trainers'));
  }
  async add(f: Form) { await this.api.post('/classes', f.value); f.reset(); await this.load(); }
  async book(c: GymClass) { await this.api.post(`/classes/${c.id}/booking`); this.toast.show(c.mine ? 'Booking cancelled.' : 'Spot booked.'); await this.load(); }
  async remove(c: GymClass) { if (confirm(`Remove ${c.name}?`)) { await this.api.delete(`/classes/${c.id}`); await this.load(); } }
}

/** The owner's simple ledgers and lists, chosen by route. */
@Component({
  imports: [FormsModule],
  template: `
  @switch (page) {
    @case ('payments') {
      <div class="head"><h1>Payments</h1><span class="num gold" style="font-size:40px">{{ money(total()) }}</span></div>
      <div class="panel scroll"><table><thead><tr><th>Date</th><th>Member</th><th>Membership</th><th>Paid by</th><th>Amount</th></tr></thead><tbody>
        @for (p of rows(); track p.id) { <tr><td>{{ p.paidOn }}</td><td>{{ names()[p.memberId] }}</td><td>{{ p.membershipName }}</td><td>{{ p.mode }}</td><td>{{ money(p.amount) }}</td></tr> }</tbody></table></div>
      <button class="btn ghost" (click)="csv()">Download CSV</button>
    }
    @case ('expenses') {
      <div class="head"><h1>Expenses</h1></div>
      <form class="panel" #f="ngForm" (ngSubmit)="add(f)"><div class="fields"><label>What was it for<input name="title" ngModel required></label><label>Amount (₹)<input name="amount" type="number" ngModel required min="1"></label><button class="btn" [disabled]="f.invalid">Add expense</button></div></form>
      <div class="panel"><ul class="list">@for (e of rows(); track e.id) { <li class="between"><span>{{ e.title }}<br><span class="mute">{{ e.spentOn }}</span></span><span class="row">{{ money(e.amount) }}<button class="btn ghost small" (click)="remove(e.id)">Remove</button></span></li> } @empty { <li class="mute">No expenses recorded.</li> }</ul></div>
    }
    @case ('memberships') {
      <div class="head"><h1>Pricing</h1></div>
      <form class="panel" #f="ngForm" (ngSubmit)="add(f)"><div class="fields"><label>Name<input name="name" ngModel required></label><label>Months<input name="months" type="number" ngModel required min="1" max="36"></label><label>Price (₹)<input name="price" type="number" ngModel required min="0"></label><button class="btn" [disabled]="f.invalid">Add membership</button></div></form>
      <div class="panel"><ul class="list">@for (m of rows(); track m.id) { <li class="between"><span><b>{{ m.name }}</b><br><span class="mute">{{ m.months }} month(s)</span></span><span class="row">{{ money(m.price) }}<button class="btn ghost small" (click)="retire(m)">{{ m.active ? 'Stop selling' : 'Sell again' }}</button></span></li> }</ul></div>
    }
    @case ('leads') {
      <div class="head"><h1>Enquiries</h1></div>
      <div class="panel scroll"><table><thead><tr><th>Date</th><th>Name</th><th>Mobile</th><th>Goal</th><th>Status</th></tr></thead><tbody>
        @for (l of rows(); track l.id) { <tr><td>{{ l.createdOn }}</td><td>{{ l.name }}</td><td><a class="gold" [href]="'tel:' + l.phone">{{ l.phone }}</a></td><td>{{ l.goal }}</td>
          <td><select aria-label="Status" [ngModel]="l.status" (ngModelChange)="status(l.id, $event)"><option>NEW</option><option>CONTACTED</option><option>JOINED</option><option>CLOSED</option></select></td></tr> }
        @empty { <tr><td colspan="5" class="mute">Enquiries from the website appear here.</td></tr> }</tbody></table></div>
    }
    @case ('announcements') {
      <div class="head"><h1>Notices</h1></div>
      <form class="panel" #f="ngForm" (ngSubmit)="add(f)"><div class="fields"><label>Title<input name="title" ngModel required maxlength="120"></label><label>Message<input name="body" ngModel required maxlength="1000"></label><button class="btn" [disabled]="f.invalid">Post notice</button></div></form>
      <div class="panel"><ul class="list">@for (n of rows(); track n.id) { <li class="between"><span><b>{{ n.title }}</b><br>{{ n.body }}</span><button class="btn ghost small" (click)="remove(n.id)">Remove</button></li> }</ul></div>
    }
  }`,
})
export class Ledger {
  private api = inject(Api);
  page = inject(Router).url.split('/').pop()!;
  money = money;
  rows = signal<any[]>([]);
  names = signal<Record<number, string>>({});
  total = computed(() => this.rows().reduce((a, p: Payment) => a + p.amount, 0));
  constructor() { this.load(); }
  async load() {
    this.rows.set(await this.api.get<any[]>('/' + this.page));
    if (this.page === 'payments') this.names.set(Object.fromEntries((await this.api.get<User[]>('/members')).map(m => [m.id, m.name])));
  }
  async add(f: Form) {
    await this.api.post('/' + this.page, this.page === 'memberships' ? { ...f.value, active: true } : f.value);
    f.reset(); await this.load();
  }
  async remove(id: number) { if (confirm('Remove this entry?')) { await this.api.delete(`/${this.page}/${id}`); await this.load(); } }
  async retire(m: Membership) { await this.api.put(`/memberships/${m.id}`, { ...m, active: !m.active }); await this.load(); }
  async status(id: number, status: string) { await this.api.put(`/leads/${id}`, { status }); await this.load(); }
  csv() {
    const cell = (v: unknown) => '"' + String(v ?? '').replace(/^[=+\-@]/, "'$&").replaceAll('"', '""') + '"';
    const lines = [['Date', 'Member', 'Membership', 'Paid by', 'Amount'], ...this.rows().map(p => [p.paidOn, this.names()[p.memberId], p.membershipName, p.mode, p.amount])];
    const a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob([lines.map(l => l.map(cell).join(',')).join('\n')], { type: 'text/csv' }));
    a.download = 'payments.csv';
    a.click();
  }
}
