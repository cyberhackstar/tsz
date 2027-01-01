import { Component, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, Membership, money, Toast } from './core';

interface Checkout {
  enabled: boolean;
  url: string | null;
  plan: string | null;
  amount: number;
  status: string;
}

@Component({
  selector: 'tsz-renew',
  imports: [FormsModule],
  template: ` <div class="panel">
    <h2>Renew membership</h2>
    @if (info(); as link) {
      @if (!link.enabled) {
        <p>Choose a plan and pay at the front desk. Your receipt will appear here.</p>
        <ul class="list">
          @for (p of plans(); track p.id) {
            <li class="between">
              {{ p.name }} · {{ p.months }} month(s)<b>{{ money(p.price) }}</b>
            </li>
          }
        </ul>
        <a class="link" href="tel:+918947889695">Call the desk</a>
      } @else if (link.url) {
        <p>{{ link.plan }} · {{ money(link.amount) }} · Pending</p>
        <p class="mute">
          Complete payment on Razorpay, then return here to check your receipt. If you already paid,
          check the status before trying again.
        </p>
        <div class="row">
          <a class="btn" [href]="link.url" target="_blank" rel="noopener noreferrer"
            >Pay on Razorpay ↗</a
          >
          <button class="btn ghost" (click)="send('refresh')" [disabled]="busy()">
            Check payment status
          </button>
        </div>
      } @else {
        <div class="row">
          @for (p of plans(); track p.id) {
            @if (p.price > 0) {
              <button class="btn" (click)="send(p.id)" [disabled]="busy()">
                {{ p.name }} · {{ money(p.price) }} · Get payment link
              </button>
            }
          } @empty {
            <a class="link" href="tel:+918947889695">Call for current plans</a>
          }
        </div>
      }
    } @else {
      <p>Checking renewal options…</p>
    }
  </div>`,
  styles: `
    p {
      margin: 10px 0 16px;
    }
    .list {
      margin: 16px 0;
    }
  `,
})
export class CheckoutPanel {
  private api = inject(Api);
  private toast = inject(Toast);
  plans = input.required<Membership[]>();
  refreshed = output<void>();
  info = signal<Checkout | null>(null);
  busy = signal(false);
  money = money;
  constructor() {
    this.api.get<Checkout>('/renewals').then((res) => this.info.set(res));
  }
  async send(action: number | 'refresh') {
    if (this.busy()) return;
    this.busy.set(true);
    try {
      const link = await this.api.post<Checkout>('/renewals/' + action);
      this.info.set(link);
      if (!link.url) {
        this.refreshed.emit();
        this.toast.show(
          link.status === 'paid'
            ? 'Payment verified. Membership renewed.'
            : link.status === 'none'
              ? 'Status updated. Check your receipt history.'
              : 'Link closed. You can request a new link.',
        );
      } else if (action === 'refresh') this.toast.show('Still awaiting payment.');
    } finally {
      this.busy.set(false);
    }
  }
}
