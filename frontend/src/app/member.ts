import { IntakeFields } from './intake';
import { Branch, upcoming } from './core';
import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  Api,
  isPaused,
  Membership,
  Payment,
  Toast,
  Trainer,
  User,
  daysLeft,
  money,
  today,
} from './core';
import { Plans } from './plans';
import { CheckoutPanel } from './checkout';
import { Journal } from './journal';
import { Barbell } from './widgets';
import { Photos } from './photos';
import { Birthday } from './birthday';

interface Visit {
  date: string;
  time: string;
}
interface Measure {
  date: string;
  weightKg?: number;
  chestCm?: number;
  waistCm?: number;
  armCm?: number;
  note?: string;
}
interface Lift {
  exercise: string;
  sets: number;
  reps: number;
  weightKg: number;
  date: string;
}

/** One member, seen by the owner, their trainer, or the member themselves. */
@Component({
  imports: [
    FormsModule,
    IntakeFields,
    Photos,
    Birthday,
    RouterLink,
    Plans,
    Barbell,
    Journal,
    CheckoutPanel,
  ],
  template: ` @if (member(); as m) {
    <div class="head">
      <div>
        @if (!own()) {
          <a routerLink="/app/members" class="mute">Back to members</a>
        }
        <h1>{{ m.name }}</h1>
        <p [class]="left() < 0 ? 'bad' : 'gold'">
          {{
            !m.active
              ? 'Account blocked'
              : upcoming(m)
                ? 'Starts ' + m.validFrom + ' · Valid until ' + m.validUntil
                : left() < 0
                  ? 'Membership not active'
                  : isPaused(m)
                    ? 'Paused through ' + m.pauseThrough + ' · Valid until ' + m.validUntil
                    : 'Active until ' + m.validUntil + ', ' + left() + ' days left'
          }}
        </p>
      </div>
      @if (own()) {
        <a class="btn" routerLink="/app/gate">{{
          checkedIn() ? 'Checked in today' : 'Gym pass'
        }}</a>
      } @else {
        <button
          class="btn"
          (click)="checkIn()"
          [disabled]="!m.active || upcoming(m) || isPaused(m) || checkedIn() || left() < 0"
        >
          {{ checkedIn() ? 'Checked in today' : 'Mark present' }}
        </button>
      }
    </div>

    @if (!own()) {
      <div class="tabs">
        @for (t of tabs(); track t) {
          <button [class.on]="current() === t" (click)="current.set(t)">{{ t }}</button>
        }
      </div>
    }

    @switch (current()) {
      @case ('overview') {
        @if (role() !== 'TRAINER') {
          <tsz-birthday [memberId]="m.id" />
        }
        @if (!own()) {
          <section class="panel">
            <div class="between">
              <div>
                <h2>Membership</h2>
                <span class="mute"
                  >{{ m.validFrom || 'Start unrecorded' }} →
                  {{ m.validUntil || 'No expiry set' }}</span
                >
              </div>
              <div class="row">
                @if (canEdit()) {
                  <button
                    class="btn ghost small"
                    [disabled]="!m.active || busy()"
                    (click)="dates.set(!dates())"
                  >
                    {{ dates() ? 'Close' : 'Edit dates' }}
                  </button>
                }
                @if (canTake()) {
                  <button
                    class="btn small"
                    [disabled]="!m.active"
                    (click)="current.set('payments')"
                  >
                    Offline payment
                  </button>
                }
                @if (role() === 'ADMIN') {
                  <a class="link" routerLink="/app/renewals" [queryParams]="{ target: m.id }"
                    >Date history</a
                  >
                }
              </div>
            </div>
            @if (dates() && canEdit()) {
              <form #period="ngForm" (ngSubmit)="setDates(period.value)">
                <p class="mute">
                  This changes access only. Use Offline payment to record money received. The owner
                  can see every change.
                </p>
                <div class="fields">
                  <label
                    >Membership start<input
                      type="date"
                      name="start"
                      [ngModel]="m.validFrom || today()"
                      required
                  /></label>
                  <label
                    >Membership end<input type="date" name="end" [ngModel]="m.validUntil" required
                  /></label>
                  <label
                    >Reason for change<input
                      name="reason"
                      ngModel
                      required
                      maxlength="250"
                      placeholder="Why are these dates changing?"
                  /></label>
                  <button
                    class="btn"
                    [disabled]="busy() || period.invalid || period.value.end < period.value.start"
                  >
                    Save dates
                  </button>
                </div>
              </form>
            }
            @if (m.starterState === 'REVIEW') {
              <p class="gold">
                Personal review requested. Check preferences before preparing plans.
              </p>
            }
            @if (m.foodChoice || m.experience) {
              <p class="mute">
                {{ m.foodChoice }} · {{ m.experience }} · {{ m.starterDays }} days per week
              </p>
            }
          </section>
        }
        @if (role() !== 'TRAINER') {
          <details class="panel" [open]="own() && !m.starterState">
            <summary style="cursor:pointer">
              <b>Contact &amp; starting plans</b> ·
              {{
                m.starterState === 'READY'
                  ? 'Plans ready'
                  : m.starterState === 'REVIEW'
                    ? 'Review requested'
                    : 'Preferences'
              }}
            </summary>
            @for (record of [m]; track record) {
              <tsz-intake #profile [initial]="record" />
              <button
                class="btn ghost"
                [disabled]="busy() || profile.invalid()"
                (click)="saveProfile(profile)"
              >
                Save preferences
              </button>
            }
          </details>
        }
        <div class="panel"><tsz-barbell [plates]="week()" [label]="week() + ' of 7 days'" /></div>
        <div class="cols">
          <div class="panel">
            <h2>Details</h2>
            @if (role() === 'ADMIN') {
              <form #f="ngForm" (ngSubmit)="saveDetails()">
                <div class="fields">
                  <label
                    >Branch<select name="branchId" [(ngModel)]="form.branchId" required>
                      @for (b of branches(); track b.id) {
                        <option [ngValue]="b.id">{{ b.name }}</option>
                      }
                    </select></label
                  ><label>Name<input name="name" [(ngModel)]="form.name" required /></label>
                  <label
                    >Mobile<input
                      name="phone"
                      [(ngModel)]="form.phone"
                      required
                      pattern="[6-9][0-9]{9}"
                  /></label>
                  <label
                    >Trainer<select name="trainer" [(ngModel)]="form.trainerId">
                      <option [ngValue]="null">None</option>
                      @for (t of trainers(); track t.id) {
                        <option [disabled]="!t.active" [ngValue]="t.id">{{ t.name }}</option>
                      }
                    </select></label
                  >
                  <label>Goal<input name="goal" [(ngModel)]="form.goal" /></label>
                  <label
                    >Height (cm)<input name="height" type="number" [(ngModel)]="form.heightCm"
                  /></label>
                  <label
                    >Account<select name="active" [(ngModel)]="form.active">
                      <option [ngValue]="true">Active</option>
                      <option [ngValue]="false">Blocked</option>
                    </select></label
                  >
                </div>
                <div class="row" style="margin-top:16px">
                  <button class="btn" [disabled]="f.invalid">Save details</button>
                  <button type="button" class="btn ghost" (click)="reset()">Reset password</button>
                </div>
              </form>
              @if (temp()) {
                <p class="gold">
                  Temporary password: <b>{{ temp() }}</b>. Share it now; it is shown only once.
                </p>
              }
            } @else {
              <ul class="list">
                <li>Mobile: {{ m.phone }}</li>
                <li>Goal: {{ m.goal || 'Not set' }}</li>
                <li>Height: {{ m.heightCm ? m.heightCm + ' cm' : 'Not set' }}</li>
                <li>Trainer: {{ trainerName() }}</li>
              </ul>
            }
          </div>
          <div class="panel">
            <h2>Recent visits</h2>
            <ul class="list">
              @for (v of visits().slice(0, 8); track v.date) {
                <li class="between">
                  <span>{{ v.date }}</span><span class="mute">{{ v.time.slice(0, 5) }}</span>
                </li>
              } @empty {
                <li class="mute">No visits yet.</li>
              }
            </ul>
          </div>
        </div>
      }
      @case ('workout') {
        <div class="panel between">
          <div>
            <b>{{ own() ? 'Train with your plan' : 'Guided workouts' }}</b><br /><small
              class="mute"
              >{{
                own()
                  ? 'Log each set and get feedback on finished sessions.'
                  : 'See completed sets, effort and coach feedback.'
              }}</small
            >
          </div>
          <a
            class="btn small"
            routerLink="/app/workouts"
            [queryParams]="own() ? {} : { memberId: m.id }"
            >{{ own() ? 'Open workout studio' : 'Review sessions' }} ↗</a
          >
        </div>
        <tsz-plans type="WORKOUT" [memberId]="m.id" [editable]="!own()" />
        <div class="cols">
          <form class="panel" #f="ngForm" (ngSubmit)="addLift(f)">
            <h2>Log a lift</h2>
            <div class="fields">
              <label>Exercise<input name="exercise" ngModel required /></label
              ><label
                >Sets<input name="sets" type="number" ngModel required min="1" max="30"
              /></label>
              <label
                >Reps<input name="reps" type="number" ngModel required min="1" max="200" /></label
              ><label
                >Weight (kg)<input name="weightKg" type="number" ngModel required min="0" max="600"
              /></label>
              <button class="btn" [disabled]="f.invalid">Save lift</button>
            </div>
          </form>
          <div class="panel">
            <h2>Personal bests</h2>
            <ul class="list">
              @for (b of bests(); track b[0]) {
                <li class="between">
                  <span>{{ b[0] }}</span><b class="gold">{{ b[1] }} kg</b>
                </li>
              } @empty {
                <li class="mute">Log a lift to start tracking.</li>
              }
            </ul>
          </div>
        </div>
      }
      @case ('diet') {
        <tsz-plans type="DIET" [memberId]="m.id" [editable]="!own()" />
      }
      @case ('journal') {
        <tsz-journal [memberId]="m.id" />
      }
      @case ('progress') {
        @if (role() !== 'ADMIN') {
          <tsz-photos [memberId]="m.id" [own]="own()" [measures]="measures()" />
        }
        @if (weights().length > 1) {
          <div class="panel">
            <div class="between">
              <h2>Weight</h2>
              <span class="num gold" style="font-size:40px"
                >{{ weights().at(-1)?.weightKg }} kg</span
              >
            </div>
            <svg
              viewBox="0 0 600 160"
              preserveAspectRatio="none"
              style="width:100%;height:180px"
              role="img"
              aria-label="Weight over time"
            >
              <polyline
                [attr.points]="line()"
                fill="none"
                stroke="var(--gold)"
                stroke-width="3"
                vector-effect="non-scaling-stroke"
              />
            </svg>
            <div class="between mute">
              <span>{{ weights()[0].date }}</span><span>{{ weights().at(-1)?.date }}</span>
            </div>
          </div>
        }
        <form class="panel" #f="ngForm" (ngSubmit)="addMeasure(f)">
          <h2>Add measurements</h2>
          <div class="fields">
            <label
              >Weight (kg)<input name="weightKg" type="number" ngModel min="20" max="300" /></label
            ><label
              >Chest (cm)<input name="chestCm" type="number" ngModel min="30" max="250"
            /></label>
            <label
              >Waist (cm)<input name="waistCm" type="number" ngModel min="30" max="250" /></label
            ><label>Arm (cm)<input name="armCm" type="number" ngModel min="10" max="100" /></label>
            <label>Note<input name="note" ngModel maxlength="250" /></label
            ><button class="btn" [disabled]="f.invalid || !f.dirty">Save</button>
          </div>
        </form>
        <div class="panel scroll">
          <table>
            <thead>
              <tr>
                <th>Date</th>
                <th>Weight</th>
                <th>Chest</th>
                <th>Waist</th>
                <th>Arm</th>
                <th>Note</th>
              </tr>
            </thead>
            <tbody>
              @for (p of measures().slice().reverse(); track $index) {
                <tr>
                  <td>{{ p.date }}</td>
                  <td>{{ p.weightKg }}</td>
                  <td>{{ p.chestCm }}</td>
                  <td>{{ p.waistCm }}</td>
                  <td>{{ p.armCm }}</td>
                  <td>{{ p.note }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
      @case ('payments') {
        @if (own()) {
          <tsz-renew [plans]="memberships()" (refreshed)="load(m.id)" />
        }
        @if (receipt(); as p) {
          <div class="panel receipt">
            <div class="proof-head">
              <img src="tsz.svg" alt="TSZ by Abhishek" width="64" height="64" />
              <h2>The Sweat Zone · Payment receipt</h2>
              <b>TSZ-{{ p.id }}</b>
            </div>
            <p>{{ receiptLocation(p.branchId) }}</p>
            <ul class="list">
              <li>Member · {{ m.name }} (#{{ m.id }})</li>
              <li>Received · {{ p.paidOn }} via {{ p.mode }}</li>
              <li>
                {{ p.training ? 'Session pack' : 'Membership' }} · {{ p.membershipName }}
                @if (p.validUntil) {
                  · Valid until {{ p.validUntil }}
                } @else {
                  · No active period
                }
              </li>
              <li>
                <b
                  >{{ p.refundOf ? 'Refund of TSZ-' + p.refundOf : 'Amount paid' }} ·
                  {{ money(p.amount) }}</b
                >
                @if (p.refunded) {
                  · Refunded
                }
              </li>
            </ul>
            <div class="row">
              <button class="btn" (click)="print()">Print or save PDF</button
              ><button class="btn ghost" (click)="receipt.set(null)">Close receipt</button>
            </div>
          </div>
        }
        @if (canTake()) {
          <form class="panel" (ngSubmit)="pay()">
            <h2>Record a payment</h2>
            <p class="mute">
              Record money already received at the desk. A current membership extends from its
              expiry. A new or expired membership starts today unless a later date is selected.
            </p>
            <div class="fields">
              <label
                >Membership<select name="membership" [(ngModel)]="membershipId">
                  @for (p of memberships(); track p.id) {
                    <option [ngValue]="p.id">
                      {{ p.name }} · {{ p.months }} mo · {{ money(p.price) }}
                    </option>
                  }
                </select></label
              >
              <label
                >Paid by<select name="mode" [(ngModel)]="mode">
                  <option>UPI</option>
                  <option>Cash</option>
                  <option>Card</option>
                </select></label
              >
              @if (canEdit() && left() < 0) {
                <label
                  >Activate on<input
                    type="date"
                    name="activation"
                    [min]="today()"
                    [(ngModel)]="activation"
                /></label>
              }
              <button
                class="btn"
                [disabled]="
                  !membershipId || busy() || !m.active || (activation && activation < today())
                "
              >
                Record payment
              </button>
            </div>
          </form>
        }
        @if (role() !== 'TRAINER') {
          <div class="panel scroll">
            <table>
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Item</th>
                  <th>Paid by</th>
                  <th>Amount</th>
                  <th>Valid until</th>
                  <th>Receipt</th>
                </tr>
              </thead>
              <tbody>
                @for (p of payments(); track p.id) {
                  <tr>
                    <td>{{ p.paidOn }}</td>
                    <td>
                      {{ p.membershipName
                      }}{{ p.refundOf ? ' · Refund' : p.refunded ? ' · Refunded' : '' }}
                    </td>
                    <td>{{ p.mode }}</td>
                    <td>{{ money(p.amount) }}</td>
                    <td>{{ p.validUntil }}</td>
                    <td><button class="link" (click)="receipt.set(p)">View receipt</button></td>
                  </tr>
                } @empty {
                  <tr>
                    <td colspan="5" class="mute">No payments yet.</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
      }
    }
  }`,
})
export class Member {
  branches = signal<Branch[]>([]);
  receiptLocation(id: number) {
    const b = this.branches().find((row) => row.id === id);
    return b ? b.address + ' · ' + b.phone : 'The Sweat Zone';
  }
  location = (id: number) => this.branches().find((b) => b.id === id)?.name;
  private branchRequest = inject(Api)
    .get<Branch[]>('/branches')
    .then((rows) => this.branches.set(rows));

