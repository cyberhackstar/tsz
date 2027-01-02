import { Branch, isPaused } from './core';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import {
  Api,
  GymClass,
  Membership,
  Payment,
  PlanType,
  Toast,
  Trainer,
  User,
  daysLeft,
  money,
  today,
  shortDate,
  clockTime,
} from './core';
import { Plans } from './plans';
type Form = { value: any; reset(): void };
/** Members list for owner and trainers; the same component lists trainers for the owner. */
@Component({
  imports: [FormsModule, RouterLink],
  template: ` <div class="head">
      <h1>{{ trainersPage ? 'Trainers' : 'Members' }}</h1>
      @if (admin) {
        <button class="btn" (click)="adding.set(!adding())">
          {{ adding() ? 'Close' : trainersPage ? 'Add trainer' : 'Add member' }}
        </button>
      }
    </div>
    @if (created(); as c) {
      <p class="panel gold">
        {{ c.user.name }} can sign in with {{ c.user.phone }} and temporary password
        <b>{{ c.temporaryPassword }}</b>. Share it now; it is shown only once.
      </p>
    }
    @if (adding()) {
      <form class="panel" #f="ngForm" (ngSubmit)="add(f)">
        <div class="fields">
          <label>Name<input name="name" ngModel required /></label>
          <label
            >Mobile<input name="phone" ngModel required pattern="[6-9][0-9]{9}" inputmode="numeric"
          /></label>
          <label
            >Branch<select name="branchId" [ngModel]="1" required>
              @for (b of branches(); track b.id) {
                <option [ngValue]="b.id">{{ b.name }}</option>
              }
            </select></label
          >
          @if (!trainersPage) {
            <label
              >Trainer<select name="trainerId" [ngModel]="null">
                <option [ngValue]="null">None</option>
                @for (t of trainers(); track t.id) {
                  <option [disabled]="!t.active" [ngValue]="t.id">{{ t.name }}</option>
                }
              </select></label
            >
            <label>Goal<input name="goal" ngModel /></label>
          }
          <button class="btn" [disabled]="f.invalid">Create account</button>
        </div>
      </form>
    }
    @if (trainersPage) {
      <div class="panel scroll">
        <table>
          <thead>
            <tr>
              <th>Name</th>
              <th>Mobile</th>
              <th>Members</th>
              <th>Account</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            @for (t of trainers(); track t.id) {
              <tr>
                <td>
                  <b>{{ t.name }}</b><br /><small class="mute">{{ location(t.branchId) }}</small>
                </td>
                <td>{{ t.phone }}</td>
                <td>{{ t.members }}</td>
                <td>{{ t.active ? 'Active' : 'Blocked' }}</td>
                <td>
                  <button class="btn ghost small" (click)="toggle(t)">
                    {{ t.active ? 'Block' : 'Unblock' }}
                  </button>
                  <button class="btn ghost small" (click)="reset(t)">Reset password</button>
                </td>
              </tr>
            } @empty {
              <tr>
                <td colspan="5" class="mute">No trainers yet.</td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    } @else {
      <div class="row" style="margin-bottom:16px">
        @if (branches().length > 1) {
          <select
            aria-label="Filter by branch"
            [ngModel]="branchFilter()"
            (ngModelChange)="branchFilter.set($event)"
            style="width:auto;max-width:100%"
          >
            <option [ngValue]="0">All branches</option>
            @for (b of branches(); track b.id) {
              <option [ngValue]="b.id">{{ b.name }}</option>
            }
          </select>
        }
        <input
          placeholder="Search name or mobile"
          aria-label="Search members"
          [ngModel]="query()"
          (ngModelChange)="query.set($event)"
        />
        <select
          aria-label="Filter"
          style="width:170px"
          [ngModel]="filter()"
          (ngModelChange)="filter.set($event)"
        >
          <option value="all">Everyone</option>
          <option value="active">Active</option>
          <option value="paused">Paused</option>
          <option value="soon">Ending soon</option>
          <option value="due">Not active</option>
        </select>
      </div>
      <div class="panel scroll">
        <table>
          <thead>
            <tr>
              <th>Name</th>
              <th>Mobile</th>
              <th>Goal</th>
              <th>Valid until</th>
              @if (admin) {
                <th></th>
              }
            </tr>
          </thead>
          <tbody>
            @for (m of shown(); track m.id) {
              <tr>
                <td>
                  <a [routerLink]="['/app/members', m.id]"
                    ><b>{{ m.name }}</b></a
                  >
                </td>
                <td>
                  {{ m.phone }}<br /><small class="mute">{{ location(m.branchId) }}</small>
                </td>
                <td>{{ m.goal }}</td>
                <td [class.bad]="days(m) < 0" [class.gold]="days(m) >= 0 && days(m) <= 7">
                  {{ m.active ? m.validUntil || 'Not paid yet' : 'Blocked' }}
                  @if (m.active && isPaused(m)) {
                    <br /><small class="gold">Paused through {{ m.pauseThrough }}</small>
                  }
                </td>
                @if (admin) {
                  <td>
                    <a class="btn ghost small" target="_blank" rel="noopener" [href]="remind(m)"
                      >WhatsApp</a
                    >
                  </td>
                }
              </tr>
            } @empty {
              <tr>
                <td colspan="5" class="mute">No members to show.</td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    }`,
})
export class People {
  isPaused = isPaused;
  branches = signal<Branch[]>([]);
  branchFilter = signal(0);
  location = (id: number) => this.branches().find((b) => b.id === id)?.name;
  private branchRequest = inject(Api)
    .get<Branch[]>('/branches')
    .then((rows) => this.branches.set(rows));

