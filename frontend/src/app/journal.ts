import { Component, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, shortDate, clockTime } from './core';

interface Entry {
  id: number;
  author: string;
  role: string;
  sentAt: string;
  message: string;
}
@Component({
  selector: 'tsz-journal',
  imports: [FormsModule],
  template: ` <section class="panel">
    <div class="between">
      <h2>Coaching journal</h2>
      <button class="btn ghost small" (click)="load()">Refresh</button>
    </div>
    <p class="mute">
      Shared with this member, their assigned trainer and the gym owner. The latest 100 entries
      appear here.
    </p>
    <form (ngSubmit)="post()">
      <label
        >Message<textarea
          name="message"
          rows="3"
          maxlength="1000"
          [(ngModel)]="message"
          required
          placeholder="Share a workout update, a question or a coaching cue"
        ></textarea>
      </label>
      <button class="btn" [disabled]="busy() || !message.trim()">Post update</button>
    </form>
    <ul class="list">
      @for (n of entries(); track n.id) {
        <li>
          <div class="between">
            <b>{{ n.author }} · {{ n.role.toLowerCase() }}</b
            ><small class="mute">{{ stamp(n.sentAt) }}</small>
          </div>
          <p>{{ n.message }}</p>
        </li>
      } @empty {
        <li class="mute">No coaching updates yet.</li>
      }
    </ul>
  </section>`,
  styles: `
    form {
      display: grid;
      gap: 12px;
      margin: 18px 0 26px;
    }
    p {
      white-space: pre-wrap;
      margin-top: 10px;
    }
    button {
      justify-self: start;
    }
  `,
})
export class Journal {
  memberId = input.required<number>();
  private api = inject(Api);
  entries = signal<Entry[]>([]);
  busy = signal(false);
  message = '';
  stamp = (s: string) => shortDate(s.slice(0, 10)) + ' · ' + clockTime(s.slice(11));
  constructor() {
    effect(() => {
      this.memberId();
      this.message = '';
      this.entries.set([]);
      this.load();
    });
  }
  async load() {
    const id = this.memberId();
    const list = await this.api.get<Entry[]>('/members/' + id + '/journal');
    if (this.memberId() === id) this.entries.set(list);
  }
  async post() {
    if (!this.message.trim() || this.busy()) return;
    this.busy.set(true);
    try {
      await this.api.post('/members/' + this.memberId() + '/journal', { message: this.message });
      this.message = '';
      await this.load();
    } finally {
      this.busy.set(false);
    }
  }
}
