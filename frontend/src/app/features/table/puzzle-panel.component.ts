import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { assetUrl } from '../../core/api';
import { Puzzle, PuzzleSetup } from '../../core/models';
import { PuzzleFaceComponent, faceOf } from '../../core/puzzle-face.component';
import { PUZZLE_KINDS, PuzzleFormComponent } from './puzzle-form.component';
import { TableStore } from './table.store';

const STATUS = { OPEN: '', SOLVED: 'Resolvido', FAILED: 'Falharam' };

/** Puzzles da cena para o Mestre: preparar, conduzir e mostrar aos jogadores. */
@Component({
  selector: 'tebm-puzzle-panel',
  imports: [FormsModule, PuzzleFaceComponent, PuzzleFormComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (editing(); as e) {
      <h3>{{ e.id ? 'Editar puzzle' : 'Novo puzzle' }}</h3>
      <tebm-puzzle-form [puzzle]="e.setup" [doors]="doors()" [busy]="store.busy()" (save)="save(e.id, $event)" (cancelled)="editing.set(null)" />
    } @else if (open()) {
      @let p = open()!;
      <button type="button" class="btn quiet back" (click)="openId.set(null)">← Todos os puzzles</button>
      <h3>{{ p.setup.title }}</h3>
      <p class="muted">{{ label(p) }}@if (p.attempts) {, {{ p.attempts }} {{ p.attempts > 1 ? 'erros' : 'erro' }}}@if (p.setup.maxAttempts) { de {{ p.setup.maxAttempts }}}</p>
      @if (p.setup.text) { <p class="text">{{ p.setup.text }}</p> }
      @if (p.setup.imageAssetId; as image) { <img [src]="assetUrl(image)" alt="Imagem do puzzle" /> }
      <tebm-puzzle-face [face]="face()!" [interactive]="!store.busy()" (pressed)="press(p, $event)" />

      @if (p.status === 'OPEN') {
        @if (p.setup.kind === 'ENIGMA' || p.setup.kind === 'COMBINACAO') {
          <form class="row" (ngSubmit)="answer(p)">
            <input name="answer" maxlength="200" autocomplete="off" [attr.aria-label]="p.setup.kind === 'ENIGMA' ? 'Resposta dos jogadores' : 'Combinação tentada'"
                   [placeholder]="p.setup.kind === 'ENIGMA' ? 'Resposta dos jogadores' : 'Combinação tentada'" [ngModel]="text()" (ngModelChange)="text.set($event)" />
            <button class="btn primary" [disabled]="!text().trim() || store.busy()">Conferir</button>
          </form>
        }
        @if (nextHint(); as h) {
          <button type="button" class="btn" [disabled]="store.busy()" (click)="step(p, 'hint')">Dar dica {{ p.hintsRevealed + 1 }}{{ h.dc ? ' (CD ' + h.dc + ')' : '' }}</button>
          <p class="muted">{{ h.text }}</p>
        }
      } @else {
        <p class="end" [class.lost]="p.status === 'FAILED'" role="status"><strong>{{ status[p.status] }}.</strong> {{ p.status === 'SOLVED' ? p.setup.reward : p.setup.failure }}</p>
      }
      @if (p.hintsRevealed) {
        <ul class="hints" aria-label="Dicas dadas">@for (h of p.setup.hints.slice(0, p.hintsRevealed); track $index) { <li>{{ h.text }}</li> }</ul>
      }
      <details><summary>Solução</summary><p class="text">{{ solution(p.setup) }}</p></details>
      <div class="actions">
        <button type="button" class="btn" [class.on]="p.shown" [attr.aria-pressed]="p.shown" [disabled]="store.busy()" (click)="show(p)">{{ p.shown ? 'Tirar da tela dos jogadores' : 'Mostrar aos jogadores' }}</button>
        @if (p.status === 'OPEN') { <button type="button" class="btn" title="Os jogadores acharam outro jeito" [disabled]="store.busy()" (click)="step(p, 'solve')">Dar como resolvido</button> }
        @if (p.status !== 'OPEN' || p.attempts || p.entered.length || p.hintsRevealed) {
          <button type="button" class="btn" [disabled]="store.busy()" (click)="step(p, 'reset')">Recomeçar</button>
        }
        <button type="button" class="btn quiet" (click)="editing.set({ id: p.id, setup: p.setup })">Editar</button>
        <button type="button" class="btn quiet" [disabled]="store.busy()" (click)="remove(p)">Excluir</button>
      </div>
    } @else {
      <ul class="entries">
        @for (p of puzzles(); track p.id) {
          <li><button type="button" (click)="select(p)"><strong>{{ p.setup.title }}</strong>
            <span class="muted">{{ p.shown ? 'Na tela dos jogadores' : status[p.status] || label(p) }}</span></button></li>
        } @empty { <li class="muted">Nenhum puzzle nesta cena. Crie um enigma, uma fechadura, uma sequência ou um painel de luzes.</li> }
      </ul>
      <button type="button" class="btn" (click)="editing.set({ id: null, setup: null })">Criar puzzle</button>
    }
  `,
  styles: `
    :host { display: grid; gap: .7rem; }
    h3 { font: 500 1.5rem/1.1 var(--display); }
    .back { justify-self: start; padding-left: 0; }
    .text { white-space: pre-line; overflow-wrap: anywhere; }
    img { max-width: 100%; border-radius: var(--radius); }
    .row { display: grid; grid-template-columns: 1fr auto; gap: .4rem; }
    .end { color: var(--moon); }
    .end.lost { color: #f0919d; }
    ul { list-style: none; margin: 0; padding: 0; }
    .hints li { padding: .3rem 0; border-top: 1px solid var(--line); }
    summary { cursor: pointer; }
    .actions { display: flex; flex-wrap: wrap; gap: .4rem; }
    .entries button { display: flex; justify-content: space-between; align-items: baseline; gap: .8rem; width: 100%; padding: .45rem 0; border: 0; border-bottom: 1px solid var(--line); background: none; text-align: left; cursor: pointer; }
    .entries button:hover strong { color: var(--moon); }
    .entries span { text-align: right; }
  `,
})
export class PuzzlePanelComponent {
  readonly store = inject(TableStore);
  readonly assetUrl = assetUrl;
  readonly status = STATUS;

  readonly puzzles = computed(() => this.store.scene()?.puzzles ?? []);
  readonly doors = computed(() => (this.store.scene()?.props ?? []).filter((p) => p.type === 'PORTA'));
  readonly editing = signal<{ id: string | null; setup: PuzzleSetup | null } | null>(null);
  readonly openId = signal<string | null>(null);
  readonly open = computed(() => this.puzzles().find((p) => p.id === this.openId()) ?? null);
  readonly face = computed(() => this.open() && faceOf(this.open()!));
  readonly nextHint = computed(() => this.open()?.setup.hints[this.open()!.hintsRevealed] ?? null);
  readonly text = signal('');

  select(p: Puzzle): void {
    this.text.set('');
    this.openId.set(p.id);
  }

  save(id: string | null, setup: PuzzleSetup): void {
    this.store.run((api, scene) => api.savePuzzle(scene, id, setup), (b) => {
      this.editing.set(null);
      this.openId.set(id ?? b.scene.puzzles.at(-1)?.id ?? null);
    });
  }

  press(p: Puzzle, index: number): void {
    this.store.run((api, scene) => api.attemptPuzzle(scene, p.id, { press: index }));
  }

  answer(p: Puzzle): void {
    const text = this.text().trim();
    if (text) {
      this.store.run((api, scene) => api.attemptPuzzle(scene, p.id, { text }), () => {
        this.text.update((now) => (now.trim() === text ? '' : now)); // não apaga a próxima, digitada durante a espera
        if (this.open()?.status === 'OPEN') {
          this.store.notify('Resposta errada.');
        }
      });
    }
  }

  step(p: Puzzle, step: 'solve' | 'hint' | 'reset'): void {
    this.store.run((api, scene) => api.advancePuzzle(scene, p.id, step));
  }

  show(p: Puzzle): void {
    this.store.run((api, scene) => api.showPuzzle(scene, p.id, !p.shown));
  }

  remove(p: Puzzle): void {
    if (confirm(`Excluir o puzzle ${p.setup.title}?`)) {
      this.store.run((api, scene) => api.deletePuzzle(scene, p.id), () => this.openId.set(null));
    }
  }

  label(p: Puzzle): string {
    return PUZZLE_KINDS.find((k) => k.id === p.setup.kind)!.label;
  }

  solution(s: PuzzleSetup): string {
    return s.kind === 'SEQUENCIA' ? s.order.map((i) => s.options[i]).join(' → ')
      : s.kind === 'LUZES' ? 'Acender todas as luzes. Cada uma inverte ela mesma e as vizinhas de cima, de baixo e dos lados.' : s.answers.join('\n');
  }
}
