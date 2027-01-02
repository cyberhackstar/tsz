import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, Branch, Toast, User } from './core';

interface Board {
  devices: {
    id: number;
    branchId: number;
    name: string;
    kind: 'FINGERPRINT' | 'FACE';
    paired: boolean;
    lastSeen: string | null;
  }[];
  enrolments: {
    id: number;
    deviceId: number;
    member: string;
    externalId: string;
    consentedOn: string;
  }[];
  events: { id: number; deviceId: number; member: string | null; admitted: boolean; at: string }[];
}

@Component({
  imports: [FormsModule],
  template: `
    <div class="head">
      <div>
        <div class="eyebrow"><i></i>Smart access</div>
        <h1>Entry devices<span class="gold">.</span></h1>
      </div>
    </div>
    <section class="panel">
      <p class="mute">
        Fingerprint and face readers match people on the device and send only their user number. TSZ
        never receives or stores a fingerprint or face. Your installer connects the reader to
        <code>POST /api/public/devices/events</code>.
      </p>
      @if (key()) {
        <p>
          Device key, shown once. Give it to your installer privately:<br /><code
            class="gold"
            style="overflow-wrap: anywhere"
            >{{ key() }}</code
          >
        </p>
        <button class="btn ghost small" (click)="key.set('')">I have saved it</button>
      }
      <form class="fields" #f="ngForm" (ngSubmit)="add(f)">
        <label>Device name<input name="name" ngModel required maxlength="60" /></label>
        <label
          >Type<select name="kind" ngModel required>
            <option value="FINGERPRINT">Fingerprint</option>
            <option value="FACE">Face recognition</option>
          </select></label
        >
        <label
          >Branch<select name="branchId" ngModel required>
            @for (b of branches(); track b.id) {
              <option [ngValue]="b.id">{{ b.name }}</option>
            }
          </select></label
        >
        <button class="btn" [disabled]="f.invalid">Pair device</button>
      </form>
    </section>
    @for (d of board()?.devices; track d.id) {
      <article class="panel">
        <div class="between">
          <h2>{{ d.name }}</h2>
          <span class="mute"
            >{{ d.kind === 'FACE' ? 'Face' : 'Fingerprint' }} ·
            {{
              !d.paired
                ? 'Revoked'
                : d.lastSeen
                  ? 'Last seen ' + d.lastSeen.slice(0, 16).replace('T', ' ')
                  : 'Not connected yet'
            }}</span
          >
        </div>
        @if (d.paired) {
          <ul class="list">
            @for (e of links(d.id); track e.id) {
              <li class="between">
                <span
                  >{{ e.member }} · user {{ e.externalId }}
                  <small class="mute">consent {{ e.consentedOn }}</small></span
                >
                <button class="btn ghost small" (click)="unlink(e.id)">Unlink</button>
              </li>
            } @empty {
              <li class="mute">No members linked.</li>
            }
          </ul>
          <form class="fields" #link="ngForm" (ngSubmit)="enrol(d.id, link)">
            <label
              >Member<select name="memberId" ngModel required>
                @for (m of members(); track m.id) {
                  <option [ngValue]="m.id">{{ m.name }}</option>
                }
              </select></label
            >
            <label
              >User number on the device<input
                name="externalId"
                ngModel
                required
                pattern="[A-Za-z0-9_\\-]{1,64}"
            /></label>
            <label class="row"
              ><input
                type="checkbox"
                name="consent"
                ngModel
                required
                style="width: auto; min-height: 0"
              />
              Member agreed to biometric entry</label
            >
            <button class="btn" [disabled]="link.invalid">Link member</button>
          </form>
          <button class="btn ghost small" (click)="revoke(d.id)">Revoke device</button>
        }
      </article>
    }
    <section class="panel">
      <div class="between">
        <h2>Recent entries</h2>
        <button class="btn ghost small" (click)="load()">Refresh</button>
      </div>
      <ul class="list">
        @for (e of board()?.events; track e.id) {
          <li>
            {{ e.at.slice(0, 16).replace('T', ' ') }} · {{ e.member ?? 'Unknown user' }} ·
            <b [class]="e.admitted ? 'gold' : 'bad'">{{ e.admitted ? 'Admitted' : 'Denied' }}</b>
          </li>
        } @empty {
          <li class="mute">No device entries yet.</li>
        }
      </ul>
    </section>
  `,
})
export class Devices {
  private api = inject(Api);
  private toast = inject(Toast);
  board = signal<Board | null>(null);
  branches = signal<Branch[]>([]);
  members = signal<User[]>([]);
  key = signal('');
  links = (id: number) => this.board()!.enrolments.filter((e) => e.deviceId === id);
  constructor() {
    this.load();
    this.api.get<Branch[]>('/branches').then((b) => this.branches.set(b));
    this.api.get<User[]>('/members').then((m) => this.members.set(m.filter((u) => u.active)));
  }
  async load() {
    this.board.set(await this.api.get<Board>('/devices'));
  }
  async add(f: { value: unknown; reset(): void }) {
    const paired = await this.api.post<{ key: string }>('/devices', f.value);
    this.key.set(paired.key);
    f.reset();
    await this.load();
  }
  async enrol(id: number, f: { value: unknown; reset(): void }) {
    await this.api.post(`/devices/${id}/enrolments`, f.value);
    f.reset();
    this.toast.show('Member linked.');
    await this.load();
  }
  async unlink(id: number) {
    await this.api.delete('/devices/enrolments/' + id);
    await this.load();
  }
  async revoke(id: number) {
    if (!confirm('Revoke this device? Its key stops working and member links are removed.')) return;
    await this.api.delete('/devices/' + id);
    await this.load();
  }
}
