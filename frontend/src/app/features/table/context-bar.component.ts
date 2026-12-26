import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, OutputEmitterRef, computed, effect, input, output, signal, untracked, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DAMAGE_TYPES, ActiveEffect, Condition, Mode, Token, newEffect } from '../../core/models';
import { EffectFormComponent } from '../../core/effect-form.component';

/** Barra do token selecionado: o essencial e as ações, só quando fazem sentido. */
@Component({
  selector: 'tebm-context-bar',
  imports: [DecimalPipe, EffectFormComponent, FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (open() === 'hp') {
      <form class="panel pop hp" (submit)="$event.preventDefault()">
        <label class="field"><span>Total dos dados</span>
          <input #field type="number" name="amount" min="1" max="9999" inputmode="numeric" [(ngModel)]="amount"
                 (keydown.enter)="apply(-1)" /></label>
        <label class="field"><span>Tipo de dano</span>
          <select name="type" [(ngModel)]="damageType"><option [ngValue]="null">Sem tipo</option>
            @for (t of damageTypes; track t) { <option [ngValue]="t">{{ t }}</option> }</select></label>
        @if ((token().currentDefenses.onlyNonMagical || token().currentDefenses.divine) && damageType) {
          <label class="check"><input type="checkbox" name="magical" [(ngModel)]="magical" /> Mágico</label>
        }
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
        <div class="exhaustion" role="group" aria-label="Exaustão">
          <span>Exaustão</span>
          @for (n of [0, 1, 2, 3, 4, 5, 6]; track n) {
            <button type="button" class="btn" [class.on]="token().exhaustion === n" [attr.aria-pressed]="token().exhaustion === n"
                    [title]="exhaustionHint[n]" [disabled]="busy()" (click)="exhaustion.emit(n)">{{ n }}</button>
          }
        </div>
        @if (token().exhaustion) { <p class="muted">{{ exhaustionHint[token().exhaustion] }}.</p> }
      </div>
    }
    @if (open() === 'effects') {
      <div class="panel pop effects">
        @for (e of token().effects; track e.id) {
          <p><span><strong>{{ e.name }}</strong> @if (e.rounds) { <span class="muted">{{ e.rounds }} {{ e.rounds > 1 ? 'turnos' : 'turno' }}</span> }
              @if (e.note) { <small class="muted">{{ e.note }}</small> }</span>
            <button type="button" class="btn quiet" [disabled]="busy()" [attr.aria-label]="'Encerrar ' + e.name" (click)="removeEffect.emit(e.id!)">Encerrar</button></p>
        }
        <form #f="ngForm" (ngSubmit)="newEffect()">
          <tebm-effect-form [effect]="effect" />
          <button class="btn primary" [disabled]="f.invalid || busy()">Aplicar efeito</button>
        </form>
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
        <div><dt>CA</dt><dd>{{ token().currentArmorClass }}</dd></div>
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
        <button type="button" class="btn" [class.on]="open() === 'effects'" [attr.aria-expanded]="open() === 'effects'" (click)="show('effects')">Efeitos{{ token().effects.length ? ' (' + token().effects.length + ')' : '' }}</button>
        <button type="button" class="btn" [class.on]="sheetOpen()" [attr.aria-expanded]="sheetOpen()" (click)="sheet.emit()">Ficha</button>
        @if (token().characterId) { <button type="button" class="btn" [class.on]="packOpen()" [attr.aria-expanded]="packOpen()" (click)="pack.emit()">Mochila</button> }
        @if (mode() === 'MASTER') {
          <button type="button" class="btn" [disabled]="busy()" (click)="toggleHidden.emit()">{{ token().hidden ? 'Revelar' : 'Ocultar' }}</button>
        }
        <button type="button" class="btn quiet" title="Delete" [disabled]="busy()" (click)="remove.emit()">Excluir</button>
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
    .hp select { width: 9rem; }
    .hp .check { padding-bottom: .6rem; }
    .conditions { flex-wrap: wrap; justify-content: center; max-width: 40rem; }
    .exhaustion { display: flex; flex-basis: 100%; align-items: center; justify-content: center; gap: .3rem; padding-top: .6rem; border-top: 1px solid var(--line); }
    .exhaustion span { margin-right: .5rem; }
    .exhaustion .btn { min-width: 2.5rem; padding-inline: .5rem; }
    .effects { display: grid; width: min(34rem, 100%); max-height: 60vh; overflow: auto; }
    .effects p { display: flex; justify-content: space-between; align-items: center; gap: 1rem; border-bottom: 1px solid var(--line); padding-bottom: .4rem; }
    .effects p .muted { margin-left: .35rem; }
    .effects small { margin: 0 !important; display: block; }
    .effects form { display: grid; gap: .7rem; }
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
  readonly packOpen = input(false);

  readonly hitPoints = output<{ delta: number; damageType: string | null; magical: boolean }>();
  readonly exhaustion = output<number>();
  readonly addEffect = output<ActiveEffect>();
  readonly removeEffect = output<string>();
  readonly temporary = output<number>();
  readonly setConditions = output<string[]>();
  readonly sheet = output<void>();
  readonly action = output<void>();
  readonly pack = output<void>();
  readonly standUp = output<void>();
  readonly deathSave = output<number>();
  readonly concentrationSave = output<number>();
  readonly endConcentration = output<void>();
  readonly toggleHidden = output<void>();
  readonly remove = output<void>();

  readonly open = signal<'hp' | 'conditions' | 'effects' | null>(null);
  readonly damageTypes = DAMAGE_TYPES;
  readonly exhaustionHint = ['Descansado', 'Desvantagem em testes de habilidade', 'Deslocamento pela metade',
    'Desvantagem em ataques e resistências', 'PV máximos pela metade', 'Deslocamento 0', 'Morte'];
  damageType: string | null = null;
  magical = false;
  effect = newEffect();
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
      : [t.stance, t.exhaustion ? `Exaustão ${t.exhaustion}` : null, ...t.effects.map((e) => e.name), t.concentration && `Concentrando em ${t.concentration}`].filter(Boolean).join(', ');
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
        this.damageType = null;
        untracked(() => this.open.set(null));
      }
    });
  }

  newEffect(): void {
    this.addEffect.emit({ ...this.effect, name: this.effect.name.trim() });
    this.effect = newEffect();
  }

  show(what: 'hp' | 'conditions' | 'effects'): void {
    this.open.update((o) => (o === what ? null : what));
  }

  valid(): boolean {
    return Number.isInteger(this.amount) && this.amount! > 0 && this.amount! <= 9999;
  }

  apply(sign: 1 | -1): void {
    if (this.valid() && !this.busy()) {
      this.hitPoints.emit({ delta: sign * this.amount!, damageType: this.damageType, magical: this.magical });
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
