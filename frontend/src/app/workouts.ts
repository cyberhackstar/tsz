import { Component, computed, DestroyRef, HostListener, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  LucideRefreshCw,
  LucideArrowUpRight,
  LucideCheck,
  LucideArrowRight,
  LucideTimer,
  LucideUndo2,
} from '@lucide/angular';
import { Api, Toast, Plan, shortDate, today } from './core';

interface Move {
  exercise: string;
  cue: string | null;
  target: number;
  prescription: string | null;
  restSec: number;
}
interface LoggedSet {
  moveIndex: number;
  reps: number | null;
  seconds: number | null;
  weightKg: number;
  loggedAt: string;
}
interface Row {
  id: number;
  memberId: number;
  memberName: string;
  title: string;
  trainingDay: string;
  setCount: number;
  targetSets: number;
  volumeKg: number;
  finishedAt: string;
  reviewedAt: string | null;
  effort: number;
}
interface Session extends Omit<Row, 'memberName'> {
  revision: number;
  moves: Move[];
  sets: LoggedSet[];
  feedback: string | null;
  reviewer: string | null;
  reflection: string | null;
}
interface Log {
  active: Session | null;
  stats: { completed: number; loggedSets: number; pending: number; volumeKg: number };
  rows: Row[];
  more: boolean;
  memberName: string | null;
}

