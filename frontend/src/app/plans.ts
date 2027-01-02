import {
  Component,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
  OnDestroy,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, Plan, PlanItem, PlanType, Toast } from './core';

const DAYS = [
  'Daily',
  'Monday',
  'Tuesday',
  'Wednesday',
  'Thursday',
  'Friday',
  'Saturday',
  'Sunday',
];

/** Workout or diet plans for one member, or the template library when memberId is null. */
@Component({
  selector: 'tsz-plans',
  imports: [FormsModule],
  template: ` @if (remaining() > 0) {
      <div class="panel between timer">
        <b>Rest · {{ remaining() }} s</b
        ><button class="btn ghost small" (click)="stop()">End rest</button>
      </div>
    }
    @if (draft() && match()) {
      <p class="panel">
        <b class="gold">{{ match() }}</b><br />Review the selected template with the member before
        saving. Nothing has been published.
      </p>
    }
    @if (draft(); as p) {
      <form class="panel" #f="ngForm" (ngSubmit)="save()">
        <div class="fields">
          <label>Plan name<input name="title" [(ngModel)]="p.title" required /></label>
          <label
            >Notes for the member<input name="notes" [(ngModel)]="p.notes" maxlength="1000"
          /></label>
          @if (templates().length && !p.id) {
            <label
              >Start from a template<select name="tpl" (change)="copy($any($event.target).value)">
                <option value="">Blank</option>
                @for (t of templates(); track t.id) {
                  <option [value]="t.id">{{ t.title }}</option>
                }
              </select></label
            >
          }
        </div>
        <div class="scroll">
          <table>
            <thead>
              <tr>
                <th>Day</th>
                @for (c of cols(); track c[0]) {
                  <th>{{ c[1] }}</th>
                }
                <th></th>
              </tr>
            </thead>
            <tbody>
              @for (item of p.items; track item; let i = $index) {
                <tr>
                  <td>
                    <select
                      [(ngModel)]="item.day"
                      [ngModelOptions]="{ standalone: true }"
                      aria-label="Day"
                    >
                      @for (d of days; track d) {
                        <option>{{ d }}</option>
                      }
                    </select>
                  </td>
                  @for (c of cols(); track c[0]) {
                    <td>
                      <input
                        [ngModelOptions]="{ standalone: true }"
                        [attr.aria-label]="c[1]"
                        [type]="c[2]"
                        [attr.min]="c[2] === 'number' ? 0 : null"
                        [style.min-width.px]="c[0] === 'name' ? 180 : 80"
                        [ngModel]="$any(item)[c[0]]"
                        (ngModelChange)="$any(item)[c[0]] = $event"
                      />
                    </td>
                  }
                  <td>
                    <button type="button" class="btn ghost small" (click)="p.items.splice(i, 1)">
                      Remove
                    </button>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <div class="row" style="margin-top:16px">
          <button type="button" class="btn ghost" (click)="add()">
            Add {{ type() === 'DIET' ? 'food' : 'exercise' }}
          </button>
          <button class="btn" [disabled]="f.invalid || !complete(p) || busy()">Save plan</button>
          <button type="button" class="btn ghost" (click)="draft.set(null)">Discard changes</button>
        </div>
      </form>
    } @else {
      @if (editable()) {
        <p class="row" style="margin-bottom:16px">
          <button class="btn" (click)="create()">
            New {{ type() === 'DIET' ? 'diet' : 'workout' }} plan
          </button>
          @if (memberId() && templates().length) {
            <button class="btn ghost" [disabled]="busy()" (click)="suggest(false)">
              Match template
            </button>
            <button class="btn ghost" [disabled]="busy()" (click)="suggest(true)">
              Try AI match
            </button>
          }
        </p>
        @if (memberId() && templates().length) {
          <p class="mute">
            AI matching requires member consent and an enabled provider. Otherwise, the club uses
            local matching.
          </p>
        }
      }
      @for (p of plans(); track p.id) {
        <article class="panel">
          <div class="between">
            <div>
              <h2 style="margin:0">{{ p.title }}</h2>
              <span class="mute">Updated {{ p.updatedOn }}</span>
            </div>
            @if (editable()) {
              <div class="row">
                <button class="btn ghost small" (click)="edit(p)">Edit</button
                ><button class="btn ghost small" (click)="remove(p)">Delete</button>
              </div>
            }
          </div>
          @if (p.notes) {
            <p>{{ p.notes }}</p>
          }
          <div class="cols" style="margin-top:16px">
            @for (g of group(p); track g.day) {
              <div>
                <h3 class="gold">{{ g.day }}</h3>
                @if (type() === 'DIET') {
                  @if (g.hasEnergy || g.hasProtein) {
                    <p class="mute">
                      Entered values ·
                      @if (g.hasEnergy) {
                        {{ g.kcal }} kcal
                      }
                      @if (g.hasProtein) {
                        · {{ g.protein }} g protein
                      }
                    </p>
                  } @else {
                    <p class="mute">{{ g.items.length }} meal ideas · Portions to review</p>
                  }
                }
                <ul class="list">
                  @for (i of g.items; track $index) {
                    <li class="between">
                      <span
                        ><b>{{ i.name }}</b
                        ><br /><span class="mute">{{ i.slot }}</span>
                        @if (type() === 'DIET') {
                          @if (i.kcal != null) {
                            <small> · {{ i.kcal }} kcal</small>
                          }
                          @if (i.protein != null) {
                            <small> · {{ i.protein }} g protein</small>
                          }
                          @if (i.kcal != null && g.kcal > 0) {
                            <progress
                              [attr.aria-label]="i.name + ' share of entered calories'"
                              style="margin:8px 0 3px"
                              [value]="i.kcal"
                              [max]="g.kcal"
                            ></progress>
                          }
                        }
                        @if (i.note) {
                          <br /><small>{{ i.note }}</small>
                        }
                        @if (i.restSec && type() === 'WORKOUT') {
                          <br /><button class="link" (click)="rest(i.restSec)">
                            Rest {{ i.restSec }}s
                          </button>
                        }
                      </span>
                      <span>{{
                        type() === 'DIET' ? i.quantity : (i.sets ?? '') + ' × ' + (i.reps ?? '')
                      }}</span>
                    </li>
                  }
                </ul>
              </div>
            }
          </div>
        </article>
      } @empty {
        <p class="panel mute">
          {{
            editable()
              ? 'No plan yet. Create the first one.'
              : 'Your trainer has not added this plan yet.'
          }}
        </p>
      }
    }`,
})
export class Plans implements OnDestroy {
  remaining = signal(0);
  private timer?: ReturnType<typeof setInterval>;
  stop() {
    clearInterval(this.timer);
    this.remaining.set(0);
  }
  rest(seconds: number) {
    this.stop();
    const end = Date.now() + seconds * 1000;
    this.remaining.set(seconds);
    this.timer = setInterval(() => {
      const left = Math.ceil((end - Date.now()) / 1000);
      if (left <= 0) {
        this.stop();
        this.toast.show('Rest complete.');
      } else this.remaining.set(left);
    }, 250);
  }
  ngOnDestroy() {
    this.stop();
  }
  type = input.required<PlanType>();
  memberId = input<number | null>(null);
  editable = input(false);
  private api = inject(Api);
  private toast = inject(Toast);
  days = DAYS;
  all = signal<Plan[]>([]);
  library = signal<Plan[]>([]);
  draft = signal<Plan | null>(null);
  busy = signal(false);
  plans = computed(() => this.all().filter((p) => p.type === this.type()));
  templates = computed(() =>
    this.memberId() ? this.library().filter((p) => p.type === this.type()) : [],
  );
  cols = computed<[string, string, string][]>(() =>
    this.type() === 'DIET'
      ? [
          ['slot', 'Meal', 'text'],
          ['name', 'Food', 'text'],
          ['quantity', 'Quantity', 'text'],
          ['kcal', 'Calories', 'number'],
          ['protein', 'Protein (g)', 'number'],
          ['note', 'Serving notes', 'text'],
        ]
      : [
          ['slot', 'Muscle group', 'text'],
          ['name', 'Exercise', 'text'],
          ['sets', 'Sets', 'number'],
          ['reps', 'Reps', 'text'],
          ['restSec', 'Rest (s)', 'number'],
          ['note', 'Coaching cue', 'text'],
        ],
  );

