import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { DisplayPuzzle, Puzzle } from './models';

type Face = Pick<DisplayPuzzle, 'kind' | 'options' | 'size' | 'length' | 'entered' | 'status'>;

export const faceOf = ({ setup, entered, status }: Puzzle): Face => ({
  kind: setup.kind, options: setup.options, size: setup.size, entered, status,
  length: setup.kind === 'COMBINACAO' ? (setup.answers[0] ?? '').trim().length : setup.order.length,
});

/** A parte do puzzle que se mexe: luzes, peças da sequência ou casas da fechadura. Tamanhos em em, para a tela grande. */
@Component({
  selector: 'tebm-puzzle-face',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let f = face();
    @switch (f.kind) {
      @case ('LUZES') {
        <div class="lights" role="group" aria-label="Painel de luzes" [style.grid-template-columns]="'repeat(' + f.size + ', 1fr)'">
          @for (lit of lights(); track $index) {
            <button type="button" [class.lit]="lit" [disabled]="!playable()" [attr.aria-pressed]="lit"
                    [attr.aria-label]="'Luz ' + ($index + 1) + (lit ? ', acesa' : ', apagada')" (click)="pressed.emit($index)"></button>
          }
        </div>
      }
      @case ('SEQUENCIA') {
        <div class="stones" role="group" aria-label="Peças">
          @for (o of f.options; track $index) {
            <button type="button" [class.last]="f.entered.length && f.entered[f.entered.length - 1] === $index" [disabled]="!playable()" (click)="pressed.emit($index)">{{ o }}</button>
          }
        </div>
        <p class="steps" [attr.aria-label]="f.entered.length + ' de ' + f.length + ' passos certos'">
          @for (n of steps(); track $index) { <i [class.lit]="n"></i> }
        </p>
      }
      @case ('COMBINACAO') {
        <p class="lock" aria-hidden="true">@for (n of steps(); track $index) { <i [class.lit]="f.status === 'SOLVED'"></i> }</p>
      }
    }
  `,
  styles: `
    :host { display: grid; justify-items: center; gap: .8em; }
    :host:empty { display: none; }
    button { font: inherit; cursor: pointer; }
    button:disabled { cursor: default; }
    .lights { display: grid; gap: .5em; }
    .lights button { width: 2.6em; height: 2.6em; padding: 0; border: .12em solid #5a444c; border-radius: 50%; background: #100c0e; transition: background .25s, box-shadow .25s; }
    .lights .lit { background: radial-gradient(circle at 40% 35%, #fff3dc, var(--moon) 55%, #b98046); border-color: var(--moon); box-shadow: 0 0 1em #ecc9a280; }
    .stones { display: flex; flex-wrap: wrap; justify-content: center; gap: .5em; }
    .stones button { min-width: 4em; padding: .55em .9em; border: .1em solid #5a444c; border-radius: .4em; background: var(--raised); color: var(--bone); font-weight: 700; }
    .stones button:hover:enabled { border-color: var(--moon); }
    .stones .last { border-color: var(--moon); color: var(--moon); }
    .steps, .lock { display: flex; gap: .4em; }
    .steps i { width: .8em; height: .8em; border-radius: 50%; border: .12em solid #5a444c; }
    .steps .lit { background: var(--moon); border-color: var(--moon); }
    .lock i { width: 1.7em; height: 2.3em; border: .12em solid #5a444c; border-radius: .3em; background: #100c0e; }
    .lock .lit { border-color: var(--moon); background: var(--moon); }
    @media (prefers-reduced-motion: reduce) { .lights button { transition: none; } }
  `,
})
export class PuzzleFaceComponent {
  readonly face = input.required<Face>();
  readonly interactive = input(true);
  readonly pressed = output<number>();
  readonly playable = computed(() => this.interactive() && this.face().status === 'OPEN');
  readonly lights = computed(() => Array.from({ length: this.face().size ** 2 }, (_, i) => this.face().entered.includes(i)));
  readonly steps = computed(() => Array.from({ length: this.face().length }, (_, i) => i < this.face().entered.length));
}
