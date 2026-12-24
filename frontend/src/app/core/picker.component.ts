import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';
import { plain } from './compendium';

export interface Option {
  id: string;
  label: string;
  hint?: string;
  /** Por que não pode ser escolhido. */
  blocked?: string;
}

/** Escolhe vários itens de uma lista longa digitando parte do nome. */
@Component({
  selector: 'tebm-picker',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <label class="field"><span>{{ label() }}</span>
      <input type="search" autocomplete="off" [placeholder]="placeholder()" [value]="query()"
             (input)="query.set($any($event.target).value)" (keydown.enter)="$event.preventDefault(); addFirst()" /></label>
    @if (matches().length) {
      <ul class="matches">
        @for (o of matches(); track o.id) {
          <li><button type="button" [disabled]="!!o.blocked" (click)="add(o.id)">{{ o.label }} <span class="muted">{{ o.blocked ?? o.hint }}</span></button></li>
        }
      </ul>
    } @else if (query()) { <p class="muted">Nada com esse nome.</p> }
    @if (chosen().length) {
      <ul class="chosen">
        @for (o of chosen(); track o.id) {
          <li><button type="button" class="btn" [class.refused]="!!o.blocked" [title]="o.blocked ?? ''" [attr.aria-label]="'Tirar ' + o.label" (click)="remove(o.id)">{{ o.label }} ✕</button></li>
        }
      </ul>
    }
  `,
  styles: `
    :host { display: grid; gap: .4rem; }
    ul { list-style: none; margin: 0; padding: 0; }
    .matches { border: 1px solid var(--line); border-radius: var(--radius); }
    .matches button { display: flex; justify-content: space-between; gap: .6rem; width: 100%; padding: .3rem .65rem; border: 0; background: none; text-align: left; cursor: pointer; }
    .matches span { text-align: right; }
    .matches button:disabled { cursor: not-allowed; color: var(--ash); }
    .refused { border-color: var(--blood-bright); color: #f0919d; }
    .matches button:hover:enabled { background: var(--raised); }
    .chosen { display: flex; flex-wrap: wrap; gap: .3rem; }
    .chosen .btn { min-height: 2rem; padding: .1rem .6rem; }
  `,
})
export class PickerComponent {
  readonly label = input.required<string>();
  readonly placeholder = input('');
  readonly options = input.required<Option[]>();
  readonly value = input.required<string[]>();
  readonly valueChange = output<string[]>();

  readonly query = signal('');
  readonly chosen = computed(() => this.value().map((id) => this.options().find((o) => o.id === id) ?? { id, label: id }));
  readonly matches = computed(() => {
    const q = plain(this.query().trim());
    return q ? this.options().filter((o) => plain(o.label).includes(q) && !this.value().includes(o.id)).slice(0, 7) : [];
  });

  add(id: string): void {
    this.query.set('');
    this.valueChange.emit([...this.value(), id]);
  }

  addFirst(): void {
    const first = this.matches().find((o) => !o.blocked);
    if (first) {
      this.add(first.id);
    }
  }

  remove(id: string): void {
    this.valueChange.emit(this.value().filter((v) => v !== id));
  }
}
