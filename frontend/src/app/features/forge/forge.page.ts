import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { catchError, of } from 'rxjs';
import { Api, errorMessage } from '../../core/api';
import {
  CustomAttack, CustomAttackRequest, CustomSpellRequest, Forge, ForgeKind, WeaponRequest,
} from '../../core/character.models';
import { ABILITY_CODES, Compendium, damageText, signed, spellLevel } from '../../core/compendium';
import { Shape, Spell, Weapon } from '../../core/models';

const KINDS: { id: ForgeKind; label: string; one: string; hint: string }[] = [
  { id: 'weapons', label: 'Armas', one: 'arma', hint: 'Entram na escolha de armas das fichas, com proficiência conferida.' },
  { id: 'spells', label: 'Magias', one: 'magia', hint: 'Entram na escolha de magias das classes marcadas, com área, resistência e dano na mesa.' },
  { id: 'attacks', label: 'Ataques', one: 'ataque', hint: 'Golpes próprios: sopros, investidas, poderes de item ou de classe.' },
];

const SHAPES: { id: Shape; label: string }[] = [
  { id: 'SPHERE', label: 'Esfera (raio)' }, { id: 'CONE', label: 'Cone' }, { id: 'CUBE', label: 'Cubo' },
  { id: 'LINE', label: 'Linha' }, { id: 'CYLINDER', label: 'Cilindro (raio)' },
];

const newWeapon = (): WeaponRequest => ({
  name: '', martial: false, ranged: false, dice: '1d6', damageType: 'cortante', finesse: false, light: false, heavy: false,
  twoHanded: false, loading: false, reach: false, versatileDice: null, rangeM: null, longRangeM: null, magicBonus: 0,
  extraDice: null, extraDamageType: null, classes: [],
});
const newSpell = (): CustomSpellRequest => ({
  name: '', level: 1, school: 'Evocação', castingTime: '1 ação', rangeM: 18, components: 'V, S', duration: 'Instantânea',
  concentration: false, classes: [], shape: null, sizeM: null, saveAbility: null, halfOnSave: false, attackRoll: false,
  dice: null, healing: false, addsAbilityModifier: false, flatBonus: 0, damageType: null, scalingDice: null, description: '',
});
const newAttack = (): CustomAttackRequest => ({
  name: '', ability: 'FOR', proficient: true, attackBonus: 0, dice: '1d8', addsAbilityToDamage: true, damageBonus: 0,
  damageType: null, reachM: 1.5, rangeM: null, longRangeM: null, bonusAction: false, classes: [], minLevel: 1, description: null,
});

