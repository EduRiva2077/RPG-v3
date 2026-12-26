import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ControlContainer, FormsModule, NgForm } from '@angular/forms';
import { catchError, of } from 'rxjs';
import { Casting, CustomFeature, Forge } from './character.models';
import { ABILITY_CODES, Compendium } from './compendium';
import { DefensesFormComponent } from './defenses-form.component';
import { ITEM_TYPES, ItemType } from './models';
import { OwnDrafts, OwnKind, newFeature } from './own-content';
import { Option, PickerComponent } from './picker.component';

const RARITIES = ['Comum', 'Incomum', 'Raro', 'Muito raro', 'Lendário', 'Artefato'];
const CASTINGS: { id: Casting; label: string }[] = [
  { id: 'NONE', label: 'Não conjura' }, { id: 'FULL', label: 'Completa, como o mago' }, { id: 'HALF', label: 'Meia, como o paladino' },
  { id: 'THIRD', label: 'Um terço' }, { id: 'PACT', label: 'De pacto, como o bruxo' },
];

/** Campos de item, raça, classe, subclasse e antecedente próprios, no molde do livro. Escreve direto no objeto recebido. */
@Component({
  selector: 'tebm-own-form',
  imports: [DefensesFormComponent, FormsModule, NgTemplateOutlet, PickerComponent],
  viewProviders: [{ provide: ControlContainer, useExisting: NgForm }],
  changeDetection: ChangeDetectionStrategy.Default,
  template: `
    <label class="field"><span>Nome</span><input name="oname" required maxlength="80" autocomplete="off" [(ngModel)]="draft().name" /></label>
    @switch (kind()) {
      @case ('items') {
        @let i = item;
        <div class="grid">
          <label class="field"><span>Tipo</span>
            <select name="otype" [ngModel]="i.type" (ngModelChange)="setType($event)">@for (t of types; track t.id) { <option [value]="t.id">{{ t.label }}</option> }</select></label>
          <label class="field"><span>Raridade</span>
            <select name="orarity" [(ngModel)]="i.rarity"><option [ngValue]="null">Comum, não mágico</option>
              @for (r of rarities; track r) { <option [ngValue]="r">{{ r }}</option> }</select></label>
          <label class="field"><span>Peso (kg)</span><input type="number" name="oweight" required min="0" max="1000" step="any" [(ngModel)]="i.weightKg" /></label>
          <label class="field"><span>Preço</span><input name="oprice" maxlength="30" placeholder="50 po" [(ngModel)]="i.price" /></label>
          @if (i.type === 'ARMA') {
            <label class="field"><span>Qual arma é</span>
              <select name="oweapon" required [(ngModel)]="i.weaponId"><option [ngValue]="null" disabled>Escolha</option>
                @for (w of weapons(); track w.id) { <option [ngValue]="w.id">{{ w.label }}</option> }</select></label>
          }
          @if (i.type === 'ARMADURA' && i.armor; as a) {
            <label class="field"><span>Armadura</span>
              <select name="oarmor" [(ngModel)]="a.type"><option value="ARMADURA_LEVE">Leve (até CA 12)</option><option value="ARMADURA_MEDIA">Média (até CA 15)</option><option value="ARMADURA_PESADA">Pesada (até CA 18)</option></select></label>
            <label class="field"><span>CA base</span><input type="number" name="obase" required min="10" [max]="a.type === 'ARMADURA_LEVE' ? 12 : a.type === 'ARMADURA_MEDIA' ? 15 : 18" [(ngModel)]="a.base" /></label>
            <label class="field"><span>Força mínima</span><input type="number" name="ostr" required min="0" max="20" [(ngModel)]="a.minStrength" /></label>
          }
        </div>
        <label class="check"><input type="checkbox" name="oconsumable" [(ngModel)]="i.consumable" /> Gasto ao usar</label>
        @if (i.consumable) {
          <div class="grid">
            <label class="field"><span>Cura</span><input name="oheal" [pattern]="dice" placeholder="2d4" [(ngModel)]="i.healDice" /></label>
            <label class="field"><span>Cura fixa</span><input type="number" name="ohealfix" required min="0" max="200" [(ngModel)]="i.healBonus" /></label>
          </div>
        } @else {
          <label class="check"><input type="checkbox" name="oattune" [(ngModel)]="i.attunement" /> Exige sintonização</label>
          <div class="grid">
            <label class="field"><span>Bônus na CA</span><input type="number" name="oac" required min="0" max="3" [(ngModel)]="i.armorClassBonus" /></label>
            <label class="field"><span>Bônus em resistências</span><input type="number" name="osave" required min="0" max="3" [(ngModel)]="i.saveBonus" /></label>
            <label class="field"><span>Deslocamento a mais (m)</span><input type="number" name="ospeed" required min="0" max="9" step="any" [(ngModel)]="i.speedBonusM" /></label>
            <label class="field"><span>Poder que concede</span>
              <select name="opower" [(ngModel)]="i.powerId"><option [ngValue]="null">Nenhum</option>
                @for (p of forge().powers; track p.id) { <option [ngValue]="p.id">{{ p.name }}</option> }</select></label>
          </div>
          <fieldset>
            <legend>Habilidade passa a ser pelo menos</legend>
            <div class="six">@for (a of abilities; track a) {
              <label class="field"><span>{{ a }}</span><input type="number" [name]="'omin' + a" min="10" max="30" [(ngModel)]="i.minimumAbilities[a]" /></label> }</div>
          </fieldset>
          <tebm-defenses-form [value]="i.defenses" (valueChange)="i.defenses = $event" />
        }
      }
      @case ('races') {
        @let r = race;
        <div class="grid">
          <label class="field"><span>Tamanho</span><select name="osize" [(ngModel)]="r.size"><option value="SMALL">Pequeno</option><option value="MEDIUM">Médio</option></select></label>
          <label class="field"><span>Deslocamento (m)</span><input type="number" name="ospeed" required min="1.5" max="18" step="any" [(ngModel)]="r.speedM" /></label>
          <label class="check"><input type="checkbox" name="ohp" [ngModel]="r.hitPointsPerLevel > 0" (ngModelChange)="r.hitPointsPerLevel = $event ? 1 : 0" /> +1 PV por nível</label>
        </div>
        <fieldset>
          <legend>Aumentos de habilidade <span class="muted">até 4 pontos somados, ou 1 em cada</span></legend>
          <div class="six">@for (a of abilities; track a) {
            <label class="field"><span>{{ a }}</span><select [name]="'oinc' + a" [ngModel]="r.increases[a] || 0" (ngModelChange)="r.increases[a] = $event">
              <option [ngValue]="0">0</option><option [ngValue]="1">+1</option><option [ngValue]="2">+2</option></select></label> }</div>
        </fieldset>
        <ng-container [ngTemplateOutlet]="training" [ngTemplateOutletContext]="{ $implicit: r }" />
        <tebm-picker label="Armas da raça" placeholder="Arco longo…" [options]="weapons()" [value]="r.weapons" (valueChange)="r.weapons = $event" />
        <tebm-defenses-form [value]="r.defenses" (valueChange)="r.defenses = $event" />
        <ng-container [ngTemplateOutlet]="features" [ngTemplateOutletContext]="{ $implicit: r }" />
      }
      @case ('classes') {
        @let c = type;
        <div class="grid">
          <label class="field"><span>Conjuração</span>
            <select name="ocast" [ngModel]="c.casting" (ngModelChange)="setCasting($event)">@for (x of castings; track x.id) { <option [value]="x.id">{{ x.label }}</option> }</select></label>
          <label class="field"><span>Dado de vida</span>
            <select name="odie" [(ngModel)]="c.hitDie">@for (n of hitDice(); track n) { <option [ngValue]="n">d{{ n }}</option> }</select></label>
          <label class="field"><span>Resistência forte</span>
            <select name="osave0" [(ngModel)]="c.saves[0]"><option>DES</option><option>CON</option><option>SAB</option></select></label>
          <label class="field"><span>Resistência fraca</span>
            <select name="osave1" [(ngModel)]="c.saves[1]"><option>FOR</option><option>INT</option><option>CAR</option></select></label>
          <label class="field"><span>Habilidade principal</span>
            <select name="omain0" [(ngModel)]="c.primary[0]">@for (a of abilities; track a) { <option [disabled]="a === c.primary[1]">{{ a }}</option> }</select></label>
          <label class="field"><span>Segunda principal</span>
            <select name="omain1" [ngModel]="c.primary[1] || null" (ngModelChange)="c.primary = $event ? [c.primary[0], $event] : [c.primary[0]]"><option [ngValue]="null">Nenhuma</option>
              @for (a of abilities; track a) { <option [ngValue]="a" [disabled]="a === c.primary[0]">{{ a }}</option> }</select></label>
          <label class="field"><span>Perícias que escolhe</span><select name="oskills" [(ngModel)]="c.skillChoices">@for (n of [2, 3, 4]; track n) { <option [ngValue]="n">{{ n }}</option> }</select></label>
        </div>
        @if (c.casting !== 'NONE') {
          <div class="grid">
            <label class="field"><span>Conjura com</span><select name="ocastwith" required [(ngModel)]="c.spellAbility"><option>INT</option><option>SAB</option><option>CAR</option></select></label>
            <label class="field"><span>Lista de magias</span>
              <select name="olist" [(ngModel)]="c.spellList"><option [ngValue]="null">Só as da forja marcadas para ela</option>
                @for (x of casters(); track x) { <option [ngValue]="x">A mesma de {{ x }}</option> }</select></label>
            <label class="check"><input type="checkbox" name="oprep" [(ngModel)]="c.prepares" /> Prepara magias por dia</label>
          </div>
        }
        @if (attacksAllowed()) {
          <fieldset>
            <legend>Ataque Extra <span class="muted">níveis em que ganha mais um, a partir do 5º</span></legend>
            <div class="six">@for (n of attackSlots(); track n) {
              <label class="field"><span>{{ n + 1 }}º</span><input type="number" [name]="'oextra' + n" min="5" max="20" placeholder="Não" [ngModel]="c.extraAttacks[n] || null" (ngModelChange)="setExtra(n, $event)" [ngModelOptions]="{ updateOn: 'blur' }" /></label> }</div>
          </fieldset>
        }
        <ng-container [ngTemplateOutlet]="training" [ngTemplateOutletContext]="{ $implicit: c }" />
        <tebm-picker label="Armas específicas" placeholder="Rapieira…" [options]="weapons()" [value]="c.weapons" (valueChange)="c.weapons = $event" />
        <p class="muted">Aumento de habilidade no 4º, 8º, 12º, 16º e 19º nível, como no livro.</p>
        <ng-container [ngTemplateOutlet]="features" [ngTemplateOutletContext]="{ $implicit: c }" />
      }
      @case ('subclasses') {
        @let s = subclass;
        <label class="field"><span>De qual classe</span>
          <select name="oof" required [(ngModel)]="s.ofClass"><option value="" disabled>Escolha</option>
            @for (x of classNames(); track x) { <option [value]="x">{{ x }}</option> }</select></label>
        <ng-container [ngTemplateOutlet]="training" [ngTemplateOutletContext]="{ $implicit: s }" />
        <ng-container [ngTemplateOutlet]="features" [ngTemplateOutletContext]="{ $implicit: s }" />
      }
      @case ('backgrounds') {
        @let b = background;
        <fieldset>
          <legend>Perícias <span class="muted">escolha 2</span></legend>
          <div class="checks">@for (k of options()?.skills; track k.id) {
            <label class="check"><input type="checkbox" [checked]="b.skills.includes(k.id)" [disabled]="b.skills.length > 1 && !b.skills.includes(k.id)" (change)="b.skills = toggled(b.skills, k.id)" /> {{ k.label }}</label> }</div>
        </fieldset>
        <label class="field"><span>Idiomas e ferramentas</span><input name="otools" maxlength="300" [(ngModel)]="b.tools" /></label>
        <label class="field"><span>Característica</span><input name="ofeature" maxlength="80" placeholder="Abrigo dos fiéis" [(ngModel)]="b.feature" /></label>
      }
    }
    <label class="field"><span>Descrição</span><textarea name="odesc" [maxlength]="kind() === 'backgrounds' ? 2000 : 4000" rows="3" [(ngModel)]="draft().description"></textarea></label>

    <ng-template #training let-x>
      <fieldset>
        <legend>Proficiências</legend>
        <div class="checks">@for (p of options()?.proficiencies; track p.id) {
          <label class="check"><input type="checkbox" [checked]="x.proficiencies.includes(p.id)" (change)="x.proficiencies = toggled(x.proficiencies, p.id)" /> {{ p.label }}</label> }</div>
      </fieldset>
    </ng-template>

    <ng-template #features let-x>
      <fieldset>
        <legend>Características</legend>
        @for (t of x.features; track t) {
          <div class="feature">
            <label class="field"><span>Nível</span><input type="number" [name]="'ofl' + $index" required min="1" max="20" [(ngModel)]="t.level" /></label>
            <label class="field"><span>Nome</span><input [name]="'oft' + $index" required maxlength="80" autocomplete="off" [(ngModel)]="t.title" /></label>
            <label class="field"><span>Poder que concede</span>
              <select [name]="'ofp' + $index" [(ngModel)]="t.powerId"><option [ngValue]="null">Só o texto</option>
                @for (p of forge().powers; track p.id) { <option [ngValue]="p.id">{{ p.name }}</option> }</select></label>
            <button type="button" class="btn quiet" [attr.aria-label]="'Tirar ' + (t.title || 'característica')" (click)="x.features.splice($index, 1)">✕</button>
            <textarea [name]="'ofx' + $index" rows="2" maxlength="2000" [attr.aria-label]="'Texto de ' + (t.title || 'característica')" [(ngModel)]="t.text"></textarea>
          </div>
        }
        <button type="button" class="btn" [disabled]="x.features.length > 19" (click)="add(x.features)">Adicionar característica</button>
      </fieldset>
    </ng-template>
  `,
  styles: `
    :host { display: grid; gap: .9rem; min-width: 0; }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(11.5rem, 1fr)); gap: .7rem; align-items: end; }
    .grid .check { min-height: 2.5rem; }
    .six { display: grid; grid-template-columns: repeat(auto-fit, minmax(4.6rem, 1fr)); gap: .5rem; }
    .checks { display: grid; grid-template-columns: repeat(auto-fill, minmax(10.5rem, 1fr)); gap: .3rem .7rem; }
    .checks .check { min-height: 2rem; }
    fieldset { display: grid; gap: .6rem; border: 0; margin: 0; padding: 0; min-width: 0; }
    legend { padding: 0 0 .35rem; color: var(--moon); font-weight: 500; }
    legend .muted { font-weight: 400; margin-left: .3rem; }
    .feature { display: grid; grid-template-columns: 4.5rem minmax(0, 1.4fr) minmax(0, 1fr) auto; gap: .4rem; align-items: end; padding-bottom: .7rem; border-bottom: 1px solid var(--line); }
    .feature textarea { grid-column: 1 / -1; min-height: 3.6rem; }
    .feature .btn { padding-inline: .6rem; }
  `,
})
export class OwnFormComponent {
  private readonly compendium = inject(Compendium);
  readonly kind = input.required<OwnKind>();
  readonly draft = input.required<OwnDrafts[OwnKind]>();
  readonly forge = input.required<Forge>();