  constructor() {
    effect(() => {
      this.memberId();
      this.type();
      untracked(() => {
        this.stop();
        this.all.set([]);
        this.draft.set(null);
        this.load();
      });
    });
  }

  async load() {
    const id = this.memberId();
    const data = await this.api.get<Plan[]>(id ? `/members/${id}/plans` : '/templates');
    if (id !== this.memberId()) return;
    this.all.set(data);
    if (id && this.editable()) this.library.set(await this.api.get<Plan[]>('/templates'));
  }

  complete(p: Plan) {
    return (
      p.items.length > 0 &&
      p.items.every(
        (i) =>
          i.name?.trim() &&
          [i.sets, i.restSec, i.kcal, i.protein].every(
            (n) => n == null || (Number.isInteger(+n) && +n >= 0),
          ),
      )
    );
  }
  match = signal('');
  async suggest(ai: boolean) {
    const id = this.memberId(),
      type = this.type();
    this.busy.set(true);
    try {
      const result = await this.api.post<{
        template: Plan;
        method: string;
        goal: number;
        visits: number;
        days: number;
      }>('/members/' + id + '/suggest?type=' + type + '&ai=' + ai);
      if (id !== this.memberId() || type !== this.type()) return;
      this.match.set(
        result.method +
          ' · ' +
          result.goal +
          ' visits per week targeted · ' +
          result.visits +
          ' recorded in 28 days',
      );
      this.draft.set({
        title: result.template.title,
        notes: result.template.notes,
        items: result.template.items,
        memberId: id,
        type,
      });
    } finally {
      this.busy.set(false);
    }
  }
  create() {
    this.match.set('');
    this.draft.set({
      type: this.type(),
      memberId: this.memberId(),
      title: '',
      items: [{ day: DAYS[0], name: '' }],
    });
  }
  edit(p: Plan) {
    this.match.set('');
    this.draft.set(structuredClone(p));
  }
  add() {
    const p = this.draft()!;
    p.items.push({ day: p.items.at(-1)?.day ?? DAYS[0], name: '' });
    this.draft.set({ ...p });
  }
  copy(id: string) {
    const t = this.library().find((x) => x.id === +id);
    const p = this.draft()!;
    if (t)
      this.draft.set({
        ...p,
        title: p.title || t.title,
        notes: t.notes,
        items: structuredClone(t.items),
      });
  }
  group(p: Plan) {
    return DAYS.map((day) => {
      const items: PlanItem[] = p.items.filter((i) => i.day === day);
      return {
        day,
        items,
        hasEnergy: items.some((i) => i.kcal != null),
        hasProtein: items.some((i) => i.protein != null),
        kcal: items.reduce((a, i) => a + (i.kcal ?? 0), 0),
        protein: items.reduce((a, i) => a + (i.protein ?? 0), 0),
      };
    }).filter((g) => g.items.length);
  }

  async save() {
    const p = this.draft()!;
    this.busy.set(true);
    try {
      await (p.id ? this.api.put(`/plans/${p.id}`, p) : this.api.post('/plans', p));
      this.draft.set(null);
      this.toast.show('Plan saved.');
      await this.load();
    } finally {
      this.busy.set(false);
    }
  }

  async remove(p: Plan) {
    if (!confirm(`Delete "${p.title}"?`)) return;
    await this.api.delete(`/plans/${p.id}`);
    await this.load();
  }
}
