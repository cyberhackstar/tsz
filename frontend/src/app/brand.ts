import { Component, Injectable, inject, signal } from '@angular/core';

export interface ClubBrand {
  name: string;
  shortName: string;
  tagline: string;
  accent: string;
  customLogo: boolean;
  version: number;
}
const original: ClubBrand = {
  name: 'The Sweat Zone',
  shortName: 'TSZ',
  tagline: 'Gym & Sports Arena',
  accent: '#e8c575',
  customLogo: false,
  version: 0,
};

@Injectable({ providedIn: 'root' })
export class BrandStore {
  readonly brand = signal(original);
  private loading?: Promise<void>;
  constructor() {
    this.load();
  }
  load() {
    // Plain fetch: a failed lookup keeps the original look without an error message.
    this.loading ??= fetch('/api/public/brand')
      .then((r) => (r.ok ? r.json() : original))
      .then((b: ClubBrand) => this.set(b))
      .catch(() => {})
      .finally(() => (this.loading = undefined));
    return this.loading;
  }
  set(brand: ClubBrand) {
    this.brand.set(brand);
    const style = document.documentElement.style;
    // An empty value removes the override, which restores the original palette.
    const accent = brand.accent === original.accent ? '' : brand.accent;
    style.setProperty('--gold', accent);
    style.setProperty('--foil', accent);
  }
}

@Component({
  selector: 'tsz-brand',
  template: `<img
      width="72"
      height="72"
      [src]="brand().customLogo ? '/api/public/brand/icon/192?v=' + brand().version : 'tsz.svg'"
      [alt]="brand().version ? brand().name : 'TSZ by Abhishek'"
    /><span
      >{{ brand().name }}<small>{{ brand().tagline }}</small></span
    >`,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      gap: 11px;
      white-space: nowrap;
      vertical-align: middle;
    }
    img {
      width: var(--logo, 72px);
      height: auto;
      border-radius: 50%;
      box-shadow: 0 0 0 1px #dabb694a;
    }
    span {
      font: 800 calc(var(--logo, 72px) * 0.325)/1.1 var(--d);
      text-transform: uppercase;
      color: var(--ink);
      letter-spacing: 0.024em;
    }
    small {
      font: 700 calc(var(--logo, 72px) * 0.122)/1.25 var(--body);
      letter-spacing: 0.21em;
      color: var(--gold);
      display: block;
      margin-top: 5px;
    }
  `,
})
export class Brand {
  brand = inject(BrandStore).brand;
}
