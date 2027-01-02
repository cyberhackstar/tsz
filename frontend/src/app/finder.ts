import {
  Component,
  ElementRef,
  HostListener,
  computed,
  inject,
  input,
  signal,
  viewChild,
} from '@angular/core';
import { Router } from '@angular/router';
import {
  LucideSearch,
  LucideX,
  LucideDynamicIcon,
  LucideUserRound,
  type LucideIcon,
} from '@lucide/angular';
import { Api, User } from './core';

interface Result {
  path: string;
  title: string;
  icon: LucideIcon;
  hint: string;
}
@Component({
  selector: 'tsz-finder',
  imports: [LucideSearch, LucideX, LucideDynamicIcon],
  template: `
    <button
      class="open"
      type="button"
      aria-label="Search workspace"
      aria-haspopup="dialog"
      (click)="open()"
    >
      <svg lucideSearch size="17" /><span>Search</span><kbd>⌘ / Ctrl K</kbd>
    </button>
    <dialog #finder aria-label="Search workspace" (close)="reset()" (click)="backdrop($event)">
      <div class="search-bar">
        <svg lucideSearch size="20" />
        <input
          autofocus
          type="search"
          autocomplete="off"
          aria-label="Search in your workspace"
          [placeholder]="staff ? 'Find a page or member' : 'Find a page'"
          [value]="query()"
          #term
          (input)="search(term.value)"
          (keydown)="key($event)"
          role="combobox"
          [attr.aria-expanded]="true"
          aria-controls="finder-results"
          [attr.aria-activedescendant]="results().length ? 'result-' + index() : null"
        />
        <button class="exit" type="button" (click)="close()" aria-label="Close search">
          <svg lucideX size="18" />
        </button>
      </div>
      <div id="finder-results" role="listbox" aria-label="Results">
        @for (row of results(); track row.path; let i = $index) {
          <button
            type="button"
            role="option"
            tabindex="-1"
            [id]="'result-' + i"
            [attr.aria-selected]="index() === i"
            (click)="choose(row)"
          >
            <svg [lucideIcon]="row.icon" size="18" /><span>{{ row.title }}</span
            ><small>{{ row.hint }}</small>
          </button>
        } @empty {
          <p class="mute" role="status">
            {{
              loading()
                ? 'Looking up members…'
                : failed()
                  ? 'The member list is unavailable. Try again.'
                  : 'No matching results.'
            }}
          </p>
        }
      </div>
      <div class="keys">
        ↑ ↓ &nbsp; Navigate <span>Enter &nbsp; Open</span><span>Esc &nbsp; Close</span>
      </div>
    </dialog>
  `,
  styles: `
    :host {
      font-size: 13px;
      font-weight: 600;
    }
    .open,
    .search-bar,
    .exit,
    .keys,
    [role='option'] {
      display: flex;
      align-items: center;
      gap: 12px;
    }
    .open {
      font-weight: 600;
      padding: 8px 14px;
      background: #ffffff05;
      border: 1px solid #ffffff20;
      color: #c4c2b9;
      border-radius: 80px;
    }
    .open:hover {
      color: var(--gold);
      border-color: var(--gold);
    }
    kbd {
      font: 500 11px var(--body);
      color: #b8b4a8;
      margin-left: 58px;
    }
    dialog {
      margin: min(14svh, 130px) auto auto;
      width: min(94vw, 540px);
      border: 1px solid #ecd99a40;
      border-radius: 20px;
      background: var(--panel);
      box-shadow: 0 20px 64px #0007;
      color: var(--ink);
    }
    dialog::backdrop {
      background: #050503ac;
      backdrop-filter: blur(6px);
    }
    .search-bar {
      padding: 10px 20px;
      border-bottom: 1px solid var(--line);
    }
    .exit {
      padding: 8px;
    }
    .search-bar input {
      font-size: 16px;
      border: none;
      background: none;
      padding: 0;
    }
    [role='listbox'] {
      padding: 10px;
      max-height: min(50svh, 378px);
      overflow: auto;
    }
    [role='option'] {
      width: 100%;
      padding: 13px 15px;
      border-radius: 10px;
      font-size: 14px;
      text-align: left;
    }
    [role='option']:hover {
      background: #ffffff08;
    }
    [role='option'][aria-selected='true'] {
      background: #ecc67214;
      color: var(--gold);
    }
    [role='option'] span {
      overflow-wrap: anywhere;
    }
    small {
      color: var(--mute);
      margin-left: auto;
      flex-shrink: 0;
    }
    p,
    .keys {
      padding: 15px 20px;
    }
    .keys {
      color: var(--mute);
      font-size: 11px;
      border-top: 1px solid var(--line);
      gap: 20px;
    }
    @media (max-width: 860px) {
      .open {
        padding: 8px;
        width: 38px;
        height: 38px;
        justify-content: center;
      }
      .open span,
      kbd,
      .keys {
        display: none;
      }
    }
  `,
})
export class Finder {
  private api = inject(Api);
  private router = inject(Router);
  links = input.required<[string, string, LucideIcon][]>();
  finder = viewChild.required<ElementRef<HTMLDialogElement>>('finder');
  field = viewChild.required<ElementRef<HTMLInputElement>>('term');
  staff = this.api.user()?.role !== 'MEMBER';
  index = signal(0);
  query = signal('');
  members = signal<User[]>([]);
  loading = signal(false);
  failed = signal(false);
  private generation = 0;
  private loaded = false;
  results = computed<Result[]>(() => {
    const q = this.query().toLowerCase().trim();
    const pages = this.links()
      .filter(([path, title]) =>
        (title + ' ' + path.replaceAll('-', ' ')).toLowerCase().includes(q),
      )
      .map(([path, title, icon]) => ({ path, title, icon, hint: 'Page' }));
    if (!this.staff || q.length < 2) return pages;
    const people = this.members()
      .filter((u) =>
        (u.name + ' ' + u.phone + ' tsz-' + String(u.id).padStart(5, '0'))
          .toLowerCase()
          .includes(q),
      )
      .slice(0, 12)
      .map((u) => ({
        path: 'members/' + u.id,
        title: u.name,
        icon: LucideUserRound,
        hint: 'Member · ' + u.phone.slice(-4),
      }));
    return [...pages, ...people];
  });
  @HostListener('document:keydown', ['$event'])
  shortcut(event: KeyboardEvent) {
    if (event.key.toLowerCase() === 'k' && (event.ctrlKey || event.metaKey) && !event.altKey) {
      event.preventDefault();
      if (!this.finder().nativeElement.open) this.open();
    }
  }
  open() {
    this.reset();
    this.finder().nativeElement.showModal();
    this.field().nativeElement.focus();
    this.finder().nativeElement.querySelector('[role=listbox]')?.scrollTo(0, 0);
  }
  reset() {
    this.generation++;
    this.loaded = false;
    this.members.set([]);
    this.loading.set(false);
    this.failed.set(false);
    this.index.set(0);
    this.query.set('');
  }
  async search(q: string) {
    this.query.set(q);
    this.index.set(0);
    this.finder().nativeElement.querySelector('[role=listbox]')?.scrollTo(0, 0);
    if (!this.staff || q.trim().length < 2 || this.loaded || this.loading()) return;
    const version = this.generation;
    this.loading.set(true);
    this.failed.set(false);
    try {
      // The directory endpoint returns only the signed-in trainer's assigned members.
      const people = await this.api.get<User[]>('/members');
      if (version === this.generation) {
        this.loaded = true;
        this.members.set(people);
      }
    } catch {
      if (version === this.generation) this.failed.set(true);
    } finally {
      if (version === this.generation) this.loading.set(false);
    }
  }
  close() {
    this.finder().nativeElement.close();
  }
  backdrop(event: MouseEvent) {
    if (event.target === this.finder().nativeElement) this.close();
  }
  choose(row: Result) {
    this.close();
    void this.router.navigateByUrl('/app/' + row.path);
  }
  key(event: KeyboardEvent) {
    if (event.isComposing) return;
    // Search inputs can consume Escape to clear their text before the dialog sees it.
    if (event.key === 'Escape') {
      event.preventDefault();
      this.close();
      return;
    }
    const n = this.results().length;
    if (!n) return;
    if (event.key === 'Enter') {
      event.preventDefault();
      this.choose(this.results()[this.index()]);
      return;
    }
    if (event.key !== 'ArrowDown' && event.key !== 'ArrowUp') return;
    event.preventDefault();
    this.index.update((i) => (i + (event.key === 'ArrowDown' ? 1 : -1) + n) % n);
    this.finder()
      .nativeElement.querySelector('#result-' + this.index())
      ?.scrollIntoView({ block: 'nearest' });
  }
}
