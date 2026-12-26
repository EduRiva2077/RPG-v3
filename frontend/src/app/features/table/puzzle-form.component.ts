import { ChangeDetectionStrategy, Component, OnInit, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, assetUrl, errorMessage } from '../../core/api';
import { Prop, PuzzleKind, PuzzleSetup } from '../../core/models';

export const PUZZLE_KINDS: { id: PuzzleKind; label: string; hint: string }[] = [
  { id: 'ENIGMA', label: 'Enigma', hint: 'Os jogadores respondem em voz alta e você digita. Acentos, maiúsculas e artigos não importam.' },
  { id: 'COMBINACAO', label: 'Fechadura com combinação', hint: 'Os jogadores veem quantas casas ela tem, nunca a combinação.' },
  { id: 'SEQUENCIA', label: 'Sequência', hint: 'Alavancas, runas ou sinos na ordem certa. Um passo errado volta ao começo.' },
  { id: 'LUZES', label: 'Painel de luzes', hint: 'Cada luz inverte as vizinhas. Resolve quando todas acendem. O sistema sorteia um começo que tem solução.' },
];

const empty = (): PuzzleSetup => ({
  title: '', kind: 'ENIGMA', text: null, imageAssetId: null, answers: [], options: [], order: [], size: 3, hints: [],
  maxAttempts: null, failure: null, reward: null, propId: null,
});

