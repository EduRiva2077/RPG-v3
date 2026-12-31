import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, map, of, switchMap, takeWhile, timer } from 'rxjs';
import { Api, errorMessage } from '../../core/api';
import { Compendium, plain, spellLevel } from '../../core/compendium';
import { OracleAnswer, Ruling } from '../../core/models';

type Tab = 'ask' | 'book' | 'spells' | 'rulings';

const VERDICTS: Record<OracleAnswer['verdict'], { label: string; note: string }> = {
  CAMPAIGN_RULE: { label: 'Regra da campanha', note: '' },
  RULE_FOUND: { label: 'Regra encontrada', note: 'O livro trata disto nestes trechos, do mais provável ao menos.' },
  RELATED: { label: 'Regra relacionada', note: 'Não achei uma regra que responda direto. Estes trechos ajudam você a decidir.' },
  NOT_FOUND: { label: 'Não encontrado', note: 'Os livros não falam disso com essas palavras. Tente outros termos ou registre uma decisão.' },
};

/** Oráculo: procura nos livros e nas decisões da mesa. Só cita; quem decide é o Mestre. */
@Component({
  selector: 'tebm-oracle-panel',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tabs" role="group" aria-label="Consultar">
      @for (t of tabs; track t.id) {
        <button type="button" class="btn quiet" [class.on]="tab() === t.id" [attr.aria-pressed]="tab() === t.id" (click)="tab.set(t.id)">{{ t.label }}</button>
      }
    </div>
    @if (error()) { <p class="error" role="alert">{{ error() }}</p> }

    @switch (tab()) {
      @case ('ask') {
        <form class="ask" (submit)="$event.preventDefault(); ask()">
          <label class="field"><span>Qual é a dúvida?</span>
            <input name="question" maxlength="500" autocomplete="off" placeholder="Como funciona agarrar?" [(ngModel)]="question" /></label>
          <button class="btn primary" [disabled]="asking()">Consultar</button>
        </form>
        @if (preparing()) { <p class="muted" role="status">O Oráculo ainda está lendo os livros. O resto da mesa já funciona, e uma pergunta feita agora espera por ele.</p> }
        @if (answer(); as r) {
          <div role="status">
            <h3 class="verdict" [attr.data-verdict]="r.verdict">{{ verdicts[r.verdict].label }}</h3>
            @if (verdicts[r.verdict].note) { <p>{{ verdicts[r.verdict].note }}</p> }
          </div>
          @for (d of r.rulings; track d.id) { <article><h4>{{ d.title }}</h4><p class="text">{{ d.ruling }}</p></article> }
          @for (d of r.similar; track d.id) {
            <details><summary><strong>{{ d.title }}</strong><span class="muted">Decisão sobre assunto parecido</span></summary><p class="text">{{ d.ruling }}</p></details>
          }
          @for (p of r.passages; track $index) {
            <details [open]="$first && !r.rulings.length">
              <summary><strong>{{ p.title }}</strong><span class="muted">{{ p.source }}, p. {{ p.page }}</span></summary>
              <p class="text">{{ p.text }}</p>
            </details>
          }
          <button type="button" class="btn" (click)="decide()">Registrar decisão do Mestre</button>
        }
      }
      @case ('book') {
        <label class="field"><span>Procurar no Livro do Jogador</span>
          <input type="search" [ngModel]="bookQuery()" (ngModelChange)="bookQuery.set($event)" /></label>
        @if (!bookQuery().trim()) {
          <label class="field"><span>Capítulo</span>
            <select [ngModel]="chapter()" (ngModelChange)="pickedChapter.set($event)">
              @for (c of chapters(); track c) { <option [value]="c">{{ c }}</option> }
            </select></label>
        }
        @for (s of sections(); track s.id) {
          <details>
            <summary><strong>{{ s.title }}</strong><span class="muted">p. {{ s.page }}</span></summary>
            <p class="text">{{ s.text }}</p>
          </details>
        } @empty { <p class="muted">{{ book() ? 'Nada encontrado.' : 'Abrindo o livro…' }}</p> }
      }
      @case ('spells') {
        <label class="field"><span>Procurar magia</span>
          <input type="search" [ngModel]="spellQuery()" (ngModelChange)="spellQuery.set($event)" /></label>
        <div class="two">
          <label class="field"><span>Classe</span>
            <select [ngModel]="spellClass()" (ngModelChange)="spellClass.set($event)">
              <option value="">Todas</option>
              @for (c of casters(); track c.id) { <option [value]="c.label">{{ c.label }}</option> }
            </select></label>
          <label class="field"><span>Nível</span>
            <select [ngModel]="spellLevel()" (ngModelChange)="spellLevel.set($event)">
              <option value="">Todos</option>
              @for (l of [0, 1, 2, 3, 4, 5, 6, 7, 8, 9]; track l) { <option [value]="l">{{ level(l) }}</option> }
            </select></label>
        </div>
        <p class="muted">{{ foundSpells().length }} magias</p>
        @for (s of foundSpells(); track s.id) {
          <details>
            <summary><strong>{{ s.name }}</strong><span class="muted">{{ level(s.level) }}</span></summary>
            <p class="muted">{{ s.school }}{{ s.ritual ? ' (ritual)' : '' }}. {{ s.classes.join(', ') }}. P. {{ s.page }}.<br />
              Conjuração: {{ s.castingTime }}. Alcance: {{ s.range }}. Componentes: {{ s.components }}. Duração: {{ s.duration }}.</p>
            <p class="text">{{ s.description }}</p>
          </details>
        }
      }
      @case ('rulings') {
        <form class="ruling" (submit)="$event.preventDefault(); register()">
          <label class="field"><span>Assunto</span><input name="title" maxlength="160" autocomplete="off" [(ngModel)]="title" /></label>
          <label class="field"><span>O que vale nesta campanha</span><textarea name="ruling" maxlength="4000" rows="3" [(ngModel)]="ruling"></textarea></label>
          <button class="btn primary" [disabled]="!title.trim() || !ruling.trim()">Registrar decisão</button>
        </form>
        @for (d of rulings(); track d.id) {
          <article><h4>{{ d.title }}</h4><p class="text">{{ d.ruling }}</p>
            <button type="button" class="btn quiet" (click)="forget(d)">Apagar decisão</button></article>
        } @empty { <p class="muted">Nenhuma decisão ainda. As que você registrar passam a responder no Oráculo antes dos livros.</p> }
      }
    }
  `,
  styles: `
    :host { display: grid; gap: .7rem; }
    .tabs { display: flex; flex-wrap: wrap; gap: .2rem; margin-left: -.5rem; }
    .tabs .btn { padding-inline: .65rem; }
    .ask { display: grid; grid-template-columns: 1fr auto; gap: .4rem; align-items: end; }
    .ruling { display: grid; gap: .6rem; }
    .two { display: grid; grid-template-columns: 1fr 1fr; gap: .6rem; }
    .verdict { font: 500 1.5rem/1.1 var(--display); color: var(--moon); }
    .verdict[data-verdict=RULE_FOUND] { color: var(--ally); }
    .verdict[data-verdict=NOT_FOUND] { color: var(--blood-bright); }
    h4 { margin: 0; font-size: 1.1rem; }
    article, details { border-top: 1px solid var(--line); padding-top: .55rem; }
    summary { display: flex; justify-content: space-between; align-items: baseline; gap: .8rem; cursor: pointer; }
    summary span { text-align: right; flex: none; max-width: 50%; }
    .text { white-space: pre-line; overflow-wrap: anywhere; margin-top: .4rem; line-height: 1.5; }
  `,
})
export class OraclePanelComponent implements OnInit {
  private readonly api = inject(Api);
  private readonly compendium = inject(Compendium);
  readonly campaignId = input.required<string>();

  readonly tabs: { id: Tab; label: string }[] = [
    { id: 'ask', label: 'Perguntar' }, { id: 'book', label: 'Livro' }, { id: 'spells', label: 'Magias' }, { id: 'rulings', label: 'Decisões' },
  ];
  readonly verdicts = VERDICTS;
  readonly level = spellLevel;
  readonly tab = signal<Tab>('ask');
  readonly error = signal('');
  readonly asking = signal(false);
  readonly answer = signal<OracleAnswer | null>(null);
  readonly rulings = signal<Ruling[]>([]);
  /** Só logo depois de o sistema iniciar. */
  readonly preparing = toSignal(timer(0, 2000).pipe(
    switchMap(() => this.api.health().pipe(map((h) => h.oracle === 'LOADING'), catchError(() => of(false)))),
    takeWhile((loading) => loading, true),
  ), { initialValue: false });
  question = '';
  title = '';
  ruling = '';

  readonly book = toSignal(this.compendium.book.pipe(catchError(() => of([]))));
  readonly bookQuery = signal('');
  readonly chapters = computed(() => [...new Set((this.book() ?? []).map((s) => s.chapter))]);
  readonly pickedChapter = signal('');
  readonly chapter = computed(() => this.pickedChapter() || this.chapters()[0]);
  readonly sections = computed(() => {
    const all = this.book() ?? [];
    const q = plain(this.bookQuery().trim());
    if (!q) {
      return all.filter((s) => s.chapter === this.chapter());
    }
    const inTitle = all.filter((s) => plain(s.title).includes(q));
    const inText = all.filter((s) => !inTitle.includes(s) && plain(s.text).includes(q));
    return [...inTitle, ...inText].slice(0, 60);
  });

  private readonly spells = toSignal(this.compendium.spells.pipe(catchError(() => of([]))), { initialValue: [] });
  private readonly classes = toSignal(this.compendium.classes.pipe(catchError(() => of([]))), { initialValue: [] });
  readonly casters = computed(() => this.classes().filter((c) => c.caster));
  readonly spellQuery = signal('');
  readonly spellClass = signal('');
  readonly spellLevel = signal('');
  readonly foundSpells = computed(() => {
    const q = plain(this.spellQuery().trim());
    return this.spells().filter((s) => plain(s.name).includes(q)
      && (!this.spellClass() || s.classes.includes(this.spellClass()))
      && (this.spellLevel() === '' || s.level === Number(this.spellLevel())));
  });

  ngOnInit(): void {
    this.api.rulings(this.campaignId()).subscribe({
      next: (r) => this.rulings.set(r),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  ask(): void {
    if (!this.question.trim() || this.asking()) {
      return;
    }
    this.asking.set(true);
    this.error.set('');
    this.api.ask(this.campaignId(), this.question.trim()).subscribe({
      next: (a) => {
        this.answer.set(a);
        this.asking.set(false);
      },
      error: (e) => {
        this.error.set(errorMessage(e));
        this.asking.set(false);
      },
    });
  }

  decide(): void {
    this.title = this.question.trim().slice(0, 160);
    this.tab.set('rulings');
  }

  register(): void {
    this.api.addRuling(this.campaignId(), this.title, this.ruling).subscribe({
      next: (r) => {
        this.rulings.update((all) => [r, ...all]);
        this.title = this.ruling = '';
        this.answer.set(null);
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  forget(r: Ruling): void {
    if (confirm(`Apagar a decisão "${r.title}"?`)) {
      this.api.deleteRuling(this.campaignId(), r.id).subscribe({
        next: () => {
          this.rulings.update((all) => all.filter((x) => x.id !== r.id));
          this.answer.set(null);
        },
        error: (e) => this.error.set(errorMessage(e)),
      });
    }
  }
}
