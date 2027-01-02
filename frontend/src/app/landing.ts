import { Component, computed, inject, signal, HostListener } from '@angular/core';
import { RouterLink } from '@angular/router';
import {
  LucideArrowUpRight,
  LucideArrowLeft,
  LucideArrowRight,
  LucideCalendarDays,
  LucideChevronDown,
  LucideUserRound,
  LucideMenu,
  LucideX,
  LucideMapPin,
  LucidePhone,
  LucideMessageCircle,
  LucideCheck,
} from '@lucide/angular';
import { Api, Membership, money, today, shortDate, clockTime } from './core';
import { Amenities } from './amenities';
import { Brand } from './brand';

interface Club {
  branches: import('./core').Branch[];
  plans: Membership[];
  sessions: {
    name: string;
    date: string;
    startTime: string;
    branchId: number;
    remaining: number;
  }[];
}
const programs = [
  {
    name: 'Strength',
    tags: 'Weight training · Core workout',
    image: 'strength',
    detail:
      'Learn the lifts, work through a strength plan and record your sets, reps and personal bests.',
  },
  {
    name: 'Group fitness',
    tags: 'Zumba · Aerobics',
    image: 'group',
    detail:
      'Move to the beat with a group. Check the timetable for Zumba and aerobics, then reserve a spot from your member account.',
  },
  {
    name: 'Mind & body',
    tags: 'Yoga · Flexibility',
    image: 'yoga',
    detail:
      'Make space for slower movement. Explore yoga and flexibility work and ask the team which session suits you.',
  },
  {
    name: 'Conditioning',
    tags: 'HIIT · Open area',
    image: 'conditioning',
    detail:
      'Alternate bursts of effort with recovery. Talk to a coach about HIIT sessions and training in our open area.',
  },
];
@Component({
  imports: [
    Brand,
    RouterLink,
    LucideArrowUpRight,
    LucideArrowLeft,
    LucideArrowRight,
    LucideCalendarDays,
    LucideChevronDown,
    LucideUserRound,
    LucideMenu,
    LucideX,
    LucideMapPin,
    LucidePhone,
    LucideMessageCircle,
    LucideCheck,
    Amenities,
  ],
  templateUrl: './landing.html',
})
export class Landing {
  api = inject(Api);
  campaign = [
    { image: 'strength', label: 'Strength training', goal: 'Strength' },
    { image: 'ropes', label: 'Conditioning', goal: 'Conditioning' },
    { image: 'yoga', label: 'Yoga & mobility', goal: 'Mind & body' },
  ];
  slide = signal(0);
  frame = computed(() => this.campaign[this.slide()]);
  private startTouch?: { x: number; y: number };
  shift(by: number) {
    this.slide.update((index) => (index + by + this.campaign.length) % this.campaign.length);
  }
  touchStart(event: TouchEvent) {
    const t = event.touches[0];
    this.startTouch = event.touches.length === 1 ? { x: t.clientX, y: t.clientY } : undefined;
  }
  touchEnd(event: TouchEvent) {
    const t = event.changedTouches[0],
      start = this.startTouch;
    this.startTouch = undefined;
    if (!start || event.touches.length) return;
    const dx = t.clientX - start.x,
      dy = t.clientY - start.y;
    if (Math.abs(dx) > 55 && Math.abs(dx) > Math.abs(dy) * 1.8) this.shift(dx < 0 ? 1 : -1);
  }
  sections = [
    ['home', 'Home'],
    ['programs', 'Programs'],
    ['schedule', 'Schedule'],
    ['membership', 'Membership'],
    ['visit', 'Visit us'],
  ];
  programs = programs;
  activities = [
    ['weight', 'Weight training'],
    ['group', 'Group sessions'],
    ['yoga', 'Yoga'],
    ['zumba', 'Zumba & aerobics'],
    ['hiit', 'HIIT'],
    ['core', 'Core workout'],
    ['flexibility', 'Body flexibility'],
    ['open', 'Open area'],
  ] as const;
  active = signal('home');
  menu = signal(false);
  selected = signal<number | null>(null);
  club = signal<Club | null>(null);
  branchId = signal(1);
  location = computed(() => this.club()?.branches.find((b) => b.id === this.branchId()));
  schedule = computed(
    () => this.club()?.sessions.filter((s) => s.branchId === this.branchId()) ?? [],
  );
  changeBranch(id: number) {
    this.branchId.set(id);
    this.day.set(this.days()[0] ?? '');
    this.sent.set(false);
  }
  source() {
    const source = new URLSearchParams(location.search).get('utm_source')?.trim() || 'Website';
    return /^[a-zA-Z0-9 _.-]{1,60}$/.test(source) ? source : 'Website';
  }
  maps(address: string) {
    return (
      'https://www.google.com/maps/search/?api=1&query=' +
      encodeURIComponent('The Sweat Zone ' + address)
    );
  }
  offline = signal(false);
  phoneTouched = signal(false);
  busy = signal(false);
  sent = signal(false);
  failed = signal(false);
  today = today();
  money = money;
  shortDate = shortDate;
  clockTime = clockTime;
  monthly = computed(() => this.club()?.plans.find((p) => p.months === 1));
  days = computed(() => [...new Set(this.schedule().map((s) => s.date))]);
  day = signal('');
  sessions = computed(() => this.schedule().filter((s) => s.date === this.day()));
  goals = [
    'General fitness',
    'Build muscle',
    'Lose weight',
    'Family membership',
    ...programs.map((p) => p.name),
  ];
  private inviteParam = new URLSearchParams(location.search).get('invite') ?? '';
  invite = /^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/.test(this.inviteParam)
    ? this.inviteParam
    : null;
  lead = { name: '', phone: '', goal: this.goals[0], visitDate: '', preference: 'Any time' };
  constructor() {
    this.load();
  }
  async load() {
    this.offline.set(false);
    try {
      this.club.set(await this.api.get<Club>('/public/club'));
      this.day.set(this.days()[0] ?? '');
      if (this.invite && location.hash === '#visit') requestAnimationFrame(() => this.go('visit'));
    } catch {
      this.offline.set(true);
    }
  }
  @HostListener('window:scroll')
  highlight() {
    const current = this.sections.filter(
      ([id]) =>
        (document.getElementById(id)?.getBoundingClientRect().top ?? Infinity) <
        window.innerHeight * 0.35,
    );
    this.active.set(current.at(-1)?.[0] ?? 'home');
  }
  @HostListener('document:keydown.escape')
  close() {
    this.menu.set(false);
  }
  go(id: string, event?: Event, goal?: string) {
    event?.preventDefault();
    this.close();
    if (goal) {
      this.lead.goal = goal;
      this.sent.set(false);
    }
    document.getElementById(id)?.scrollIntoView();
  }
  async send(event: SubmitEvent) {
    event.preventDefault();
    const form = event.currentTarget as HTMLFormElement;
    if (!form.reportValidity()) return;
    const values = new FormData(form);
    this.lead = {
      name: String(values.get('name') ?? '').trim(),
      phone: String(values.get('phone') ?? ''),
      goal: String(values.get('goal') ?? ''),
      visitDate: String(values.get('date') ?? ''),
      preference: String(values.get('time') ?? ''),
    };
    if (!this.lead.name) {
      this.failed.set(true);
      return;
    }
    if (this.busy() || this.sent() || !this.lead.name.trim()) return;
    this.failed.set(false);
    this.busy.set(true);
    try {
      await this.api.post('/public/leads', {
        ...this.lead,
        invite: this.invite,
        branchId: this.branchId(),
        source: this.source(),
        visitDate: this.lead.visitDate || null,
      });
      this.sent.set(true);
    } catch {
      this.failed.set(true);
    } finally {
      this.busy.set(false);
    }
  }
}
