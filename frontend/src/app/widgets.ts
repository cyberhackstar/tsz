import { Component, computed, input } from '@angular/core';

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
        fill="#ffd326"
      />
    }
    <text
      x="450"
      y="76"
      text-anchor="middle"
      fill="#f4f4f2"
      font-size="44"
      font-weight="400"
      font-family="Anton"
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
  template: `<div class="chart">
    @for (b of data(); track b.label) {
      <div
        class="col"
        [title]="b.label + ': ' + b.value + (b.other !== undefined ? ' / ' + b.other : '')"
      >
        <span class="v">{{ compact(b.value) }}</span>
        <div class="pair">
          <i [style.height.%]="(b.value * 100) / max()"></i>
          @if (b.other !== undefined) {
            <i class="o" [style.height.%]="(b.other * 100) / max()"></i>
          }
        </div>
        <span class="mute">{{ b.label }}</span>
      </div>
    }
  </div>`,
  styles: `
    .chart {
      display: flex;
      gap: 10px;
      height: 190px;
    }
    .col {
      flex: 1;
      display: flex;
      flex-direction: column;
      align-items: center;
      font-size: 12px;
      min-width: 0;
    }
    .pair {
      flex: 1;
      display: flex;
      align-items: flex-end;
      gap: 3px;
      width: 100%;
      justify-content: center;
      border-bottom: 1px solid var(--line);
    }
    i {
      width: 40%;
      max-width: 26px;
      background: var(--gold);
      min-height: 2px;
    }
    .o {
      background: #6b6b64;
    }
  `,
})
export class Bars {
  compact = (value: number) =>
    new Intl.NumberFormat('en-IN', { notation: 'compact', maximumFractionDigits: 1 }).format(value);
  data = input<Bar[]>([]);
  max = computed(() => Math.max(1, ...this.data().flatMap((b) => [b.value, b.other ?? 0])));
}
