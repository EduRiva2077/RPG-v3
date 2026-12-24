import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { DAMAGE_TYPES, Defenses } from './models';

type Level = 'resist' | 'immune' | 'vulnerable';

/** Um clique por tipo de dano: normal, resistente, imune, vulnerável. */
@Component({
  selector: 'tebm-defenses-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <details [open]="count() > 0">
      <summary>Resistências e imunidades <span class="muted">{{ count() || 'nenhuma' }}</span></summary>
      <div class="types">
        @for (t of types; track t) {
          <label><span>{{ t }}</span>
            <select [value]="level(t)" (change)="set(t, $event)">
              <option value="">Normal</option><option value="resist">Metade</option>
              <option value="immune">Imune</option><option value="vulnerable">Dobro</option>
            </select></label>
        }
      </div>
      <label class="check"><input type="checkbox" [checked]="value().onlyNonMagical" (change)="flag('onlyNonMagical')" /> Dano físico: só contra ataques não mágicos</label>
      <label class="check"><input type="checkbox" [checked]="value().magicResistance" (change)="flag('magicResistance')" /> Vantagem em resistências contra magia</label>
    </details>
  `,
  styles: `
    summary { cursor: pointer; }
    .types { display: grid; grid-template-columns: repeat(auto-fill, minmax(8.5rem, 1fr)); gap: .4rem .6rem; padding: .6rem 0; }
    .types label { display: grid; gap: .1rem; }
    .types span { color: var(--ash); font-size: .9375rem; }
    .check { min-height: 2rem; }
  `,
})
export class DefensesFormComponent {
  readonly value = input.required<Defenses>();
  readonly valueChange = output<Defenses>();
  readonly types = DAMAGE_TYPES;
  readonly count = computed(() => this.value().resist.length + this.value().immune.length + this.value().vulnerable.length);

  level(type: string): Level | '' {
    const v = this.value();
    return v.immune.includes(type) ? 'immune' : v.resist.includes(type) ? 'resist' : v.vulnerable.includes(type) ? 'vulnerable' : '';
  }

  set(type: string, event: Event): void {
    const level = (event.target as HTMLSelectElement).value;
    const next = { ...this.value() };
    for (const l of ['resist', 'immune', 'vulnerable'] as Level[]) {
      const others = next[l].filter((t) => t !== type);
      next[l] = l === level ? [...others, type] : others;
    }
    this.valueChange.emit(next);
  }

  flag(name: 'onlyNonMagical' | 'magicResistance'): void {
    this.valueChange.emit({ ...this.value(), [name]: !this.value()[name] });
  }
}