  private api = inject(Api);
  private toast = inject(Toast);
  admin = this.api.user()!.role === 'ADMIN';
  trainersPage = inject(Router).url.split('?')[0].endsWith('/trainers');
  members = signal<User[]>([]);
  trainers = signal<Trainer[]>([]);
  adding = signal(false);
  created = signal<{ user: User; temporaryPassword: string } | null>(null);
  query = signal('');
  filter = signal('all');
  days = (m: User) => (m.active ? daysLeft(m.validUntil) : -1);
  shown = computed(() =>
    this.members().filter((m) => {
      const d = this.days(m),
        f = this.filter();
      return (
        (f === 'all' ||
          (f === 'paused'
            ? m.active && isPaused(m)
            : f === 'due'
              ? d < 0
              : !isPaused(m) && d >= 0 && (f !== 'soon' || d <= 7))) &&
        (!this.branchFilter() || m.branchId === this.branchFilter()) &&
        (m.name + m.phone).toLowerCase().includes(this.query().toLowerCase())
      );
    }),
  );
  constructor() {
    this.load();
  }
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
    const text =
      daysLeft(m.validUntil) < 0
        ? 'your Sweat Zone membership is not active. Renew to keep training.'
        : `your Sweat Zone membership is valid until ${m.validUntil}.`;
    return `https://wa.me/91${m.phone}?text=${encodeURIComponent(`Hi ${m.name}, ${text}`)}`;
  }
}

@Component({
  imports: [Plans],
  template: `<div class="head"><h1>Plan library</h1></div>
    <div class="tabs">
      <button [class.on]="type() === 'WORKOUT'" (click)="type.set('WORKOUT')">Workout</button
      ><button [class.on]="type() === 'DIET'" (click)="type.set('DIET')">Diet</button>
    </div>
    <tsz-plans [type]="type()" [editable]="true" />`,
})
export class Templates {
  type = signal<PlanType>('WORKOUT');
}

