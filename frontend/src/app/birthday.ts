import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, Toast, today } from './core';

@Component({
  selector: 'tsz-birthday',
  imports: [FormsModule],
  template: `<form class="panel row" (ngSubmit)="save()">
    <label
      >Date of birth<input type="date" name="birthDate" [max]="max" [(ngModel)]="date"
    /></label>
    <button class="btn ghost small" [disabled]="!loaded()">Save birthday</button>
  </form>`,
})
export class Birthday {
  memberId = input.required<number>();
  private api = inject(Api);
  private toast = inject(Toast);
  loaded = signal(false);
  max = today();
  date = '';
  constructor() {
    effect(() => {
      const id = this.memberId();
      untracked(async () => {
        this.loaded.set(false);
        this.date = '';
        const saved = await this.api.get<{ birthDate: string | null }>(`/members/${id}/birthday`);
        if (id !== this.memberId()) return;
        this.date = saved.birthDate ?? '';
        this.loaded.set(true);
      });
    });
  }
  async save() {
    await this.api.put(`/members/${this.memberId()}/birthday`, { birthDate: this.date || null });
    this.toast.show('Birthday saved.');
  }
}
