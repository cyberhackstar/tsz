import { IntakeFields, Preferences } from './intake';
import { Branch } from './core';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, Trainer, Toast, User, today, shortDate } from './core';

interface Lead extends Preferences {
  branchId: number;
  source: string;
  id: number;
  name: string;
  phone: string;
  goal: string;
  status: string;
  createdOn: string;
  visitDate: string | null;
  preference: string | null;
  notes: string;
  followUp: string | null;
  memberId: number | null;
}
@Component({
  imports: [FormsModule, RouterLink, IntakeFields],
  template: `
    <div class="head">
      <h1>Enquiries</h1>
      <span class="gold">{{ due() }} follow-ups due</span>
    </div>
    @if (created(); as c) {
      <div class="panel">
        <b>Account created for {{ c.user.name }}.</b> Share the temporary password privately. It is
        only shown once.
        <p class="gold">{{ c.temporaryPassword }}</p>
        <a class="link" [routerLink]="['/app/members', c.user.id]"
          >Open member &amp; record payment</a
        >
      </div>
    }
    <div class="fields" style="margin-bottom:20px">
      <input
        aria-label="Search enquiries"
        placeholder="Search name or mobile"
        [ngModel]="query()"
        (ngModelChange)="query.set($event)"
      />
      <select
        aria-label="Filter enquiries"
        [ngModel]="filter()"
        (ngModelChange)="filter.set($event)"
      >
        <option value="">All enquiries</option>
        <option value="due">Follow up today</option>
        @for (s of statuses; track s) {
          <option [value]="s">{{ label[s] }}</option>
        }
      </select>
    </div>
    @for (l of shown(); track l.id) {
      <article class="panel">
        <div class="between">
          <div>
            <h2 style="margin:0">{{ l.name }}</h2>
            {{ l.goal }} · {{ shortDate(l.createdOn) }} · {{ location(l.branchId) }} ·
            {{ l.source }}
          </div>
          <div class="row">
            <a class="link" [href]="'tel:' + l.phone">{{ l.phone }}</a><a
              class="btn ghost small"
              target="_blank"
              rel="noopener"
              [href]="'https://wa.me/91' + l.phone"
              >WhatsApp</a
            >
          </div>
        </div>
        <p style="margin:14px 0" class="mute">
          Preferred visit · {{ l.visitDate ? shortDate(l.visitDate) : 'Flexible' }} ·
          {{ l.preference || 'Any time' }}
        </p>
        <div class="fields">
          <label
            >Stage<select [(ngModel)]="l.status" [disabled]="!!l.memberId">
              @for (s of statuses; track s) {
                <option [value]="s">{{ label[s] }}</option>
              }
            </select></label
          >
          <label [class.gold]="isDue(l)"
            >Follow up<input type="date" [(ngModel)]="l.followUp"
          /></label>
          <label
            >Desk notes<input
              maxlength="500"
              [(ngModel)]="l.notes"
              placeholder="What happens next?"
          /></label>
          <button class="btn ghost" [disabled]="busy()" (click)="save(l)">Save changes</button>
        </div>
        @if (l.memberId) {
          <a class="link" [routerLink]="['/app/members', l.memberId]">View member</a>
        } @else if (l.status !== 'CLOSED') {
          <details>
            <summary>Enrol as member</summary>
            <p class="mute">
              Creates an account with this phone number. Record the payment separately to activate
              access.
            </p>
            <div class="fields">
              <label
                >Assign trainer<select #trainer>
                  <option value="">Unassigned</option>
                  @for (t of trainers(); track t.id) {
                    <option [value]="t.id">{{ t.name }}</option>
                  }
                </select></label
              >
            </div>
            <tsz-intake #preferences [initial]="l" [enquiry]="true" />
            <div>
              <button
                class="btn"
                (click)="enrol(l, trainer.value, preferences)"
                [disabled]="busy() || preferences.invalid()"
              >
                Create member
              </button>
            </div>
          </details>
        }
      </article>
    } @empty {
      <p class="panel mute">No matching enquiries. Visit requests appear here.</p>
    }
  `,
})
export class Enquiries {
  branches = signal<Branch[]>([]);
  branchFilter = signal(0);
  location = (id: number) => this.branches().find((b) => b.id === id)?.name;
  private branchRequest = inject(Api)
    .get<Branch[]>('/branches')
    .then((rows) => this.branches.set(rows));

  private api = inject(Api);
  private toast = inject(Toast);
  leads = signal<Lead[]>([]);
  trainers = signal<Trainer[]>([]);
  query = signal('');
  filter = signal('');
  busy = signal(false);
  created = signal<{ user: User; temporaryPassword: string } | null>(null);
  shortDate = shortDate;
  label: Record<string, string> = {
    NEW: 'New',
    CONTACTED: 'Contacted',
    TOUR: 'Visit confirmed',
    JOINED: 'Joined',
    CLOSED: 'Closed',
  };
  statuses = Object.keys(this.label);
  isDue = (l: Lead) =>
    !!l.followUp && l.followUp <= today() && !['JOINED', 'CLOSED'].includes(l.status);
  due = computed(() => this.leads().filter(this.isDue).length);
  shown = computed(() =>
    this.leads().filter(
      (l) =>
        (l.name + l.phone).toLowerCase().includes(this.query().toLowerCase()) &&
        (!this.filter() || (this.filter() === 'due' ? this.isDue(l) : l.status === this.filter())),
    ),
  );
  constructor() {
    this.load();
  }
  async load() {
    this.leads.set(await this.api.get<Lead[]>('/leads'));
    this.trainers.set((await this.api.get<Trainer[]>('/trainers')).filter((t) => t.active));
  }
  async save(l: Lead) {
    this.busy.set(true);
    try {
      const saved = await this.api.put<Lead>('/leads/' + l.id, {
        status: l.status,
        followUp: l.followUp || null,
        notes: l.notes,
      });
      this.leads.update((rows) => rows.map((x) => (x.id === l.id ? saved : x)));
      this.toast.show('Follow-up saved.');
    } finally {
      this.busy.set(false);
    }
  }
  async enrol(l: Lead, trainer: string, preferences: IntakeFields) {
    this.busy.set(true);
    try {
      this.created.set(
        await this.api.post('/leads/' + l.id + '/enrol', {
          trainerId: Number(trainer) || null,
          intake: preferences.value(),
        }),
      );
      await this.load();
      window.scrollTo(0, 0);
    } finally {
      this.busy.set(false);
    }
  }
}
