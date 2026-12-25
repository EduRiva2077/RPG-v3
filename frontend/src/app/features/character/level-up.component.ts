import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorMessage } from '../../core/api';
import { Character, LevelUpPreview } from '../../core/character.models';
import { ABILITY_CODES, signed } from '../../core/compendium';

/** Um nível por vez: dado de vida, aumento de habilidade e o que a classe ganha. */
@Component({
  selector: 'tebm-level-up',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (next(); as n) {
      <h2>{{ n.level }}º nível</h2>
      <form (ngSubmit)="confirm()">
        @if (n.classes.length > 1 || n.classLevel < n.level) {
          <label class="field"><span>Classe que sobe</span>
            <select name="class" [ngModel]="n.characterClass" (ngModelChange)="load($event)">
              @for (c of n.classes; track c.id) {
                <option [ngValue]="c.id" [disabled]="!!c.refusal">{{ c.label }}{{ c.refusal ? ' (' + c.refusal + ')' : c.level ? ', do ' + c.level + 'º ao ' + (c.level + 1) + 'º' : ', nova classe' }}</option>
              }
            </select></label>
        }
        @if (n.subclasses.length) {
          <label class="field"><span>Subclasse</span>
            <select name="subclass" [ngModel]="subclass()" (ngModelChange)="subclass.set($event)">
              <option [ngValue]="null">Escolher depois</option>
              @for (s of n.subclasses; track s) { <option [ngValue]="s">{{ s }}</option> }
            </select></label>
        }
        <div class="hp">
          <label class="field"><span>Role 1d{{ n.hitDie }}</span>
            <input type="number" name="die" min="1" [max]="n.hitDie" inputmode="numeric" [placeholder]="'Média: ' + n.averageHitPoints"
                   [ngModel]="die()" (ngModelChange)="die.set($event)" /></label>
          <p class="muted">Em branco usa a média. O sistema soma CON {{ signed(n.constitution) }} aos PV.</p>
        </div>
        @if (n.abilityIncrease) {
          <fieldset>
            <legend>Aumento de habilidade <span class="muted">{{ left() ? 'distribua 2 pontos, ou deixe vazio se escolher um talento' : 'pronto' }}</span></legend>
            <div class="abilities">
              @for (a of abilities; track a) {
                <div><span>{{ a }} {{ score(a) }}</span>
                  <button type="button" class="btn" [attr.aria-label]="'Tirar ponto de ' + a" [disabled]="!points()[a]" (click)="add(a, -1)">−</button>
                  <button type="button" class="btn" [attr.aria-label]="'Pôr ponto em ' + a" [disabled]="!left() || score(a) >= 20" (click)="add(a, 1)">+</button></div>
              }
            </div>
          </fieldset>
        }
        <p class="muted">Proficiência {{ signed(n.proficiencyBonus) }}. {{ n.attacksPerAction }} {{ n.attacksPerAction > 1 ? 'ataques' : 'ataque' }} por ação.
          @if (n.slots.length) { Espaços: @for (s of n.slots; track s.level) {{{ s.max }} de {{ s.level }}º{{ $last ? '.' : ', ' }}} }</p>
        @for (f of n.features; track f.title) {
          <details><summary>{{ f.title }}</summary><p class="text">{{ f.text }}</p></details>
        }
        @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
        <footer>
          <button class="btn primary" [disabled]="busy() || !valid()">Subir para o {{ n.level }}º nível</button>
          <button type="button" class="btn quiet" (click)="closed.emit()">Agora não</button>
        </footer>
      </form>
    } @else { <p class="muted">{{ error() || 'Abrindo o próximo nível…' }}</p> }
  `,
  styles: `
    :host { display: block; }
    h2 { font-size: 1.8rem; margin-bottom: .6rem; }
    form { display: grid; gap: .8rem; }
    fieldset { border: 0; margin: 0; padding: 0; }
    legend { padding: 0 0 .4rem; color: var(--moon); font-weight: 500; }
    .hp { display: grid; grid-template-columns: 9rem 1fr; gap: .8rem; align-items: end; }
    .hp input { font-size: 1.2rem; }
    .abilities { display: grid; grid-template-columns: 1fr 1fr; gap: .4rem 1rem; }
    .abilities div { display: flex; align-items: center; gap: .3rem; }
    .abilities span { flex: 1; font-weight: 700; }
    .abilities .btn { min-height: 2.2rem; width: 2.4rem; padding: 0; }
    summary { cursor: pointer; font-weight: 500; }
    .text { white-space: pre-line; padding: .3rem 0 .6rem; color: var(--ash); }
    footer { display: flex; flex-wrap: wrap; gap: .4rem; }
  `,
})
export class LevelUpComponent implements OnInit {
  private readonly api = inject(Api);
  readonly character = input.required<Character>();
  readonly done = output<Character>();
  readonly closed = output<void>();

  readonly abilities = ABILITY_CODES;
  readonly signed = signed;
  readonly next = signal<LevelUpPreview | null>(null);
  readonly die = signal<number | null>(null);
  readonly subclass = signal<string | null>(null);
  readonly points = signal<Record<string, number>>({});
  readonly left = computed(() => 2 - Object.values(this.points()).reduce((a, b) => a + b, 0));
  readonly busy = signal(false);
  readonly error = signal('');

  ngOnInit(): void {
    this.load(null);
  }

  load(characterClass: string | null): void {
    this.api.levelUpPreview(this.character().id, characterClass).subscribe({
      next: (n) => {
        this.next.set(n);
        this.die.set(null);
        this.points.set({});
        this.subclass.set(null);
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  score(code: string): number {
    return this.character().derived.abilities.find((a) => a.code === code)!.score + (this.points()[code] ?? 0);
  }

  add(code: string, n: number): void {
    this.points.update((p) => {
      const { [code]: old = 0, ...rest } = p;
      return old + n ? { ...rest, [code]: old + n } : rest;
    });
  }

  valid(): boolean {
    const die = this.die();
    return (die === null || (Number.isInteger(die) && die >= 1 && die <= this.next()!.hitDie)) && this.left() !== 1;
  }

  confirm(): void {
    this.busy.set(true);
    this.api.levelUp(this.character().id, this.die(), this.points(),
      this.next()!.characterClass, this.subclass()).subscribe({
      next: (c) => this.done.emit(c),
      error: (e) => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }
}
