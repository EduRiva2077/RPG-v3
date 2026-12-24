import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, OutputEmitterRef, computed, effect, input, output, signal, untracked, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Condition, Mode, Token } from '../../core/models';

/** Barra do token selecionado: o essencial e as ações, só quando fazem sentido. */
@Component({
  selector: 'tebm-context-bar',
  imports: [DecimalPipe, FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (open() === 'hp') {
      <form class="panel pop hp" (submit)="$event.preventDefault()">
        <label class="field"><span>Total dos dados</span>
          <input #field type="number" name="amount" min="1" max="9999" inputmode="numeric" [(ngModel)]="amount"
                 (keydown.enter)="apply(-1)" /></label>
        <button type="button" class="btn primary" [disabled]="!valid() || busy()" (click)="apply(-1)">Dano</button>
        <button type="button" class="btn heal" [disabled]="!valid() || busy()" (click)="apply(1)">Cura</button>
        <button type="button" class="btn" title="PV temporários não se somam: vale o maior" [disabled]="!valid() || busy()" (click)="applyTemporary()">Temporários</button>
      </form>
    }
    @if (open() === 'conditions') {
      <div class="panel pop conditions" role="group" aria-label="Condições">
        @for (c of conditions(); track c.id) {
          <button type="button" class="btn" [class.on]="has(c)" [attr.aria-pressed]="has(c)" [disabled]="busy()"
                  (click)="toggle(c)">{{ c.label }}</button>
        }
      </div>
    }
    @if (dying()) {
      <form class="panel pop ask" (submit)="$event.preventDefault(); send(deathSave)">
        <p><strong>Resistência à morte</strong>
          <span class="muted">{{ token().deathSuccesses }} de 3 sucessos, {{ token().deathFailures }} de 3 fracassos</span></p>
        <label class="field"><span>d20</span><input type="number" name="d20" min="1" max="20" inputmode="numeric" [(ngModel)]="d20" /></label>
        <button class="btn primary" [disabled]="busy()">Conferir</button>
      </form>
    } @else if (token().concentrationDc) {
      <form class="panel pop ask" (submit)="$event.preventDefault(); send(concentrationSave)">
        <p><strong>Manter {{ token().concentration }}?</strong>
          <span class="muted">Resistência de CON, CD {{ token().concentrationDc }}</span></p>
        <label class="field"><span>d20</span><input type="number" name="d20" min="1" max="20" inputmode="numeric" [(ngModel)]="d20" /></label>
        <button class="btn primary" [disabled]="busy()">Conferir</button>
      </form>
    }
    <section class="panel bar" [attr.data-kind]="token().kind" [attr.aria-label]="'Selecionado: ' + token().name">
      <div class="who">
        <strong>{{ token().name }}</strong>
        @if (status()) { <span class="status">{{ status() }}</span> }
        @else if (token().subtitle) { <span class="muted">{{ token().subtitle }}</span> }
      </div>
      <dl>
        <div><dt>PV</dt><dd [class.low]="token().hitPoints * 4 <= token().maxHitPoints">{{ token().hitPoints }}/{{ token().maxHitPoints }}@if (token().temporaryHitPoints) { <span class="temp" title="PV temporários">+{{ token().temporaryHitPoints }}</span> }</dd></div>
        <div><dt>CA</dt><dd>{{ token().armorClass }}</dd></div>
        <div><dt>Movimento</dt><dd>
          @if (inCombat()) { {{ token().movementUsedM | number: '1.0-1' }}/ }{{ token().speedM | number: '1.0-1' }} m</dd></div>
      </dl>
      <div class="actions">
        <button type="button" class="btn primary" [class.on]="actionOpen()" [attr.aria-expanded]="actionOpen()" [disabled]="token().defeated" (click)="action.emit()">Ação</button>
        @if (prone()) { <button type="button" class="btn" [disabled]="busy()" (click)="standUp.emit()">Levantar</button> }
        @if (token().concentration && !token().concentrationDc) {
          <button type="button" class="btn quiet" [disabled]="busy()" (click)="endConcentration.emit()">Encerrar {{ token().concentration }}</button>
        }
        <button type="button" class="btn" [class.on]="open() === 'hp'" [attr.aria-expanded]="open() === 'hp'" (click)="show('hp')">PV</button>
        <button type="button" class="btn" [class.on]="open() === 'conditions'" [attr.aria-expanded]="open() === 'conditions'" (click)="show('conditions')">Condição</button>
        <button type="button" class="btn" [class.on]="sheetOpen()" [attr.aria-expanded]="sheetOpen()" (click)="sheet.emit()">Ficha</button>
        @if (mode() === 'MASTER') {
          <button type="button" class="btn" [disabled]="busy()" (click)="toggleHidden.emit()">{{ token().hidden ? 'Revelar' : 'Ocultar' }}</button>
          <button type="button" class="btn quiet" [disabled]="busy()" (click)="remove.emit()">Remover</button>
        }
      </div>
    </section>
  `,
  styles: `
    :host { display: grid; justify-items: center; gap: .5rem; max-width: 100%; }
    .bar { --kind: var(--enemy); display: flex; flex-wrap: wrap; align-items: center; gap: .5rem 1.4rem; padding: .55rem .6rem .55rem 1rem; max-width: 100%; }
    .bar[data-kind=PLAYER] { --kind: var(--player); }
    .bar[data-kind=ALLY] { --kind: var(--ally); }
    .who { display: grid; line-height: 1.15; max-width: 15rem; }
    .who strong { color: var(--kind); font-size: 1.2rem; }
    .who * { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    dl { display: flex; gap: 1.2rem; margin: 0; }
    dt { color: var(--ash); font-size: .875rem; line-height: 1; }
    dd { margin: 0; font-size: 1.2rem; font-weight: 700; line-height: 1.2; font-variant-numeric: lining-nums tabular-nums; white-space: nowrap; }
    .low { color: var(--blood-bright); }
    .temp { color: var(--player); }
    .actions { display: flex; flex-wrap: wrap; gap: .4rem; }
    .pop { padding: .7rem; display: flex; gap: .5rem; }
    .status { color: var(--moon); }
    .ask { align-items: end; border-color: var(--moon); }
    .ask p { display: grid; padding-right: .6rem; }
    .ask input { width: 5rem; font-size: 1.2rem; }
    .hp { align-items: end; }
    .hp input { width: 8rem; font-size: 1.2rem; }
    .heal { background: #3f5a34; border-color: #3f5a34; font-weight: 700; }
    .conditions { flex-wrap: wrap; justify-content: center; max-width: 40rem; }
  `,
})
export class ContextBarComponent {
  readonly token = input.required<Token>();
  readonly mode = input.required<Mode>();
  readonly inCombat = input(false);
  readonly conditions = input<Condition[]>([]);
  readonly busy = input(false);
  readonly sheetOpen = input(false);
  readonly actionOpen = input(false);

  readonly hitPoints = output<number>();
  readonly temporary = output<number>();
  readonly setConditions = output<string[]>();
  readonly sheet = output<void>();
  readonly action = output<void>();
  readonly standUp = output<void>();
  readonly deathSave = output<number>();
  readonly concentrationSave = output<number>();
  readonly endConcentration = output<void>();
  readonly toggleHidden = output<void>();
  readonly remove = output<void>();

  readonly open = signal<'hp' | 'conditions' | null>(null);
  amount: number | null = null;
  d20: number | null = null;
  readonly prone = computed(() => this.token().conditions.some((c) => c.id === 'CAIDO'));
  readonly dying = computed(() => {
    const t = this.token();
    return t.kind === 'PLAYER' && t.defeated && !t.dead && !t.stable;
  });
  readonly status = computed(() => {
    const t = this.token();
    return t.dead ? 'Fora de combate' : t.stable && t.defeated ? 'Estável, inconsciente'
      : [t.stance, t.concentration && `Concentrando em ${t.concentration}`].filter(Boolean).join('. ');
  });
  private lastId = '';
  private readonly field = viewChild<ElementRef<HTMLInputElement>>('field');

  constructor() {
    effect(() => this.field()?.nativeElement.focus());
    effect(() => {
      const id = this.token().id;
      if (id !== this.lastId) {
        this.lastId = id;
        this.amount = null;
        this.d20 = null;
        untracked(() => this.open.set(null));
      }
    });
  }

  show(what: 'hp' | 'conditions'): void {
    this.open.update((o) => (o === what ? null : what));
  }

  valid(): boolean {
    return Number.isInteger(this.amount) && this.amount! > 0 && this.amount! <= 9999;
  }

  apply(sign: 1 | -1): void {
    if (this.valid() && !this.busy()) {
      this.hitPoints.emit(sign * this.amount!);
      this.amount = null;
      this.open.set(null);
    }
  }

  applyTemporary(): void {
    if (this.valid() && !this.busy()) {
      this.temporary.emit(this.amount!);
      this.amount = null;
      this.open.set(null);
    }
  }

  send(to: OutputEmitterRef<number>): void {
    if (Number.isInteger(this.d20) && this.d20! >= 1 && this.d20! <= 20) {
      to.emit(this.d20!);
      this.d20 = null;
    }
  }

  has(c: Condition): boolean {
    return this.token().conditions.some((x) => x.id === c.id);
  }

  toggle(c: Condition): void {
    const ids = this.token().conditions.map((x) => x.id);
    this.setConditions.emit(this.has(c) ? ids.filter((id) => id !== c.id) : [...ids, c.id]);
  }
}
