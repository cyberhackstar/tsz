import { Component, inject, signal } from '@angular/core';
import { Api, Toast } from './core';

interface InstallPrompt extends Event {
  prompt(): Promise<void>;
}
const install = signal<InstallPrompt | null>(null);
// The browser offers installation once, often before this component exists.
addEventListener('beforeinstallprompt', (event) => {
  event.preventDefault();
  install.set(event as InstallPrompt);
});

/** Install the app and turn on notifications for this device. */
@Component({
  selector: 'tsz-device-alerts',
  template: `
    @if (install(); as offer) {
      <button class="btn ghost small" (click)="add(offer)">Install app</button>
    }
    @if (key()) {
      <button class="btn ghost small" [disabled]="busy()" (click)="toggle()">
        {{ on() ? 'Turn off notifications' : 'Turn on notifications' }}
      </button>
    }
  `,
  styles: `
    :host {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      padding: 0 20px 12px;
    }
    :host:empty {
      display: none;
    }
  `,
})
export class DeviceAlerts {
  private api = inject(Api);
  private toast = inject(Toast);
  install = install;
  key = signal('');
  on = signal(false);
  busy = signal(false);

  constructor() {
    this.check();
  }
  private async check() {
    if (!('serviceWorker' in navigator) || !('PushManager' in window)) return;
    const config = await this.api.get<{ enabled: boolean; key: string | null }>('/push');
    if (!config.enabled) return;
    const registration = await navigator.serviceWorker.ready;
    const existing = await registration.pushManager.getSubscription();
    this.on.set(!!existing);
    this.key.set(config.key!);
  }
  async add(offer: InstallPrompt) {
    await offer.prompt();
    install.set(null);
  }
  async toggle() {
    this.busy.set(true);
    try {
      const registration = await navigator.serviceWorker.ready;
      const existing = await registration.pushManager.getSubscription();
      if (existing) {
        await this.api.post('/push/remove', { endpoint: existing.endpoint });
        await existing.unsubscribe();
        this.on.set(false);
        return;
      }
      let subscription: PushSubscription;
      try {
        subscription = await registration.pushManager.subscribe({
          userVisibleOnly: true,
          applicationServerKey: this.key(),
        });
      } catch {
        this.toast.show('Allow notifications in your browser settings, then try again.');
        return;
      }
      const { endpoint, keys } = subscription.toJSON();
      await this.api.put('/push', { endpoint, p256dh: keys!['p256dh'], auth: keys!['auth'] });
      this.on.set(true);
      this.toast.show('Notifications are on for this device.');
    } finally {
      this.busy.set(false);
    }
  }
}
