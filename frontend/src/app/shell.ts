import { Component, computed, inject, signal, HostListener } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import {
  LucideDynamicIcon,
  LucideLayoutDashboard,
  LucideChartNoAxesCombined,
  LucideCalendarClock,
  LucideListChecks,
  LucideSettings,
  LucideTarget,
  LucideUsers,
  LucideDumbbell,
  LucideCalendarDays,
  LucideNotebookText,
  LucideWallet,
  LucideReceipt,
  LucideTag,
  LucideInbox,
  LucideGift,
  LucideMegaphone,
  LucideQrCode,
  LucideActivity,
  LucideUtensils,
  LucideMenu,
  LucideX,
  LucideScanLine,
  LucideMessagesSquare,
  LucideUserRound,
  LucideLogOut,
  type LucideIcon,
} from '@lucide/angular';
import { Api, Role, shortDate, today } from './core';
import { Brand } from './brand';

type Entry = [string, string, LucideIcon];
const home: Entry = ['home', 'Overview', LucideLayoutDashboard];
const members: Entry = ['members', 'Members', LucideUsers];
const classes: Entry = ['classes', 'Classes', LucideCalendarDays];
const library: Entry = ['templates', 'Plan library', LucideNotebookText];
const scan: Entry = ['gate', 'Scan pass', LucideScanLine];
const training: Entry = ['training', 'Personal training', LucideCalendarClock];
const menu: Record<Role, Entry[]> = {
  ADMIN: [
    home,
    members,
    scan,
    ['business', 'Business insights', LucideChartNoAxesCombined],
    ['follow-ups', 'Follow-ups', LucideListChecks],
    ['leads', 'Enquiries', LucideInbox],
    ['benefits', 'Member benefits', LucideGift],
    classes,
    training,
    ['trainers', 'Trainers', LucideDumbbell],
    library,
    ['payments', 'Payments', LucideWallet],
    ['expenses', 'Expenses', LucideReceipt],
    ['memberships', 'Pricing', LucideTag],
    ['payroll', 'Payroll', LucideWallet],
    ['announcements', 'Notices', LucideMegaphone],
    ['control', 'Club settings', LucideSettings],
  ],
  TRAINER: [home, members, classes, scan, training, library, ['payroll', 'My pay', LucideWallet]],
  MEMBER: [
    ['home', 'Today', LucideLayoutDashboard],
    ['me/workout', 'Workout', LucideDumbbell],
    ['gate', 'Gym pass', LucideQrCode],
    classes,
    training,
    ['benefits', 'My benefits', LucideGift],
    ['routine', 'My rhythm', LucideTarget],
    ['me/diet', 'Nutrition', LucideUtensils],
    ['me/progress', 'Progress', LucideActivity],
    ['me/journal', 'Coaching', LucideMessagesSquare],
    ['me/payments', 'Payments', LucideWallet],
    ['me/overview', 'My profile', LucideUserRound],
  ],
};

