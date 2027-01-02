import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, Toast } from './core';

interface Rule {
  type: 'BIRTHDAY' | 'MISSED_WORKOUT' | 'RENEWAL' | 'REENGAGE';
  enabled: boolean;
  days: number;
}
interface Board {
  rules: Rule[];
  recent: { id: number; member: string; type: Rule['type']; sentOn: string }[];
}

@Component({
  imports: [FormsModule],
  template: `
    <div class="head">
      <div>
        <div class="eyebrow"><i></i>Member care</div>
        <h1>Journeys<span class="gold">.</span></h1>
      </div>
      <button class="btn" [disabled]="busy()" (click)="run()">Send due messages now</button>
    </div>
    <p class="mute">
      Messages appear in each member’s club updates, and as a notification on devices where they
      turned notifications on. Enabled journeys run hourly from 10 am to 5 pm. Each occasion is sent
      once.
    </p>
    @for (r of board()?.rules; track r.type) {
      <form class="panel" #f="ngForm" (ngSubmit)="save(r)">
        <h2>{{ names[r.type] }}</h2>
        <div class="fields">
          <label class="row"
            ><input
              type="checkbox"
              name="enabled"
              [(ngModel)]="r.enabled"
              style="width: auto; min-height: 0"
            />
            Enabled</label
          >
          @if (r.type !== 'BIRTHDAY') {
            <label
              >{{ help[r.type]
              }}<input type="number" name="days" min="1" max="90" required [(ngModel)]="r.days"
            /></label>
          }
          <button class="btn ghost" [disabled]="f.invalid">Save</button>
        </div>
      </form>
    }
    <section class="panel">
      <h2>Recently sent</h2>
      <ul class="list">
        @for (s of board()?.recent; track s.id) {
          <li>{{ s.sentOn }} · {{ s.member }} · {{ names[s.type] }}</li>
        } @empty {
          <li class="mute">Nothing sent yet.</li>
        }
      </ul>
    </section>
  `,
})
export class Journeys {
  private api = inject(Api);
  private toast = inject(Toast);
  board = signal<Board | null>(null);
  busy = signal(false);
  names = {
    BIRTHDAY: 'Birthday wishes',
    MISSED_WORKOUT: 'Missed workouts',
    RENEWAL: 'Renewal reminder',
    REENGAGE: 'Win back expired members',
  };
  help = {
    BIRTHDAY: '',
    MISSED_WORKOUT: 'Days without a visit',
    RENEWAL: 'Days before expiry',
    REENGAGE: 'Days after expiry',
  };
  constructor() {
    this.load();
  }
  async load() {
    this.board.set(await this.api.get<Board>('/journeys'));
  }
  async save(rule: Rule) {
    await this.api.put('/journeys/' + rule.type, { enabled: rule.enabled, days: rule.days });
    this.toast.show('Journey saved.');
    await this.load();
  }
  async run() {
    this.busy.set(true);
    try {
      const { sent } = await this.api.post<{ sent: number }>('/journeys/run');
      this.toast.show(sent === 1 ? '1 message sent.' : sent + ' messages sent.');
      await this.load();
    } finally {
      this.busy.set(false);
    }
  }
}
