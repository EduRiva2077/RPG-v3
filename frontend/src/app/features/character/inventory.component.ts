import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { catchError, of } from 'rxjs';
import { Coins, InventoryEntry, Pack } from '../../core/character.models';
import { Compendium, plain, signed } from '../../core/compendium';
import { ITEM_TYPES, Item } from '../../core/models';

const COINS: { key: keyof Coins; label: string }[] = [
  { key: 'copper', label: 'Cobre' }, { key: 'silver', label: 'Prata' }, { key: 'electrum', label: 'Electro' }, { key: 'gold', label: 'Ouro' },
  { key: 'platinum', label: 'Platina' },
];

/** A mochila: mostra e emite intenções. Peso, limites e recusas chegam prontos em pack; quem usa decide como salvar. */
@Component({
  selector: 'tebm-inventory',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="find">
      <label class="field"><span>Adicionar item</span>
        <input type="search" autocomplete="off" placeholder="Poção de cura, corda, anel…" [value]="query()" (input)="query.set($any($event.target).value)"
               (keydown.enter)="$event.preventDefault(); matches()[0] && take(matches()[0])" /></label>
      <button type="button" class="btn" (click)="create.emit()">Criar item próprio</button>
    </div>
    @if (matches().length) {
      <ul class="matches">
        @for (i of matches(); track i.id) {
          <li><button type="button" [disabled]="busy()" (click)="take(i)"><span>{{ i.name }}</span><span class="muted">{{ about(i) }}</span></button></li>
        }
      </ul>
    } @else if (query().trim()) { <p class="muted">Nada com esse nome.</p> }

    <ul class="items">
      @for (e of entries(); track e.key) {
        @let st = status().get(e.key);
        <li [class.active]="st?.active">
          <div class="line">
            <button type="button" class="name" [attr.aria-expanded]="openKey() === e.key" (click)="openKey.set(openKey() === e.key ? null : e.key)">
              <strong>{{ e.item.name }}{{ e.quantity > 1 ? ' ×' + e.quantity : '' }}</strong><small class="muted">{{ about(e.item) }}</small></button>
            @if (st?.equippable) {
              <button type="button" class="btn" [class.on]="e.equipped" [attr.aria-pressed]="e.equipped" [title]="st?.equipRefusal ?? ''"
                      [disabled]="busy() || (!e.equipped && !!st?.equipRefusal)" (click)="change(e, { equipped: !e.equipped })">{{ e.equipped ? 'Equipado' : 'Equipar' }}</button>
            }
            @if (e.item.attunement) {
              <button type="button" class="btn" [class.on]="e.attuned" [attr.aria-pressed]="e.attuned" [title]="st?.attuneRefusal ?? ''"
                      [disabled]="busy() || (!e.attuned && !!st?.attuneRefusal)" (click)="change(e, { attuned: !e.attuned })">{{ e.attuned ? 'Sintonizado' : 'Sintonizar' }}</button>
            }
          </div>
          @if (st?.equippable && !e.equipped && st?.equipRefusal) { <p class="muted">{{ st?.equipRefusal }}.</p> }
          @if (e.item.attunement && !e.attuned && st?.attuneRefusal) { <p class="muted">{{ st?.attuneRefusal }}.</p> }
          @if (openKey() === e.key) {
            <div class="more">
              @if (effects(e.item); as x) { <p class="gives">{{ x }}</p> }
              @if (e.item.description) { <p class="text">{{ e.item.description }}</p> }
              <div class="tools">
                <label class="field"><span>Quantidade</span><input type="number" min="1" max="9999" [value]="e.quantity" (change)="setQuantity(e, $event)" /></label>
                <label class="field notes"><span>Anotação</span><input maxlength="500" [value]="e.notes ?? ''" (change)="change(e, { notes: $any($event.target).value.trim() || null })" /></label>
              </div>
              <div class="tools">
                @if (companions().length) {
                  <select aria-label="Entregar a quem" [disabled]="busy()" (change)="give(e, $event)"><option value="">Entregar 1 a…</option>
                    @for (c of companions(); track c.id) { <option [value]="c.id">{{ c.name }}</option> }</select>
                }
                @if (canShow()) { <button type="button" class="btn" [disabled]="busy()" (click)="shown.emit(e.item)">Mostrar aos jogadores</button> }
                <button type="button" class="btn quiet" [disabled]="busy()" (click)="removed.emit(e.key)">Tirar da mochila</button>
              </div>
            </div>
          }
        </li>
      } @empty { <li class="muted">A mochila está vazia.</li> }
    </ul>

    <div class="coins" role="group" aria-label="Moedas">
      @for (c of coinKinds; track c.key) {
        <label class="field"><span>{{ c.label }}</span><input type="number" min="0" max="9999999" [value]="coins()[c.key]" (change)="setCoins(c.key, $event)" /></label>
      }
    </div>
    @if (pack(); as p) {
      <p class="muted">Carrega <strong [class.error]="p.overloaded">{{ num(p.weightKg) }}</strong> de {{ num(p.capacityKg) }} kg.
        @if (p.overloaded) { <span class="error">Acima da capacidade.</span> }
        Sintonia: {{ p.attuned }} de {{ p.attunementLimit }}.</p>
    }
  `,
  styles: `
    :host { display: grid; gap: .8rem; min-width: 0; }
    ul { list-style: none; margin: 0; padding: 0; }
    .find { display: flex; flex-wrap: wrap; gap: .5rem; align-items: end; }
    .find .field { flex: 1 1 13rem; }
    .matches { border: 1px solid var(--line); border-radius: var(--radius); }
    .matches button { display: flex; justify-content: space-between; gap: .6rem; width: 100%; padding: .35rem .65rem; border: 0; background: none; text-align: left; cursor: pointer; }
    .matches button:hover:enabled { background: var(--raised); }
    .matches .muted { text-align: right; }
    .items > li { padding: .4rem 0; border-bottom: 1px solid var(--line); }
    .line { display: flex; flex-wrap: wrap; align-items: center; gap: .4rem; }
    .name { flex: 1 1 9rem; min-width: 0; display: grid; padding: .1rem 0; border: 0; background: none; text-align: left; cursor: pointer; line-height: 1.2; overflow-wrap: anywhere; }
    .name:hover strong, .active .name strong { color: var(--moon); }
    .line .btn { min-height: 2.1rem; padding: 0 .7rem; }
    .more { display: grid; gap: .6rem; padding: .5rem 0 .3rem; }
    .gives { color: var(--moon); }
    .text { white-space: pre-line; color: var(--ash); max-height: 18rem; overflow: auto; }
    .tools { display: flex; flex-wrap: wrap; gap: .5rem; align-items: end; }
    .tools .field { width: 6.5rem; }
    .tools .notes { flex: 1 1 10rem; }
    .tools select { width: auto; }
    .coins { display: grid; grid-template-columns: repeat(auto-fit, minmax(4.6rem, 1fr)); gap: .5rem; }
  `,
})
export class InventoryComponent {
  readonly entries = input.required<InventoryEntry[]>();
  readonly coins = input.required<Coins>();
  readonly pack = input<Pack | null>(null);
  /** Itens da forja, antes dos do livro na busca. */
  readonly own = input<Item[]>([]);
  readonly companions = input<{ id: string; name: string }[]>([]);
  readonly canShow = input(false);
  readonly busy = input(false);

  readonly added = output<Item>();
  readonly changed = output<InventoryEntry>();
  readonly removed = output<string>();
  readonly given = output<{ key: string; to: string }>();
  readonly coinsChanged = output<Coins>();
  readonly shown = output<Item>();
  readonly create = output<void>();

  readonly coinKinds = COINS;
  readonly query = signal('');
  readonly openKey = signal<string | null>(null);
  private readonly book = toSignal(inject(Compendium).items.pipe(catchError(() => of([]))), { initialValue: [] });
  readonly status = computed(() => new Map((this.pack()?.items ?? []).map((s) => [s.key, s])));
  readonly matches = computed(() => {
    const q = plain(this.query().trim());
    if (!q) {
      return [];
    }
    const found = [...this.own(), ...this.book()].filter((i) => plain(i.name).includes(q));
    // Quem começa pelo que foi digitado vem antes.
    return found.sort((a, b) => Number(plain(b.name).startsWith(q)) - Number(plain(a.name).startsWith(q))).slice(0, 8);
  });

  take(item: Item): void {
    this.query.set('');
    this.added.emit(item);
  }

  change(e: InventoryEntry, patch: Partial<InventoryEntry>): void {
    this.changed.emit({ ...e, ...patch });
  }

  setQuantity(e: InventoryEntry, event: Event): void {
    const field = event.target as HTMLInputElement;
    const quantity = Math.min(9999, Math.max(1, Math.round(field.valueAsNumber) || 1));
    field.value = String(quantity);
    this.change(e, { quantity });
  }

  setCoins(key: keyof Coins, event: Event): void {
    const field = event.target as HTMLInputElement;
    const amount = Math.min(9999999, Math.max(0, Math.round(field.valueAsNumber) || 0));
    field.value = String(amount);
    this.coinsChanged.emit({ ...this.coins(), [key]: amount });
  }

  give(e: InventoryEntry, event: Event): void {
    const field = event.target as HTMLSelectElement;
    const to = field.value;
    field.value = '';
    if (to) {
      this.given.emit({ key: e.key, to });
    }
  }

  about(i: Item): string {
    return [i.type === 'EQUIPAMENTO' ? '' : ITEM_TYPES[i.type], i.rarity, i.weightKg ? `${this.num(i.weightKg)} kg` : '', i.price].filter(Boolean).join(', ');
  }

  /** O que o sistema já aplica sozinho; o resto está na descrição. */
  effects(i: Item): string {
    return [
      i.armor ? `CA base ${i.armor.base}` : '', i.armorClassBonus ? `CA ${signed(i.armorClassBonus)}` : '', i.saveBonus ? `resistências ${signed(i.saveBonus)}` : '',
      i.speedBonusM ? `deslocamento ${signed(i.speedBonusM)} m` : '', ...Object.entries(i.minimumAbilities).map(([a, n]) => `${a} vira ${n}`),
      i.defenses.resist.length ? `resiste a ${i.defenses.resist.join(', ')}` : '', i.defenses.immune.length ? `imune a ${i.defenses.immune.join(', ')}` : '',
      i.healDice || i.healBonus ? `cura ${[i.healDice, i.healBonus || null].filter(Boolean).join(' + ')}` : '',
    ].filter(Boolean).join('; ');
  }

  num(n: number): string {
    return n.toLocaleString('pt-BR', { maximumFractionDigits: 2 });
  }
}