@Component({
  imports: [
    FormsModule,
    RouterLink,
    LucideRefreshCw,
    LucideArrowUpRight,
    LucideCheck,
    LucideArrowRight,
    LucideTimer,
    LucideUndo2,
  ],
  templateUrl: './workouts.html',
  styleUrl: './workouts.css',
})
export class Workouts {
  private api = inject(Api);
  private toast = inject(Toast);
  private version = 0;
  private restUntil = 0;
  private memberId: number | null = null;
  private route = inject(ActivatedRoute);
  member = this.api.user()!.role === 'MEMBER';
  owner = this.api.user()!.role === 'ADMIN';
  busy = signal(false);
  failed = signal(false);
  log = signal<Log | null>(null);
  plans = signal<Plan[]>([]);
  selected = signal(0);
  plan = computed(() => this.plans().find((p) => p.id === this.selected()));
  day = signal('');
  days = computed(() => Array.from(new Set(this.plan()?.items.map((i) => i.day))));
  outline = computed(
    () => this.plan()?.items.filter((i) => i.day === 'Daily' || i.day === this.day()) ?? [],
  );
  total = computed(() => this.outline().reduce((n, i) => n + Math.max(1, i.sets ?? 1), 0));
  active = signal<Session | null>(null);
  index = signal(0);
  move = computed(() => this.active()?.moves[this.index()]);
  counts = computed(() => {
    const s = this.active();
    const totals = s?.moves.map(() => 0) ?? [];
    s?.sets.forEach((v) => totals[v.moveIndex]++);
    return totals;
  });
  remaining = signal(0);
  seconds = false;
  amount: number | null = null;
  weight: number | null = 0;
  finishing = signal(false);
  effort: number | null = null;
  reflection = '';
  feedback = '';
  focus = signal<Session | null>(null);
  performed = computed(() => {
    const session = this.focus();
    if (!session) return [];
    const rows = session.moves.map((move) => ({ move, entries: [] as LoggedSet[] }));
    for (const set of session.sets) rows[set.moveIndex].entries.push(set);
    return rows;
  });
  pending = signal(!this.member);
  page = signal(0);
  date = (s: string) => shortDate(s.slice(0, 10)) + ' ' + s.slice(0, 4);
  kg = (n: number) => n.toLocaleString('en-IN', { maximumFractionDigits: 2 }) + ' kg';
  line = (s: LoggedSet) =>
    (s.reps == null ? s.seconds + ' s' : s.reps + ' reps') +
    ' · ' +
    (s.weightKg ? this.kg(s.weightKg) : 'Bodyweight');
  valid() {
    return (
      this.amount != null &&
      Number.isInteger(this.amount) &&
      this.amount >= 1 &&
      this.amount <= (this.seconds ? 3600 : 200) &&
      this.weight != null &&
      this.weight >= 0 &&
      this.weight <= 600 &&
      Number(this.weight.toFixed(2)) === this.weight
    );
  }
  constructor() {
    const stop = inject(DestroyRef);
    const timer = setInterval(() => this.tick(), 500);
    stop.onDestroy(() => {
      clearInterval(timer);
      this.version++;
    });
    this.route.queryParamMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      this.memberId = this.member ? null : Number(params.get('memberId')) || null;
      this.page.set(0);
      this.pending.set(!this.member && !this.memberId);
      this.log.set(null);
      this.focus.set(null);
      this.refresh();
    });
  }
  private tick() {
    this.remaining.set(Math.max(0, Math.ceil((this.restUntil - Date.now()) / 1000)));
  }
  endRest() {
    this.restUntil = 0;
    this.tick();
  }
  @HostListener('window:tsz-refresh')
  reload() {
    if (this.busy()) return;
    this.page.set(0);
    this.pending.set(false);
    this.refresh();
  }
  async refresh() {
    const v = ++this.version;
    this.busy.set(true);
    this.failed.set(false);
    try {
      const query =
        '?page=' +
        this.page() +
        '&pending=' +
        this.pending() +
        (this.memberId ? '&memberId=' + this.memberId : '');
      const [log, plans] = await Promise.all([
        this.api.get<Log>('/workouts' + query),
        this.member
          ? this.api.get<Plan[]>('/members/' + this.api.user()!.id + '/plans')
          : Promise.resolve([]),
      ]);
      if (v !== this.version) return;
      this.log.set(log);
      this.focus.set(null);
      this.plans.set(plans.filter((p) => p.type === 'WORKOUT' && p.items.length));
      if (!this.plan() || !this.days().includes(this.day()))
        this.pickPlan(this.plan()?.id ?? this.plans()[0]?.id ?? 0);
      this.setActive(log.active);
    } catch {
      if (v === this.version) this.failed.set(true);
    } finally {
      if (v === this.version) this.busy.set(false);
    }
  }
  pickPlan(id: number) {
    this.selected.set(id);
    const weekday = new Date(today() + 'T12:00:00').toLocaleDateString('en-US', {
      weekday: 'long',
    });
    this.day.set(this.days().includes(weekday) ? weekday : (this.days()[0] ?? ''));
  }
  choose(index: number) {
    this.index.set(index);
    const move = this.move();
    const last = this.active()
      ?.sets.filter((s) => s.moveIndex === index)
      .at(-1);
    const target = move?.prescription?.trim() ?? '';
    this.seconds = last ? last.seconds != null : /^\d+\s*(s|sec|seconds?)$/i.test(target);
    this.amount =
      last?.reps ??
      last?.seconds ??
      (/^\d+$/.test(target) || this.seconds ? parseInt(target, 10) : null);
    this.weight = last?.weightKg ?? 0;
  }
  private setActive(s: Session | null) {
    const changed = this.active()?.id !== s?.id;
    this.active.set(s);
    if (changed) {
      this.effort = null;
      this.reflection = '';
      this.finishing.set(false);
    }
    this.endRest();
    if (!s) return;
    const last = s.sets.at(-1);
    const i = last?.moveIndex ?? 0;
    const next =
      this.counts()[i] < s.moves[i].target
        ? i
        : s.moves.findIndex((m, k) => this.counts()[k] < m.target);
    this.choose(next < 0 ? i : next);
    if (last && next >= 0) {
      this.restUntil = Date.parse(last.loggedAt + '+05:30') + s.moves[i].restSec * 1000;
      this.tick();
    }
    if (next < 0) this.finishing.set(true);
  }
  private async run(
    action: () => Promise<Session>,
    kind: 'start' | 'log' | 'undo' | 'finish' | 'review' | 'view' | 'discard',
  ) {
    if (this.busy()) return;
    const v = ++this.version;
    this.busy.set(true);
    try {
      const s = await action();
      if (v !== this.version) return;
      if (kind === 'view') {
        this.focus.set(s);
        this.feedback = '';
        return;
      }
      if (kind === 'start' || kind === 'log' || kind === 'undo') {
        this.setActive(s);
        if (kind === 'undo') {
          this.finishing.set(false);
          this.endRest();
        }
        return;
      }
      this.toast.show(
        kind === 'review'
          ? 'Feedback shared with the member.'
          : kind === 'finish'
            ? 'Workout saved for review.'
            : 'Draft discarded.',
      );
      this.page.set(0);
      await this.refresh();
    } catch (e: any) {
      // A stale, disconnected or lost response may already have committed. Read before retrying.
      if (v === this.version && [0, 404, 409].includes(e?.status)) await this.refresh();
    } finally {
      if (v === this.version) this.busy.set(false);
    }
  }
  start() {
    this.run(
      () => this.api.post('/workouts', { planId: this.selected(), day: this.day() }),
      'start',
    );
  }
  save(s: Session) {
    if (!this.valid()) return;
    const set = {
      revision: s.revision,
      moveIndex: this.index(),
      reps: this.seconds ? null : this.amount,
      seconds: this.seconds ? this.amount : null,
      weightKg: this.weight,
    };
    this.run(() => this.api.put('/workouts/' + s.id + '/sets', set), 'log');
  }
  undo(s: Session) {
    this.run(() => this.api.put('/workouts/' + s.id + '/undo', { revision: s.revision }), 'undo');
  }
  discard(s: Session) {
    if (!confirm('Discard this draft and all its sets?')) return;
    this.run(async () => {
      await this.api.delete('/workouts/' + s.id + '?revision=' + s.revision);
      return s;
    }, 'discard');
  }
  finish(s: Session) {
    if (!this.effort || this.effort < 1 || this.effort > 10 || !Number.isInteger(this.effort))
      return;
    this.run(
      () =>
        this.api.put('/workouts/' + s.id + '/finish', {
          revision: s.revision,
          effort: this.effort,
          reflection: this.reflection.trim(),
        }),
      'finish',
    );
  }
  change(pending: boolean, page = 0) {
    this.pending.set(pending);
    this.page.set(page);
    this.refresh();
  }
  open(row: Row) {
    if (this.focus()?.id === row.id) {
      this.focus.set(null);
      return;
    }
    this.run(() => this.api.get('/workouts/' + row.id), 'view');
  }
  review(s: Session) {
    if (!this.feedback.trim()) return;
    this.run(
      () =>
        this.api.put('/workouts/' + s.id + '/review', {
          revision: s.revision,
          feedback: this.feedback.trim(),
        }),
      'review',
    );
  }
}
