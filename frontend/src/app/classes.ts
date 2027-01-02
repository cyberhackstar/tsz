import { Component, computed, HostListener, inject, signal } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import {
  LucideRefreshCw,
  LucidePlus,
  LucideCalendarPlus,
  LucideCheck,
  LucideUsers,
} from '@lucide/angular';
import {
  Api,
  Toast,
  shortDate,
  clockTime,
  Branch,
  GymClass,
  User,
  Trainer,
  isPaused,
  upcoming,
} from './core';

type Outcome = 'PRESENT' | 'ABSENT' | null;
interface Seat {
  id: number;
  revision: number;
  name: string;
  outcome: Outcome;
}
interface Register {
  classId: number;
  name: string;
  date: string;
  branchId: number;
  time: string;
  capacity: number;
  editable: boolean;
  ended: boolean;
  seats: Seat[];
}
interface Change {
  name: string;
  date: string;
  branchId: number;
  time: string;
  affected: number;
  series: boolean;
  reason: string;
}
interface History {
  sessions: Register[];
  changes: Change[];
}

@Component({
  imports: [FormsModule, LucideRefreshCw, LucidePlus, LucideCalendarPlus, LucideCheck, LucideUsers],
  templateUrl: './classes.html',
  styleUrl: './classes.css',
})
export class Classes {
  private api = inject(Api);
  private toast = inject(Toast);
  private generation = 0;
  profile = signal(this.api.user()!);
  role = this.profile().role;
  member = this.role === 'MEMBER';
  owner = this.role === 'ADMIN';
  sections = this.member ? ['Timetable', 'My history'] : ['Timetable', 'Attendance', 'Changes'];
  tab = signal(0);
  branch = signal(0);
  selectedOnly = signal(false);
  creating = signal(false);
  editing = signal<GymClass | null>(null);
  busy = signal(false);
  failed = signal(false);
  ready = signal(false);
  trainers = signal<Trainer[]>([]);
  branches = signal<Branch[]>([]);
  classes = signal<GymClass[]>([]);
  history = signal<History>({ sessions: [], changes: [] });
  location = (id: number) => this.branches().find((b) => b.id === id)?.name;
  days = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];
  shortDate = shortDate;
  clockTime = clockTime;
  visible = (row: { branchId: number }) => !this.branch() || row.branchId === this.branch();
  sessions = computed(() =>
    this.classes().filter(
      (c) =>
        this.visible(c) &&
        (!this.selectedOnly() || (this.member ? c.mine : c.trainerId === this.profile().id)),
    ),
  );
  registers = computed(() => this.history().sessions.filter(this.visible));
  changes = computed(() => this.history().changes.filter(this.visible));
  pending = (c: GymClass) =>
    isPaused(this.profile(), c.date)
      ? 'Membership paused'
      : upcoming(this.profile(), c.date)
        ? 'Before membership starts'
        : (this.profile().validUntil ?? '') < c.date
          ? 'Renew to book'
          : '';
  stats = computed(() => {
    const seats = this.registers().flatMap((c) => c.seats);
    const present = seats.filter((s) => s.outcome === 'PRESENT').length;
    const missed = seats.filter((s) => s.outcome === 'ABSENT').length;
    const marked = present + missed;
    return {
      present,
      missed,
      unmarked: seats.length - marked,
      rate: marked ? Math.round((present * 100) / marked) + '%' : '—',
    };
  });
  totals = computed(() => {
    const sessions = this.sessions();
    return {
      booked: sessions.reduce((a, c) => a + c.booked, 0),
      waiting: sessions.reduce((a, c) => a + c.waiting, 0),
      confirmed: sessions.filter((s) => s.mine && !s.waitPosition).length,
      queued: sessions.filter((s) => s.mine && s.waitPosition).length,
    };
  });
  constructor() {
    this.load();
  }
  @HostListener('window:tsz-refresh') refreshFromInbox() {
    if (!this.busy()) this.load();
  }
  @HostListener('document:visibilitychange') visibleAgain() {
    if (!document.hidden && !this.busy() && !this.editing() && !this.creating()) this.load();
  }
  async load() {
    const version = ++this.generation;
    try {
      const [classes, branches, history, trainers, user] = await Promise.all([
        this.api.get<GymClass[]>('/classes'),
        this.api.get<Branch[]>('/branches'),
        this.api.get<History>('/classes/history'),
        this.owner ? this.api.get<Trainer[]>('/trainers') : [],
        this.member ? this.api.get<User>('/me') : null,
      ]);
      if (version !== this.generation) return;
      this.classes.set(classes);
      this.branches.set(branches);
      this.history.set(history);
      this.trainers.set(trainers);
      if (user) this.profile.set(user);
      this.ready.set(true);
      this.failed.set(false);
    } catch {
      if (version === this.generation) this.failed.set(true);
    }
  }
  select(tab: number) {
    this.tab.set(tab);
    this.creating.set(false);
    this.editing.set(null);
    if (!this.busy()) this.load();
  }
  async change(action: () => Promise<unknown>, message: string) {
    if (this.busy()) return;
    this.busy.set(true);
    this.generation++;
    try {
      await action();
      this.toast.show(message);
      this.editing.set(null);
      this.creating.set(false);
      window.dispatchEvent(new Event('tsz-alerts'));
    } catch {
      /* The interceptor shows any server error. Always reload after a race. */
    } finally {
      await this.load();
      this.busy.set(false);
    }
  }
  add(f: NgForm) {
    if (f.invalid) return;
    return this.change(() => this.api.post('/classes', f.value), 'Weekly class published.');
  }
  book(c: GymClass) {
    const url = '/classes/' + c.id + '/booking?date=' + c.date;
    return this.change(
      () =>
        c.mine
          ? this.api.delete(url)
          : this.api.put(url + '&waitlist=' + (c.booked === c.capacity), {}),
      c.mine ? 'Reservation removed.' : 'Reservation saved.',
    );
  }
  cancel(c: GymClass, reason: string, series: boolean) {
    if (!reason.trim() || this.busy()) return;
    if (
      series &&
      !confirm('Retire ' + c.name + ' and cancel its next session? Past attendance stays on file.')
    )
      return;
    return this.change(
      () =>
        this.api.post('/classes/' + c.id + '/cancel', {
          date: c.date,
          reason: reason.trim(),
          series,
        }),
      series ? 'Weekly class retired.' : 'Session cancelled. The next weekly date is open.',
    );
  }
  mark(row: Seat, outcome: Exclude<Outcome, null>) {
    const next = row.outcome === outcome ? 'CLEAR' : outcome;
    return this.change(
      () =>
        this.api.put('/classes/attendance/' + row.id, { outcome: next, revision: row.revision }),
      next === 'CLEAR' ? 'Mark cleared.' : 'Attendance saved.',
    );
  }
  saveDate(c: GymClass) {
    if (!c.mine || c.waitPosition) return;
    const starts = new Date(c.date + 'T' + c.startTime.slice(0, 5) + ':00+05:30');
    const utc = (d: Date) =>
      d
        .toISOString()
        .replace(/[-:]/g, '')
        .replace(/\.\d{3}/, '');
    const escape = (s: string) =>
      s
        .replace(/\\/g, '\\\\')
        .replace(/[\n\r]+/g, '\\n')
        .replace(/[,;]/g, '\\$&');
    const location = this.branches().find((b) => b.id === c.branchId);
    const lines = [
      'BEGIN:VCALENDAR',
      'VERSION:2.0',
      'PRODID:-//The Sweat Zone//Classes//EN',
      'BEGIN:VEVENT',
      'UID:class-' + c.id + '-' + c.date + '@tsz.local',
      'DTSTAMP:' + utc(new Date()),
      'DTSTART:' + utc(starts),
      'DTEND:' + utc(new Date(starts.getTime() + 3600000)),
      'SUMMARY:' + escape(c.name + ' · The Sweat Zone'),
      'LOCATION:' + escape(location?.address || location?.name || 'The Sweat Zone'),
      'STATUS:CONFIRMED',
      'END:VEVENT',
      'END:VCALENDAR',
    ];
    const encoder = new TextEncoder();
    const text =
      lines
        .map((line) => {
          let count = 0,
            out = '';
          for (const char of line) {
            const n = encoder.encode(char).length;
            if (count + n > 75) {
              out += '\r\n ';
              count = 1;
            }
            out += char;
            count += n;
          }
          return out;
        })
        .join('\r\n') + '\r\n';
    const link = document.createElement('a');
    link.href = URL.createObjectURL(new Blob([text], { type: 'text/calendar;charset=utf-8' }));
    link.download = 'TSZ-' + c.date + '.ics';
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 30000);
  }
}
