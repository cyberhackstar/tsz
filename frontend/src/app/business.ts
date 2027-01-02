import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink, Router, ActivatedRoute } from '@angular/router';
import { Api, Branch, Toast, money, shortDate, today } from './core';

interface Channel {
  channel: string;
  enquiries: number;
  enrolled: number;
  paid: number;
  collected: number;
}
interface Location {
  branch: Branch;
  collected: number;
  spent: number;
  active: number;
  visits: number;
  expiring: number;
  opportunity: number;
  channels: Channel[];
}
interface Contact {
  loggedAt: string;
  note: string;
  outcome: string;
  followUp: string;
}
interface Task {
  branchId: number;
  audience: 'LEAD' | 'MEMBER';
  whatsApp: boolean;
  id: number;
  name: string;
  phone: string;
  reason: string;
  due: string;
  value: number;
  last: Contact | null;
}
interface Report {
  today: string;
  locations: Location[];
  tasks: Task[];
}
interface Dispatch {
  enabled: boolean;
  recent: { id: number; memberId: number; requestedAt: string; state: string; expiry: string }[];
}
const addDays = (n: number) =>
  new Date(Date.parse(today()) + n * 86400000).toISOString().slice(0, 10);

@Component({
  imports: [RouterLink, FormsModule],
  templateUrl: './business.html',
  styleUrl: './business.css',
})
export class Business {
  private api = inject(Api);
  private toast = inject(Toast);
  outreach = inject(Router).url.includes('follow-ups');
  report = signal<Report | null>(null);
  failed = signal(false);
  branch = signal(Number(inject(ActivatedRoute).snapshot.queryParamMap.get('branch')) || 0);
  days = signal(30);
  rate = signal(70);
  later = signal(false);
  money = money;
  short = shortDate;
  selected = signal<Task | null>(null);
  history = signal<Contact[]>([]);
  dispatch = signal<Dispatch | null>(null);
  busy = signal(false);
  search = signal('');
  tomorrow = addDays(1);
  log = { outcome: 'SPOKE', next: addDays(3), note: '' };
  locations = computed(
    () =>
      this.report()?.locations.filter((l) => !this.branch() || l.branch.id === this.branch()) ?? [],
  );
  sums = computed(() =>
    this.locations().reduce(
      (a, b) => ({
        active: a.active + b.active,
        visits: a.visits + b.visits,
        collected: a.collected + b.collected,
        spent: a.spent + b.spent,
        expiring: a.expiring + b.expiring,
        opportunity: a.opportunity + b.opportunity,
      }),
      { active: 0, visits: 0, collected: 0, spent: 0, expiring: 0, opportunity: 0 },
    ),
  );
  funnel = computed(() => {
    const byName = new Map<string, Channel>();
    for (const x of this.locations().flatMap((l) => l.channels)) {
      const c = byName.get(x.channel) ?? {
        channel: x.channel,
        enquiries: 0,
        enrolled: 0,
        paid: 0,
        collected: 0,
      };
      c.enquiries += x.enquiries;
      c.enrolled += x.enrolled;
      c.paid += x.paid;
      c.collected += x.collected;
      byName.set(x.channel, c);
    }
    return [...byName.values()].sort((a, b) => b.collected - a.collected);
  });
  counts = computed(() =>
    this.funnel().reduce(
      (a, b) => ({
        enquiries: a.enquiries + b.enquiries,
        enrolled: a.enrolled + b.enrolled,
        paid: a.paid + b.paid,
      }),
      { enquiries: 0, enrolled: 0, paid: 0 },
    ),
  );
  projection = computed(() => Math.round((this.sums().opportunity * this.rate()) / 100));
  tasks = computed(
    () => this.report()?.tasks.filter((t) => !this.branch() || this.branch() === t.branchId) ?? [],
  );
  due = computed(() => this.tasks().filter((t) => t.due <= this.report()!.today));
  visible = computed(() =>
    this.tasks().filter(
      (t) =>
        t.due > this.report()!.today === this.later() &&
        (t.name + ' ' + t.reason + ' ' + t.phone)
          .toLowerCase()
          .includes(this.search().trim().toLowerCase()),
    ),
  );
  constructor() {
    this.load();
  }
  async load(period = this.days()) {
    this.days.set(period);
    this.failed.set(false);
    try {
      const data = await this.api.get<Report>('/business?days=' + period);
      if (this.days() === period) {
        if (!data.locations.some((x) => x.branch.id === this.branch())) this.branch.set(0);
        this.report.set(data);
      }
      if (this.outreach) this.dispatch.set(await this.api.get<Dispatch>('/deliveries'));
    } catch {
      this.failed.set(true);
    }
  }
  whatsapp(t: Task) {
    const message =
      t.audience === 'LEAD'
        ? 'would you like to arrange a visit to The Sweat Zone?'
        : t.reason === 'Missed a week'
          ? 'can we help you find a new training slot?'
          : 'can we help with your membership at The Sweat Zone?';
    return (
      'https://wa.me/91' + t.phone + '?text=' + encodeURIComponent('Hi ' + t.name + ', ' + message)
    );
  }
  branchName(id: number) {
    return this.report()?.locations.find((b) => b.branch.id === id)?.branch.name;
  }
  path(t: Task) {
    return '/business/contacts/' + t.audience + '/' + t.id;
  }
  async edit(t: Task) {
    this.selected.set(this.selected() === t ? null : t);
    if (!this.selected()) return;
    this.history.set([]);
    this.log = { outcome: 'SPOKE', next: addDays(3), note: '' };
    const items = await this.api.get<Contact[]>(this.path(t));
    if (t === this.selected()) this.history.set(items);
  }
  async save(t: Task) {
    if (this.busy()) return;
    this.busy.set(true);
    try {
      await this.api.post(this.path(t), this.log);
      this.toast.show('Follow-up scheduled for ' + shortDate(this.log.next) + '.');
      this.selected.set(null);
      await this.load();
    } finally {
      this.busy.set(false);
    }
  }
}