/** A forja da campanha: armas, magias e ataques criados pelo Mestre. */
@Component({
  selector: 'tebm-forge-page',
  imports: [FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './forge.page.html',
  styleUrl: './forge.page.scss',
})
export class ForgePage implements OnInit {
  private readonly api = inject(Api);
  readonly campaignId = input.required<string>();

  readonly kinds = KINDS;
  readonly shapes = SHAPES;
  readonly abilities = ABILITY_CODES;
  readonly levels = [0, 1, 2, 3, 4, 5, 6, 7, 8, 9];
  readonly levelLabel = spellLevel;
  readonly damageTypes = ['ácido', 'concussão', 'cortante', 'elétrico', 'energia', 'fogo', 'frio', 'necrótico', 'perfurante',
    'psíquico', 'radiante', 'trovejante', 'veneno'];
  readonly schools = ['Abjuração', 'Adivinhação', 'Conjuração', 'Encantamento', 'Evocação', 'Ilusão', 'Necromancia', 'Transmutação'];
  readonly times = ['1 ação', '1 ação bônus', '1 reação', '1 minuto', '10 minutos'];
  readonly dicePattern = '\\d{1,2}d\\d{1,3}';
  readonly classes = toSignal(inject(Compendium).classes.pipe(catchError(() => of([]))), { initialValue: [] });

  readonly kind = signal<ForgeKind>('weapons');
  readonly current = computed(() => KINDS.find((k) => k.id === this.kind())!);
  readonly forge = signal<Forge | null>(null);
  readonly editing = signal<string | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly saved = signal('');
  readonly items = computed(() => {
    const f = this.forge();
    return !f ? [] : this.kind() === 'weapons' ? f.weapons.map((w) => ({ id: w.id, name: w.name, hint: `${w.dice} ${w.damageType}` }))
      : this.kind() === 'spells' ? f.spells.map((s) => ({ id: s.id, name: s.name, hint: spellLevel(s.level) }))
      : f.attacks.map((a) => ({ id: a.id, name: a.name, hint: damageText(a) }));
  });

  weapon = newWeapon();
  spell = newSpell();
  attack = newAttack();
  readonly signed = signed;

  ngOnInit(): void {
    this.load();
  }

  private load(): void {
    this.api.forge(this.campaignId()).subscribe({
      next: (f) => this.forge.set(f),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  show(kind: ForgeKind): void {
    this.kind.set(kind);
    this.reset();
  }

  reset(): void {
    this.editing.set(null);
    this.error.set('');
    this.saved.set('');
    this.weapon = newWeapon();
    this.spell = newSpell();
    this.attack = newAttack();
  }

  edit(id: string): void {
    this.reset();
    this.editing.set(id);
    const f = this.forge()!;
    if (this.kind() === 'weapons') {
      this.weapon = weaponRequest(f.weapons.find((w) => w.id === id)!);
    } else if (this.kind() === 'spells') {
      this.spell = spellRequest(f.spells.find((s) => s.id === id)!);
    } else {
      this.attack = attackRequest(f.attacks.find((a) => a.id === id)!);
    }
  }

  get classList(): string[] {
    return this.kind() === 'weapons' ? this.weapon.classes : this.kind() === 'spells' ? this.spell.classes : this.attack.classes;
  }

  toggleClass(label: string): void {
    const list = this.classList;
    const next = list.includes(label) ? list.filter((c) => c !== label) : [...list, label];
    if (this.kind() === 'weapons') {
      this.weapon.classes = next;
    } else if (this.kind() === 'spells') {
      this.spell.classes = next;
    } else {
      this.attack.classes = next;
    }
  }

  setShape(shape: Shape | null): void {
    this.spell.shape = shape;
    this.spell.sizeM = shape ? (this.spell.sizeM ?? 6) : null;
    if (shape) {
      this.spell.attackRoll = false;
    }
  }

  save(): void {
    const raw = this.kind() === 'weapons' ? this.weapon : this.kind() === 'spells' ? this.spell : this.attack;
    // Campos de texto apagados voltam como '' e o backend espera null.
    const request = Object.fromEntries(Object.entries(raw).map(([k, v]) => [k, v === '' ? null : v]));
    this.busy.set(true);
    this.error.set('');
    this.api.saveForged(this.campaignId(), this.kind(), this.editing(), request).subscribe({
      next: () => {
        const name = raw.name;
        this.busy.set(false);
        this.reset();
        this.saved.set(`${name} está na forja e já aparece nas fichas.`);
        this.load();
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }

  remove(): void {
    const id = this.editing()!;
    const name = this.items().find((i) => i.id === id)?.name;
    if (confirm(`Apagar ${name}? Some das fichas que usam. Isso não pode ser desfeito.`)) {
      this.api.deleteForged(this.campaignId(), id).subscribe({
        next: () => {
          this.reset();
          this.load();
        },
        error: (e) => this.error.set(errorMessage(e)),
      });
    }
  }
}

function weaponRequest(w: Weapon): WeaponRequest {
  const [damageType, extraDamageType] = w.damageType.split(' + ');
  return {
    name: w.name, martial: w.category.includes('Marciais'), ranged: w.ranged, dice: w.dice, damageType, finesse: w.finesse,
    light: w.light, heavy: w.heavy, twoHanded: w.twoHanded, loading: w.loading, reach: w.reachM === 3,
    versatileDice: w.versatileDice, rangeM: w.rangeM, longRangeM: w.longRangeM, magicBonus: w.magicBonus,
    extraDice: w.extraDice, extraDamageType: extraDamageType ?? null, classes: w.classes,
  };
}

function spellRequest(s: Spell): CustomSpellRequest {
  return {
    name: s.name, level: s.level, school: s.school, castingTime: s.castingTime, rangeM: s.rangeM ?? 0, components: s.components,
    duration: s.duration, concentration: s.concentration, classes: s.classes, shape: s.shape, sizeM: s.sizeM,
    saveAbility: s.saveAbility, halfOnSave: s.halfOnSave, attackRoll: s.attackRoll, dice: s.dice, healing: s.healing,
    addsAbilityModifier: s.addsAbilityModifier, flatBonus: s.flatBonus, damageType: s.damageType,
    scalingDice: s.scalingDice, description: s.description,
  };
}

function attackRequest({ id: _, economy, ...a }: CustomAttack): CustomAttackRequest {
  return { ...a, bonusAction: economy === 'BONUS' };
}
