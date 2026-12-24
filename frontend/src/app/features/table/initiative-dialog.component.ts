import { ChangeDetectionStrategy, Component, ElementRef, OnInit, afterNextRender, input, output, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Token } from '../../core/models';

/** Os dados são físicos: aqui só se informa o total de cada um. */
@Component({
  selector: 'tebm-initiative-dialog',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dialog #dialog class="panel" aria-labelledby="ini-title" (close)="closed.emit()">
      <form #f="ngForm" (ngSubmit)="submit()">
        <h2 id="ini-title">Iniciativa</h2>
        <p class="muted">Role os dados na mesa e informe o total. Quem ficar em branco não entra na ordem.</p>
        <div class="list">
          @for (t of tokens(); track t.id) {
            <label [attr.data-kind]="t.kind"><span>{{ t.name }}</span>
              <input type="number" [name]="t.id" min="-20" max="60" inputmode="numeric" [(ngModel)]="values[t.id]" /></label>
          }
        </div>
        <footer>
          <button type="button" class="btn quiet" (click)="dialog.close()">Cancelar</button>
          <button class="btn primary" [disabled]="f.invalid || !any()">Começar combate</button>
        </footer>
      </form>
    </dialog>
  `,
  styles: `
    dialog { color: inherit; width: min(26rem, 100% - 2rem); padding: 1.2rem; }
    dialog::backdrop { background: #070405c0; }
    h2 { font-size: 2rem; }
    .list { display: grid; gap: .4rem; max-height: 50vh; overflow: auto; margin: 1rem 0; padding: 3px; }
    .list label { display: grid; grid-template-columns: 1fr 6rem; align-items: center; gap: 1rem; color: var(--enemy); font-weight: 500; }
    .list label[data-kind=PLAYER] { color: var(--player); }
    .list label[data-kind=ALLY] { color: var(--ally); }
    .list input { color: var(--bone); }
    .list span { overflow-wrap: anywhere; }
    footer { display: flex; justify-content: flex-end; gap: .5rem; }
  `,
})
export class InitiativeDialogComponent implements OnInit {
  readonly tokens = input.required<Token[]>();
  readonly start = output<Record<string, number>>();
  readonly closed = output<void>();
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  values: Record<string, number | null> = {};

  constructor() {
    afterNextRender(() => this.dialog().nativeElement.showModal());
  }

  ngOnInit(): void {
    this.tokens().forEach((t) => (this.values[t.id] = t.initiative));
  }

  any(): boolean {
    return Object.values(this.values).some((v) => v !== null);
  }

  submit(): void {
    this.start.emit(Object.fromEntries(
      Object.entries(this.values).filter((e): e is [string, number] => e[1] !== null)));
  }
}