  id = input<string>();
  tab = input<string>();
  private api = inject(Api);
  private toast = inject(Toast);
  money = money;
  member = signal<User | null>(null);
  visits = signal<Visit[]>([]);
  measures = signal<Measure[]>([]);
  lifts = signal<Lift[]>([]);
  payments = signal<Payment[]>([]);
  trainers = signal<Trainer[]>([]);
  memberships = signal<Membership[]>([]);
  current = signal('overview');
  temp = signal('');
  busy = signal(false);
  membershipId: number | null = null;
  mode = 'UPI';
  activation = '';
  receipt = signal<Payment | null>(null);
  print = () => window.print();
  private requestId?: string;
  form = {} as User;

  role = computed(() => this.api.user()?.role);
  own = computed(() => this.role() === 'MEMBER');
  memberId = computed(() => (this.own() ? (this.api.user()?.id ?? 0) : Number(this.id())));
  tabs = computed(() => [
    'overview',
    'workout',
    'diet',
    'progress',
    'journal',
    ...(this.own() || this.canTake() ? ['payments'] : []),
  ]);
  isPaused = isPaused;
  upcoming = upcoming;
  today = today;
  dates = signal(false);
  operator = signal<User | null>(null);
  canEdit = computed(
    () => this.role() === 'ADMIN' || (this.role() === 'TRAINER' && this.operator()?.editDates),
  );
  canTake = computed(
    () => this.role() === 'ADMIN' || (this.role() === 'TRAINER' && this.operator()?.takePayments),
  );
  async setDates(values: object) {
    if (this.busy()) return;
    this.busy.set(true);
    try {
      await this.api.put('/membership-desk/members/' + this.memberId(), {
        ...values,
        revision: this.member()?.membershipRevision,
      });
      this.dates.set(false);
      await this.done('Membership dates updated.');
    } finally {
      this.busy.set(false);
    }
  }
  async saveProfile(p: IntakeFields) {
    if (this.busy() || p.invalid()) return;
    this.busy.set(true);
    try {
      await this.api.put('/members/' + this.memberId() + '/intake', p.value());
      await this.done('Preferences saved.');
    } finally {
      this.busy.set(false);
    }
  }
  left = computed(() => daysLeft(this.member()?.validUntil ?? null));
  checkedIn = computed(() => this.visits().some((v) => v.date === today()));
  week = computed(
    () =>
      this.visits().filter((v) => (Date.parse(today()) - Date.parse(v.date)) / 864e5 < 7).length,
  );
  trainerName = computed(
    () => this.trainers().find((t) => t.id === this.member()?.trainerId)?.name ?? 'Not assigned',
  );
  weights = computed(() => this.measures().filter((p) => p.weightKg));
  line = computed(() => {
    const w = this.weights().map((p) => p.weightKg!),
      min = Math.min(...w),
      span = Math.max(...w) - min || 1;
    return w
      .map((v, i) => `${(i * 600) / Math.max(1, w.length - 1)},${145 - ((v - min) * 130) / span}`)
      .join(' ');
  });
  bests = computed(() =>
    Object.entries(
      this.lifts().reduce<Record<string, number>>((a, l) => {
        a[l.exercise] = Math.max(a[l.exercise] ?? 0, l.weightKg);
        return a;
      }, {}),
    ),
  );

