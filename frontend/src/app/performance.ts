import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, Toast, money } from './core';

interface Card {
  id: number;
  name: string;
  clients: number;
  activeClients: number;
  termsEnded: number;
  renewed: number;
  retention: number | null;
  collections: number;
  commissionPaid: number;
  commissionRate: number;
  estimatedCommission: number;
  weeklyVisits: number;
  measured: number;
  towardGoal: number;
  liftingUp: number;
  sessions: number;
}

@Component({
  imports: [FormsModule],
  template: `
    <div class="head">
      <div>
        <div class="eyebrow"><i></i>Coaching</div>
        <h1>{{ owner ? 'Trainer performance' : 'My results' }}<span class="gold">.</span></h1>
      </div>
      <label
        >Period<select [ngModel]="days" (ngModelChange)="load($event)">
          <option [ngValue]="30">30 days</option>
          <option [ngValue]="90">90 days</option>
          <option [ngValue]="180">180 days</option>
        </select></label
      >
    </div>
    @for (t of cards(); track t.id) {
      <article class="panel">
        <div class="between">
          <h2>{{ t.name }}</h2>
          <span class="gold">{{ money(t.collections) }} collected</span>
        </div>
        <div class="stats">
          <div>
            Retention<span class="num gold">{{
              t.retention === null ? '—' : t.retention + '%'
            }}</span>
            <small class="mute">{{ t.renewed }} of {{ t.termsEnded }} ended terms renewed</small>
          </div>
          <div>
            Active clients<span class="num">{{ t.activeClients }}</span>
            <small class="mute">of {{ t.clients }} assigned</small>
          </div>
          <div>
            Visits a week<span class="num">{{ t.weeklyVisits }}</span>
            <small class="mute">per active client</small>
          </div>
          <div>
            Weight goal<span class="num">{{ t.towardGoal }}/{{ t.measured }}</span>
            <small class="mute">moving the right way</small>
          </div>
          <div>
            Stronger<span class="num">{{ t.liftingUp }}</span>
            <small class="mute">clients with a new best lift</small>
          </div>
          <div>
            PT sessions<span class="num">{{ t.sessions }}</span>
            <small class="mute">completed</small>
          </div>
        </div>
        <p>
          Commission paid {{ money(t.commissionPaid) }} · At {{ t.commissionRate }}% this period’s
          collections come to {{ money(t.estimatedCommission) }}
        </p>
        @if (owner) {
          <form class="row" #f="ngForm" (ngSubmit)="save(t)">
            <label
              >Default commission (%)<input
                type="number"
                name="rate"
                min="0"
                max="100"
                step="1"
                required
                [(ngModel)]="t.commissionRate"
            /></label>
            <button class="btn small" [disabled]="f.invalid">Save rate</button>
          </form>
        }
      </article>
    } @empty {
      <p class="panel mute">{{ loading() ? 'Loading…' : 'No trainers yet.' }}</p>
    }
  `,
})
export class Performance {
  private api = inject(Api);
  private toast = inject(Toast);
  money = money;
  owner = this.api.user()!.role === 'ADMIN';
  days = 90;
  cards = signal<Card[]>([]);
  loading = signal(true);
  constructor() {
    this.load(this.days);
  }
  async load(days: number) {
    this.days = days;
    const report = await this.api.get<{ trainers: Card[] }>('/performance?days=' + days);
    if (days !== this.days) return;
    this.cards.set(report.trainers);
    this.loading.set(false);
  }
  async save(card: Card) {
    await this.api.put(`/performance/${card.id}/rate`, { rate: card.commissionRate });
    this.toast.show('Commission rate saved.');
    await this.load(this.days);
  }
}