@Component({
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    Brand,
    LucideDynamicIcon,
    LucideMenu,
    LucideX,
    LucideLogOut,
  ],
  template: `
    <aside [class.open]="more()">
      <div class="between">
        <a routerLink="/" aria-label="Public site"><tsz-brand /></a>
        <button type="button" class="close" aria-label="Close menu" (click)="more.set(false)">
          <svg lucideX />
        </button>
      </div>
      <div class="context">{{ role() }} workspace</div>
      <nav aria-label="All pages">
        @for (item of items(); track item[0]) {
          @if (
            api.user()?.role === 'ADMIN' &&
            (item[0] === 'classes' || item[0] === 'payments' || item[0] === 'announcements')
          ) {
            <div class="group">
              {{
                item[0] === 'classes'
                  ? 'Coaching'
                  : item[0] === 'payments'
                    ? 'Finance'
                    : 'Management'
              }}
            </div>
          }
          <a
            [routerLink]="'/app/' + item[0]"
            routerLinkActive="on"
            ariaCurrentWhenActive="page"
            (click)="more.set(false)"
          >
            <svg [lucideIcon]="item[2]" size="18" />{{ item[1] }}
          </a>
        }
      </nav>
      <div class="account">
        <b>{{ api.user()?.name }}</b>
        <a routerLink="/password">Change password</a>
        <button (click)="api.logout()"><svg lucideLogOut size="16" />Sign out</button>
      </div>
    </aside>
    <div class="workspace">
      <header class="between">
        <a routerLink="/" aria-label="Public site"><tsz-brand /></a>
        <span class="context">The Sweat Zone &nbsp; / &nbsp; Jaipur</span>
        <div class="row">
          <span class="mute">{{ date }}</span><button
            class="avatar"
            [attr.aria-label]="api.user()?.name + ' account'"
            (click)="more.set(true)"
          >
            {{ initials() }}
          </button>
        </div>
      </header>
      <main><router-outlet /></main>
    </div>
    <nav class="bottom" aria-label="Quick links">
      @for (item of quick(); track item[0]) {
        <a [routerLink]="'/app/' + item[0]" routerLinkActive="on" (click)="more.set(false)">
          <svg [lucideIcon]="item[2]" size="20" />{{ item[1] }}
        </a>
      }
      <button (click)="more.set(true)" [attr.aria-expanded]="more()">
        <svg lucideMenu size="20" />More
      </button>
    </nav>
  `,
  styles: `
    :host {
      display: grid;
      grid-template-columns: 236px minmax(0, 1fr);
      min-height: 100svh;
    }
    aside {
      background: #101011;
      border-right: 1px solid #262628;
      padding: 28px 16px 24px;
      display: flex;
      flex-direction: column;
      position: sticky;
      top: 0;
      height: 100dvh;
      overflow: auto;
      z-index: 11;
    }
    tsz-brand {
      --logo: 67px;
    }
    aside .between {
      padding-inline: 8px;
    }
    aside .context {
      margin: 25px 0 12px 12px;
      color: var(--gold);
    }
    .context {
      font-size: 10px;
      font-weight: 800;
      text-transform: uppercase;
      letter-spacing: 0.13em;
      color: var(--mute);
    }
    nav {
      display: flex;
      flex-direction: column;
      gap: 1px;
    }
    nav a,
    .account button {
      display: flex;
      align-items: center;
      gap: 14px;
      color: #c1c1c6;
      font-weight: 650;
      font-size: 14px;
      padding: 10px 14px;
      border-radius: 6px;
    }
    nav a.on,
    nav a:hover {
      color: var(--gold);
      background: #ffd32610;
    }
    .group {
      font-size: 10px;
      margin: 13px 12px 4px;
      text-transform: uppercase;
      letter-spacing: 0.16em;
      color: #aaaab0;
      font-weight: 750;
    }
    @media (min-width: 861px) {
      aside nav a {
        padding: 7px 12px;
        font-size: 13px;
      }
      aside {
        scrollbar-width: thin;
        scrollbar-color: #46464b transparent;
      }
    }
    .account {
      margin-top: auto;
      padding: 26px 12px 0;
      display: grid;
      gap: 7px;
    }
    .account b {
      border-top: 1px solid var(--line);
      padding-top: 20px;
      overflow-wrap: anywhere;
    }
    .account button,
    .account a {
      font-size: 13px;
      color: var(--mute);
      padding: 5px 0;
    }
    .account > *:hover {
      color: var(--gold);
    }
    .workspace {
      --space: clamp(20px, 3.6vw, 80px);
      min-width: 0;
    }
    main {
      padding: 32px var(--space);
      max-width: 1680px;
      margin: auto;
    }
    header {
      border-bottom: 1px solid #242426;
      padding: 20px var(--space);
      height: 73px;
      font-weight: 650;
      font-size: 13px;
    }
    header a,
    .close,
    .bottom {
      display: none;
    }
    .avatar {
      pointer-events: none;
      background: var(--gold);
      color: #111;
      font-size: 12px;
      font-weight: 800;
      width: 32px;
      height: 32px;
      border-radius: 50%;
    }
    @media (max-width: 860px) {
      :host {
        display: block;
      }
      main {
        padding-top: 26px;
        padding-bottom: calc(86px + env(safe-area-inset-bottom));
      }
      aside {
        display: none;
      }
      aside.open {
        display: flex;
        position: fixed;
        inset: 0;
      }
      aside .context {
        margin-top: 22px;
      }
      .context {
        display: none;
      }
      .avatar {
        pointer-events: auto;
      }
      header {
        padding: 16px var(--space);
        height: 66px;
      }
      header a,
      .close {
        display: flex;
      }
      tsz-brand {
        --logo: 56px;
      }
      .bottom {
        position: fixed;
        inset: auto 0 0;
        background: #141415f7;
        border-top: 1px solid var(--line);
        display: grid;
        grid-template-columns: repeat(5, 1fr);
        z-index: 10;
        gap: 0;
        padding-bottom: env(safe-area-inset-bottom);
      }
      .bottom a,
      .bottom button {
        padding: 11px 0;
        display: flex;
        flex-direction: column;
        align-items: center;
        gap: 6px;
        font-size: clamp(9px, 2.6vw, 12px);
        font-weight: 700;
        white-space: nowrap;
      }
      .bottom a.on {
        box-shadow: inset 0 2px var(--gold);
        border-radius: 0;
      }
    }
    @media (min-width: 861px) {
      .avatar {
        display: none;
      }
    }
    @media (max-width: 380px) {
      header .mute {
        display: none;
      }
    }
  `,
})
export class Shell {
  api = inject(Api);
  more = signal(false);
  items = computed(() => (this.api.user() ? menu[this.api.user()!.role] : []));
  quick = computed(() =>
    this.items()
      .slice(0, 4)
      .map(
        ([route, name, icon]) => [route, route === 'business' ? 'Insights' : name, icon] as Entry,
      ),
  );
  initials = computed(() =>
    this.api
      .user()
      ?.name.split(' ')
      .map((n) => n[0])
      .slice(0, 2)
      .join(''),
  );
  role = computed(
    () =>
      ({ ADMIN: 'Owner', MEMBER: 'Member', TRAINER: 'Trainer' })[this.api.user()?.role ?? 'MEMBER'],
  );
  date = shortDate(today());
  @HostListener('document:keydown.escape') close() {
    this.more.set(false);
  }
}
