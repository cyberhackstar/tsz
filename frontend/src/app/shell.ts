import { Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Api, Role } from './core';

const MENU: Record<Role, [string, string][]> = {
  ADMIN: [['home', 'Overview'], ['members', 'Members'], ['trainers', 'Trainers'], ['templates', 'Plan library'], ['classes', 'Classes'],
    ['payments', 'Payments'], ['expenses', 'Expenses'], ['memberships', 'Pricing'], ['leads', 'Enquiries'], ['announcements', 'Notices']],
  TRAINER: [['home', 'Today'], ['members', 'My members'], ['templates', 'Plan library'], ['classes', 'Classes']],
  MEMBER: [['home', 'Today'], ['me/workout', 'Workout'], ['me/diet', 'Diet'], ['me/progress', 'Progress'], ['classes', 'Classes'], ['me/payments', 'Payments']],
};

@Component({
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
  <aside>
    <a class="logo" routerLink="/app/home">The Sweat Zone</a>
    <nav>@for (m of menu(); track m[0]) { <a [routerLink]="'/app/' + m[0]" routerLinkActive="on">{{ m[1] }}</a> }</nav>
    <div class="who"><b>{{ api.user()?.name }}</b><br><a routerLink="/password" class="mute">Change password</a><br>
      <button class="btn ghost small" (click)="api.logout()">Sign out</button></div>
  </aside>
  <main><button class="btn ghost small out" (click)="api.logout()">Sign out</button><router-outlet /></main>`,
  styles: `:host{display:grid;grid-template-columns:232px minmax(0,1fr);min-height:100vh}
  aside{border-right:1px solid var(--line);padding:24px 0;display:flex;flex-direction:column;position:sticky;top:0;height:100vh;overflow-y:auto}
  .logo{font:900 27px var(--d);padding:0 24px 24px}
  nav{display:flex;flex-direction:column;flex:1}
  nav a{padding:9px 24px;color:var(--mute);font-weight:700;border-left:3px solid transparent}
  nav a.on{color:var(--ink);border-color:var(--gold);background:var(--panel)}
  .who{padding:16px 24px 0;font-size:13px}.who button{margin-top:10px}
  main{padding:clamp(16px,3.5vw,44px)}
  .out{display:none;float:right}
  @media(max-width:760px){:host{display:block}
    aside{position:fixed;inset:auto 0 0 0;height:auto;padding:0;background:var(--bg);border:0;border-top:1px solid var(--line);z-index:10}
    .logo,.who{display:none}nav{flex-direction:row;overflow-x:auto}
    nav a{white-space:nowrap;padding:16px 14px;border:0;border-top:3px solid transparent}
    main{padding-bottom:90px}.out{display:inline-flex}}`,
})
export class Shell {
  api = inject(Api);
  menu = computed(() => { const u = this.api.user(); return u ? MENU[u.role] : []; });
}