  readonly abilities = ABILITY_CODES;
  readonly rarities = RARITIES;
  readonly castings = CASTINGS;
  readonly types = (Object.entries(ITEM_TYPES) as [ItemType, string][]).map(([id, label]) => ({ id, label }));
  readonly dice = '\\d{1,2}d\\d{1,3}';
  readonly options = toSignal(this.compendium.sheetOptions.pipe(catchError(() => of(null))), { initialValue: null });
  private readonly bookWeapons = toSignal(this.compendium.weapons.pipe(catchError(() => of([]))), { initialValue: [] });
  private readonly bookClasses = toSignal(this.compendium.classes.pipe(catchError(() => of([]))), { initialValue: [] });
  readonly weapons = computed<Option[]>(() => [...this.forge().weapons, ...this.bookWeapons()].map((w) => ({ id: w.id, label: w.name, hint: `${w.dice} ${w.damageType}` })));
  readonly classNames = computed(() => [...this.forge().classes.map((c) => c.name), ...this.bookClasses().map((c) => c.label)]);
  readonly casters = computed(() => this.bookClasses().filter((c) => c.caster).map((c) => c.label));

  /** kind decide qual dos cinco é; o template só lê o que combina com ele. */
  get item(): OwnDrafts['items'] { return this.draft() as OwnDrafts['items']; }
  get race(): OwnDrafts['races'] { return this.draft() as OwnDrafts['races']; }
  get type(): OwnDrafts['classes'] { return this.draft() as OwnDrafts['classes']; }
  get subclass(): OwnDrafts['subclasses'] { return this.draft() as OwnDrafts['subclasses']; }
  get background(): OwnDrafts['backgrounds'] { return this.draft() as OwnDrafts['backgrounds']; }

