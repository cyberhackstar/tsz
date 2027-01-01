import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, Toast, User } from './core';

import { ActivatedRoute } from '@angular/router';
import { Brand } from './brand';
const AUTH_STYLE = `:host{display:grid;align-items:center;min-height:100svh;padding:7vw;background:linear-gradient(90deg,#080808 12%,#080808e0 34%,#08080810 94%),url(/images/ropes.webp) 65% center/cover}
form{width:min(410px,100%);display:grid;gap:18px}h1{margin-top:48px;font-size:60px} .btn{min-height:50px}
@media(max-width:760px){:host{background:linear-gradient(#080808a8,#080808 72%),url(/images/ropes.webp) 74% top/auto 70% no-repeat}form{margin:auto}}`;
@Component({
  imports: [FormsModule, RouterLink, Brand],
  template: `<form #f="ngForm" (ngSubmit)="submit()">
    <a routerLink="/" aria-label="Home"><tsz-brand /></a>
    <h1>Sign in<span class="gold">.</span></h1>
    <p class="mute">Members, trainers and owners use the same sign-in.</p>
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
    <label
      >Password<input
        name="password"
        type="password"
        [(ngModel)]="password"
        required
        autocomplete="current-password"
    /></label>
    <button class="btn" [disabled]="f.invalid || busy()">Sign in</button>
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
  async submit() {
    this.busy.set(true);
    try {
      this.api.start(
        await this.api.post<{ token: string; user: User }>('/auth/login', {
          phone: this.phone,
          password: this.password,
        }),
        this.next,
      );
    } catch {
      this.password = '';
    } finally {
      this.busy.set(false);
    }
  }
}

@Component({
  imports: [FormsModule],
  template: `<form #f="ngForm" (ngSubmit)="submit()">
    <h1>New password</h1>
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