/** Criar ou editar um puzzle. As regras de cada tipo são conferidas no backend. */
@Component({
  selector: 'tebm-puzzle-form',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form #f="ngForm" (ngSubmit)="submit()">
      <label class="field"><span>Nome</span><input name="title" required maxlength="120" autocomplete="off" [(ngModel)]="d.title" /></label>
      <label class="field"><span>Tipo</span>
        <select name="kind" [(ngModel)]="d.kind">@for (k of kinds; track k.id) { <option [value]="k.id">{{ k.label }}</option> }</select></label>
      <p class="muted">{{ hint() }}</p>
      <label class="field"><span>O que os jogadores leem</span><textarea name="text" rows="3" maxlength="3000" [(ngModel)]="d.text"></textarea></label>

      @switch (d.kind) {
        @case ('ENIGMA') {
          <label class="field"><span>Respostas aceitas, uma por linha</span><textarea name="answers" required rows="2" placeholder="sombra" [(ngModel)]="answers"></textarea></label>
        }
        @case ('COMBINACAO') {
          <label class="field"><span>Combinação certa</span><input name="code" required minlength="2" maxlength="10" autocomplete="off" placeholder="3719" [(ngModel)]="code" /></label>
        }
        @case ('SEQUENCIA') {
          <label class="field"><span>Peças, uma por linha</span><textarea name="options" required rows="3" placeholder="Lua&#10;Sol&#10;Estrela" [ngModel]="options" (ngModelChange)="setOptions($event)"></textarea></label>
          @if (pieces().length > 1) {
            <div>
              <p class="label">Ordem certa: clique nas peças</p>
              <div class="row">@for (p of pieces(); track $index) { <button type="button" class="btn" [disabled]="d.order.length > 11" (click)="d.order = d.order.concat($index)">{{ p }}</button> }</div>
              <p class="order">{{ orderText() || 'Nenhum passo ainda.' }}
                @if (d.order.length) { <button type="button" class="btn quiet" (click)="d.order = d.order.slice(0, -1)">Tirar o último</button> }</p>
            </div>
          }
        }
        @case ('LUZES') {
          <label class="field"><span>Tamanho</span>
            <select name="size" [(ngModel)]="d.size">@for (n of [2, 3, 4, 5]; track n) { <option [ngValue]="n">{{ n }} × {{ n }}</option> }</select></label>
        }
      }

      <fieldset>
        <legend>Dicas</legend>
        @for (h of d.hints; track h) {
          <div class="hint">
            <input [name]="'h' + $index" required maxlength="500" [attr.aria-label]="'Dica ' + ($index + 1)" [(ngModel)]="h.text" />
            <input type="number" [name]="'dc' + $index" min="1" max="30" placeholder="CD" [attr.aria-label]="'CD da dica ' + ($index + 1)" [(ngModel)]="h.dc" />
            <button type="button" class="btn quiet" [attr.aria-label]="'Tirar dica ' + ($index + 1)" (click)="d.hints.splice($index, 1)">✕</button>
          </div>
        }
        @if (d.hints.length < 6) { <button type="button" class="btn" (click)="d.hints.push({ text: '', dc: 12 })">Adicionar dica</button> }
      </fieldset>

      <details [open]="!!(d.maxAttempts || d.failure || d.reward || d.propId || d.imageAssetId)">
        <summary>Consequências e imagem</summary>
        <div class="stack">
          <label class="field"><span>Limite de erros</span><input type="number" name="max" min="1" max="20" placeholder="Sem limite" [(ngModel)]="d.maxAttempts" /></label>
          <label class="field"><span>Quando os erros acabam</span><textarea name="failure" rows="2" maxlength="1000" placeholder="Dardos: 2d10 perfurante, DES CD 13" [(ngModel)]="d.failure"></textarea></label>
          <label class="field"><span>Quando resolvem</span><textarea name="reward" rows="2" maxlength="1000" [(ngModel)]="d.reward"></textarea></label>
          @if (doors().length) {
            <label class="field"><span>Porta que se abre</span>
              <select name="door" [(ngModel)]="d.propId"><option [ngValue]="null">Nenhuma</option>
                @for (p of doors(); track p.id) { <option [ngValue]="p.id">Porta em {{ at(p) }}</option> }</select></label>
          } @else { <p class="muted">Coloque uma porta em Cenário para o puzzle abrir quando for resolvido.</p> }
          @if (d.imageAssetId) { <img [src]="assetUrl(d.imageAssetId)" alt="Imagem do puzzle" /> }
          <label class="field"><span>{{ uploading() ? 'Enviando…' : 'Imagem para os jogadores' }}</span>
            <input type="file" accept="image/png,image/jpeg,image/webp" (change)="upload($event)" /></label>
          @if (d.imageAssetId) { <button type="button" class="btn quiet" (click)="d.imageAssetId = null">Tirar imagem</button> }
        </div>
      </details>
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      <div class="row">
        <button class="btn primary" [disabled]="f.invalid || busy() || uploading() || (d.kind === 'SEQUENCIA' && d.order.length < 2)">Salvar puzzle</button>
        <button type="button" class="btn quiet" (click)="cancelled.emit()">Cancelar</button>
      </div>
    </form>
  `,
  styles: `
    form, .stack { display: grid; gap: .8rem; }
    .stack { padding-top: .7rem; }
    .label { color: var(--ash); font-size: .9375rem; margin-bottom: .3rem; }
    .row { display: flex; flex-wrap: wrap; gap: .4rem; }
    .order { margin-top: .4rem; color: var(--moon); }
    fieldset { display: grid; gap: .4rem; border: 0; margin: 0; padding: 0; min-width: 0; }
    legend { padding: 0 0 .3rem; color: var(--ash); font-size: .9375rem; }
    .hint { display: grid; grid-template-columns: 1fr 4.2rem auto; gap: .3rem; }
    .hint .btn { padding-inline: .5rem; }
    summary { cursor: pointer; }
    img { max-width: 100%; border-radius: var(--radius); }
  `,
})
export class PuzzleFormComponent implements OnInit {
  private readonly api = inject(Api);
  readonly puzzle = input<PuzzleSetup | null>(null);
  readonly doors = input<Prop[]>([]);
  readonly busy = input(false);
  readonly save = output<PuzzleSetup>();
  readonly cancelled = output<void>();

  readonly kinds = PUZZLE_KINDS;
  readonly assetUrl = assetUrl;
  readonly uploading = signal(false);
  readonly error = signal('');
  d = empty();
  answers = '';
  code = '';
  options = '';

  ngOnInit(): void {
    const p = this.puzzle();
    if (p) {
      this.d = { ...structuredClone(p), size: p.size || 3 };
      this.answers = p.answers.join('\n');
      this.code = p.answers[0] ?? '';
      this.options = p.options.join('\n');
    }
  }

  hint(): string {
    return PUZZLE_KINDS.find((k) => k.id === this.d.kind)!.hint;
  }

  pieces(): string[] {
    return lines(this.options);
  }

  /** Mexer nas peças pode tirar uma que a ordem usava. */
  setOptions(text: string): void {
    this.options = text;
    this.d.order = this.d.order.filter((i) => i < this.pieces().length);
  }

  orderText(): string {
    return this.d.order.map((i) => this.pieces()[i]).join(' → ');
  }

  at(p: Prop): string {
    const m = (n: number) => n.toLocaleString('pt-BR', { maximumFractionDigits: 1 });
    return `${m(p.x)} m, ${m(p.y)} m`;
  }

  upload(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (file) {
      this.uploading.set(true);
      this.error.set('');
      this.api.upload(file).subscribe({
        next: (id) => {
          this.d.imageAssetId = id;
          this.uploading.set(false);
        },
        error: (e) => {
          this.uploading.set(false);
          this.error.set(errorMessage(e));
        },
      });
    }
  }

  submit(): void {
    const { d } = this;
    const text = (v: string | null) => v?.trim() || null;
    this.save.emit({
      ...d, title: d.title.trim(), text: text(d.text), failure: text(d.failure), reward: text(d.reward),
      answers: d.kind === 'ENIGMA' ? lines(this.answers) : d.kind === 'COMBINACAO' ? [this.code.trim()] : [],
      options: d.kind === 'SEQUENCIA' ? this.pieces() : [], order: d.kind === 'SEQUENCIA' ? d.order : [],
      size: d.kind === 'LUZES' ? d.size : 0,
    });
  }
}

const lines = (text: string): string[] => text.split('\n').map((l) => l.trim()).filter(Boolean);
