import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, Toast, money, today } from './core';

interface Slip {
  id: number;
  period: string;
  basePay: number;
  rate: number;
  sales: number;
  commission: number;
  expenseId: number;
  recordedOn: string;
}
interface Pay {
  id: number;
  name: string;
  sales: number;
  paid: Slip | null;
  commissionRate: number;
  base: number;
  rate: number;
}
const lastMonth = () =>
  new Date(Date.parse(today().slice(0, 7) + '-01') - 86400000).toISOString().slice(0, 7);

@Component({
  imports: [FormsModule],
  template: `
    <div class="head">
      <div>
        <div class="eyebrow"><i></i>Team</div>
        <h1>{{ owner ? 'Trainer payroll' : 'My pay' }}<span class="gold">.</span></h1>
      </div>
      @if (owner) {
        <label
          >Completed month<input
            type="month"
            min="2000-01"
            [max]="max"
            [ngModel]="period()"
            (ngModelChange)="load($event)"
        /></label>
      }
    </div>
    @if (owner) {
      <section class="panel">
        <h2>Record pay after settlement</h2>
        <p class="mute">
          Commission uses receipts attributed to the trainer at payment time. Recording a payout
          adds one expense today and locks the month. Settle with the trainer separately.
        </p>
      </section>
      @for (p of people(); track p.id) {
        <article class="panel">
          <div class="between">
            <h2>{{ p.name }}</h2>
            <span class="gold">{{ money(p.sales) }} in collections</span>
          </div>
          @if (p.paid; as slip) {
            <p>
              Recorded {{ slip.recordedOn }} · Expense #{{ slip.expenseId }} ·
              {{ money(slip.basePay) }} base + {{ money(slip.commission) }} commission
            </p>
            <b class="gold">{{ money(slip.basePay + slip.commission) }} paid</b>
          } @else {
            <form class="fields" #form="ngForm" (ngSubmit)="save(p)">
              <label
                >Base pay (₹)<input
                  type="number"
                  name="base"
                  min="0"
                  max="10000000"
                  [(ngModel)]="p.base"
                  required
              /></label>
              <label
                >Commission (%)<input
                  type="number"
                  name="rate"
                  min="0"
                  max="100"
                  [(ngModel)]="p.rate"
                  required
              /></label>
              <div>
                Commission <b>{{ money(fee(p)) }}</b><br />Total
                <b class="gold">{{ money(p.base + fee(p)) }}</b>
              </div>
              <button
                class="btn"
                [disabled]="busy() || form.invalid || p.base + fee(p) <= 0 || !whole(p)"
              >
                Record paid
              </button>
            </form>
          }
        </article>
      } @empty {
        <p class="mute">
          {{ busy() ? 'Loading…' : 'Select a completed month to see your trainers.' }}
        </p>
      }
    } @else {
      @for (s of slips(); track s.id) {
        <article class="panel">
          <div class="between">
            <h2>{{ s.period }}</h2>
            <b class="gold">{{ money(s.basePay + s.commission) }} paid</b>
          </div>
          <p>
            Base {{ money(s.basePay) }} · Commission {{ money(s.commission) }} ({{ s.rate }}% of
            {{ money(s.sales) }})
          </p>
          <p class="mute">Recorded {{ s.recordedOn }} · TSZ-P{{ s.id }}</p>
        </article>
      } @empty {
        <p class="panel">Your pay statements will appear here once posted by the owner.</p>
      }
    }
  `,
})
export class Payroll {
  api = inject(Api);
  toast = inject(Toast);
  owner = this.api.user()!.role === 'ADMIN';
  max = lastMonth();
  period = signal(this.max);
  people = signal<Pay[]>([]);
  slips = signal<Slip[]>([]);
  money = money;
  busy = signal(false);
  fee = (p: Pay) => Math.round(p.sales * (p.rate / 100));
  whole = (p: Pay) => Number.isInteger(p.base) && Number.isInteger(p.rate);
  constructor() {
    this.load(this.period());
  }
  async load(period: string) {
    if (!this.owner) {
      this.slips.set(await this.api.get<Slip[]>('/payroll/mine'));
      return;
    }
    this.period.set(period);
    this.people.set([]);
    if (!period || period > this.max || period < '2000-01') return;
    this.busy.set(true);
    try {
      const data = await this.api.get<Pay[]>('/payroll?period=' + period);
      if (period === this.period())
        this.people.set(data.map((x) => ({ ...x, rate: x.commissionRate, base: 0 })));
    } finally {
      this.busy.set(false);
    }
  }
  async save(p: Pay) {
    if (
      this.busy() ||
      !confirm(
        'Record ' +
          money(p.base + this.fee(p)) +
          ' as paid to ' +
          p.name +
          ' for ' +
          this.period() +
          '? This locks the entry.',
      )
    )
      return;
    this.busy.set(true);
    try {
      await this.api.post('/payroll/' + p.id, {
        basePay: p.base,
        rate: p.rate,
        expectedSales: p.sales,
        period: this.period(),
      });
      this.toast.show('Payout added to expenses.');
      await this.load(this.period());
    } finally {
      this.busy.set(false);
    }
  }
}
