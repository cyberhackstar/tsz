import {
  Component,
  computed,
  DestroyRef,
  ElementRef,
  HostListener,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { Router, NavigationEnd } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { LucideBell, LucideArrowUpRight, LucideX } from '@lucide/angular';
import { Api, shortDate, clockTime } from './core';
import { DeviceAlerts } from './device-alerts';

interface Notice {
  id: number;
  title: string;
  message: string;
  destination:
    | 'classes'
    | 'training'
    | 'benefits'
    | 'workouts'
    | 'me/overview'
    | 'me/payments'
    | 'me/diet'
    | 'members';
  createdAt: string;
  seen: boolean;
}

@Component({
  selector: 'tsz-alerts',
  imports: [LucideBell, LucideX, LucideArrowUpRight, DeviceAlerts],
  template: `
    <button class="bell" aria-label="Club updates" aria-haspopup="dialog" (click)="open()">
      <svg lucideBell size="17" />
      @if (unread()) {
        <span aria-live="polite">{{ unread() }}</span>
      }
    </button>
    <dialog #tray aria-labelledby="update-title" (click)="backdrop($event)">
      <div class="between">
        <h2 id="update-title">Club updates</h2>
        <button aria-label="Close updates" class="exit" (click)="tray.close()">
          <svg lucideX size="20" />
        </button>
      </div>
      <tsz-device-alerts />
      <div class="between summary">
        <small class="mute">Latest {{ items().length }} · {{ unread() }} unread</small>
        @if (unread()) {
          <button class="gold" [disabled]="busy()" (click)="read()">Mark all shown as read</button>
        }
      </div>
      @if (failed()) {
        <p>Updates unavailable. <button class="gold" (click)="refresh()">Retry</button></p>
      } @else {
        @for (item of items(); track item.id) {
          <button class="update" [class.new]="!item.seen" [disabled]="busy()" (click)="read(item)">
            <small
              >{{ date(item.createdAt.slice(0, 10)) }} ·
              {{ time(item.createdAt.slice(11, 19)) }} IST</small
            >
            <strong>{{ item.title }} <svg lucideArrowUpRight size="15" /></strong>
            <span>{{ item.message }}</span>
          </button>
        } @empty {
          <p class="mute">
            {{
              loaded()
                ? 'You’re all caught up. New club updates will appear here.'
                : 'Loading updates…'
            }}
          </p>
        }
      }
    </dialog>
  `,
  styles: `
    :host {
      display: block;
    }
    .bell,
    .exit {
      display: grid;
      place-items: center;
      width: 38px;
      height: 38px;
      position: relative;
      border-radius: 50%;
      border: 1px solid #ffffff20;
      color: #d8d5cd;
    }
    .bell:hover,
    .exit:hover {
      border-color: var(--gold);
      color: var(--gold);
    }
    .bell span {
      position: absolute;
      top: -5px;
      right: -4px;
      border-radius: 50%;
      min-width: 18px;
      padding: 2px;
      background: var(--gold);
      color: #12110e;
      font-size: 10px;
      font-weight: 800;
    }
    dialog {
      margin: min(11svh, 98px) max(3vw, 10px) auto auto;
      background: var(--panel);
      color: var(--ink);
      width: min(458px, 94vw);
      border: 1px solid #e3c57a45;
      max-height: 78svh;
      padding: 0;
      box-shadow: 0 24px 80px #0009;
      border-radius: 20px;
    }
    dialog::backdrop {
      background: #050503ad;
      backdrop-filter: blur(5px);
    }
    .between,
    p {
      padding: 16px 20px;
    }
    .between:first-child {
      padding-bottom: 0;
    }
    h2 {
      font: 750 22px var(--body);
      margin: 0;
      letter-spacing: -0.04em;
    }
    .summary,
    .summary small {
      font-size: 12px;
    }
    .update {
      border-top: 1px solid var(--line);
      display: grid;
      gap: 5px;
      text-align: left;
      padding: 18px 20px;
      width: 100%;
      font-size: 14px;
      overflow-wrap: anywhere;
    }
    .update small,
    .update span {
      font-weight: 500;
      color: var(--mute);
    }
    .update small {
      font-size: 11px;
    }
    .update span {
      line-height: 1.65;
    }
    .update strong {
      display: flex;
      align-items: center;
      justify-content: space-between;
      font-size: 15px;
    }
    .update.new {
      color: var(--gold);
      background: #ebc77508;
      box-shadow: inset 3px 0 var(--gold);
    }
    .update:hover {
      background: #e1be7020;
    }
  `,
})
export class Alerts {
  private api = inject(Api);
  private router = inject(Router);
  tray = viewChild.required<ElementRef<HTMLDialogElement>>('tray');
  items = signal<Notice[]>([]);
  unread = computed(() => this.items().filter((n) => !n.seen).length);
  failed = signal(false);
  loaded = signal(false);
  busy = signal(false);
  date = shortDate;
  time = clockTime;
  private generation = 0;
  constructor() {
    this.refresh();
    this.router.events.pipe(takeUntilDestroyed()).subscribe((event) => {
      if (event instanceof NavigationEnd) this.refresh();
    });
    const timer = setInterval(() => {
      if (!document.hidden) this.refresh();
    }, 60000);
    inject(DestroyRef).onDestroy(() => {
      clearInterval(timer);
      this.generation++;
    });
  }
  @HostListener('window:tsz-alerts') onActivity() {
    this.refresh();
  }
  @HostListener('document:visibilitychange') visible() {
    if (!document.hidden) this.refresh();
  }
  async refresh() {
    if (!this.api.token || this.busy()) return;
    const version = ++this.generation;
    try {
      const entries = await this.api.get<Notice[]>('/alerts');
      if (version === this.generation) {
        this.items.set(entries);
        this.failed.set(false);
        this.loaded.set(true);
      }
    } catch {
      if (version === this.generation) this.failed.set(true);
    }
  }
  backdrop(e: MouseEvent) {
    if (e.target === this.tray().nativeElement) this.tray().nativeElement.close();
  }
  open() {
    this.tray().nativeElement.showModal();
    this.refresh();
  }
  async read(item?: Notice) {
    if (this.busy()) return;
    this.busy.set(true);
    this.generation++;
    const ids = (item ? [item] : this.items()).filter((i) => !i.seen).map((i) => i.id);
    try {
      if (ids.length) await this.api.put('/alerts/read', { ids });
      this.items.update((rows) => rows.map((r) => (ids.includes(r.id) ? { ...r, seen: true } : r)));
      if (item) {
        this.tray().nativeElement.close();
        const path = '/app/' + item.destination;
        if (this.router.url === path) window.dispatchEvent(new Event('tsz-refresh'));
        else await this.router.navigateByUrl(path);
      }
    } catch {
      /* The API shows a retry message. */
    } finally {
      this.busy.set(false);
    }
  }
}
