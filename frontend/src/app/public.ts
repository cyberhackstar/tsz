import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, Toast, User } from './core';

import { ActivatedRoute } from '@angular/router';
import { Brand } from './brand';
const AUTH_STYLE = `
:host{display:grid;align-items:center;min-height:100svh;padding:6vw 8vw;background:linear-gradient(90deg,#0c0a07 7%,#0d0c09de 31%,transparent 91%),url(/images/yoga.webp) 57% center/cover}
form{width:min(406px,100%);display:grid;gap:18px;min-width:0}
h1{margin-top:34px;font:700 clamp(44px,4.2vw,69px)/1.1 var(--body);letter-spacing:-.055em;text-transform:none}
em{font:italic 500 1.08em var(--serif);color:var(--gold)}
.btn{min-height:50px;margin-top:4px}
label{font-weight:650;color:#eee7d7}
input{background:#100e0b96;border-color:#fbf0ca45;padding:13px}
.mute{font-size:14px;color:#d0c9b8}
@media(max-width:760px){
 :host{padding:36px 6vw;align-items:end;background:linear-gradient(#0c0a070d,#0c0a07ed 52%,#0c0a07 72%),url(/images/yoga.webp) 73% top/auto 56% no-repeat}
 form{margin:auto;padding-top:19vh;gap:14px}
 h1{margin-top:12px}
 tsz-brand{--logo:60px}
}`;
@Component({
  imports: [FormsModule, RouterLink, Brand],
  template: `<form #f="ngForm" (ngSubmit)="submit()">
    <a routerLink="/" aria-label="Home"><tsz-brand /></a>
    <h1>Welcome <em>back.</em></h1>
    <p class="mute">Sign in to your Sweat Zone account.</p>
    <label
      >Mobile number<input
        name="phone"
        [(ngModel)]="phone"
        required
        pattern="[6-9][0-9]{9}"
        maxlength="10"
        inputmode="numeric"
        autocomplete="username"
    /></label>
    @if (!byCode()) {
      <label
        >Password<input
          name="password"
          type="password"
          [(ngModel)]="password"
          required
          autocomplete="current-password"
      /></label>
    } @else if (sent()) {
      <p class="mute" role="status">
        If this number can use a code, it is on its way on WhatsApp.
      </p>
      <label
        >6-digit code<input
          name="code"
          [(ngModel)]="code"
          required
          pattern="[0-9]{6}"
          maxlength="6"
          inputmode="numeric"
          autocomplete="one-time-code"
      /></label>
    }
    <button class="btn" [disabled]="f.invalid || busy()">
      {{ byCode() && !sent() ? 'Send code' : 'Sign in' }}
    </button>
    @if (otp()) {
      <button type="button" class="btn ghost" (click)="switchMethod()">
        {{ byCode() ? 'Use password instead' : 'Sign in with a WhatsApp code' }}
      </button>
    }
    <p class="mute">Forgot your password? Ask the front desk to reset it.</p>
  </form>`,
  styles: AUTH_STYLE,
})
export class Login {
  private api = inject(Api);
  private next = inject(ActivatedRoute).snapshot.queryParamMap.get('next') ?? 'home';
  phone = '';
  password = '';
  busy = signal(false);
  code = '';
  otp = signal(false);
  byCode = signal(false);
  sent = signal(false);
  constructor() {
    this.api.get<{ enabled: boolean }>('/auth/otp').then(
      (r) => this.otp.set(r.enabled),
      () => {},
    );
  }
  switchMethod() {
    this.byCode.update((v) => !v);
    this.sent.set(false);
    this.password = this.code = '';
  }
  async submit() {
    this.busy.set(true);
    try {
      if (this.byCode() && !this.sent()) {
        await this.api.post('/auth/otp/request', { phone: this.phone });
        this.sent.set(true);
        return;
      }
      const [url, secret] = this.byCode()
        ? ['/auth/otp/verify', { code: this.code }]
        : ['/auth/login', { password: this.password }];
      this.api.start(
        await this.api.post<{ token: string; user: User }>(url as string, {
          phone: this.phone,
          ...(secret as object),
        }),
        this.next,
      );
    } catch {
      this.password = this.code = '';
    } finally {
      this.busy.set(false);
    }
  }
}

@Component({
  imports: [FormsModule, Brand],
  template: `<form #f="ngForm" (ngSubmit)="submit()">
    <tsz-brand />
    <h1>New <em>password.</em></h1>
    <label
      >Current or temporary password<input
        name="current"
        type="password"
        [(ngModel)]="current"
        required
    /></label>
    <label
      >New password, 8 characters or more<input
        name="password"
        type="password"
        [(ngModel)]="password"
        required
        minlength="8"
        maxlength="72"
    /></label>
    <button class="btn" [disabled]="f.invalid">Save password</button>
    <button type="button" class="btn ghost" (click)="api.logout()">Sign out</button>
  </form>`,
  styles: AUTH_STYLE,
})
export class Password {
  api = inject(Api);
  private toast = inject(Toast);
  private router = inject(Router);
  current = '';
  password = '';
  async submit() {
    this.api.start(
      await this.api.post<{ token: string; user: User }>('/auth/password', {
        current: this.current,
        password: this.password,
      }),
    );
    this.toast.show('Password saved.');
  }
}
