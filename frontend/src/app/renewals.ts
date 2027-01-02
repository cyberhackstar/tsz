import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Api, Branch, User, Trainer, today, isPaused, upcoming, daysLeft, Toast } from './core';

type Channel = 'EMAIL' | 'IN_APP';
interface Notice {
  id: number;
  memberId: number;
  expiry: string;
  channel: Channel;
  createdAt: string;
  status: string;
}
interface Change {
  id: number;
  targetId: number;
  targetName: string;
  actorId: number | null;
  actorName: string;
  actorRole: string;
  changedAt: string;
  action: string;
  reason: string;
  beforeStart: string;
  beforeEnd: string;
  afterStart: string;
  afterEnd: string;
  receiptId: number | null;
}

@Component({
  imports: [FormsModule, RouterLink],
  templateUrl: './renewals.html',
  styleUrl: './renewals.css',
})
export class Renewals {
  private api = inject(Api);
  private toast = inject(Toast);
  private route = inject(ActivatedRoute);
  private members = signal<User[]>([]);
  trainers = signal<Trainer[]>([]);
  branches = signal<Branch[]>([]);
  ready = signal(false);
  expanded = signal(false);
  busy = signal(false);
  sending = signal(false);
  emailEnabled = signal(false);
  names = computed(() => new Map(this.members().map((m) => [m.id, m.name])));
  soon = computed(() => this.members().filter((m) => this.due(m, 7)).length);
  lapsed = computed(() => this.members().filter((m) => this.state(m) === 'Expired').length);
  missing = computed(() => this.members().filter((m) => this.state(m) === 'No dates').length);
  count = computed(() => this.members().length);
  channels = signal<Notice[]>([]);
  history = signal<Change[]>([]);
  more = signal(false);
  page = signal(0);
  target = signal(Number(this.route.snapshot.queryParamMap.get('target')) || 0);
  tab = signal(this.target() ? 'Activity' : 'Directory');
  modes = ['Directory', 'Activity', 'Messages'];
  filters = [
    'Everyone',
    'Within 7 days',
    'Within 15 days',
    'Within 30 days',
    'Active',
    'Expired',
    'No dates',
    'Upcoming',
    'Paused',
    'Blocked',
    'Review requested',
    'Email enabled',
  ];
  empty = { query: '', mode: 'Everyone', from: '', through: '', trainer: 0, branch: 0 };
  criteria = signal({ ...this.empty });
  chosen = signal<Set<number>>(new Set());
  preview = signal<{ channel: Channel; people: User[]; excluded: number } | null>(null);
  result = signal('');
  days = daysLeft;
  activePage = signal(0);
  size = 25;
  trainer = (m: User) => this.trainers().find((t) => t.id === m.trainerId)?.name ?? 'Unassigned';
  branch = (m: User) => this.branches().find((b) => b.id === m.branchId)?.name ?? '';
  state(m: User) {
    if (!m.active) return 'Blocked';
    if (!m.validUntil) return 'No dates';
    if (upcoming(m)) return 'Upcoming';
    if (isPaused(m)) return 'Paused';
    return daysLeft(m.validUntil) < 0 ? 'Expired' : 'Active';
  }
  due(m: User, n: number) {
    return this.state(m) === 'Active' && daysLeft(m.validUntil) <= n;
  }
  matched = computed(() => {
    const q = this.criteria();
    return this.members()
      .filter((m) => {
        if (
          (q.trainer && (m.trainerId ?? -1) !== q.trainer) ||
          (q.branch && q.branch !== m.branchId)
        )
          return false;
        if (
          (q.from && (!m.validUntil || m.validUntil < q.from)) ||
          (q.through && (!m.validUntil || m.validUntil > q.through))
        )
          return false;
        if (
          q.query &&
          ![m.name, m.phone, m.email, m.goal, String(m.id)].some((v) =>
            v?.toLowerCase().includes(q.query.trim().toLowerCase()),
          )
        )
          return false;
        if (q.mode.startsWith('Within')) return this.due(m, Number(q.mode.split(' ')[1]));
        if (q.mode === 'Review requested') return m.starterState === 'REVIEW';
        if (q.mode === 'Email enabled') return m.emailOptIn && m.active;
        return q.mode === 'Everyone' || q.mode === this.state(m);
      })
      .sort(
        (a, b) =>
          (a.validUntil || 'z').localeCompare(b.validUntil || 'z') || a.name.localeCompare(b.name),
      );
  });
  displayed = computed(() =>
    this.matched().slice(this.activePage() * this.size, (this.activePage() + 1) * this.size),
  );
  scope = computed(() =>
    this.chosen().size ? this.matched().filter((m) => this.chosen().has(m.id)) : this.matched(),
  );
  eligible = computed(() => this.scope().filter((m) => m.active && !!m.validUntil));
  mailList = computed(() => this.eligible().filter((m) => m.emailOptIn && m.email));
  columns: { label: string; on: boolean; value: (m: User) => unknown }[] = [
    { label: 'Member ID', on: true, value: (m) => m.id },
    { label: 'Name', on: true, value: (m) => m.name },
    { label: 'Mobile', on: true, value: (m) => m.phone },
    { label: 'Email', on: true, value: (m) => m.email },
    { label: 'Trainer', on: true, value: (m) => this.trainer(m) },
    { label: 'Branch', on: true, value: (m) => this.branch(m) },
    { label: 'Status', on: true, value: (m) => this.state(m) },
    { label: 'Start', on: true, value: (m) => m.validFrom },
    { label: 'Expiry', on: true, value: (m) => m.validUntil },
    { label: 'Days left', on: true, value: (m) => (m.validUntil ? daysLeft(m.validUntil) : '') },
    { label: 'Joined', on: false, value: (m) => m.joinedOn },
    { label: 'Goal', on: false, value: (m) => m.goal },
    { label: 'Email opt-in', on: false, value: (m) => m.emailOptIn },
    { label: 'SMS opt-in', on: false, value: (m) => m.smsOptIn },
    { label: 'WhatsApp opt-in', on: false, value: (m) => m.reminders },
  ];
  constructor() {
    this.refresh();
  }
  async refresh() {
    if (this.busy()) return;
    this.busy.set(true);
    try {
      const [members, trainers, branches] = await Promise.all([
        this.api.get<User[]>('/members'),
        this.api.get<Trainer[]>('/trainers'),
        this.api.get<Branch[]>('/branches'),
        this.messages(),
        this.events(0),
      ]);
      this.members.set(members);
      this.trainers.set(trainers);
      this.branches.set(branches);
      this.change({});
      this.ready.set(true);
    } finally {
      this.busy.set(false);
    }
  }
  async events(page: number) {
    const target = this.target();
    const data = await this.api.get<{ rows: Change[]; more: boolean }>(
      '/membership-desk/history?target=' + target + '&page=' + page,
    );
    if (target !== this.target()) return;
    this.history.set(data.rows);
    this.more.set(data.more);
    this.page.set(page);
  }
  async messages() {
    const result = await this.api.get<{ emailEnabled: boolean; recent: Notice[] }>(
      '/renewal-notices',
    );
    this.emailEnabled.set(result.emailEnabled);
    this.channels.set(result.recent);
  }
  preset(mode: string) {
    this.change({ ...this.empty, mode });
  }
  change(newValue: Partial<typeof this.empty>) {
    this.activePage.set(0);
    this.chosen.set(new Set());
    this.preview.set(null);
    this.result.set('');
    this.criteria.update((prev) => ({ ...prev, ...newValue }));
  }
  switchTab(mode: string) {
    this.tab.set(mode);
    this.preview.set(null);
    if (mode === 'Messages') this.messages();
    if (mode === 'Activity') this.events(0);
  }
  choose(id: number) {
    const next = new Set(this.chosen());
    if (next.has(id)) next.delete(id);
    else next.add(id);
    this.chosen.set(next);
    this.preview.set(null);
  }
  chooseAll() {
    this.chosen.set(
      this.chosen().size === this.matched().length
        ? new Set()
        : new Set(this.matched().map((m) => m.id)),
    );
    this.preview.set(null);
  }
  download() {
    const cols = this.columns.filter((c) => c.on);
    if (!cols.length) {
      this.toast.show('Choose columns to download.');
      return;
    }
    if (!this.scope().length) return;
    const cell = (raw: unknown) => {
      const value = String(raw ?? '').replace(/[\r\n\t]/g, ' ');
      const clean =
        typeof raw === 'string' && /^[\s\u0000-\u001f]*[+=@\-]/.test(value) ? "'" + value : value;
      return '"' + clean.replace(/"/g, '""') + '"';
    };
    const lines = [
      cols.map((c) => c.label),
      ...this.scope().map((m) => cols.map((c) => c.value(m))),
    ];
    const blob = new Blob(['\uFEFF' + lines.map((row) => row.map(cell).join(',')).join('\r\n')], {
      type: 'text/csv;charset=utf-8',
    });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = 'TSZ-members-' + today() + '.csv';
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 1000);
  }
  body(m: User) {
    return (
      'Your membership expiry date at The Sweat Zone is ' +
      m.validUntil +
      '. Renew in the member app or visit the front desk. If you already renewed, please disregard this reminder.'
    );
  }
  draft(m: User, type: string) {
    const msg = encodeURIComponent(this.body(m));
    if (type === 'email')
      return (
        'mailto:' +
        encodeURIComponent(m.email!) +
        '?subject=The%20Sweat%20Zone%20%C2%B7%20Membership%20reminder&body=' +
        msg
      );
    return type === 'sms'
      ? 'sms:+91' + m.phone + '?body=' + msg
      : 'https://wa.me/91' + m.phone + '?text=' + msg;
  }
  prepare(channel: Channel) {
    const people = channel === 'EMAIL' ? this.mailList() : this.eligible();
    if (!people.length || people.length > 50) return;
    this.preview.set({ channel, people, excluded: this.scope().length - people.length });
    this.result.set('');
  }
  async submit() {
    const p = this.preview();
    if (!p || this.sending()) return;
    this.sending.set(true);
    try {
      const data = await this.api.post<{ accepted: number; skipped: number }>('/renewal-notices', {
        channel: p.channel,
        recipients: p.people.map((m) => ({
          memberId: m.id,
          expiry: m.validUntil,
          email: p.channel === 'EMAIL' ? m.email : null,
        })),
      });
      this.result.set(
        data.accepted +
          (p.channel === 'EMAIL' ? ' queued' : ' posted') +
          ' · ' +
          data.skipped +
          ' skipped after checking expiry, preferences and duplicates.',
      );
      this.preview.set(null);
      this.chosen.set(new Set());
      await this.messages();
    } finally {
      this.sending.set(false);
    }
  }
}
