import {
  ChangeDetectionStrategy, Component, ElementRef, OnInit, afterNextRender, computed, inject, input, output, signal, viewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, errorMessage } from '../../core/api';
import { Character, Spoils } from '../../core/character.models';
import { Board } from '../../core/models';

/** Fim da batalha: o XP dos derrotados vai para as fichas de quem lutou. */
@Component({
  selector: 'tebm-experience-dialog',
  imports: [FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dialog #dialog class="panel" aria-labelledby="xp-title" (close)="closed.emit()">
      <h2 id="xp-title">Experiência</h2>
      @if (result(); as party) {
        <ul>
          @for (c of party; track c.id) {
            <li><strong>{{ c.sheet.name }}</strong><span class="muted">{{ num(c.experience) }} XP</span>
              @if (c.canLevelUp) { <a class="btn" [routerLink]="['/campanhas', c.campaignId, 'personagens', c.id]">Subir de nível</a> }</li>
          }
        </ul>
        <footer><button type="button" class="btn primary" (click)="dialog.close()">Voltar à mesa</button></footer>
      } @else if (spoils()) {
        @let s = spoils()!;
        <form (ngSubmit)="give()">
          @if (!s.foes.length) { <p class="muted">Nenhum derrotado novo. Você ainda pode dar XP por outros feitos.</p> } @else { <p class="muted">@for (f of s.foes; track f.tokenId) {{{ f.name }} ({{ num(f.experience) }}){{ $last ? '' : ', ' }}}</p> }
          @if (s.lastAward) {
            <p class="last"><span class="muted">Última entrega: {{ s.lastAward }}</span>
              <button type="button" class="btn quiet" [disabled]="busy()" (click)="undo()">Desfazer entrega</button></p>
          }
          <label class="field"><span>XP total</span>
            <input type="number" name="total" min="1" max="9999999" [ngModel]="total()" (ngModelChange)="total.set($event)" /></label>
          @if (s.characters.length) {
            <fieldset>
              <legend class="muted">Dividir entre</legend>
              @for (c of s.characters; track c.id) {
                <label class="check"><input type="checkbox" [checked]="!out().includes(c.id)" (change)="toggle(c.id)" /> {{ c.name }}</label>
              }
            </fieldset>
          } @else { <p class="error">Nenhum personagem com ficha nesta cena.</p> }
          @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
          <footer>
            <button type="button" class="btn quiet" (click)="dialog.close()">Depois</button>
            <button class="btn primary" [disabled]="busy() || !total() || !party().length">Entregar XP</button>
          </footer>
        </form>
      } @else { <p class="muted">{{ error() || 'Contando os derrotados…' }}</p> }
    </dialog>
  `,
  styles: `
    dialog { color: inherit; width: min(27rem, 100% - 2rem); padding: 1.2rem; }
    dialog::backdrop { background: #070405c0; }
    h2 { font-size: 2rem; margin-bottom: .6rem; }
    form { display: grid; gap: .9rem; }
    input[type=number] { font-size: 1.3rem; font-weight: 700; }
    .last { display: flex; align-items: center; justify-content: space-between; gap: .6rem; }
    fieldset { display: grid; gap: .3rem; border: 0; margin: 0; padding: 0; }
    legend { padding: 0 0 .3rem; }
    .check { min-height: 2rem; }
    ul { list-style: none; margin: 0 0 1rem; padding: 0; }
    li { display: flex; align-items: center; gap: .8rem; min-height: 3rem; border-bottom: 1px solid var(--line); }
    li strong { flex: 1; color: var(--player); }
    footer { display: flex; justify-content: flex-end; gap: .5rem; }
  `,
})
export class ExperienceDialogComponent implements OnInit {
  private readonly api = inject(Api);
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  readonly sceneId = input.required<string>();
  readonly campaignId = input.required<string>();
  readonly awarded = output<Board>();
  readonly closed = output<void>();

  readonly spoils = signal<Spoils | null>(null);
  readonly total = signal<number | null>(null);
  readonly out = signal<string[]>([]);
  readonly party = computed(() => (this.spoils()?.characters ?? []).filter((c) => !this.out().includes(c.id)).map((c) => c.id));
  readonly result = signal<Character[] | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');

  constructor() {
    afterNextRender(() => this.dialog().nativeElement.showModal());
  }

  ngOnInit(): void {
    this.api.spoils(this.sceneId()).subscribe({
      next: (s) => {
        this.spoils.set(s);
        this.total.set(s.total);
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  /** Tira das fichas o XP da última entrega; os derrotados voltam a valer. */
  undo(): void {
    this.busy.set(true);
    this.api.undoAward(this.sceneId()).subscribe({
      next: (board) => {
        this.busy.set(false);
        this.awarded.emit(board);
        this.ngOnInit();
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }

  toggle(id: string): void {
    this.out.update((ids) => (ids.includes(id) ? ids.filter((i) => i !== id) : [...ids, id]));
  }

  give(): void {
    const party = this.party();
    this.busy.set(true);
    this.api.award(this.sceneId(), this.total()!, party, this.spoils()!.foes.map((f) => f.tokenId)).subscribe({
      next: (board) => {
        this.awarded.emit(board);
        this.api.characters(this.campaignId()).subscribe({
          next: (all) => this.result.set(all.filter((c) => party.includes(c.id))),
          error: () => this.dialog().nativeElement.close(),
        });
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }

  num(n: number): string {
    return n.toLocaleString('pt-BR');
  }
}