  constructor() {
    effect(() => {
      const id = this.memberId();
      untracked(() => {
        this.member.set(null);
        this.dates.set(false);
        this.operator.set(null);
        this.memberships.set([]);
        this.requestId = undefined;
        this.payments.set([]);
        this.receipt.set(null);
        this.load(id);
      });
    });
    effect(() => this.current.set(this.tab() ?? 'overview'));
  }

  async load(id: number) {
    if (!id) return;
    this.temp.set('');
    const base = `/members/${id}`;
    const [m, visits, measures, lifts, trainers, actor] = await Promise.all([
      this.api.get<User>(base),
      this.api.get<Visit[]>(base + '/attendance'),
      this.api.get<Measure[]>(base + '/progress'),
      this.api.get<Lift[]>(base + '/lifts'),
      this.api.get<Trainer[]>('/trainers'),
      this.role() === 'TRAINER' ? this.api.get<User>('/me') : null,
    ]);
    if (id !== this.memberId()) return;
    this.operator.set(actor);
    this.form = { ...m };
    this.member.set(m);
    this.visits.set(visits);
    this.measures.set(measures);
    this.lifts.set(lifts);
    this.trainers.set(trainers);
    if (this.role() !== 'TRAINER') {
      const records = await this.api.get<Payment[]>(base + '/payments');
      if (id !== this.memberId()) return;
      this.payments.set(records);
    }
    if (this.own() || this.canTake()) {
      const list = (await this.api.get<Membership[]>('/memberships')).filter((p) => p.active);
      if (id !== this.memberId()) return;
      this.memberships.set(list);
      this.membershipId = list[0]?.id ?? null;
      this.activation = this.left() < 0 && this.canEdit() ? today() : '';
    }
  }

