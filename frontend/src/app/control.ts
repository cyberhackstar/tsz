import { Component, inject, signal } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { Api, Branch, Toast } from './core';

interface Event {
  id: number;
  occurredAt: string;
  actorId: number;
  operation: string;
  target: number | null;
  status: number;
}
interface Actor {
  id: number;
  name: string;
  role: string;
}
interface ControlData {
  events: Event[];
  actors: Actor[];
  paired: number[];
}

@Component({
  imports: [FormsModule],
  templateUrl: './control.html',
  styles: `
    .list p {
      margin: 4px 0 12px;
    }
    .panel .row {
      margin: 10px 0;
    }
    .secret {
      overflow-wrap: anywhere;
      font-family: monospace;
      user-select: all;
      font-size: 15px;
    }
    .between select {
      width: min(100%, 300px);
    }
    .result {
      border-left: 3px solid var(--gold);
      padding: 12px 16px;
      background: #0e0e0f;
    }
  `,
})
export class Control {
  api = inject(Api);
  toast = inject(Toast);
  data = signal<ControlData | null>(null);
  branches = signal<Branch[]>([]);
  target = signal(0);
  secret = signal<{ label: string; value: string } | null>(null);
  busy = signal(false);
  actorName = (id: number) => this.data()?.actors.find((a) => a.id === id)?.name || 'Account ' + id;
  selected = () => this.data()?.actors.find((a) => a.id === this.target());
  constructor() {
    this.load();
  }
  async load(id = this.target()) {
    this.target.set(id);
    const [data, branches] = await Promise.all([
      this.api.get<ControlData>('/control' + (id ? '?actor=' + id : '')),
      this.api.get<Branch[]>('/branches'),
    ]);
    if (id === this.target()) {
      this.data.set(data);
      this.branches.set(branches);
    }
  }
  async open(f: NgForm) {
    if (this.busy() || !confirm('Publish this branch on the website?')) return;
    this.busy.set(true);
    try {
      await this.api.post('/branches', f.value);
      f.resetForm();
      await this.load();
      this.toast.show('Branch published.');
    } finally {
      this.busy.set(false);
    }
  }
  async set(action: 'sessions' | 'badges' | 'terminals', id: number, name: string, remove = false) {
    if (this.busy()) return;
    const purpose = action === 'terminals' ? 'terminal key' : 'badge reference';
    const caption =
      action === 'sessions'
        ? 'Sign out all sessions for ' + name + '?'
        : (remove ? 'Revoke' : 'Issue a new') +
          ' ' +
          purpose +
          ' for ' +
          name +
          '? Existing credentials will stop working.';
    if (!confirm(caption)) return;
    const path = '/control/' + action + '/' + id;
    this.busy.set(true);
    this.secret.set(null);
    try {
      if (remove) await this.api.delete(path);
      else {
        const result = await this.api.post<{ value: string } | null>(path);
        if (result?.value) this.secret.set({ label: name + ' · ' + purpose, value: result.value });
      }
      await this.load();
      this.toast.show('Access updated.');
    } finally {
      this.busy.set(false);
    }
  }
}
