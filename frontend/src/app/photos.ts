import { HttpClient } from '@angular/common/http';
import {
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { Api, Toast } from './core';

interface Photo {
  id: number;
  takenOn: string;
  pose: 'FRONT' | 'SIDE' | 'BACK';
}
export interface Measurement {
  date: string;
  weightKg?: number;
  chestCm?: number;
  waistCm?: number;
  armCm?: number;
}
const fields = [
  ['weightKg', 'Weight (kg)'],
  ['chestCm', 'Chest (cm)'],
  ['waistCm', 'Waist (cm)'],
  ['armCm', 'Arm (cm)'],
] as const;

/** Resize in the browser, which also applies rotation and drops location metadata. */
async function shrink(file: File) {
  const source = await createImageBitmap(file, { imageOrientation: 'from-image' });
  const scale = Math.min(1, 1280 / Math.max(source.width, source.height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.round(source.width * scale);
  canvas.height = Math.round(source.height * scale);
  canvas.getContext('2d')!.drawImage(source, 0, 0, canvas.width, canvas.height);
  source.close();
  for (const quality of [0.85, 0.7, 0.55]) {
    const blob = await new Promise<Blob | null>((done) =>
      canvas.toBlob(done, 'image/jpeg', quality),
    );
    if (blob && blob.size <= 900_000) return blob;
  }
  throw new Error('too large');
}

@Component({
  selector: 'tsz-photos',
  imports: [FormsModule],
  template: `
    <section class="panel">
      <h2>Transformation photos</h2>
      @if (own()) {
        <p class="mute">
          Private to you. Your coach sees them only while sharing is on. The owner has no view of
          them in the app.
        </p>
        <label class="row"
          ><input
            type="checkbox"
            [ngModel]="shared()"
            (ngModelChange)="share($event)"
            style="width: auto; min-height: 0"
          />
          Share with my coach</label
        >
        <div class="fields">
          <label
            >Pose<select [(ngModel)]="pose">
              <option value="FRONT">Front</option>
              <option value="SIDE">Side</option>
              <option value="BACK">Back</option>
            </select></label
          >
          <label
            >Add today’s photo<input
              type="file"
              accept="image/*"
              [disabled]="busy()"
              (change)="upload($event)"
          /></label>
        </div>
      } @else if (!shared()) {
        <p class="mute">This member has not shared progress photos.</p>
      }
      <ul class="list">
        @for (p of photos(); track p.id) {
          <li class="between">
            <span>{{ p.takenOn }} · {{ p.pose.toLowerCase() }}</span>
            @if (own()) {
              <button class="btn ghost small" (click)="remove(p)">Delete</button>
            }
          </li>
        }
      </ul>
    </section>
    @if (photos().length > 1) {
      <section class="panel receipt">
        <h2>Comparison report</h2>
        <div class="fields">
          <label
            >Before<select [ngModel]="before()?.id" (ngModelChange)="beforeId.set($event)">
              @for (p of photos(); track p.id) {
                <option [ngValue]="p.id">{{ p.takenOn }} · {{ p.pose.toLowerCase() }}</option>
              }
            </select></label
          >
          <label
            >After<select [ngModel]="after()?.id" (ngModelChange)="afterId.set($event)">
              @for (p of photos(); track p.id) {
                <option [ngValue]="p.id">{{ p.takenOn }} · {{ p.pose.toLowerCase() }}</option>
              }
            </select></label
          >
        </div>
        <div class="pair">
          @for (p of [before(), after()]; track $index) {
            @if (p) {
              <figure>
                @if (urls()[p.id]; as url) {
                  <img [src]="url" [alt]="p.pose.toLowerCase() + ' photo, ' + p.takenOn" />
                }
                <figcaption>{{ p.takenOn }}</figcaption>
              </figure>
            }
          }
        </div>
        @if (changes().length) {
          <table>
            <thead>
              <tr>
                <th>Measure</th>
                <th>Before</th>
                <th>After</th>
                <th>Change</th>
              </tr>
            </thead>
            <tbody>
              @for (c of changes(); track c.label) {
                <tr>
                  <td>{{ c.label }}</td>
                  <td>{{ c.from }}</td>
                  <td>{{ c.to }}</td>
                  <td class="gold">{{ c.change > 0 ? '+' : '' }}{{ c.change }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
        <button class="btn ghost small" (click)="print()">Print or save PDF</button>
      </section>
    }
  `,
  styles: `
    .pair {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 12px;
      margin: 16px 0;
    }
    img {
      width: 100%;
      border-radius: 12px;
      display: block;
    }
  `,
})
export class Photos {
  memberId = input.required<number>();
  own = input(false);
  measures = input<Measurement[]>([]);
  private api = inject(Api);
  private http = inject(HttpClient);
  private toast = inject(Toast);
  photos = signal<Photo[]>([]);
  shared = signal(false);
  urls = signal<Record<number, string>>({});
  beforeId = signal(0);
  afterId = signal(0);
  busy = signal(false);
  pose = 'FRONT';
  print = () => window.print();

  before = computed(
    () => this.photos().find((p) => p.id === this.beforeId()) ?? this.photos().at(-1),
  );
  after = computed(() => this.photos().find((p) => p.id === this.afterId()) ?? this.photos()[0]);
  changes = computed(() => {
    const a = this.before();
    const b = this.after();
    if (!a || !b) return [];
    // The latest value recorded on or before the photo date.
    const at = (date: string, key: (typeof fields)[number][0]) =>
      this.measures()
        .filter((m) => m.date <= date && m[key] != null)
        .at(-1)?.[key];
    return fields.flatMap(([key, label]) => {
      const from = at(a.takenOn, key);
      const to = at(b.takenOn, key);
      return from == null || to == null
        ? []
        : [{ label, from, to, change: Math.round((to - from) * 10) / 10 }];
    });
  });

  constructor() {
    effect(() => {
      this.memberId();
      untracked(() => {
        this.release();
        this.photos.set([]);
        this.load();
      });
    });
    effect(() => {
      const wanted = [this.before(), this.after()];
      untracked(() => wanted.forEach((p) => p && this.fetch(p.id)));
    });
    inject(DestroyRef).onDestroy(() => this.release());
  }

  private base() {
    return `/members/${this.memberId()}/photos`;
  }
  private release() {
    Object.values(this.urls()).forEach((url) => URL.revokeObjectURL(url));
    this.urls.set({});
  }
  private async fetch(id: number) {
    if (this.urls()[id]) return;
    const member = this.memberId();
    const blob = await firstValueFrom(
      this.http.get('/api' + this.base() + '/' + id, { responseType: 'blob' }),
    );
    if (member !== this.memberId() || this.urls()[id]) return;
    this.urls.update((all) => ({ ...all, [id]: URL.createObjectURL(blob) }));
  }
  async load() {
    const member = this.memberId();
    const gallery = await this.api.get<{ shared: boolean; photos: Photo[] }>(this.base());
    if (member !== this.memberId()) return;
    this.shared.set(gallery.shared);
    this.photos.set(gallery.photos);
  }
  async share(shared: boolean) {
    await this.api.put(this.base() + '/sharing', { shared });
    this.toast.show(shared ? 'Your coach can see your photos.' : 'Photos are private again.');
    await this.load();
  }
  async upload(event: Event) {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file || this.busy()) return;
    this.busy.set(true);
    try {
      let blob: Blob;
      try {
        blob = await shrink(file);
      } catch {
        this.toast.show('That photo could not be read. Try a JPEG or PNG.');
        return;
      }
      await this.api.post(this.base() + '?pose=' + this.pose, blob);
      this.toast.show('Photo saved.');
      await this.load();
    } finally {
      input.value = '';
      this.busy.set(false);
    }
  }
  async remove(photo: Photo) {
    if (!confirm('Delete this photo permanently?')) return;
    await this.api.delete(this.base() + '/' + photo.id);
    await this.load();
  }
}
