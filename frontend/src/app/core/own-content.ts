import { CustomBackground, CustomClass, CustomFeature, CustomRace, CustomSubclass, Forge } from './character.models';
import { ITEM_TYPES, Item, NO_DEFENSES } from './models';

/** O que se cria com o mesmo formulário na forja e dentro da ficha. */
export type OwnKind = 'items' | 'races' | 'classes' | 'subclasses' | 'backgrounds';

export interface OwnDrafts {
  items: Omit<Item, 'id'>;
  races: Omit<CustomRace, 'id'>;
  classes: Omit<CustomClass, 'id'>;
  subclasses: Omit<CustomSubclass, 'id'>;
  backgrounds: Omit<CustomBackground, 'id'>;
}

export const OWN_KINDS: Record<OwnKind, { label: string; one: string; feminine: boolean; hint: string }> = {
  items: { label: 'Itens', one: 'item', feminine: false, hint: 'Entram na busca do inventário. Equipados, os bônus já contam na ficha e na mesa.' },
  races: { label: 'Raças', one: 'raça', feminine: true, hint: 'Aparecem na escolha de raça, com o molde do livro: tamanho, deslocamento, aumentos e características.' },
  classes: { label: 'Classes', one: 'classe', feminine: true, hint: 'Aparecem na escolha de classe e sobem de nível como as do livro.' },
  subclasses: { label: 'Subclasses', one: 'subclasse', feminine: true, hint: 'Aparecem na classe escolhida, do livro ou sua.' },
  backgrounds: { label: 'Antecedentes', one: 'antecedente', feminine: false, hint: 'Aparecem na escolha de antecedente e trazem as duas perícias.' },
};

export const isOwn = (kind: string): kind is OwnKind => kind in OWN_KINDS;

export const newFeature = (): CustomFeature => ({ level: 1, title: '', text: null, powerId: null });

const NEW: { [K in OwnKind]: () => OwnDrafts[K] } = {
  items: () => ({
    name: '', type: 'MARAVILHOSO', rarity: null, attunement: false, weightKg: 0, price: null, armorClassBonus: 0, saveBonus: 0, speedBonusM: 0,
    minimumAbilities: {}, defenses: structuredClone(NO_DEFENSES), armor: null, shield: false, weaponId: null, powerId: null, consumable: false,
    healDice: null, healBonus: 0, description: null, page: 0,
  }),
  races: () => ({
    name: '', size: 'MEDIUM', speedM: 9, increases: {}, proficiencies: [], weapons: [], defenses: structuredClone(NO_DEFENSES),
    hitPointsPerLevel: 0, features: [], description: null,
  }),
  classes: () => ({
    name: '', hitDie: 8, saves: ['DES', 'INT'], primary: ['DES'], casting: 'NONE', spellAbility: null, spellList: null, prepares: false,
    proficiencies: ['ARMAS_SIMPLES', 'ARMADURA_LEVE'], weapons: [], skillChoices: 2, extraAttacks: [], features: [], description: null,
  }),
  subclasses: () => ({ name: '', ofClass: '', proficiencies: [], features: [], description: null }),
  backgrounds: () => ({ name: '', skills: [], tools: null, feature: null, description: null }),
};

export const newOwn = <K extends OwnKind>(kind: K): OwnDrafts[K] => NEW[kind]();

/** Cópia para editar: cancelar não pode mexer na lista. */
export function ownDraft<K extends OwnKind>(kind: K, forge: Forge, id: string): OwnDrafts[K] {
  const { id: _, ...rest } = (forge[kind] as { id: string }[]).find((x) => x.id === id)!;
  return structuredClone(rest) as OwnDrafts[K];
}

/** Campos apagados voltam como '' do formulário, e os que não valem para o tipo escolhido não são enviados. */
export function ownRequest<K extends OwnKind>(kind: K, draft: OwnDrafts[K]): object {
  const clean = Object.fromEntries(Object.entries(draft).map(([k, v]) => [k, v === '' ? null : v]));
  if (kind === 'items') {
    const i = draft as OwnDrafts['items'];
    const lasting = !i.consumable;
    return {
      ...clean, shield: i.type === 'ESCUDO', armor: i.type === 'ARMADURA' ? i.armor : null, weaponId: i.type === 'ARMA' ? i.weaponId : null,
      healDice: i.consumable ? i.healDice || null : null, healBonus: i.consumable ? i.healBonus : 0,
      attunement: lasting && i.attunement, armorClassBonus: lasting ? i.armorClassBonus : 0, saveBonus: lasting ? i.saveBonus : 0,
      speedBonusM: lasting ? i.speedBonusM : 0, minimumAbilities: lasting ? filled(i.minimumAbilities) : {}, powerId: lasting ? i.powerId : null,
    };
  }
  if (kind === 'races') {
    return { ...clean, increases: filled((draft as OwnDrafts['races']).increases) };
  }
  if (kind === 'classes') {
    const c = draft as OwnDrafts['classes'];
    return c.casting === 'NONE' ? { ...clean, spellAbility: null, spellList: null, prepares: false }
      : { ...clean, extraAttacks: c.casting === 'HALF' || c.casting === 'THIRD' ? c.extraAttacks.slice(0, 1) : [] };
  }
  return clean;
}

const filled = (values: Record<string, number | null>) => Object.fromEntries(Object.entries(values).filter(([, n]) => !!n));

/** Uma linha sobre cada criação, para as listas. */
export function ownHint(kind: OwnKind, x: OwnDrafts[OwnKind]): string {
  const as = <K extends OwnKind>() => x as OwnDrafts[K];
  switch (kind) {
    case 'items': return [ITEM_TYPES[as<'items'>().type], as<'items'>().rarity].filter(Boolean).join(', ');
    case 'races': return Object.entries(as<'races'>().increases).map(([a, n]) => `${a} +${n}`).join(', ');
    case 'classes': return `d${as<'classes'>().hitDie}`;
    case 'subclasses': return as<'subclasses'>().ofClass;
    case 'backgrounds': return as<'backgrounds'>().feature ?? '';
  }
}

