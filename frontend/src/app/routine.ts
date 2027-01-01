import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, Toast, shortDate } from './core';

interface Routine {
  settings: { weeklyGoal: number; reminders: boolean; aiConsent: boolean };
  visits: number[];
  streak: number;
  sets: number;
  automation: boolean;
  ai: boolean;
  bests: { id: number; exercise: string; weightKg: number; date: string; reps: number }[];
}
@Component({
  imports: [FormsModule, RouterLink],
  template: `
    <div class="head">
      <div>
        <div class="eyebrow"><i></i>Member</div>
        <h1>My rhythm<span class="gold">.</span></h1>
      </div>
      <a class="btn" routerLink="/app/me/workout">Log a lift ↗</a>
    </div>
    @if (data(); as d) {
      <div class="cols">
        <div class="panel rings">
          <div class="ring" [style.--arc]="arc() + 'deg'">
            <div>
              <strong class="num">{{ d.visits[7] }} / {{ goal() }}</strong
              >visits this week
            </div>
          </div>
          <div>
            <b>Last 8 weeks</b>
            <div class="spark">
              @for (w of d.visits; track $index) {
                <div [class.hit]="w >= goal()" [style.height.%]="10 + w * 12">
                  <span>{{ w }}</span>
                </div>
              }
            </div>
            <small>{{ d.streak }} weeks at this target · {{ d.sets }} sets this week</small>
          </div>
        </div>
        <form class="panel" (ngSubmit)="save(d)">
          <h2>Weekly target</h2>
          <p class="mute">How many visits would you like to make each week?</p>
          <div class="choices">
            @for (n of [1, 2, 3, 4, 5, 6, 7]; track n) {
              <button
                type="button"
                [class.on]="goal() === n"
                [attr.aria-pressed]="goal() === n"
                (click)="goal.set(n)"
              >
                {{ n }}
              </button>
            }
          </div>
          <label
            ><input name="reminders" type="checkbox" [(ngModel)]="d.settings.reminders" />Send a
            WhatsApp reminder three days before my membership expires.</label
          >
          @if (!d.automation) {
            <small>WhatsApp delivery is currently off at this club.</small>
          }
          <label
            ><input type="checkbox" name="ai" [(ngModel)]="d.settings.aiConsent" />Allow my coach to
            use OpenAI to match templates using visit counts, my target and numeric template
            scores.</label
          >
          @if (!d.ai) {
            <small>The club currently uses local matching only.</small>
          }
          <button class="btn" [disabled]="busy()">Save preferences</button>
        </form>
      </div>
      <section class="panel">
        <div class="between">
          <h2>Personal bests</h2>
          <a routerLink="/app/me/progress" class="link">See measurements ↗</a>
        </div>
        <ul class="list">
          @for (p of d.bests; track p.id) {
            <li class="between">
              <b>{{ p.exercise }}</b
              ><span
                >{{ short(p.date) }} · {{ p.reps }} reps ·
                <b class="gold">{{ p.weightKg }} kg</b></span
              >
            </li>
          } @empty {
            <li class="mute">Log your first lift to start tracking your best weights.</li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    .cols {
      align-items: stretch;
    }
    .rings {
      display: flex;
      flex-direction: column;
      gap: 34px;
      align-items: center;
      justify-content: center;
      background: radial-gradient(circle at 50% 8%, #342e18, transparent 60%), #141415;
    }
    .rings > div + div {
      width: 100%;
    }
    .ring {
      width: min(230px, 90%);
      border-radius: 50%;
      aspect-ratio: 1;
      display: grid;
      place-items: center;
      background: conic-gradient(var(--gold) var(--arc), #3d3a33 0);
      padding: 14px;
    }
    .ring > div {
      display: grid;
      place-content: center;
      width: 100%;
      height: 100%;
      border-radius: 50%;
      text-align: center;
      background: #111113;
    }
    .ring strong {
      font-size: 48px;
      font-weight: 400;
    }
    .spark {
      height: 112px;
      display: flex;
      gap: 8px;
      align-items: end;
      margin: 16px 0;
    }
    .spark div {
      flex: 1;
      position: relative;
      background: #57575a;
      border-radius: 3px;
    }
    .spark .hit {
      background: var(--gold);
    }
    .spark span {
      position: absolute;
      bottom: 100%;
      font-size: 13px;
      width: 100%;
      text-align: center;
    }
    label {
      display: flex;
      gap: 12px;
      margin: 20px 0 4px;
      color: #eee;
      line-height: 1.6;
    }
    input[type='checkbox'] {
      accent-color: var(--gold);
      width: 19px;
      height: 19px;
      flex-shrink: 0;
      min-height: 0;
    }
    .choices {
      display: flex;
      gap: 5px;
    }
    .choices button {
      flex: 1;
      min-height: 42px;
      border-radius: 5px;
      background: #303034;
      color: white;
    }
    .choices .on {
      background: var(--gold);
      color: black;
    }
    small {
      color: var(--mute);
    }
    form .btn {
      display: block;
      margin-top: 23px;
    }
  `,
})
export class RoutinePage {
  api = inject(Api);
  toast = inject(Toast);
  data = signal<Routine | null>(null);
  goal = signal(3);
  busy = signal(false);
  arc = () => Math.min(360, ((this.data()?.visits[7] ?? 0) * 360) / this.goal());
  short = shortDate;
  constructor() {
    this.load();
  }
  async load() {
    const d = await this.api.get<Routine>('/routine');
    this.goal.set(d.settings.weeklyGoal);
    this.data.set(d);
  }
  async save(d: Routine) {
    if (this.busy()) return;
    this.busy.set(true);
    try {
      await this.api.put('/routine', { ...d.settings, weeklyGoal: this.goal() });
      await this.load();
      this.toast.show('Weekly target and permissions saved.');
    } finally {
      this.busy.set(false);
    }
  }
}