@Component({
  imports: [FormsModule],
  template: ` <div class="head"><h1>Classes</h1></div>
    @if (role === 'ADMIN') {
      <form class="panel" #f="ngForm" (ngSubmit)="add(f)">
        <div class="fields">
          <label>Class<input name="name" ngModel required /></label>
          <label
            >Day<select name="dayOfWeek" ngModel required>
              @for (d of days; track d) {
                <option [value]="d">{{ d.toLowerCase() }}</option>
              }
            </select></label
          >
          <label>Starts<input name="startTime" type="time" ngModel required /></label>
          <label
            >Spots<input name="capacity" type="number" ngModel required min="1" max="200"
          /></label>
          <label
            >Trainer<select name="trainerId" [ngModel]="null">
              <option [ngValue]="null">None</option>
              @for (t of trainers(); track t.id) {
                <option [disabled]="!t.active" [ngValue]="t.id">{{ t.name }}</option>
              }
            </select></label
          >
          <label
            >Branch<select name="branchId" [ngModel]="1" required>
              @for (b of branches(); track b.id) {
                <option [ngValue]="b.id">{{ b.name }}</option>
              }
            </select></label
          ><button class="btn" [disabled]="f.invalid || busy()">Add class</button>
        </div>
      </form>
    }
    <div class="cols">
      @for (c of classes(); track c.id) {
        <div class="panel">
          <div class="between">
            <h2 style="margin:0">{{ c.name }}</h2>
            <span class="num gold" style="font-size:26px">{{ clockTime(c.startTime) }}</span>
          </div>
          <p style="margin:14px 0">
            {{ shortDate(c.date) }} · {{ c.trainer || 'The Sweat Zone' }} · {{ location(c.branchId)
            }}<br />
            <span class="mute"
              >{{ c.capacity - c.booked }} of {{ c.capacity }} spots left ·
              {{ c.waiting }} waiting</span
            >
          </p>
          <progress [value]="c.booked" [max]="c.capacity" aria-label="Spots filled"></progress>
          @if (c.mine) {
            <p class="gold">
              {{
                c.waitPosition
                  ? 'Waitlist position ' + c.waitPosition + ' · You move up automatically'
                  : 'Your place is confirmed'
              }}
            </p>
          }
          @if (c.roster.length) {
            <p>Booked: {{ c.roster.join(', ') }}</p>
          }
          @if (role === 'MEMBER') {
            <button
              class="btn"
              style="margin-top:12px"
              [class.ghost]="c.mine"
              [disabled]="busy() || (!c.mine && paused(c.date))"
              (click)="book(c)"
            >
              {{
                c.mine
                  ? c.waitPosition
                    ? 'Leave waitlist'
                    : 'Cancel booking'
                  : paused(c.date)
                    ? 'Membership paused'
                    : c.booked === c.capacity
                      ? 'Join waitlist'
                      : 'Book spot'
              }}
            </button>
          }
          @if (role === 'ADMIN') {
            <button class="btn ghost small" (click)="remove(c)">Remove class</button>
          }
        </div>
      } @empty {
        <p class="panel mute">No classes scheduled yet.</p>
      }
    </div>`,
})
export class Classes {
  branches = signal<Branch[]>([]);
  branchFilter = signal(0);
  location = (id: number) => this.branches().find((b) => b.id === id)?.name;
  private branchRequest = inject(Api)
    .get<Branch[]>('/branches')
    .then((rows) => this.branches.set(rows));

  private api = inject(Api);
  private toast = inject(Toast);
  role = this.api.user()!.role;
  days = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];
  profile = signal(this.api.user()!);
  paused = (date: string) => isPaused(this.profile(), date);
  classes = signal<GymClass[]>([]);
  busy = signal(false);
  shortDate = shortDate;
  clockTime = clockTime;
  trainers = signal<Trainer[]>([]);
  constructor() {
    this.load();
  }
  async load() {
    const [classes, me] = await Promise.all([
      this.api.get<GymClass[]>('/classes'),
      this.role === 'MEMBER' ? this.api.get<User>('/me') : null,
    ]);
    if (me) this.profile.set(me);
    this.classes.set(classes);
    if (this.role === 'ADMIN') this.trainers.set(await this.api.get<Trainer[]>('/trainers'));
  }
  async add(f: Form) {
    if (this.busy()) return;
    this.busy.set(true);
    try {
      await this.api.post('/classes', f.value);
      f.reset();
      await this.load();
    } finally {
      this.busy.set(false);
    }
  }
  async book(c: GymClass) {
    if (this.busy()) return;
    this.busy.set(true);
    const url = `/classes/${c.id}/booking?date=${c.date}`;
    try {
      if (c.mine) await this.api.delete(url);
      else await this.api.put(url + '&waitlist=' + (c.booked === c.capacity), {});
      this.toast.show(c.mine ? 'Reservation removed.' : 'Reservation saved.');
    } catch {
      /* API displays the reason. Refresh even if someone took the last spot. */
    } finally {
      this.busy.set(false);
      await this.load();
    }
  }
  async remove(c: GymClass) {
    if (confirm(`Remove the recurring class ${c.name} and all of its bookings?`)) {
      await this.api.delete(`/classes/${c.id}`);
      await this.load();
    }
  }
}

