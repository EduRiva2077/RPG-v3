import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { ControlContainer, FormsModule, NgForm } from '@angular/forms';
import { ActiveEffect, DAMAGE_TYPES } from './models';

/** Campos de um efeito ativo, dentro do formulário de quem usa (mesa ou forja). Escreve direto no objeto recebido. */
@Component({
  selector: 'tebm-effect-form',
  imports: [FormsModule],
  viewProviders: [{ provide: ControlContainer, useExisting: NgForm }],
  changeDetection: ChangeDetectionStrategy.Default,
  template: `
    @let e = effect();
    <div class="grid">
      <label class="field wide"><span>Nome do efeito</span><input name="ename" required maxlength="80" autocomplete="off" [(ngModel)]="e.name" /></label>
      <label class="field"><span>Turnos</span><input type="number" name="erounds" min="1" max="1000" placeholder="Até tirar" [(ngModel)]="e.rounds" /></label>
      <label class="field"><span>Ataques dele</span>
        <select name="eattacks" [(ngModel)]="e.attacks"><option [ngValue]="null">Normais</option><option value="ADVANTAGE">Com vantagem</option><option value="DISADVANTAGE">Com desvantagem</option></select></label>
      <label class="field"><span>Ataques contra ele</span>
        <select name="eby" [(ngModel)]="e.attackedBy"><option [ngValue]="null">Normais</option><option value="ADVANTAGE">Com vantagem</option><option value="DISADVANTAGE">Com desvantagem</option></select></label>
      <label class="field"><span>Bônus no ataque</span><input type="number" name="eatk" required min="-20" max="20" [(ngModel)]="e.attackBonus" /></label>
      <label class="field"><span>Bônus no dano</span><input type="number" name="edmg" required min="-50" max="50" [(ngModel)]="e.damageBonus" /></label>
      <label class="field"><span>Dado extra no dano</span><input name="edice" pattern="\\d{1,2}d\\d{1,3}" placeholder="1d6" [ngModel]="e.extraDice" (ngModelChange)="e.extraDice = $event || null" /></label>
      <label class="field"><span>Bônus na CA</span><input type="number" name="eac" required min="-20" max="20" [(ngModel)]="e.armorBonus" /></label>
      <label class="field"><span>Bônus em resistências</span><input type="number" name="esave" required min="-20" max="20" [(ngModel)]="e.saveBonus" /></label>
      <label class="field"><span>Deslocamento (m)</span><input type="number" name="espeed" required min="-30" max="60" step="any" [(ngModel)]="e.speedBonusM" /></label>
    </div>
    <details>
      <summary>Resistência a dano <span class="muted">{{ e.resist.length ? e.resist.join(', ') : 'nenhuma' }}</span></summary>
      <div class="checks">
        @for (t of types; track t) {
          <label class="check"><input type="checkbox" [checked]="e.resist.includes(t)" (change)="toggle(t)" /> {{ t }}</label>
        }
      </div>
    </details>
    <label class="check"><input type="checkbox" name="eonce" [(ngModel)]="e.once" /> Acaba no próximo ataque dele</label>
    <label class="check"><input type="checkbox" name="eblock" [(ngModel)]="e.blocksSpells" /> Impede conjurar</label>
  `,
  styles: `
    :host { display: grid; gap: .5rem; }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(9.5rem, 1fr)); gap: .6rem; }
    .wide { grid-column: 1 / -1; }
    .checks { display: grid; grid-template-columns: repeat(auto-fill, minmax(8.5rem, 1fr)); padding-top: .4rem; }
    summary { cursor: pointer; }
  `,
})
export class EffectFormComponent {
  readonly effect = input.required<ActiveEffect>();
  readonly types = DAMAGE_TYPES;

  toggle(type: string): void {
    const e = this.effect();
    e.resist = e.resist.includes(type) ? e.resist.filter((t) => t !== type) : [...e.resist, type];
  }
}
