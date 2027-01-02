import { Component, computed, input, signal } from '@angular/core';

import { money } from './core';

/** The gym's signature: one plate for every visit in the last seven days. */
@Component({
  selector: 'tsz-barbell',
  template: `<svg viewBox="0 0 900 220" role="img" [attr.aria-label]="label()">
    <rect x="40" y="104" width="820" height="12" fill="#55554f" />
    <rect x="276" y="86" width="14" height="48" fill="#d8d8d4" />
    <rect x="610" y="86" width="14" height="48" fill="#d8d8d4" />
    @for (p of list(); track $index) {
      <rect
        [attr.x]="p.x"
        [attr.y]="110 - p.h / 2"
        [attr.height]="p.h"
        width="30"
        rx="5"
        fill="var(--gold)"
      />
    }
    <text
      x="450"
      y="76"
      text-anchor="middle"
      fill="#f4f4f2"
      font-size="44"
      font-weight="800"
      font-family="Big Shoulders"
    >
      {{ label() }}
    </text>
  </svg>`,
  styles: 'svg{width:100%;height:auto;display:block}',
})
export class Barbell {
  plates = input(0);
  label = input('');
  list = computed(() =>
    Array.from({ length: Math.min(this.plates(), 8) }, (_, i) => {
      const k = Math.floor(i / 2);
      return { x: i % 2 ? 628 + k * 36 : 242 - k * 36, h: 190 - k * 24 };
    }),
  );
}

export interface Bar {
  label: string;
  value: number;
  other?: number;
}

@Component({
  selector: 'tsz-bars',
  template: `
    <div
      class="chart"
      role="group"
      [attr.aria-label]="monetary() ? 'Income and expenses by month' : 'Visits by day'"
    >
      @for (b of data(); track b.label; let i = $index) {
        <button
          class="col"
          type="button"
          [attr.aria-label]="describe(b)"
          [title]="describe(b)"
          [attr.aria-pressed]="selected() === i"
          (click)="selected.set(selected() === i ? null : i)"
        >
          <span class="v">{{ compact(b.value) }}</span>
          <span class="pair">
            <i [style.height.%]="(b.value * 100) / max()"></i>
            @if (b.other !== undefined) {
              <i class="o" [style.height.%]="(b.other * 100) / max()"></i>
            }
          </span>
          <span class="mute">{{ b.label }}</span>
        </button>
      }
    </div>
    <p aria-live="polite">{{ summary() }}</p>
  `,
  styles: `
    .chart {
      display: flex;
      gap: 7px;
      height: 180px;
      position: relative;
      background: repeating-linear-gradient(
          0deg,
          transparent 0 31px,
          #ffffff0e 32px,
          transparent 33px
        )
        center 3px/100% 88% no-repeat;
    }
    .col {
      flex: 1;
      min-width: 0;
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 8px;
      padding: 6px 0;
      font-size: 12px;
      font-weight: 650;
      border-radius: 6px;
    }
    .col:hover,
    .col[aria-pressed='true'] {
      background: #dcbc7510;
      color: var(--gold);
    }
    .pair {
      flex: 1;
      display: flex;
      align-items: flex-end;
      justify-content: center;
      gap: 4px;
      width: 100%;
      border-bottom: 1px solid var(--line);
    }
    i {
      width: 34%;
      max-width: 24px;
      min-height: 2px;
      background: linear-gradient(#f3d797, #c49a53);
      border-radius: 5px 5px 0 0;
    }
    .o {
      background: #787670;
    }
    p {
      font-size: 12px;
      font-weight: 600;
      color: #d4d0c5;
      margin-top: 16px;
      font-variant-numeric: tabular-nums;
    }
    @media (max-width: 520px) {
      .chart {
        gap: 3px;
      }
      .col {
        font-size: 11px;
      }
    }
  `,
})
export class Bars {
  monetary = input(false);
  selected = signal<number | null>(null);
  describe = (b: Bar) =>
    this.monetary()
      ? b.label + ' · Income ' + money(b.value) + ' · Expenses ' + money(b.other ?? 0)
      : b.label + ' · ' + b.value + (b.value === 1 ? ' visit' : ' visits');
  summary = computed(() => {
    const idx = this.selected();
    if (idx !== null && this.data()[idx]) return this.describe(this.data()[idx]);
    const amount = this.data().reduce((sum, b) => sum + b.value, 0);
    return this.monetary()
      ? money(amount) + ' collected · Last six months'
      : amount + ' total visits · Last seven days';
  });
  compact = (value: number) =>
    new Intl.NumberFormat('en-IN', { notation: 'compact', maximumFractionDigits: 1 }).format(value);
  data = input<Bar[]>([]);
  max = computed(() => Math.max(1, ...this.data().flatMap((b) => [b.value, b.other ?? 0])));
}