/** The owner's simple ledgers and lists, chosen by route. */
@Component({
  imports: [FormsModule],
  template: ` @switch (page) {
    @case ('payments') {
      <div class="head">
        <h1>Payments</h1>
        <span class="num gold" style="font-size:40px">{{ money(total()) }}</span>
      </div>
      <div class="fields" style="margin-bottom:18px">
        @if (branches().length > 1) {
          <select
            aria-label="Filter by branch"
            [ngModel]="branchFilter()"
            (ngModelChange)="branchFilter.set($event)"
            style="width:auto;max-width:100%"
          >
            <option [ngValue]="0">All branches</option>
            @for (b of branches(); track b.id) {
              <option [ngValue]="b.id">{{ b.name }}</option>
            }
          </select>
        }
        <label
          >From<input type="date" [ngModel]="from()" (ngModelChange)="from.set($event)"
        /></label>
        <label>To<input type="date" [ngModel]="to()" (ngModelChange)="to.set($event)" /></label>
        <label
          >Payment method<select [ngModel]="method()" (ngModelChange)="method.set($event)">
            <option value="">All methods</option>
            <option>Cash</option>
            <option>UPI</option>
            <option>Card</option>
            <option>Razorpay</option>
          </select></label
        >
        <label
          >Search receipts<input
            placeholder="Member, plan or receipt no."
            [ngModel]="search()"
            (ngModelChange)="search.set($event)"
        /></label>
        <button class="btn ghost" (click)="clear()">Reset filters</button>
      </div>
      <div class="panel scroll">
        <table>
          <thead>
            <tr>
              <th>Receipt</th>
              <th>Date</th>
              <th>Member</th>
              <th>Item</th>
              <th>Paid by</th>
              <th>Amount</th>
            </tr>
          </thead>
          <tbody>
            @for (p of filtered(); track p.id) {
              <tr>
                <td>TSZ-{{ p.id }}</td>
                <td>
                  {{ p.paidOn }}<br /><small class="mute">{{ location(p.branchId) }}</small>
                </td>
                <td>{{ names()[p.memberId] }}</td>
                <td>
                  {{ p.membershipName }}
                  @if (p.refundOf) {
                    <br /><small class="mute"
                      >Refund of TSZ-{{ p.refundOf }} · {{ p.refundReason }}</small
                    >
                  }
                </td>
                <td>{{ p.mode }}</td>
                <td>
                  {{ money(p.amount) }}
                  @if (p.refunded) {
                    <br /><small class="mute">Refunded</small>
                  } @else if (p.amount > 0 && !p.training) {
                    <br /><button class="link" (click)="refund(p)">Refund</button>
                  }
                </td>
              </tr>
            } @empty {
              <tr>
                <td colspan="6">No matching receipts</td>
              </tr>
            }
          </tbody>
        </table>
      </div>
      <button class="btn ghost" (click)="csv()">Download CSV</button>
    }
    @case ('expenses') {
      <div class="head"><h1>Expenses</h1></div>
      <form class="panel" #f="ngForm" (ngSubmit)="add(f)">
        <div class="fields">
          <label
            >Branch<select name="branchId" [ngModel]="1" required>
              @for (b of branches(); track b.id) {
                <option [ngValue]="b.id">{{ b.name }}</option>
              }
            </select></label
          ><label>What was it for<input name="title" ngModel required /></label
          ><label>Amount (₹)<input name="amount" type="number" ngModel required min="1" /></label
          ><button class="btn" [disabled]="f.invalid || busy()">Add expense</button>
        </div>
      </form>
      <div class="panel">
        <ul class="list">
          @for (e of rows(); track e.id) {
            <li class="between">
              <span
                >{{ e.title }}<br /><span class="mute"
                  >{{ e.spentOn }} · {{ location(e.branchId) }}</span
                ></span
              ><span class="row"
                >{{ money(e.amount)
                }}<button class="btn ghost small" (click)="remove(e.id)">Remove</button></span
              >
            </li>
          } @empty {
            <li class="mute">No expenses recorded.</li>
          }
        </ul>
      </div>
    }
    @case ('memberships') {
      <div class="head"><h1>Pricing</h1></div>
      <form class="panel" #f="ngForm" (ngSubmit)="add(f)">
        <div class="fields">
          <label>Name<input name="name" ngModel required /></label
          ><label
            >Months<input name="months" type="number" ngModel required min="1" max="36" /></label
          ><label>Price (₹)<input name="price" type="number" ngModel required min="0" /></label
          ><button class="btn" [disabled]="f.invalid || busy()">Add membership</button>
        </div>
      </form>
      <div class="panel">
        <ul class="list">
          @for (m of rows(); track m.id) {
            <li class="between">
              <span
                ><b>{{ m.name }}</b
                ><br /><span class="mute">{{ m.months }} month(s)</span></span
              ><span class="row"
                >{{ money(m.price)
                }}<button class="btn ghost small" (click)="retire(m)">
                  {{ m.active ? 'Stop selling' : 'Sell again' }}
                </button></span
              >
            </li>
          }
        </ul>
      </div>
    }
    @case ('announcements') {
      <div class="head"><h1>Notices</h1></div>
      <form class="panel" #f="ngForm" (ngSubmit)="add(f)">
        <div class="fields">
          <label>Title<input name="title" ngModel required maxlength="120" /></label
          ><label>Message<input name="body" ngModel required maxlength="1000" /></label
          ><button class="btn" [disabled]="f.invalid || busy()">Post notice</button>
        </div>
      </form>
      <div class="panel">
        <ul class="list">
          @for (n of rows(); track n.id) {
            <li class="between">
              <span
                ><b>{{ n.title }}</b
                ><br />{{ n.body }}</span
              ><button class="btn ghost small" (click)="remove(n.id)">Remove</button>
            </li>
          }
        </ul>
      </div>
    }
  }`,
})
export class Ledger {
  branches = signal<Branch[]>([]);
  branchFilter = signal(0);
  location = (id: number) => this.branches().find((b) => b.id === id)?.name;
  private branchRequest = inject(Api)
    .get<Branch[]>('/branches')
    .then((rows) => this.branches.set(rows));