  private async done(message: string) {
    this.toast.show(message);
    await this.load(this.memberId());
  }
  async checkIn() {
    await this.api.post(`/members/${this.memberId()}/attendance`);
    await this.done('Checked in.');
  }
  async saveDetails() {
    await this.api.put(`/users/${this.memberId()}`, this.form);
    await this.done('Details saved.');
  }
  async reset() {
    if (!confirm('Reset this password? The member is signed out.')) return;
    this.temp.set(
      (
        await this.api.post<{ temporaryPassword: string }>(
          `/users/${this.memberId()}/reset-password`,
        )
      ).temporaryPassword,
    );
  }
  async addLift(f: { value: unknown; reset(): void }) {
    await this.api.post(`/members/${this.memberId()}/lifts`, f.value);
    f.reset();
    await this.done('Lift saved.');
  }
  async addMeasure(f: { value: unknown; reset(): void }) {
    await this.api.post(`/members/${this.memberId()}/progress`, f.value);
    f.reset();
    await this.done('Measurements saved.');
  }
  async pay() {
    const plan = this.memberships().find((p) => p.id === this.membershipId);
    if (
      !plan ||
      this.busy() ||
      !confirm(
        `Record ${money(plan.price)} received by ${this.mode} for ${this.member()?.name}? ${plan.name} · ${plan.months} mo · ${this.activation ? 'Starts ' + this.activation : this.left() < 0 ? 'Starts today' : 'Extends from ' + this.member()?.validUntil}`,
      )
    )
      return;
    this.busy.set(true);
    try {
      this.requestId ??= crypto.randomUUID();
      const target = this.memberId();
      const payment = await this.api.post<Payment>(`/members/${target}/payments`, {
        revision: this.member()?.membershipRevision,
        quotedPrice: plan.price,
        quotedMonths: plan.months,
        start: this.activation || null,
        membershipId: this.membershipId,
        mode: this.mode,
        requestId: this.requestId,
      });
      if (target !== this.memberId()) return;
      this.requestId = undefined;
      this.receipt.set(payment);
      await this.done('Payment recorded.');
    } finally {
      this.busy.set(false);
    }
  }
}
