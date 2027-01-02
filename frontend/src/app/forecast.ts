import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api, money } from './core';

interface Report {
  renewalRate: number;
  sample: number;
  assumedRate: boolean;
  forecast: { month: string; members: number; listValue: number; expected: number }[];
  atRisk: {
    id: number;
    name: string;
    phone: string;
    score: number;
    level: 'HIGH' | 'MEDIUM';
    reasons: string[];
    validUntil: string;
  }[];
}

@Component({
  imports: [RouterLink],
  template: `
    <div class="head">
      <div>
        <div class="eyebrow"><i></i>Revenue intelligence</div>
        <h1>Forecast<span class="gold">.</span></h1>
      </div>
    </div>
    @if (report(); as r) {
      <div class="stats">
        <div>
          Expected in 3 months<span class="num gold">{{ money(total()) }}</span>
        </div>
        <div>
          Renewal rate<span class="num">{{ r.renewalRate }}%</span>
          <small class="mute">{{
            r.assumedRate
              ? 'Assumed until 10 past terms exist (' + r.sample + ' so far)'
              : 'From ' + r.sample + ' terms in the past year'
          }}</small>
        </div>
        <div>
          Likely to drop out<span class="num bad">{{ high() }}</span>
          <small class="mute">high risk</small>
        </div>
      </div>
      <section class="panel scroll">
        <h2>Renewals coming due</h2>
        <table>
          <thead>
            <tr>
              <th>Month</th>
              <th>Members</th>
              <th>Last paid value</th>
              <th>Expected</th>
            </tr>
          </thead>
          <tbody>
            @for (m of r.forecast; track m.month) {
              <tr>
                <td>{{ m.month }}</td>
                <td>{{ m.members }}</td>
                <td>{{ money(m.listValue) }}</td>
                <td class="gold">{{ money(m.expected) }}</td>
              </tr>
            }
          </tbody>
        </table>
        <p class="mute">
          Estimate from past renewals, lowered for members at risk. It is not a guarantee.
        </p>
      </section>
      <section class="panel">
        <h2>Dropout risk</h2>
        <ul class="list">
          @for (m of r.atRisk; track m.id) {
            <li class="between">
              <div>
                <a [routerLink]="['/app/members', m.id]"
                  ><b>{{ m.name }}</b></a
                >
                <span [class]="m.level === 'HIGH' ? 'bad' : 'gold'">
                  · {{ m.level === 'HIGH' ? 'High' : 'Medium' }} {{ m.score }}/100</span
                ><br />
                <span class="mute">{{ m.reasons.join(' · ') }}</span>
              </div>
              <a
                class="btn ghost small"
                [href]="'https://wa.me/91' + m.phone"
                target="_blank"
                rel="noopener"
                >Open WhatsApp</a
              >
            </li>
          } @empty {
            <li class="mute">No member currently shows a dropout signal.</li>
          }
        </ul>
        <p class="mute">
          Scores come from fixed rules on visit gaps, falling attendance and expiry dates.
        </p>
      </section>
    } @else {
      <p class="mute">Loading…</p>
    }
  `,
})
export class Forecast {
  private api = inject(Api);
  money = money;
  report = signal<Report | null>(null);
  total = computed(() => this.report()?.forecast.reduce((a, m) => a + m.expected, 0) ?? 0);
  high = computed(() => this.report()?.atRisk.filter((m) => m.level === 'HIGH').length ?? 0);
  constructor() {
    this.api.get<Report>('/insights').then((r) => this.report.set(r));
  }
}