  private api = inject(Api);
  page = inject(Router).url.split('?')[0].split('/').pop()!;
  money = money;
  rows = signal<any[]>([]);
  names = signal<Record<number, string>>({});
  method = signal('');
  from = signal('');
  to = signal('');
  search = signal('');
  clear() {
    this.branchFilter.set(0);
    this.method.set('');
    this.from.set('');
    this.to.set('');
    this.search.set('');
  }
  filtered = computed<Payment[]>(() =>
    this.rows().filter(
      (p: Payment) =>
        (!this.branchFilter() || p.branchId === this.branchFilter()) &&
        (!this.method() || p.mode === this.method()) &&
        (!this.from() || p.paidOn >= this.from()) &&
        (!this.to() || p.paidOn <= this.to()) &&
        [this.names()[p.memberId], p.membershipName, 'TSZ-' + p.id]
          .join(' ')
          .toLowerCase()
          .includes(this.search().trim().toLowerCase()),
    ),
  );
  total = computed(() => this.filtered().reduce((a, p: Payment) => a + p.amount, 0));
  constructor() {
    this.load();
  }
  async load() {
    this.rows.set(await this.api.get<any[]>('/' + this.page));
    if (this.page === 'payments')
      this.names.set(
        Object.fromEntries((await this.api.get<User[]>('/members')).map((m) => [m.id, m.name])),
      );
  }
  busy = signal(false);
  async add(f: Form) {
    if (this.busy()) return;
    this.busy.set(true);
    try {
      await this.api.post(
        '/' + this.page,
        this.page === 'memberships' ? { ...f.value, active: true } : f.value,
      );
      f.reset();
      await this.load();
    } finally {
      this.busy.set(false);
    }
  }
  async remove(id: number) {
    if (confirm('Remove this entry?')) {
      await this.api.delete(`/${this.page}/${id}`);
      await this.load();
    }
  }
  async refund(p: Payment) {
    const reason = prompt(
      `Refund TSZ-${p.id}, ${money(p.amount)}? Return the money yourself (cash, UPI or the Razorpay dashboard). This only records it and removes the days it added. Reason:`,
    )?.trim();
    if (!reason) return;
    await this.api.post(`/payments/${p.id}/refund`, { reason: reason.slice(0, 200) });
    await this.load();
  }
  async retire(m: Membership) {
    await this.api.put(`/memberships/${m.id}`, { ...m, active: !m.active });
    await this.load();
  }

  csv() {
    const cell = (v: unknown) =>
      '"' +
      String(v ?? '')
        .replace(/^[\s]*[=+\-@]/, "'$&")
        .replaceAll('"', '""') +
      '"';
    const lines = [
      ['Receipt', 'Date', 'Member', 'Item', 'Paid by', 'Amount', 'Branch'],
      ...this.filtered().map((p) => [
        'TSZ-' + p.id,
        p.paidOn,
        this.names()[p.memberId],
        p.membershipName,
        p.mode,
        p.amount,
        this.location(p.branchId),
      ]),
    ];
    const a = document.createElement('a');
    a.href = URL.createObjectURL(
      new Blob([lines.map((l) => l.map(cell).join(',')).join('\n')], { type: 'text/csv' }),
    );
    a.download = 'payments.csv';
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 1000);
  }
}
