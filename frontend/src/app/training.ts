import { Component, HostListener, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  Api,
  upcoming,
  isPaused,
  Branch,
  Toast,
  User,
  today,
  shortDate,
  clockTime,
  money,
} from './core';

interface Pack {
  id: number;
  remaining: number;
  total: number;
  expiresOn: string;
  paymentId: number;
}
interface Slot {
  id: number;
  trainer: string;
  member: string | null;
  startsAt: string;
  branchId: number;
  revision: number;
  started: boolean;
  state: string;
}
interface Calendar {
  slots: Slot[];
  packs: Pack[];
}
const plus = (days: number) =>
  new Date(Date.parse(today()) + days * 86400000).toISOString().slice(0, 10);
@Component({
  imports: [FormsModule, RouterLink],
  templateUrl: './training.html',
  styles: `
    .hero-line {
      padding: 18px;
      border-radius: 6px;
      background: linear-gradient(110deg, #242218, #141414 80%);
      display: flex;
      align-items: center;
      gap: 24px;
      flex-wrap: wrap;
    }
    .hero-line .num {
      color: var(--gold);
      font-size: 64px;
      line-height: 1;
    }
    .hero-line p {
      margin: 0;
    }
    .when {
      display: grid;
      grid-template-columns: minmax(98px, auto) 1fr;
      gap: 16px;
      align-items: center;
    }
    .when .num {
      font-size: 32px;
    }
    .when small {
      display: block;
      color: var(--mute);
    }
    .list li {
      padding: 20px 0;
    }
    .list li:last-child {
      padding-bottom: 0;
    }
    .state {
      font-size: 12px;
      letter-spacing: 0.05em;
    }
    .pack-list {
      margin: 16px 0 0;
    }
    .expiry {
      color: var(--mute);
    }
  `,
})
export class Training {
  api = inject(Api);
  toast = inject(Toast);
  role = this.api.user()!.role;
  admin = this.role === 'ADMIN';
  client = this.role === 'MEMBER';
  busy = signal(false);
  members = signal<User[]>([]);
  branches = signal<Branch[]>([]);
  calendar = signal<Calendar | null>(null);
  packs = signal<Pack[]>([]);
  selected = signal(0);
  past = signal(false);
  short = shortDate;
  time = clockTime;
  money = money;
  today = today();
  latest = plus(89);
  open = { date: plus(1), hour: 9 };
  hours = Array.from({ length: 24 }, (_, i) => i);
  sale = {
    count: 8,
    amount: null as number | null,
    expiresOn: plus(60),
    mode: 'UPI',
    requestId: '',
  };
  available = computed(() =>
    this.packs()
      .filter((p) => p.expiresOn >= this.today)
      .reduce((s, p) => s + p.remaining, 0),
  );
  rows = computed(() => this.calendar()?.slots.filter((s) => s.started === this.past()) ?? []);
  location = (id: number) => this.branches().find((b) => b.id === id)?.name;
  me = signal(this.api.user()!);
  paused = (s: Slot) => isPaused(this.me(), s.startsAt.slice(0, 10));
  valid = (s: Slot) =>
    this.packs().some((p) => p.expiresOn >= s.startsAt.slice(0, 10) && p.remaining > 0);
  constructor() {
    this.load();
  }
  @HostListener('window:tsz-refresh') reloadUpdates() {
    if (!this.busy()) this.load();
  }
  async load() {
    const [calendar, locations, me] = await Promise.all([
      this.api.get<Calendar>('/training'),
      this.api.get<Branch[]>('/branches'),
      this.client ? this.api.get<User>('/me') : null,
    ]);
    if (me) this.me.set(me);
    this.calendar.set(calendar);
    this.branches.set(locations);
    if (this.client) this.packs.set(calendar.packs);
    if (this.admin) {
      this.members.set(
        (await this.api.get<User[]>('/members')).filter(
          (m) =>
            m.active &&
            !upcoming(m) &&
            !isPaused(m) &&
            m.trainerId &&
            m.validUntil &&
            m.validUntil >= this.today,
        ),
      );
      if (this.selected()) await this.choose(this.selected());
    }
  }
  async choose(id: number) {
    this.selected.set(id);
    this.packs.set([]);
    if (!id) return;
    const packs = await this.api.get<Pack[]>('/training/packs/' + id);
    if (id === this.selected()) this.packs.set(packs);
  }
  async work(task: () => Promise<unknown>, message: string) {
    if (this.busy()) return;
    this.busy.set(true);
    try {
      await task();
      this.toast.show(message);
      await this.load();
    } finally {
      this.busy.set(false);
    }
  }
  sell() {
    const id = this.selected();
    if (
      !id ||
      !this.sale.amount ||
      !confirm(
        'Record ' +
          money(this.sale.amount) +
          ' received from ' +
          this.members().find((m) => m.id === id)?.name +
          ' for ' +
          this.sale.count +
          ' sessions?',
      )
    )
      return;
    this.sale.requestId ||= crypto.randomUUID();
    this.work(async () => {
      await this.api.post('/training/packs/' + id, this.sale);
      this.sale.requestId = '';
      this.sale.amount = null;
    }, 'Session pack credited and receipt created.');
  }
  publish() {
    this.work(() => this.api.post('/training/slots', this.open), 'Session published.');
  }
  reserve(s: Slot) {
    if (confirm('Reserve this hour for one credit?'))
      this.work(() => this.api.put('/training/slots/' + s.id, {}), 'Session reserved.');
  }
  cancel(s: Slot) {
    if (
      confirm(
        s.state === 'OPEN'
          ? 'Remove this hour?'
          : 'Cancel this session and return the credit to its original pack?',
      )
    )
      this.work(
        () => this.api.delete('/training/slots/' + s.id + '?revision=' + s.revision),
        'Calendar updated.',
      );
  }
  finish(s: Slot, state: string) {
    if (
      confirm(
        'Close this booking as ' +
          state.toLowerCase().replace('_', ' ') +
          '? This uses one credit.',
      )
    )
      this.work(
        () => this.api.post('/training/slots/' + s.id + '/close?revision=' + s.revision, { state }),
        'Session closed.',
      );
  }
}
