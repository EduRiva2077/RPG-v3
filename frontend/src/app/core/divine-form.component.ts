import { ChangeDetectionStrategy, Component, computed, inject, input, output } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { catchError, of } from 'rxjs';
import { Compendium } from './compendium';
import { DAMAGE_TYPES, DivineSheet, DivineTraits } from './models';
import { PickerComponent } from './picker.component';

/** Posto Divino e talentos. Os números vêm do backend em traits. */
@Component({
  selector: 'tebm-divine-form',
  imports: [PickerComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <label class="field"><span>Posto Divino</span>
      <select (change)="setRank($event)">
        <option value="" [selected]="!value()">Mortal</option>
        @for (r of ranks; track r) { <option [value]="r" [selected]="value()?.rank === r">{{ r }}</option> }
      </select></label>
    @if (value(); as v) {
      @if (traits(); as t) {
        <p class="muted">{{ t.title }}: até {{ t.talentLimit }} {{ t.talentLimit > 1 ? 'talentos' : 'talento' }},
          {{ t.abilityPoints }} pontos a distribuir nas habilidades (máximo 30), {{ t.extraConcentrations ?? 'infinitas' }} concentrações a mais.
          Regenera {{ t.regeneration }} PV por turno.@if (t.actions) { {{ t.actions }} pontos de ação divina por rodada. Aura de {{ metres(t.auraRadiusM!) }}, CD {{ t.auraDc }}.}</p>
      }
      <tebm-picker label="Talentos divinos" placeholder="Poderio Divino, Avatar…" [options]="options()" [value]="v.talents"
                   (valueChange)="valueChange.emit({ rank: v.rank, talents: $event, damageType: v.damageType })" />
      @if (v.talents.includes('poderio-divino')) {
        <label class="field"><span>Dano do portfólio</span>
          <select (change)="setType($event)">
            @for (t of types; track t) { <option [value]="t" [selected]="(v.damageType ?? 'radiante') === t">{{ t }}</option> }
          </select></label>
      }
      @for (t of chosen(); track t.id) {
        <details><summary>{{ t.name }} <span class="muted">p. {{ t.page }}</span></summary>
          @if (t.requirement) { <p class="muted">Pede {{ t.requirement }}.</p> }
          <p class="text">{{ t.text }}</p></details>
      }
    }
  `,
  styles: `
    :host { display: grid; gap: .5rem; }
    summary { cursor: pointer; }
    .text { white-space: pre-line; }
  `,
})
export class DivineFormComponent {
  readonly value = input.required<DivineSheet | null>();
  readonly traits = input<DivineTraits | null>(null);
  readonly valueChange = output<DivineSheet | null>();
  readonly ranks = Array.from({ length: 21 }, (_, i) => i);
  readonly types = DAMAGE_TYPES;
  private readonly talents = toSignal(inject(Compendium).divineTalents.pipe(catchError(() => of([]))), { initialValue: [] });
  readonly options = computed(() => this.talents().map((t) => ({ id: t.id, label: t.name, hint: t.requirement ?? '' })));
  readonly chosen = computed(() => this.talents().filter((t) => this.value()?.talents.includes(t.id)));

  setRank(event: Event): void {
    const rank = (event.target as HTMLSelectElement).value;
    this.valueChange.emit(rank === '' ? null : { talents: [], damageType: null, ...this.value(), rank: Number(rank) });
  }

  setType(event: Event): void {
    this.valueChange.emit({ ...this.value()!, damageType: (event.target as HTMLSelectElement).value });
  }

  metres(m: number): string {
    return m >= 1000 ? `${(m / 1000).toLocaleString('pt-BR')} km` : `${m} m`;
  }
}