  setType(type: ItemType): void {
    this.item.type = type;
    this.item.armor = type === 'ARMADURA' ? (this.item.armor ?? { type: 'ARMADURA_LEVE', base: 11, minStrength: 0 }) : null;
    this.item.consumable = type === 'POCAO' || type === 'PERGAMINHO';
  }

  /** O molde do livro: quanto mais magia, menor o dado de vida e menos Ataque Extra. */
  setCasting(casting: Casting): void {
    this.type.casting = casting;
    this.type.spellAbility = casting === 'NONE' ? null : (this.type.spellAbility ?? 'INT');
    this.type.hitDie = Math.min(this.type.hitDie, this.hitDice().at(-1)!);
    this.type.extraAttacks = this.type.extraAttacks.slice(0, this.attackSlots().length);
  }

  hitDice(): number[] {
    return { NONE: [6, 8, 10, 12], FULL: [6, 8], PACT: [6, 8], HALF: [6, 8, 10], THIRD: [6, 8, 10] }[this.type.casting];
  }

  attackSlots(): number[] {
    return { NONE: [0, 1, 2], FULL: [], PACT: [], HALF: [0], THIRD: [0] }[this.type.casting];
  }

  attacksAllowed(): boolean {
    return this.attackSlots().length > 0;
  }

  setExtra(index: number, level: number | null): void {
    const levels = [...this.type.extraAttacks];
    if (level) {
      levels[index] = level;
    } else {
      levels.splice(index, 1);
    }
    this.type.extraAttacks = [...new Set(levels.filter(Boolean))].sort((a, b) => a - b);
  }

  toggled(list: string[], id: string): string[] {
    return list.includes(id) ? list.filter((x) => x !== id) : [...list, id];
  }

  add(features: CustomFeature[]): void {
    features.push(newFeature());
  }
}
