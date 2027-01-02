import { Component } from '@angular/core';

@Component({
  selector: 'tsz-brand',
  template: `<img width="72" height="72" src="tsz.svg" alt="TSZ by Abhishek" /><span
      >The Sweat Zone<small>Gym &amp; Sports Arena</small></span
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
export class Brand {}
