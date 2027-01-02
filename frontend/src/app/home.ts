import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import {
  LucideArrowUpRight,
  LucideQrCode,
  LucideScanLine,
  LucideArrowRight,
} from '@lucide/angular';
import {
  Api,
  upcoming,
  isPaused,
  daysLeft,
  today,
  shortDate,
  clockTime,
  money,
  GymClass,
  User,
  Plan,
} from './core';
import { Bar, Bars } from './widgets';

interface Dashboard {
  rewards: number;
  requests: number;
  paused: number;
  activeMembers: number;
  expiringSoon: number;
  expired: number;
  newLeads: number;
  checkInsToday: number;
  week: { date: string; visits: number }[];
  months: { month: string; income: number; expense: number }[];
}
interface Client {
  id: number;
  name: string;
  validUntil: string | null;
  goal: string;
  visits: number;
  lastVisit: string | null;
  trainer: string | null;
}
interface Notice {
  id: number;
  title: string;
  body: string;
  createdOn: string;
}

@Component({
  imports: [RouterLink, Bars, LucideArrowUpRight, LucideQrCode, LucideScanLine, LucideArrowRight],
  templateUrl: './home.html',
  styleUrl: './home.css',
})
export class Home {
  private api = inject(Api);
  me = signal(this.api.user()!);
  owner = this.me().role === 'ADMIN';
  member = this.me().role === 'MEMBER';
  dashboard = signal<Dashboard | null>(null);
  clients = signal<Client[]>([]);
  sessions = signal<GymClass[]>([]);
  notices = signal<Notice[]>([]);
  workouts = signal<Plan[]>([]);
  visits = signal<string[]>([]);
  pendingReviews = signal(0);
  ready = signal(false);
  failed = signal(false);
  upcoming = upcoming;
  isPaused = isPaused;
  money = money;
  shortDate = shortDate;
  clockTime = clockTime;
  daysLeft = daysLeft;
  dates = Array.from({ length: 7 }, (_, i) =>
    new Date(Date.parse(today()) - (6 - i) * 86400000).toISOString().slice(0, 10),
  );
  day = (date: string) =>
    new Date(date + 'T12:00').toLocaleDateString('en-IN', { weekday: 'short' });
  month = computed(() => this.dashboard()?.months.at(-1));
  months = computed<Bar[]>(
    () =>
      this.dashboard()?.months.map((m) => ({
        label: new Date(m.month + '-15').toLocaleDateString('en-IN', { month: 'short' }),
        value: m.income,
        other: m.expense,
      })) ?? [],
  );
  week = computed<Bar[]>(
    () => this.dashboard()?.week.map((d) => ({ label: this.day(d.date), value: d.visits })) ?? [],
  );
  focus = computed(() => this.clients().filter((c) => !c.visits || daysLeft(c.validUntil) <= 7));
  checkedIn = computed(() => this.visits().includes(today()));
  constructor() {
    this.load();
  }
  async load() {
    this.failed.set(false);
    try {
      const [me, sessions, notices] = await Promise.all([
        this.api.get<User>('/me'),
        this.api.get<GymClass[]>('/classes'),
        this.api.get<Notice[]>('/announcements'),
      ]);
      this.me.set(me);
      this.notices.set(notices);
      this.sessions.set(
        sessions.filter((s) => this.owner || (this.member ? s.mine : s.trainerId === me.id)),
      );
      if (this.member) {
        const [visits, plans] = await Promise.all([
          this.api.get<{ date: string }[]>('/members/' + me.id + '/attendance'),
          this.api.get<Plan[]>('/members/' + me.id + '/plans'),
        ]);
        this.visits.set(visits.map((v) => v.date).filter((d) => this.dates.includes(d)));
        this.workouts.set(plans.filter((p) => p.type === 'WORKOUT'));
      } else {
        this.api
          .get<{ pending: number }>('/workouts/summary')
          .then((stats) => this.pendingReviews.set(stats.pending))
          .catch(() => this.pendingReviews.set(0));
        this.clients.set(await this.api.get<Client[]>('/coaching'));
        if (this.owner) this.dashboard.set(await this.api.get<Dashboard>('/dashboard'));
      }
      this.ready.set(true);
    } catch {
      this.failed.set(true);
    }
  }
}
