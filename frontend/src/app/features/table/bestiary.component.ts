import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, of } from 'rxjs';
import { Compendium, plain } from '../../core/compendium';
import { Monster, TokenRequest } from '../../core/models';

const SHOWN = 60;
/** Brasão por tipo de criatura; só aparência. */
const ICON_BY_TYPE: Record<string, string> = {
  Besta: 'paw', Enxame: 'paw', Monstruosidade: 'claw', Aberração: 'claw', Dragão: 'horns', Corruptor: 'horns',
  'Morto-vivo': 'skull', Gigante: 'axe', Celestial: 'moon', Fada: 'moon', Elemental: 'staff', Constructo: 'shield',
};

/** Manual dos Monstros pesquisável; clicar coloca a criatura no mapa com ataques, poderes e magias prontos. */
@Component({
  selector: 'tebm-bestiary',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="filter">
      <label class="field"><span>Procurar criatura</span>
        <input type="search" [ngModel]="query()" (ngModelChange)="query.set($event)" /></label>
      <label class="field"><span>Desafio</span>
        <select [ngModel]="challenge()" (ngModelChange)="challenge.set($event)">
          <option value="">Todos</option>
          @for (c of challenges(); track c) { <option [value]="c">{{ c }}</option> }
        </select></label>
    </div>
    <ul class="entries">
      @for (m of found().slice(0, shown); track m.id) {
        <li><button type="button" [disabled]="busy()" (click)="pick.emit({ creature: m.id, sheet: sheet(m) })">
          <strong>{{ m.name }}</strong><span class="muted">ND {{ m.challenge }}, {{ m.experience }} XP, CA {{ m.armorClass }}, {{ m.hitPoints }} PV</span>
        </button></li>
      } @empty { <li class="muted empty">{{ monsters() ? 'Nenhuma criatura com esse nome.' : 'Abrindo o bestiário…' }}</li> }
    </ul>
    @if (found().length > shown) { <p class="muted">Mais {{ found().length - shown }}. Digite parte do nome para achar.</p> }
  `,
  styles: `
    .filter { display: grid; grid-template-columns: 1fr 6rem; gap: .5rem; margin-bottom: .6rem; }
    .entries { margin: 0 -1rem .6rem; }
    .entries button { display: flex; justify-content: space-between; align-items: baseline; gap: .6rem; width: 100%; padding: .4rem 1rem; border: 0; background: none; text-align: left; cursor: pointer; }
    .entries button:hover { background: var(--raised); }
    .entries button:focus-visible { outline-offset: -2px; }
    .entries strong { font-size: 1.0625rem; }
    .entries span { flex: none; font-size: .9375rem; }
    .empty { padding: 0 1rem; }
  `,
})
export class BestiaryComponent {
  readonly busy = input(false);
  readonly pick = output<{ creature: string; sheet: TokenRequest }>();
  readonly shown = SHOWN;
  readonly monsters = toSignal(inject(Compendium).monsters.pipe(catchError(() => of([]))));
  readonly query = signal('');
  readonly challenge = signal('');
  readonly challenges = computed(() => [...new Set((this.monsters() ?? []).map((m) => m.challenge))].sort((a, b) => cr(a) - cr(b)));
  readonly found = computed(() => {
    const q = plain(this.query().trim());
    const all = (this.monsters() ?? []).filter((m) =>
      plain(m.name).includes(q) && (!this.challenge() || m.challenge === this.challenge()));
    // Quem começa com o texto vem antes: "orc" acha Orc antes de Porco.
    return [...all.filter((m) => plain(m.name).startsWith(q)), ...all.filter((m) => !plain(m.name).startsWith(q))];
  });

  sheet(m: Monster): TokenRequest {
    return {
      name: m.name, subtitle: m.subtitle.slice(0, 120), kind: 'ENEMY', size: m.size, icon: ICON_BY_TYPE[m.subtitle.split(' ')[0]] ?? 'sword',
      imageAssetId: null, hidden: false, maxHitPoints: m.hitPoints, armorClass: m.armorClass, speedM: m.speedM,
      initiative: null, abilities: m.abilities, notes: m.details, level: 0, characterClass: null,
      proficiencyBonus: m.proficiencyBonus, defenses: m.defenses, saveBonuses: m.saves, attacks: m.attacks, weapons: [], spells: m.spells,
      experiencePoints: m.experience, divine: null,
    };
  }
}

const cr = (challenge: string): number => {
  const [a, b] = challenge.split('/').map(Number);
  return b ? a / b : a;
};
