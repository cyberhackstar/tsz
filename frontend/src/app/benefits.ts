import { Component, HostListener, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import qrcode from 'qrcode';
import { Api, Toast, today, money } from './core';

interface Rules {
  version: number;
  pauseDays: number;
  referralDays: number;
}
interface Pause {
  id: number;
  memberId: number;
  startsOn: string;
  endsOn: string;
  requestedOn: string;
  creditedDays: number;
}
interface RequestView {
  pause: Pause;
  member: string;
  state: string;
}
interface Referral {
  leadId: number;
  inviterId: number;
  memberId: number | null;
  receipt: { id: number; amount: number; paidOn: string; plan: string } | null;
  inviter: string;
  visitor: string;
  state: string;
  days: number;
  awarded: string | null;
}
interface Account {
  rules: Rules;
  requests: RequestView[];
  code: string | null;
  eligible: boolean;
  enquiries: number;
  paid: number;
  earned: number;
  validUntil: string | null;
}
interface Desk {
  rules: Rules;
  requests: RequestView[];
  referrals: Referral[];
}
const base = '/benefits';
const open = ['PENDING', 'ACTIVE', 'SCHEDULED'];
const days = (start: string, end: string) =>
  Math.round((Date.parse(end) - Date.parse(start)) / 86400000) + 1;
@Component({
  imports: [FormsModule, RouterLink],
  templateUrl: './benefits.html',
  styleUrl: './benefits.css',
})
export class Benefits {
  private api = inject(Api);
  private toast = inject(Toast);
  owner = this.api.user()?.role === 'ADMIN';
  busy = signal(false);
  error = signal('');
  desk = signal<Desk | null>(null);
  account = signal<Account | null>(null);
  requests = computed(() => this.desk()?.requests ?? this.account()?.requests ?? []);
  current = computed(() => this.requests().filter((r) => open.includes(r.state)));
  past = signal(false);
  search = signal('');
  contains = (name: string) => name.toLowerCase().includes(this.search().toLowerCase().trim());
  visible = computed(() =>
    this.requests().filter(
      (r) => open.includes(r.state) !== this.past() && this.contains(r.member),
    ),
  );
  referrals = computed(
    () =>
      this.desk()
        ?.referrals.filter((r) => this.contains(r.inviter + ' ' + r.visitor))
        .sort((a, b) => Number(this.canCredit(b)) - Number(this.canCredit(a))) ?? [],
  );
  canCredit = (r: Referral) => r.state === 'PAID' && r.days > 0;
  awaiting = computed(() => this.current().filter((r) => r.state === 'PENDING').length);
  ready = computed(() => this.desk()?.referrals.filter(this.canCredit).length ?? 0);
  money = money;
  revenue = computed(
    () => this.desk()?.referrals.reduce((sum, lead) => sum + (lead.receipt?.amount ?? 0), 0) ?? 0,
  );
  granted = computed(
    () => this.desk()?.referrals.reduce((s, r) => s + (r.awarded ? r.days : 0), 0) ?? 0,
  );
  draft: Rules = { version: 0, pauseDays: 0, referralDays: 0 };
  today = today();
  start = signal(this.today);
  end = signal(this.today);
  amount = computed(() => days(this.start(), this.end()) || 0);
  left = computed(() => {
    const year = (this.start() || this.today).slice(0, 4);
    const used = this.requests().reduce(
      (s, r) => s + (r.pause.startsOn.startsWith(year) ? r.pause.creditedDays : 0),
      0,
    );
    return Math.max(0, (this.account()?.rules.pauseDays ?? 0) - used);
  });
  expected = computed(() => {
    const expiry = this.account()?.validUntil;
    if (
      !expiry ||
      this.amount() < 1 ||
      this.amount() > this.left() ||
      this.end() > expiry ||
      this.start() < this.today
    )
      return '';
    return new Date(Date.parse(expiry) + this.amount() * 86400000).toISOString().slice(0, 10);
  });
  date = (s: string) =>
    new Date(s + 'T12:00').toLocaleDateString('en-IN', {
      day: 'numeric',
      month: 'short',
      year: 'numeric',
    });
  setStart(s: string) {
    this.start.set(s);
    if (this.end() < s) this.end.set(s);
  }
  duration = (p: Pause) => days(p.startsOn, p.endsOn);
  label = (state: string) => state[0] + state.slice(1).toLowerCase();
  link = computed(() =>
    this.account()?.code ? location.origin + '/?invite=' + this.account()!.code + '#visit' : '',
  );
  share = computed(
    () =>
      'https://wa.me/?text=' +
      encodeURIComponent(
        'Come train with me at The Sweat Zone, Jaipur. Request a visit here ' + this.link(),
      ),
  );
  qr = signal('');
  constructor() {
    this.load();
  }
  @HostListener('window:tsz-refresh') reloadUpdates() {
    if (!this.busy()) this.load();
  }
  async load() {
    this.error.set('');
    try {
      if (this.owner) {
        const data = await this.api.get<Desk>(base + '/desk');
        this.draft = { ...data.rules };
        this.desk.set(data);
      } else {
        const data = await this.api.get<Account>(base + '/mine');
        this.account.set(data);
        this.qr.set('');
        if (data.code && data.eligible) {
          const link = this.link();
          const image = await qrcode.toDataURL(link, { width: 360, margin: 4 }).catch(() => '');
          if (this.link() === link) this.qr.set(image);
        }
      }
    } catch {
      this.error.set('Could not refresh benefits. Reload to check the current status.');
    }
  }
  async act(task: () => Promise<unknown>, success: string, question?: string) {
    if (this.busy() || (question && !confirm(question))) return;
    this.busy.set(true);
    this.error.set('');
    try {
      await task();
      this.toast.show(success);
      await this.load();
    } catch (e: any) {
      this.error.set(
        e.error?.message ?? 'Could not confirm this change. Reload to check the current status.',
      );
    } finally {
      this.busy.set(false);
    }
  }
  save() {
    this.act(() => this.api.put(base + '/rules', this.draft), 'Benefits updated.');
  }
  request() {
    if (!this.expected()) return;
    this.past.set(false);
    this.act(
      () => this.api.post(base + '/pauses', { startsOn: this.start(), endsOn: this.end() }),
      'Pause requested.',
    );
  }
  decide(r: RequestView, state: 'APPROVED' | 'DECLINED') {
    const summary =
      state === 'APPROVED'
        ? 'Approve this pause and add ' + this.duration(r.pause) + ' days for ' + r.member + '?'
        : 'Decline the pause for ' + r.member + '?';
    this.act(
      () => this.api.post(base + '/pauses/' + r.pause.id + '/review', { state }),
      'Review saved.',
      summary,
    );
  }
  withdraw(r: RequestView) {
    this.act(
      () => this.api.delete(base + '/pauses/' + r.pause.id),
      'Request withdrawn.',
      'Withdraw this pause request?',
    );
  }
  resume(r: RequestView) {
    this.act(
      () => this.api.post(base + '/pauses/' + r.pause.id + '/resume'),
      'Membership updated.',
      'End the pause for ' + r.member + ' and remove all unused extra days from the membership?',
    );
  }
  credit(r: Referral) {
    this.act(
      () => this.api.post(base + '/referrals/' + r.leadId + '/credit'),
      'Reward credited.',
      'Add ' + r.days + ' days to ' + r.inviter + '’s membership for referring ' + r.visitor + '?',
    );
  }
  issue() {
    this.act(() => this.api.post(base + '/invite'), 'Your invitation is ready.');
  }
  revoke() {
    this.act(
      () => this.api.delete(base + '/invite'),
      'Link disabled.',
      'Disable this link and QR code? Existing referrals will stay on record.',
    );
  }
  async copy(field: HTMLInputElement) {
    try {
      await navigator.clipboard.writeText(this.link());
      this.toast.show('Invitation copied.');
    } catch {
      field.focus();
      field.select();
      this.toast.show('Select Copy to share the highlighted link.');
    }
  }
}
