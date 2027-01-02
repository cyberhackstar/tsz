import { IntakeFields } from './intake';
import { Branch, isPaused, upcoming } from './core';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import {
  Api,
  Membership,
  Payment,
  PlanType,
  Toast,
  Trainer,
  User,
  daysLeft,
  money,
  today,
} from './core';
import { Plans } from './plans';
type Form = { value: any; reset(): void };
/** Members list for owner and trainers; the same component lists trainers for the owner. */
@Component({
  imports: [FormsModule, RouterLink, IntakeFields],
  styles: [
    `
      .coach-access [role='switch'] {
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 10px;
        min-height: 40px;
      }
      .coach-access [role='switch']::after {
        content: '';
        display: block;
        min-width: 27px;
        height: 15px;
        border-radius: 20px;
        background: radial-gradient(circle at 7px, #dbdad4 5px, transparent 6px), #474641;
      }
      .coach-access [aria-checked='true']::after {
        background: radial-gradient(circle at 20px, #161512 5px, transparent 6px), var(--gold);
      }
      .coach-access [aria-checked='true'] {
        border-color: #8f7442;
        color: var(--gold);
      }
      @media (max-width: 1100px) {
        .coach-access table,
        .coach-access tbody {
          display: block;
          white-space: normal;
        }
        .coach-access thead {
          display: none;
        }
        .coach-access tr {
          display: grid;
          grid-template-columns: 1fr auto;
          gap: 8px;
          align-items: center;
          padding: 6px 0;
        }
        .coach-access tr + tr {
          margin-top: 18px;
          padding-top: 22px;
          border-top: 1px solid var(--line);
        }
        .coach-access td {
          padding: 0;
          min-width: 0;
          border: 0;
          overflow-wrap: anywhere;
        }
        .coach-access td:nth-child(3)::after {
          content: ' assigned';
        }
        .coach-access td:nth-child(2),
        .coach-access td:nth-child(4) {
          text-align: right;
        }
        .coach-access td:nth-child(n + 5) {
          grid-column: 1/-1;
          margin-top: 6px;
        }
        .coach-access td:nth-child(6) {
          display: flex;
          gap: 8px;
          flex-wrap: wrap;
        }
        .coach-access td:first-child b {
          font-size: 18px;
        }
        .coach-access [role='switch'] {
          min-height: 44px;
        }
      }
    `,
  ],
  template: ` <div class="head">
      <h1>{{ trainersPage ? 'Trainers' : 'Members' }}</h1>
      @if (admin) {
        <a routerLink="/app/renewals" class="btn ghost">Renewal desk</a>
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
      <form class="panel" #f="ngForm" (ngSubmit)="add(f, profile)">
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
        </div>
        <tsz-intake
          #profile
          [hidden]="trainersPage"
          [style.display]="trainersPage ? 'none' : null"
        />
        <button class="btn" [disabled]="f.invalid || profile.invalid() || saving()">
          Create account
        </button>
      </form>
    }
    @if (trainersPage) {
      <p class="mute">
        Membership access applies only to assigned members. Blocking a trainer switches both
        permissions off.
      </p>
      <div class="panel scroll coach-access">
        <table>
          <thead>
            <tr>
              <th>Name</th>
              <th>Mobile</th>
              <th>Members</th>
              <th>Account</th>
              <th>Membership access</th>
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
                  <div style="display:grid;gap:7px;justify-items:stretch">
                    <button
                      type="button"
                      class="btn ghost small"
                      role="switch"
                      [attr.aria-checked]="!!t.editDates"
                      [disabled]="!t.active || saving()"
                      (click)="grant(t, 'editDates')"
                    >
                      Edit dates · {{ t.editDates ? 'On' : 'Off' }}
                    </button>
                    <button
                      type="button"
                      class="btn ghost small"
                      role="switch"
                      [attr.aria-checked]="!!t.takePayments"
                      [disabled]="!t.active || saving()"
                      (click)="grant(t, 'takePayments')"
                    >
                      Offline payments · {{ t.takePayments ? 'On' : 'Off' }}
                    </button>
                  </div>
                </td>
                <td>
                  <button class="btn ghost small" (click)="toggle(t)">
                    {{ t.active ? 'Block' : 'Unblock' }}
                  </button>
                  <button class="btn ghost small" (click)="reset(t)">Reset password</button>
                </td>
              </tr>
            } @empty {
              <tr>
                <td colspan="6" class="mute">No trainers yet.</td>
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
          <option value="future">Upcoming</option>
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
                  @if (m.active && upcoming(m)) {
                    <br /><small>Starts {{ m.validFrom }}</small>
                  }
                  @if (m.active && isPaused(m)) {
                    <br /><small class="gold">Paused through {{ m.pauseThrough }}</small>
                  }
                </td>
                @if (admin) {
                  <td>
                    @if (m.active && m.reminders && m.validUntil) {
                      <a class="btn ghost small" target="_blank" rel="noopener" [href]="remind(m)"
                        >WhatsApp</a
                      >
                    } @else {
                      <a class="link" [routerLink]="['/app/members', m.id]">Profile</a>
                    }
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
  upcoming = upcoming;
  saving = signal(false);
  async grant(t: Trainer, key: 'takePayments' | 'editDates') {
    if (
      this.saving() ||
      !confirm(
        `${t[key] ? 'Remove' : 'Grant'} ${key === 'editDates' ? 'membership date' : 'offline payment'} access for ${t.name}?`,
      )
    )
      return;
    this.saving.set(true);
    try {
      await this.api.put('/membership-desk/trainers/' + t.id, {
        editDates: t.editDates,
        takePayments: t.takePayments,
        revision: t.accessRevision,
        [key]: !t[key],
      });
      this.toast.show('Membership access updated.');
    } finally {
      this.saving.set(false);
      await this.load();
    }
  }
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
          (f === 'future'
            ? m.active && upcoming(m)
            : f === 'paused'
              ? m.active && isPaused(m)
              : f === 'due'
                ? d < 0
                : !upcoming(m) && !isPaused(m) && d >= 0 && (f !== 'soon' || d <= 7))) &&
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
  async add(f: Form, profile: IntakeFields) {
    if (this.saving() || profile.invalid()) return;
    this.saving.set(true);
    try {
      this.created.set(
        await this.api.post(
          this.trainersPage ? '/trainers' : '/members',
          this.trainersPage ? f.value : { ...f.value, intake: profile.value() },
        ),
      );
      this.adding.set(false);
      await this.load();
    } finally {
      this.saving.set(false);
    }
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
