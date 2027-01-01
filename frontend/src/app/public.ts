import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, Toast, User } from './core';

@Component({
  imports: [FormsModule, RouterLink],
  template: `
  <header><b>The Sweat Zone</b><a class="btn ghost small" routerLink="/login">Sign in</a></header>
  <main>
    <section class="hero">
      <h1>Train.<br>Transform.<br>Thrive.</h1>
      <div class="between">
        <p>Gym and sports arena for the whole family on Tonk Road, Jaipur. Membership ₹1,200 a month.</p>
        <div class="row"><a class="btn" href="#join" (click)="scroll($event)">Join the gym</a><a class="btn ghost" href="tel:+918947889695">Call 89478 89695</a></div>
      </div>
    </section>
    <ul class="progs">@for (p of programs; track p) { <li>{{ p }}</li> }</ul>
    <section class="two">
      <div><h2>Inside the zone</h2><ul class="list">@for (f of facilities; track f) { <li>{{ f }}</li> }</ul></div>
      <div><h2>Your own plan</h2><p class="mute">Members sign in to see their workout and diet plan, check in, book classes and track progress. Trainers manage their own members from the same place.</p></div>
    </section>
    <section class="two" id="join">
      <div><div class="num price">₹1,200</div><p>Per month. Terms and conditions apply.</p></div>
      <form #f="ngForm" (ngSubmit)="send()">
        <h2>Ask about joining</h2>
        <label>Your name<input name="name" [(ngModel)]="lead.name" required maxlength="80"></label>
        <label>Mobile number<input name="phone" [(ngModel)]="lead.phone" required pattern="[6-9][0-9]{9}" inputmode="numeric"></label>
        <label>Your goal<select name="goal" [(ngModel)]="lead.goal">@for (g of goals; track g) { <option>{{ g }}</option> }</select></label>
        <button class="btn" [disabled]="f.invalid || sent()">{{ sent() ? 'Enquiry sent' : 'Send enquiry' }}</button>
      </form>
    </section>
    <footer class="two">
      <div><h3>Find us</h3><p>3, 4, Shanti Vihar, Kalyan Nagar, Tonk Road, Jaipur<br>Near Hanuman Mandir</p></div>
      <div><h3>Talk to us</h3><p><a href="tel:+918947889695">89478 89695</a><br><a href="tel:+919928325144">99283 25144</a><br><a class="gold" href="https://wa.me/918947889695" target="_blank" rel="noopener">WhatsApp</a></p></div>
    </footer>
  </main>`,
  styles: `header{display:flex;justify-content:space-between;align-items:center;padding:16px clamp(20px,5vw,72px);border-bottom:1px solid var(--line)}
  header b{font:900 28px var(--d)}
  main{padding:0 clamp(20px,5vw,72px)}
  .hero{padding:clamp(40px,8vh,90px) 0 48px}
  h1{font-size:clamp(64px,15vw,220px);line-height:.86;margin-bottom:40px}
  .hero p{max-width:44ch;color:var(--mute)}
  .progs{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,300px),1fr));border-top:1px solid var(--line)}
  .progs li{font:900 38px var(--d);text-transform:uppercase;padding:22px 0;border-bottom:1px solid var(--line)}
  .two{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,340px),1fr));gap:48px;padding:72px 0;border-bottom:1px solid var(--line)}
  .list li{font:700 26px var(--d)}
  .price{font-size:clamp(100px,18vw,230px);color:var(--gold)}
  form{display:grid;gap:14px}
  footer{border:0}`,
})
export class Landing {
  private api = inject(Api);
  programs = ['Weight training', 'Group sessions', 'Yoga', 'Zumba and aerobics', 'HIIT', 'Core workout', 'Body flexibility', 'Open area'];
  facilities = ['Steam bath and shower', 'Fully air-conditioned', 'Expert trainers', 'Hygiene maintained'];
  goals = ['General fitness', 'Build muscle', 'Lose weight', 'Flexibility', 'Family membership'];
  lead = { name: '', phone: '', goal: this.goals[0] };
  sent = signal(false);
  scroll(e: Event) { e.preventDefault(); document.getElementById('join')?.scrollIntoView({ behavior: 'smooth' }); }
  async send() {
    await this.api.post('/public/leads', this.lead);
    this.sent.set(true);
  }
}

const AUTH_STYLE = `:host{display:grid;place-content:center;min-height:100vh;padding:24px}
  form{width:min(380px,calc(100vw - 48px));display:grid;gap:14px}h1{margin-bottom:12px}`;

@Component({
  imports: [FormsModule, RouterLink],
  template: `<form #f="ngForm" (ngSubmit)="submit()">
    <a routerLink="/" class="mute">The Sweat Zone</a><h1>Sign in</h1>
    <label>Mobile number<input name="phone" [(ngModel)]="phone" required inputmode="numeric" autocomplete="username"></label>
    <label>Password<input name="password" type="password" [(ngModel)]="password" required autocomplete="current-password"></label>
    <button class="btn" [disabled]="f.invalid || busy()">Sign in</button>
    <p class="mute">Forgot your password? Ask the front desk to reset it.</p>
  </form>`,
  styles: AUTH_STYLE,
})
export class Login {
  private api = inject(Api);
  phone = '';
  password = '';
  busy = signal(false);
  async submit() {
    this.busy.set(true);
    try {
      this.api.start(await this.api.post<{ token: string; user: User }>('/auth/login', { phone: this.phone, password: this.password }));
    } finally { this.busy.set(false); }
  }
}

@Component({
  imports: [FormsModule],
  template: `<form #f="ngForm" (ngSubmit)="submit()">
    <h1>New password</h1>
    <label>Current or temporary password<input name="current" type="password" [(ngModel)]="current" required></label>
    <label>New password, 8 characters or more<input name="password" type="password" [(ngModel)]="password" required minlength="8" maxlength="72"></label>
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
    this.api.start(await this.api.post<{ token: string; user: User }>('/auth/password', { current: this.current, password: this.password }));
    this.toast.show('Password saved.');
  }
}
