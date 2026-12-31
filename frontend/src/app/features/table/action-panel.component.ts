import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RECOVERY, damageText, spellLevel } from '../../core/compendium';
import { Attack, Cover, DamagePart, Item, Pool, PowerCost, PowerOption, RollMode, Spell, Token, TurnAction } from '../../core/models';
import { ActionStore } from './action.store';
import { TableStore } from './table.store';

const COSTS: Record<PowerCost, string> = { FREE: 'Livre', ACTION: 'Ação', BONUS: 'Ação bônus', REACTION: 'Reação' };
const FACTORS: Record<number, string> = { 0: 'imune', 0.5: 'metade', 2: 'dobro' };

const MODES: Record<RollMode, string> = { NORMAL: 'Normal', ADVANTAGE: 'Vantagem', DISADVANTAGE: 'Desvantagem' };

const IN_COMBAT: { id: TurnAction; label: string; hint: string }[] = [
  { id: 'DASH', label: 'Disparada', hint: 'Dobra o deslocamento neste turno' },
  { id: 'DODGE', label: 'Esquivar', hint: 'Ataques contra ele têm desvantagem até o próximo turno' },
  { id: 'DISENGAGE', label: 'Desengajar', hint: 'Afastar-se não provoca ataques de oportunidade' },
];
const EXTRA = { id: 'EXTRA_ACTION' as TurnAction, label: 'Liberar outra ação', hint: 'Surto de Ação, Velocidade e o que mais o Mestre permitir' };
const RESTS: typeof IN_COMBAT = [
  { id: 'SHORT_REST', label: 'Descanso curto', hint: 'Pelo menos 1 hora' }, { id: 'LONG_REST', label: 'Descanso longo', hint: 'Pelo menos 8 horas' },
];

