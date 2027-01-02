import { HttpClient, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, firstValueFrom, throwError } from 'rxjs';

export type Role = 'ADMIN' | 'TRAINER' | 'MEMBER';
export interface Branch {
  id: number;
  name: string;
  address: string;
  phone: string;
}
export interface User {
  branchId: number;
  id: number;
  name: string;
  phone: string;
  role: Role;
  active: boolean;
  mustChangePassword: boolean;
  trainerId: number | null;
  validUntil: string | null;
  validFrom: string | null;
  membershipRevision: number;
  editDates: boolean;
  takePayments: boolean;
  email: string | null;
  emailOptIn: boolean;
  smsOptIn: boolean;
  reminders: boolean;
  foodChoice: string | null;
  experience: string | null;
  starterDays: number | null;
  starterState: string | null;
  pauseFrom: string | null;
  pauseThrough: string | null;
  joinedOn: string;
  goal: string | null;
  heightCm: number | null;
}
export interface Membership {
  id: number;
  name: string;
  months: number;
  price: number;
  active: boolean;
}
export interface Payment {
  refunded?: boolean;
  refundOf?: number | null;
  refundReason?: string | null;
  training: boolean;
  branchId: number;
  id: number;
  memberId: number;
  amount: number;
  mode: string;
  membershipName: string;
  paidOn: string;
  validUntil: string;
}
export interface PlanItem {
  day: string;
  slot?: string;
  name: string;
  sets?: number;
  reps?: string;
  restSec?: number;
  quantity?: string;
  kcal?: number;
  protein?: number;
  note?: string;
}
export type PlanType = 'WORKOUT' | 'DIET';
export interface Plan {
  id?: number;
  type: PlanType;
  memberId: number | null;
  title: string;
  notes?: string;
  updatedOn?: string;
  items: PlanItem[];
}
export interface Trainer {
  branchId: number;
  id: number;
  name: string;
  active: boolean;
  phone?: string;
  members?: number;
  editDates?: boolean;
  takePayments?: boolean;
  accessRevision?: number;
}
export interface GymClass {
  branchId: number;
  id: number;
  name: string;
  dayOfWeek: string;
  startTime: string;
  capacity: number;
  trainerId: number | null;
  date: string;
  booked: number;
  mine: boolean;
  roster: string[];
  waitPosition: number;
  waiting: number;
  trainer: string | null;
}

export const today = () => new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });
export const upcoming = (m: User, date = today()) => !!m.validFrom && m.validFrom > date;
export const isPaused = (m: User, date = today()) =>
  !!(m.pauseFrom && m.pauseThrough && date >= m.pauseFrom && date <= m.pauseThrough);
export const shortDate = (d: string) =>
  new Date(d + 'T12:00').toLocaleDateString('en-IN', {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
  });
export const clockTime = (t: string) =>
  new Date('2000-01-01T' + t).toLocaleTimeString('en-IN', {
    hour: 'numeric',
    minute: '2-digit',
    hour12: true,
  });
export const daysLeft = (until: string | null) =>
  until ? Math.round((Date.parse(until) - Date.parse(today())) / 864e5) : -1;
export const money = (n: number) => '₹' + n.toLocaleString('en-IN');

@Injectable({ providedIn: 'root' })
export class Toast {
  readonly text = signal('');
  private timer?: ReturnType<typeof setTimeout>;
  show(message: string) {
    this.text.set(message);
    clearTimeout(this.timer);
    this.timer = setTimeout(() => this.text.set(''), 3500);
  }
}

@Injectable({ providedIn: 'root' })
export class Api {
  private http = inject(HttpClient);
  private router = inject(Router);
  readonly user = signal<User | null>(read('tsz.user'));
  token = read<string>('tsz.token');

  get<T>(url: string) {
    return firstValueFrom(this.http.get<T>('/api' + url));
  }
  post<T>(url: string, body: unknown = {}) {
    return firstValueFrom(this.http.post<T>('/api' + url, body));
  }
  put<T>(url: string, body: unknown) {
    return firstValueFrom(this.http.put<T>('/api' + url, body));
  }
  delete(url: string) {
    return firstValueFrom(this.http.delete('/api' + url));
  }

  start(session: { token: string; user: User }, next = 'home') {
    this.token = session.token;
    this.user.set(session.user);
    // Session storage: signing in is forgotten when the tab closes.
    sessionStorage.setItem('tsz.token', JSON.stringify(session.token));
    sessionStorage.setItem('tsz.user', JSON.stringify(session.user));
    this.router.navigateByUrl(
      session.user.mustChangePassword
        ? '/password'
        : next === 'classes'
          ? '/app/classes'
          : '/app/home',
    );
  }

  logout() {
    // A shared phone must not keep showing the last person's notifications.
    navigator.serviceWorker
      ?.getRegistration()
      .then((r) => r?.pushManager?.getSubscription())
      .then((s) => s?.unsubscribe())
      .catch(() => {});
    this.token = null;
    this.user.set(null);
    sessionStorage.removeItem('tsz.token');
    sessionStorage.removeItem('tsz.user');
    this.router.navigateByUrl('/login');
  }
}

function read<T>(key: string): T | null {
  try {
    return JSON.parse(sessionStorage.getItem(key) ?? 'null');
  } catch {
    return null;
  }
}

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const api = inject(Api);
  const toast = inject(Toast);
  const login = req.url.endsWith('/auth/login') || req.url.includes('/auth/otp');
  const session = api.token;
  const isPublic = req.url.startsWith('/api/public/');
  const withToken =
    api.token && !login && !isPublic && req.url.startsWith('/api/')
      ? req.clone({ setHeaders: { Authorization: `Bearer ${api.token}` } })
      : req;
  return next(withToken).pipe(
    catchError((e: HttpErrorResponse) => {
      if (isPublic) return throwError(() => e);
      if (e.status === 401 && !login && session === api.token) api.logout();
      toast.show(e.error?.message ?? 'Could not reach the server. Try again.');
      return throwError(() => e);
    }),
  );
};

export const signedIn: CanActivateFn = (route) => {
  const api = inject(Api);
  const router = inject(Router);
  const user = api.user();
  if (!user) return router.parseUrl('/login');
  if (user.mustChangePassword && route.routeConfig?.path !== 'password')
    return router.parseUrl('/password');
  const roles: Role[] | undefined = route.data['roles'];
  return !roles || roles.includes(user.role) ? true : router.parseUrl('/app/home');
};
