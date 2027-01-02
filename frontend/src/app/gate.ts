import qrcode from 'qrcode';
import jsQR from 'jsqr';
import { Component, ElementRef, OnDestroy, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, upcoming, isPaused, User, daysLeft, today, shortDate } from './core';

@Component({
  imports: [FormsModule, RouterLink],
  template: `
    <div class="head">
      <h1>{{ member ? 'My gym pass' : 'Check-in desk' }}</h1>
    </div>
    @if (member) {
      <section class="panel pass">
        <img class="seal" src="tsz.svg" alt="The Sweat Zone by Abhishek" width="100" height="100" />
        <div class="eyebrow">
          Member &nbsp; / &nbsp; TSZ-{{ me().id.toString().padStart(5, '0') }}
        </div>
        <h2>{{ me().name }}</h2>
        @if (checked()) {
          <p class="gold" role="status">Checked in today · {{ date }}</p>
          <a class="btn" routerLink="/app/me/workout">Open workout</a>
        } @else if (!ready()) {
          <p>Checking membership…</p>
        } @else if (isPaused(me())) {
          <p>Membership paused through {{ shortDate(me().pauseThrough!) }}.</p>
          <a class="btn" routerLink="/app/benefits">View pause details</a>
        } @else if (upcoming(me())) {
          <p>Membership starts {{ shortDate(me().validFrom!) }}.</p>
        } @else if (!active()) {
          <p>Your membership isn’t active.</p>
          <a routerLink="/app/me/payments" class="btn">Renew membership</a>
        } @else {
          @if (qr() && remaining() > 0) {
            <img [src]="qr()" alt="Single-use entry pass" width="220" height="220" />
            <p>Show this at the desk · {{ remaining() }}s left</p>
            <button class="btn ghost" (click)="refresh()">Check entry status</button>
          } @else {
            <p>Show a single-use QR pass at the front desk. Each pass is valid for 90 seconds.</p>
            <button class="btn" [disabled]="busy()" (click)="issue()">
              {{ qr() ? 'Get fresh pass' : 'Generate QR pass' }}
            </button>
          }
          @if (self()) {
            <button class="btn ghost" [disabled]="busy()" (click)="checkIn()">
              Check in directly
            </button>
          }
        }
      </section>
    } @else {
      <div class="cols">
        <section class="panel">
          <h2>Scan member pass</h2>
          <video #camera playsinline muted [hidden]="!scanning()"></video>
          @if (scanning()) {
            <button class="btn ghost" (click)="stop()">Stop camera</button>
          } @else {
            <p class="mute">
              Ask the member to open Gym pass. Scan the code with your camera or choose a QR image.
            </p>
            <button class="btn" (click)="start()" [disabled]="busy()">Open camera</button>
            <label
              >Scan a QR image<input
                type="file"
                accept="image/*"
                (change)="fromFile(upload)"
                #upload
                [disabled]="busy()"
            /></label>
          }
          @if (error()) {
            <p role="alert" class="bad">{{ error() }}</p>
          }
          @if (success()) {
            <p role="status" class="gold">{{ success() }}</p>
          }
        </section>
        <section class="panel">
          <h2>Manual attendance</h2>
          <p class="mute">
            If a member has no phone, verify their identity, open their profile and choose Mark
            present.
          </p>
          <a class="btn ghost" routerLink="/app/members">Find member</a>
        </section>
      </div>
    }
  `,
  styles: `
    .pass {
      max-width: 440px;
      margin: auto;
      padding: 36px;
      text-align: center;
      border: 1px solid #d7b36c7d;
      background: radial-gradient(ellipse at 95% 0, #6351354d, transparent 55%), #161612;
      box-shadow: 0 30px 48px -22px #0008;
    }
    .pass .seal {
      border-radius: 50%;
      outline: 1px solid #e4c7784d;
      margin-bottom: 22px;
    }
    .pass h2 {
      font-size: 32px;
      letter-spacing: -0.045em;
    }
    .eyebrow {
      justify-content: center;
      margin-bottom: 26px;
    }
    h2 {
      font-size: 24px;
    }
    img {
      display: block;
      margin: auto;
      border-radius: 7px;
      max-width: 100%;
      height: auto;
    }
    p {
      margin-bottom: 16px;
    }
    video {
      max-width: 100%;
      max-height: 52vh;
      border-radius: 8px;
    }
    .btn {
      margin: 14px 0;
      display: flex;
      width: 100%;
    }
  `,
})
export class Gate implements OnDestroy {
  private api = inject(Api);
  me = signal(this.api.user()!);
  member = this.me().role === 'MEMBER';
  date = shortDate(today());
  upcoming = upcoming;
  active = () => !upcoming(this.me()) && daysLeft(this.me().validUntil) >= 0;
  scanning = signal(false);
  qr = signal('');
  remaining = signal(0);
  shortDate = shortDate;
  isPaused = isPaused;
  ready = signal(false);
  busy = signal(false);
  checked = signal(false);
  self = signal(false);
  success = signal('');
  error = signal('');
  private video = viewChild<ElementRef<HTMLVideoElement>>('camera');
  private stream?: MediaStream;
  private timer?: ReturnType<typeof setInterval>;
  private frame?: ReturnType<typeof setTimeout>;
  private destroyed = false;
  private canvas = document.createElement('canvas');
  constructor() {
    if (this.member) this.refresh();
  }
  async refresh() {
    const base = '/members/' + this.me().id;
    const [me, visits, options] = await Promise.all([
      this.api.get<User>('/me'),
      this.api.get<{ date: string }[]>(base + '/attendance'),
      this.api.get<{ selfCheckIn: boolean }>(base + '/check-in-options'),
    ]);
    this.me.set(me);
    this.self.set(options.selfCheckIn);
    this.checked.set(visits.some((v) => v.date === today()));
    if (this.checked()) clearInterval(this.timer);
    this.ready.set(true);
  }
  async checkIn() {
    this.busy.set(true);
    try {
      await this.api.post('/members/' + this.me().id + '/attendance');
      await this.refresh();
    } finally {
      this.busy.set(false);
    }
  }
  async issue() {
    this.busy.set(true);
    try {
      const then = Date.now();
      const pass = await this.api.post<{ code: string; seconds: number }>('/gate/pass');
      this.qr.set(await qrcode.toDataURL('tsz:' + pass.code, { width: 440 }));
      if (this.destroyed) return;
      clearInterval(this.timer);
      this.remaining.set(pass.seconds);
      this.timer = setInterval(() => {
        const left = pass.seconds - Math.floor((Date.now() - then) / 1000);
        this.remaining.set(left);
        if (left <= 0) clearInterval(this.timer);
        if (left % 5 === 0) this.refresh();
      }, 1000);
    } finally {
      this.busy.set(false);
    }
  }
  async start() {
    this.error.set('');
    this.success.set('');
    this.busy.set(true);
    try {
      this.stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: { ideal: 'environment' } },
        audio: false,
      });
      if (this.destroyed) {
        this.stop();
        return;
      }
      this.scanning.set(true);
      const video = this.video()!.nativeElement;
      video.srcObject = this.stream;
      await video.play();
      this.capture(video);
    } catch {
      this.stop();
      this.error.set('Camera unavailable. Use HTTPS, allow camera access or choose an image.');
    } finally {
      this.busy.set(false);
    }
  }
  private async capture(video: HTMLVideoElement) {
    if (!this.scanning()) return;
    if (video.videoWidth && (await this.decode(video, video.videoWidth, video.videoHeight))) return;
    if (this.scanning()) this.frame = setTimeout(() => this.capture(video), 250);
  }
  async fromFile(input: HTMLInputElement) {
    const file = input.files?.[0];
    if (!file) return;
    input.value = '';
    this.error.set('');
    this.success.set('');
    if (file.size > 8_000_000) {
      this.error.set('Choose an image under 8 MB.');
      return;
    }
    let bitmap: ImageBitmap | undefined;
    try {
      bitmap = await createImageBitmap(file);
      if (!(await this.decode(bitmap, bitmap.width, bitmap.height)))
        this.error.set('No TSZ pass found in the image.');
    } catch {
      this.error.set('Choose a clear image of a TSZ pass.');
    } finally {
      bitmap?.close();
    }
  }
  private async decode(source: CanvasImageSource, width: number, height: number) {
    const scale = Math.min(1, 900 / Math.max(width, height));
    const w = (this.canvas.width = Math.round(width * scale)),
      h = (this.canvas.height = Math.round(height * scale));
    const ctx = this.canvas.getContext('2d', { willReadFrequently: true })!;
    ctx.drawImage(source, 0, 0, w, h);
    const code = jsQR(ctx.getImageData(0, 0, w, h).data, w, h)?.data;
    if (!code || !/^tsz:[0-9a-f]{32}$/.test(code) || this.destroyed) return false;
    this.stop();
    this.busy.set(true);
    try {
      const result = await this.api.post<{ name: string; time: string }>('/gate/scan', {
        code: code.slice(4),
      });
      this.success.set(result.name + ' checked in at ' + result.time.slice(0, 5));
    } catch {
      this.error.set('Check-in declined. Verify the member and pass.');
    } finally {
      this.busy.set(false);
    }
    return true;
  }
  stop() {
    this.scanning.set(false);
    clearTimeout(this.frame);
    this.stream?.getTracks().forEach((t) => t.stop());
  }
  ngOnDestroy() {
    this.destroyed = true;
    this.stop();
    clearInterval(this.timer);
  }
}