/** Conduz uma ação: escolher, mirar no mapa, digitar os dados físicos e aplicar. */
@Component({
  selector: 'tebm-action-panel',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (a.outcome()) { <p class="outcome" role="status">{{ a.outcome() }}</p> }
    @if (a.followUp(); as f) {
      <button type="button" class="btn primary" (click)="a.applyFollowUp()">{{ f.power.name }} em {{ tokenName(f.targetId) }}</button>
    }

    @if (!a.chosen()) {
      @if (a.options(); as o) {
        @if (o.turn; as t) {
          @if (table.inCombat()) {
            <ul class="economy" aria-label="O que resta do turno">
              <li [class.spent]="t.actionUsed && !t.attacksLeft">{{ t.attacksLeft ? t.attacksLeft + (t.attacksLeft > 1 ? ' ataques' : ' ataque') : 'Ação' }}</li>
              <li [class.spent]="t.bonusUsed">Ação bônus</li>
              <li [class.spent]="t.reactionUsed">Reação</li>
            </ul>
          }
        }
        @for (g of groups(); track g.title) {
          <h3>{{ g.title }}</h3>
          @if (g.blocked) { <p class="muted">{{ g.blocked }}.</p> }
          <ul class="list" [class.tight]="g.blocked">
            @for (x of g.items; track x.index) {
              <li><button type="button" [disabled]="!!x.option.blocked" (click)="a.chooseAttack(x.index)">
                <strong>{{ x.option.attack.name }}</strong><span class="muted">{{ g.blocked ? summary(x.option.attack) : (x.option.blocked ?? summary(x.option.attack)) }}</span></button></li>
            }
          </ul>
        }
        @if (o.book; as book) {
          <button type="button" class="btn" [disabled]="table.busy()" (click)="adopt(book.id)">Trazer poderes de {{ book.name }} do livro</button>
        }
        @if (o.powers.length) {
          <h3>Poderes</h3>
          @if (pools().length) {
            <ul class="pools">
              @for (p of pools(); track p.pool.id) {
                <li><span>{{ p.pool.label }} <small class="muted">{{ recovery[p.pool.recovery] }}</small></span>
                  @if (p.pool.recovery === 'RECHARGE') {
                    <button type="button" class="btn" [disabled]="table.busy()" (click)="setUsed(p.pool.id, 0)">Recarregou</button>
                  } @else {
                  <button type="button" class="btn" [attr.aria-label]="'Gastar ' + p.pool.label" [disabled]="table.busy() || p.used >= p.pool.max" (click)="setUsed(p.pool.id, p.used + 1)">−</button>
                  <strong>{{ p.pool.max - p.used }}/{{ p.pool.max }}</strong>
                  <button type="button" class="btn" [attr.aria-label]="'Recuperar ' + p.pool.label" [disabled]="table.busy() || !p.used" (click)="setUsed(p.pool.id, p.used - 1)">+</button>
                  }</li>
              }
            </ul>
          }
          <ul class="list">
            @for (x of o.powers; track x.power.id) {
              <li><button type="button" [disabled]="!!x.blocked" (click)="a.choosePower(x.power)">
                <strong>{{ x.power.name }}</strong><span class="muted">{{ x.blocked ?? (x.power.cost > 1 && x.power.pool ? 'Custa ' + x.power.cost : costLabel[x.power.economy]) }}</span></button></li>
            }
          </ul>
        }
        @if (o.items.length) {
          <h3>Itens</h3>
          <ul class="list">
            @for (x of o.items; track x.key) {
              <li><button type="button" [disabled]="!!x.blocked" (click)="a.chooseItem(x)">
                <strong>{{ x.item.name }}{{ x.quantity > 1 ? ' ×' + x.quantity : '' }}</strong><span class="muted">{{ x.blocked ?? cures(x.item) }}</span></button></li>
            }
          </ul>
        }
        @if (token().slots.length) {
          <h3>Espaços de magia</h3>
          <ul class="slots">
            @for (s of token().slots; track s.level) {
              <li><span class="muted">{{ s.level }}º</span>
                @for (used of pips(s.max, s.used); track $index) {
                  <button type="button" [class.used]="used" [disabled]="table.busy()"
                          [attr.aria-label]="(used ? 'Recuperar' : 'Gastar') + ' espaço de ' + s.level + 'º nível'"
                          (click)="setSlots(s.level, s.used + (used ? -1 : 1))"></button>
                }
              </li>
            }
          </ul>
        }
        @if (o.spells.length) {
          <h3>Magias</h3>
          <ul class="list">
            @for (x of spells(); track x.spell.id) {
              @let s = x.spell;
              <li><button type="button" [disabled]="!!x.blocked" (click)="a.chooseSpell(s)">
                <strong>{{ s.name }}</strong><span class="muted">{{ x.blocked ?? level(s.level) + (s.concentration ? ', concentração' : '') }}</span></button></li>
            }
          </ul>
        }
        <h3>Outras ações</h3>
        <div class="row">
          @for (m of maneuvers(); track m.id) {
            <button type="button" class="btn" [title]="o.refusals[m.id] ?? m.hint" [disabled]="table.busy() || !!o.refusals[m.id]" (click)="act(m.id)">{{ m.label }}</button>
          }
        </div>
        @for (r of refusals(); track r) { <p class="muted">{{ r }}.</p> }
      } @else { <p class="muted">Carregando ações…</p> }
    } @else {
      <button type="button" class="btn quiet back" (click)="a.clear()">← Outras ações</button>
      <h3 class="title">{{ a.attack()?.name ?? a.spell()?.name ?? a.power()?.name ?? a.item()?.item?.name }}</h3>

      @if (a.item(); as x) {
        <p class="versus">Em <strong>{{ targetName() ?? token().name }}</strong></p>
        <p class="hint">Clique em quem está ao lado para usar nele.</p>
        <form class="dice" (submit)="$event.preventDefault(); useItem()">
          @if (x.item.healDice) {
            <label class="field"><span>Role {{ x.item.healDice }} e some os dados</span>
              <input type="number" name="heal" min="1" max="999" inputmode="numeric" [ngModel]="damage()" (ngModelChange)="damage.set($event)" /></label>
          }
          <button class="btn primary" [disabled]="table.busy() || (!!x.item.healDice && !damage())">Usar</button>
        </form>
        @if (x.item.healBonus) { <p class="muted">Cura. O sistema {{ x.item.healDice ? 'soma ' + signed(x.item.healBonus) : 'aplica ' + x.item.healBonus }}.</p> }
        <p class="text">{{ x.item.description }}</p>
      } @else {
      @if (a.spell(); as s) {
        <p class="muted">{{ level(s.level) }}. {{ s.castingTime }}. Alcance {{ s.range }}. {{ s.duration }}.</p>
        @if (s.level > 0 && token().slots.length && !a.roll()) {
          <div class="row">
            <label class="field slot"><span>Espaço usado</span>
              <select [ngModel]="a.slotLevel()" (ngModelChange)="a.setSlot(+$event)">
                @for (l of slotLevels(s); track l) { <option [value]="l">{{ l }}º nível</option> }
              </select></label>
            <label class="check"><input type="checkbox" [ngModel]="a.spendSlot()" (ngModelChange)="a.spendSlot.set($event)" /> Gastar espaço</label>
          </div>
        }
      }

      @if (a.power(); as w) {
        <p class="muted">{{ w.source }}. {{ costLabel[w.economy] }}@if (w.rangeM) {, alcance {{ num(w.rangeM) }} m}.</p>
        @if (w.note) { <p>{{ w.note }}</p> }
        @if (w.variableCost && w.pool) {
          <label class="field"><span>Quantos usos gastar</span>
            <input type="number" min="1" [max]="w.pool.max" [ngModel]="a.powerCost()" (ngModelChange)="$event > 0 && a.setPowerCost($event)" /></label>
        }
        @if (w.targets !== 'SELF') { <p class="hint">{{ w.targets === 'ONE' ? 'Clique no alvo no mapa.' : 'Clique nos alvos no mapa. Clique de novo para tirar.' }}</p> }
        @if (a.powerPreview(); as p) {
          @if (p.blocked && (w.targets === 'SELF' || p.targets.length)) { <p class="error" role="alert">{{ p.blocked }}.</p> }
          @if (w.saveAbility) { <p class="versus">Resistência de <strong>{{ w.saveAbility }}</strong>, CD <strong>{{ w.saveDc }}</strong>
            @if (w.halfOnSave) { <span class="muted">(metade se passar)</span> }</p> }
          @if (p.budget !== null) { <p>Reparta até <strong>{{ p.budget }}</strong> PV.</p> }
          <ul class="targets">
            @for (t of w.targets === 'SELF' && !w.saveAbility && p.budget === null ? [] : p.targets; track t.tokenId) {
              <li><span>{{ t.name }} @if (t.note) { <small class="muted">{{ t.note }}</small> }</span>
                @if (w.saveAbility && !t.autoFail) {
                  <label class="save"><span class="muted">d20 {{ signed(t.saveBonus ?? 0) }}</span>
                    <input type="number" min="1" max="20" inputmode="numeric" [attr.aria-label]="'d20 de ' + t.name" [ngModel]="saves()[t.tokenId]" (ngModelChange)="setSave(t.tokenId, $event)" /></label>
                }
                @if (p.budget !== null) {
                  <label class="save"><span class="muted">PV</span>
                    <input type="number" min="0" [max]="p.budget" inputmode="numeric" [attr.aria-label]="'PV para ' + t.name" [ngModel]="amounts()[t.tokenId]" (ngModelChange)="setAmount(t.tokenId, $event)" /></label>
                }
              </li>
            }
          </ul>
          <form class="dice" (submit)="$event.preventDefault(); usePower()">
            @if (w.dice) {
              <label class="field"><span>Role {{ w.dice }} e some os dados</span>
                <input type="number" name="power" min="0" max="999" inputmode="numeric" [ngModel]="damage()" (ngModelChange)="damage.set($event)" /></label>
            }
            <button class="btn primary" [disabled]="!powerReady() || table.busy()">Usar</button>
          </form>
          @if (w.amount !== 'NONE' && w.amount !== 'BUDGET' && w.amount !== 'FELL') {
            <p class="muted">@if (w.bonus) { O sistema {{ w.dice ? 'soma' : 'aplica' }} {{ w.dice ? signed(w.bonus) : w.bonus }}. } {{ w.amount === 'HEAL' ? 'Cura' : w.amount === 'TEMPORARY' ? 'PV temporários' : 'Dano: ' + (w.damageType ?? 'sem tipo') }}.</p>
          }
        }
      } @else if (a.isAttack()) {
        @let r = a.roll();
        @if (a.attackPreview(); as p) {
          <p class="versus"><strong>{{ targetName() }}</strong> <span class="muted">a {{ num(p.distanceM) }} m, CA {{ p.targetArmorClass }}</span></p>
          @if (p.reason) {
            <p class="error" role="alert">{{ p.reason }}.@if (p.reason === 'Fora de alcance') { Alcance: {{ p.rangeText }}. }</p>
          } @else if (r) {
            <p class="result" [class.crit]="r.critical">{{ r.critical ? 'Acerto crítico!' : 'Acertou!' }} <span class="muted">Total {{ r.total }}</span></p>
            <form class="dice" (submit)="$event.preventDefault(); applyDamage(r.parts)">
              @if (optional(r.parts).length) {
                <div class="riders" role="group" aria-label="Somar ao dano">
                  @for (x of optional(r.parts); track x.id) {
                    <button type="button" class="btn" [class.on]="a.riders().includes(x.id)" [attr.aria-pressed]="a.riders().includes(x.id)" (click)="a.toggleRider(x.id)">{{ x.label }}</button>
                  }
                </div>
              }
              @for (x of used(r.parts); track x.id) {
                <div class="part">
                  @if (x.dice) {
                    <label class="field"><span>{{ $first ? 'Role ' + x.dice + ' e some os dados' : x.label + ': role ' + x.dice }}</span>
                      <input type="number" [name]="x.id" min="0" max="999" inputmode="numeric" [autofocus]="$first"
                             [ngModel]="rolled()[x.id]" (ngModelChange)="setRolled(x.id, $event)" /></label>
                  } @else if (!$first) { <span>{{ x.label }}</span> }
                  <span class="muted">{{ x.bonus ? signed(x.bonus) : '' }} {{ x.type }}
                    @if (factor[x.factor] && a.forceFactor() === null) { <strong class="warn">{{ factor[x.factor] }}</strong> }</span>
                </div>
              }
              <label class="field"><span>Defesas do alvo</span>
                <select name="factor" [ngModel]="a.forceFactor()" (ngModelChange)="a.forceFactor.set($event)">
                  <option [ngValue]="null">Pela ficha</option><option [ngValue]="1">Dano normal</option><option [ngValue]="0.5">Metade</option>
                  <option [ngValue]="2">Dobro</option><option [ngValue]="0">Nenhum dano</option></select></label>
              <button class="btn primary" [disabled]="!rolledAll(r.parts) || table.busy()">Aplicar dano</button>
            </form>
          } @else {
            <div class="row" role="group" aria-label="Jogada">
              @for (m of modes; track m) {
                <button type="button" class="btn" [class.on]="p.mode === m" [attr.aria-pressed]="p.mode === m" (click)="a.setMode(m)">{{ modeLabel[m] }}</button>
              }
            </div>
            @if (p.notes.length) { <ul class="notes">@for (n of p.notes; track n) { <li>{{ n }}</li> }</ul> }
            <div class="row" role="group" aria-label="Cobertura do alvo">
              @for (c of covers; track c.id) {
                <button type="button" class="btn" [class.on]="a.cover() === c.id" [attr.aria-pressed]="a.cover() === c.id" (click)="a.setCover(c.id)">{{ c.label }}</button>
              }
            </div>
            <form class="dice" (submit)="$event.preventDefault(); roll(p.mode)">
              <label class="field"><span>{{ p.mode === 'NORMAL' ? 'd20' : '1º d20' }}</span>
                <input type="number" name="first" min="1" max="20" inputmode="numeric" [ngModel]="first()" (ngModelChange)="first.set($event)" /></label>
              @if (p.mode !== 'NORMAL') {
                <label class="field"><span>2º d20</span>
                  <input type="number" name="second" min="1" max="20" inputmode="numeric" [ngModel]="second()" (ngModelChange)="second.set($event)" /></label>
              }
              <button class="btn primary" [disabled]="!d20(first()) || (p.mode !== 'NORMAL' && !d20(second())) || table.busy()">Conferir</button>
            </form>
            <p class="muted">Digite o número do dado. O sistema soma {{ signed(p.bonus) }}.</p>
          }
        } @else { <p class="hint">Clique no alvo no mapa.</p> }
      } @else {
        @if (a.spellPreview(); as p) {
          @if (p.reason) { <p class="error" role="alert">{{ p.reason }}.</p> }
          @if (p.endsConcentration) { <p class="warn">Encerra a concentração em {{ p.endsConcentration }}.</p> }
          @if (p.saveAbility) {
            <p class="versus">Resistência de <strong>{{ p.saveAbility }}</strong>, CD <strong>{{ p.saveDc }}</strong>
              @if (p.halfOnSave) { <span class="muted">(metade se passar)</span> }</p>
          }
          @if (p.targets.length) {
            <ul class="targets">
              @for (t of p.targets; track t.tokenId) {
                <li [class.out]="a.excluded().includes(t.tokenId)">
                  <label class="check"><input type="checkbox" [checked]="!a.excluded().includes(t.tokenId)" (change)="a.toggleTarget(t.tokenId)" />
                    <span>{{ t.name }} @if (t.note) { <small class="muted">{{ t.note }}</small> }
                      @if (factor[t.factor] && !a.ignoreDefenses()) { <small class="warn">{{ factor[t.factor] }}</small> }</span></label>
                  @if (p.saveAbility && !t.autoFail) {
                    <label class="save"><span class="muted">d20 {{ signed(t.saveBonus ?? 0) }}</span>
                      <input type="number" min="1" max="20" inputmode="numeric" [attr.aria-label]="'d20 de ' + t.name"
                             [ngModel]="saves()[t.tokenId]" (ngModelChange)="setSave(t.tokenId, $event)" /></label>
                  }
                </li>
              }
            </ul>
            @if (resisted()) {
              <label class="check"><input type="checkbox" [checked]="a.ignoreDefenses()" (change)="a.ignoreDefenses.set(!a.ignoreDefenses())" /> Ignorar resistências e imunidades</label>
            }
          } @else { <p class="hint">Ninguém na área.</p> }
        }
        @if (a.hasArea() && !a.point()) { <p class="hint">Clique no mapa para fixar a área.</p> }
        @if (!a.hasArea()) { <p class="hint">Clique nos alvos no mapa. Clique de novo para tirar.</p> }
        <form class="dice" (submit)="$event.preventDefault(); cast()">
          @if (a.spellPreview()?.dice; as dice) {
            <label class="field"><span>Role {{ dice }} e some os dados</span>
              <input type="number" name="dice" min="0" max="999" inputmode="numeric" [ngModel]="damage()" (ngModelChange)="damage.set($event)" /></label>
          }
          <button class="btn primary" [disabled]="!ready() || table.busy()">Conjurar</button>
        </form>
        @if (a.spellPreview(); as p) {
          @if (!p.dice && p.diceBonus && !p.healing) { <p class="muted">Dano máximo, sem rolar: {{ p.diceBonus }}.</p> }
          @if (p.dice) {
            <p class="muted">@if (p.diceBonus) { O sistema soma {{ signed(p.diceBonus) }}. } {{ p.healing ? 'Cura' : 'Dano: ' + (p.damageType ?? 'ver descrição') }}.</p>
          }
        }
      }
      @if (a.spell(); as s) { <p class="text">{{ s.description }}</p> }
      }
    }
  `,
  styles: `
    :host { display: grid; gap: .7rem; }
    h3 { font-size: 1rem; color: var(--moon); margin-top: .3rem; }
    .title { font: 500 1.6rem/1.05 var(--display); color: var(--bone); margin: 0; }
    .back { justify-self: start; padding-left: 0; }
    ul { list-style: none; margin: 0; padding: 0; }
    .list { margin: 0 -1rem; }
    .list button { display: flex; justify-content: space-between; align-items: baseline; gap: .8rem; width: 100%; padding: .4rem 1rem; border: 0; background: none; text-align: left; cursor: pointer; }
    .tight button { padding-block: .15rem; }
    .economy { display: flex; flex-wrap: wrap; gap: .3rem 1.2rem; font-weight: 700; color: var(--moon); }
    .economy .spent { color: var(--ash); font-weight: 400; text-decoration: line-through; }
    .list button:disabled { cursor: not-allowed; }
    .list button:disabled strong { color: var(--ash); font-weight: 500; }
    .list button:hover:enabled { background: var(--raised); }
    .list button:focus-visible { outline-offset: -2px; }
    .list span { text-align: right; }
    .slots { display: grid; grid-template-columns: 1fr 1fr; gap: .3rem .8rem; }
    .slots li { display: flex; align-items: center; gap: .3rem; }
    .slots button { width: 1.5rem; height: 1.5rem; border: 2px solid var(--moon); border-radius: 50%; background: var(--moon); cursor: pointer; }
    .slots button.used { background: transparent; }
    .row, .dice { display: flex; flex-wrap: wrap; gap: .4rem; align-items: end; }
    .row .btn { flex: 1; padding-inline: .5rem; }
    .row .check { padding-bottom: .6rem; }
    .slot { flex: 1; }
    .dice .field { flex: 1; min-width: 5rem; }
    .dice input { font-size: 1.3rem; font-weight: 700; }
    .riders { display: flex; flex-wrap: wrap; gap: .4rem; width: 100%; }
    .riders .btn { white-space: normal; min-height: 2.2rem; }
    .part { display: flex; align-items: end; gap: .6rem; width: 100%; }
    .part > span:last-child { padding-bottom: .6rem; }
    .pools { display: grid; gap: .3rem; }
    .pools li { display: flex; align-items: center; gap: .4rem; }
    .pools li > span { flex: 1; }
    .pools small { display: block; line-height: 1; }
    .pools .btn { min-height: 2rem; padding: 0 .7rem; }
    .versus strong { font-size: 1.15rem; }
    .versus .muted, .result .muted { margin-left: .35rem; }
    .result { font-size: 1.3rem; font-weight: 700; color: var(--moon); }
    .result.crit { color: var(--blood-bright); }
    .result .muted { font-size: 1rem; font-weight: 400; }
    .notes { color: var(--moon); }
    .hint { color: var(--moon); font-weight: 500; }
    .warn { color: #f2b04e; }
    .outcome { padding: .5rem .7rem; border-radius: var(--radius); background: var(--raised); }
    .targets li { display: flex; justify-content: space-between; align-items: center; gap: .5rem; min-height: 2.9rem; }
    .targets small { display: block; font-size: .9rem; }
    .targets .out { opacity: .5; }
    .save { display: flex; align-items: center; gap: .4rem; white-space: nowrap; }
    .save input { width: 4rem; }
    .text { white-space: pre-line; border-top: 1px solid var(--line); padding-top: .7rem; }
  `,
})
export class ActionPanelComponent {
  readonly a = inject(ActionStore);
  readonly table = inject(TableStore);
  readonly token = input.required<Token>();

  readonly level = spellLevel;
  readonly modes: RollMode[] = ['DISADVANTAGE', 'NORMAL', 'ADVANTAGE'];
  readonly modeLabel = MODES;
  readonly costLabel = COSTS;
  readonly factor = FACTORS;
  readonly recovery = RECOVERY;
  readonly covers: { id: Cover; label: string }[] = [
    { id: 'NONE', label: 'Sem cobertura' }, { id: 'HALF', label: 'Meia' }, { id: 'THREE_QUARTERS', label: 'Três quartos' },
  ];

  readonly first = signal<number | null>(null);
  readonly second = signal<number | null>(null);
  readonly damage = signal<number | null>(null);
  readonly saves = signal<Record<string, number>>({});
  /** PV de cada alvo, quando o poder reparte cura. */
  readonly amounts = signal<Record<string, number>>({});
  /** Soma dos dados de cada parcela do dano. */
  readonly rolled = signal<Record<string, number | null>>({});

  readonly pools = computed(() => {
    const all = new Map<string, { pool: Pool; used: number }>();
    for (const { power, used } of this.a.options()?.powers ?? ([] as PowerOption[])) {
      if (power.pool && power.pool.max < 1000 && (power.pool.max > 1 || used)) {
        all.set(power.pool.id, { pool: power.pool, used });
      }
    }
    return [...all.values()];
  });
  readonly resisted = computed(() => this.a.spellPreview()?.targets.some((t) => FACTORS[t.factor]) ?? false);
  readonly powerReady = computed(() => {
    const p = this.a.powerPreview();
    const sum = Object.values(this.amounts()).reduce((x, y) => x + (y || 0), 0);
    return !!p && !p.blocked && (!p.power.dice || this.damage() !== null)
      && (p.budget === null || (sum > 0 && sum <= p.budget))
      && (!p.power.saveAbility || p.targets.every((t) => t.autoFail || this.d20(this.saves()[t.tokenId])));
  });

  readonly spells = computed(() => [...(this.a.options()?.spells ?? [])]
    .sort((x, y) => x.spell.level - y.spell.level || x.spell.name.localeCompare(y.spell.name)));
  /** O índice é o da lista do backend. */
  readonly groups = computed(() => {
    const all = (this.a.options()?.attacks ?? []).map((option, index) => ({ option, index }));
    return [
      { title: 'Ataques', items: all.filter((x) => x.option.economy === 'ACTION') },
      { title: 'Ação bônus', items: all.filter((x) => x.option.economy !== 'ACTION') },
    ].filter((g) => g.items.length).map((g) => {
      // O mesmo motivo para todos aparece uma vez só.
      const reasons = new Set(g.items.map((x) => x.option.blocked));
      return { ...g, blocked: g.items.length > 1 && reasons.size === 1 ? g.items[0].option.blocked : null };
    });
  });
  readonly maneuvers = computed(() => !this.table.inCombat() ? RESTS : this.a.options()?.turn?.actionUsed ? [...IN_COMBAT, EXTRA] : IN_COMBAT);
  /** Os motivos das manobras apagadas, cada um uma vez. */
  readonly refusals = computed(() =>
    [...new Set(this.maneuvers().map((m) => this.a.options()?.refusals[m.id]).filter((r): r is string => !!r))]);
  readonly targetName = computed(() => this.table.board()?.tokens.find((t) => t.id === this.a.targetId())?.name);
  readonly ready = computed(() => {
    const p = this.a.spellPreview();
    if (!p) {
      return !this.a.hasArea(); // magia sem alvo: só registra e gasta o espaço
    }
    return p.allowed && (!this.a.hasArea() || !!this.a.point())
      && (!p.dice || !this.a.affected().length || this.damage() !== null)
      && (!p.saveAbility || this.a.affected().every((t) => t.autoFail || this.d20(this.saves()[t.tokenId])));
  });

  constructor() {
    // Os campos são de uma jogada só: limpam quando ela é aplicada ou a ação muda.
    effect(() => {
      this.a.attempt();
      this.amounts.set({});
      this.rolled.set({});
      this.first.set(null);
      this.second.set(null);
      this.damage.set(null);
      this.saves.set({});
    });
  }

  d20(n: number | null | undefined): boolean {
    return Number.isInteger(n) && n! >= 1 && n! <= 20;
  }

  roll(mode: RollMode): void {
    if (this.d20(this.first()) && (mode === 'NORMAL' || this.d20(this.second()))) {
      this.a.rollAttack(mode === 'NORMAL' ? [this.first()!] : [this.first()!, this.second()!]);
    }
  }

  cast(): void {
    if (this.ready()) {
      this.a.cast(this.saves(), this.damage());
    }
  }

  useItem(): void {
    if (!this.a.item()!.item.healDice || this.damage()) {
      this.a.useItem(this.damage());
    }
  }

  cures(i: Item): string {
    return i.healDice ? `Cura ${i.healDice}${i.healBonus ? this.signed(i.healBonus) : ''}` : i.healBonus ? `Cura ${i.healBonus}` : 'Gasta ao usar';
  }

  optional(parts: DamagePart[]): DamagePart[] {
    return parts.filter((p) => p.optional);
  }

  used(parts: DamagePart[]): DamagePart[] {
    return parts.filter((p) => !p.optional || this.a.riders().includes(p.id));
  }

  rolledAll(parts: DamagePart[]): boolean {
    return this.used(parts).every((p) => !p.dice || typeof this.rolled()[p.id] === 'number');
  }

  applyDamage(parts: DamagePart[]): void {
    if (this.rolledAll(parts)) {
      const [weapon, ...extra] = this.used(parts);
      this.a.applyDamage(this.rolled()[weapon.id] ?? 0, Object.fromEntries(extra.map((p) => [p.id, this.rolled()[p.id] ?? 0])));
    }
  }

  setRolled(id: string, value: number | null): void {
    this.rolled.update((r) => ({ ...r, [id]: value }));
  }

  usePower(): void {
    if (this.powerReady()) {
      this.a.usePower(this.damage(), this.amounts(), this.saves());
    }
  }

  setAmount(id: string, value: number): void {
    this.amounts.update((s) => ({ ...s, [id]: value || 0 }));
  }

  adopt(creature: string): void {
    this.table.run((api, scene) => api.adoptCreature(scene, this.token().id, creature));
  }

  tokenName(id: string): string {
    return this.table.board()?.tokens.find((t) => t.id === id)?.name ?? '';
  }

  setUsed(pool: string, used: number): void {
    this.table.run((api, scene) => api.setResource(scene, this.token().id, pool, used));
  }

  setSave(id: string, value: number): void {
    this.saves.update((s) => ({ ...s, [id]: value }));
  }

  slotLevels(spell: Spell): number[] {
    return Array.from({ length: 10 - spell.level }, (_, i) => spell.level + i);
  }

  pips(max: number, used: number): boolean[] {
    return Array.from({ length: max }, (_, i) => i >= max - used);
  }

  setSlots(level: number, used: number): void {
    this.table.run((api, scene) => api.setSlots(scene, this.token().id, level, used));
  }

  act(action: TurnAction): void {
    this.table.run((api, scene) => api.turnAction(scene, this.token().id, action),
      (b) => this.a.outcome.set(b.chronicle[0]?.message ?? ''));
  }

  summary(x: Attack): string {
    return `${this.signed(x.attackBonus)}, ${damageText(x)}`;
  }

  signed(n: number): string {
    return n < 0 ? `−${-n}` : `+${n}`;
  }

  num(n: number): string {
    return n.toLocaleString('pt-BR');
  }
}
