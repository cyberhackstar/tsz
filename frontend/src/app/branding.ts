import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, Toast } from './core';
import { BrandStore, ClubBrand } from './brand';

@Component({
  imports: [FormsModule],
  template: `
    <div class="head">
      <div>
        <div class="eyebrow"><i></i>White label</div>
        <h1>App branding<span class="gold">.</span></h1>
      </div>
    </div>
    <p class="mute">
      Sets the name, colour and icon of the signed-in app and the installed app. The public website
      keeps its own text and artwork. Phones that already installed the app may take a day to
      update.
    </p>
    <form class="panel" #f="ngForm" (ngSubmit)="save()">
      <div class="fields">
        <label
          >Club name<input name="name" [(ngModel)]="form.name" required maxlength="40"
        /></label>
        <label
          >Short name (under the icon)<input
            name="shortName"
            [(ngModel)]="form.shortName"
            required
            maxlength="12"
        /></label>
        <label>Tagline<input name="tagline" [(ngModel)]="form.tagline" maxlength="40" /></label>
        <label
          >Accent colour<input type="color" name="accent" [(ngModel)]="form.accent" required
        /></label>
        <button class="btn" [disabled]="f.invalid">Save</button>
      </div>
    </form>
    <section class="panel">
      <h2>App icon</h2>
      <label
        >Square PNG, at least 512 pixels<input
          type="file"
          accept="image/png"
          (change)="upload($event)"
      /></label>
      @if (custom()) {
        <button class="btn ghost small" (click)="remove()">Use the original icon</button>
      }
    </section>
  `,
})
export class Branding {
  private api = inject(Api);
  private toast = inject(Toast);
  private store = inject(BrandStore);
  custom = signal(this.store.brand().customLogo);
  form = { ...this.store.brand() };
  constructor() {
    this.store.load().then(() => {
      this.form = { ...this.store.brand() };
      this.custom.set(this.form.customLogo);
    });
  }
  private apply(brand: ClubBrand, message: string) {
    this.store.set(brand);
    this.form = { ...brand };
    this.custom.set(brand.customLogo);
    this.toast.show(message);
  }
  async save() {
    const { name, shortName, tagline, accent } = this.form;
    this.apply(
      await this.api.put<ClubBrand>('/brand', { name, shortName, tagline, accent }),
      'Branding saved.',
    );
  }
  async upload(event: Event) {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    input.value = '';
    if (file.size > 900_000) {
      this.toast.show('Use a PNG under 900 KB.');
      return;
    }
    this.apply(await this.api.post<ClubBrand>('/brand/logo', file), 'Icon updated.');
  }
  async remove() {
    await this.api.delete('/brand/logo');
    await this.store.load();
    this.apply(this.store.brand(), 'Original icon restored.');
  }
}
