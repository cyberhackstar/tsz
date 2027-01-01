import { Component } from '@angular/core';

@Component({
  selector: 'tsz-brand',
  template: `<img width="84" height="31" src="tsz.svg" alt="TSZ" /><span
      >The Sweat Zone<small>Gym &amp; Sports Arena</small></span
    >`,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      gap: 12px;
      white-space: nowrap;
    }
    img {
      width: var(--logo, 78px);
      height: auto;
    }
    span {
      font: 400 calc(var(--logo, 78px) * 0.235)/1.14 var(--d);
      text-transform: uppercase;
      letter-spacing: 0.035em;
      color: #fff;
    }
    small {
      font: 800 calc(var(--logo, 78px) * 0.102)/1.1 var(--body);
      letter-spacing: 0.147em;
      display: block;
      margin-top: 3px;
    }
  `,
})
export class Brand {}
