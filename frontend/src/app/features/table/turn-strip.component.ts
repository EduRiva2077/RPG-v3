import { ChangeDetectionStrategy, Component, ElementRef, afterRenderEffect, computed, inject, input, output } from '@angular/core';
import { BoardToken } from '../../core/models';

/** Rodada e ordem de iniciativa; usada na mesa e na tela dos jogadores. */
@Component({
  selector: 'tebm-turn-strip',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <strong class="round">Rodada {{ round() }}</strong>
    <ol aria-label="Ordem de iniciativa">
      @for (t of queue(); track t.id) {
        <li [attr.data-kind]="t.kind" [class.active]="t.id === activeId()" [class.defeated]="t.defeated"
            [attr.aria-current]="t.id === activeId() ? 'true' : null">
          @if (interactive()) {
            <button type="button" (click)="pick.emit(t.id)">{{ t.name }}</button>
          } @else { <span>{{ t.name }}</span> }
        </li>
      }
    </ol>
  `,
  styles: `
    :host { display: flex; align-items: center; gap: .9rem; min-width: 0; }
    .round { font: 500 1.45rem/1 var(--display); white-space: nowrap; color: var(--moon); }
    ol { display: flex; gap: .3rem; list-style: none; margin: 0; padding: 3px; overflow-x: auto; scrollbar-width: none; }
    li { --kind: var(--enemy); flex: none; }
    li[data-kind=PLAYER] { --kind: var(--player); }
    li[data-kind=ALLY] { --kind: var(--ally); }
    li > * { display: block; padding: .3rem .7rem; border: 1px solid transparent; border-radius: var(--radius); background: none; color: var(--kind); font-weight: 500; white-space: nowrap; }
    button { cursor: pointer; }
    button:hover { background: var(--raised); }
    .active > * { background: var(--moon); color: #1c1013; font-weight: 700; }
    .defeated > * { text-decoration: line-through; opacity: .55; }
  `,
})
export class TurnStripComponent {
  readonly round = input.required<number>();
  readonly order = input.required<string[]>();
  readonly tokens = input.required<BoardToken[]>();
  readonly activeId = input<string | null>(null);
  readonly interactive = input(true);
  readonly pick = output<string>();

  constructor() {
    const host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
    // Com muita gente na ordem, a fila rola até quem está jogando.
    afterRenderEffect(() => {
      this.activeId();
      this.queue();
      const list = host.querySelector('ol')!;
      const active = host.querySelector<HTMLElement>('.active');
      if (active) {
        list.scrollLeft += active.getBoundingClientRect().left - list.getBoundingClientRect().left - 40;
      }
    });
  }

  readonly queue = computed(() =>
    this.order().map((id) => this.tokens().find((t) => t.id === id)).filter((t): t is BoardToken => !!t));
}
