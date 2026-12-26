import {
  AbilityScores, ActiveEffect, AttackOption, CreatureSize, Defenses, DivineSheet, DivineTraits, Item, Power, PowerAmount, PowerCost, Shape, Spell, Weapon,
} from './models';

export interface ClassLevel {
  characterClass: string;
  subclass: string | null;
  level: number;
  /** Só em Derived: a classe criada pelo Mestre por trás de PROPRIA. */
  custom?: CustomClass | null;
}

/** Item na mochila; item é a cópia que o backend mantém em dia com o livro e a forja. */
export interface InventoryEntry {
  key: string;
  item: Item;
  quantity: number;
  equipped: boolean;
  attuned: boolean;
  notes: string | null;
}

export interface Coins {
  copper: number;
  silver: number;
  electrum: number;
  gold: number;
  platinum: number;
}

export interface Pack {
  weightKg: number;
  capacityKg: number;
  overloaded: boolean;
  attuned: number;
  attunementLimit: number;
  items: { key: string; active: boolean; equippable: boolean; equipRefusal: string | null; attuneRefusal: string | null }[];
}

/** Classe e raça que vêm da forja, dentro da ficha. */
export const OWN_CLASS = 'PROPRIA';
export const OWN_RACE = 'OUTRA';

/** O que o jogador escreve na ficha; o que é calculado vem em Derived. */
export interface CharacterSheet {
  name: string;
  playerName: string | null;
  race: string;
  background: string | null;
  alignment: string | null;
  characterClass: string | null;
  subclass: string | null;
  size: CreatureSize;
  icon: string;
  imageAssetId: string | null;
  abilities: AbilityScores;
  maxHitPoints: number;
  speedM: number;
  armor: string;
  shield: boolean;
  armorClassBonus: number;
  armorClassOverride: number | null;
  fightingStyle: string | null;
  attacksPerAction: number | null;
  weapons: string[];
  spells: string[];
  attacks: string[];
  skills: string[];
  expertise: string[];
  extraProficiencies: string[];
  extraWeapons: string[];
  anySpell: boolean;
  story: Record<string, string>;
  notes: string | null;
  /** Multiclasse: níveis fora da classe principal. */
  otherClasses: ClassLevel[];
  powers: string[];
  defenses: Defenses;
  divine: DivineSheet | null;
  /** Raça da forja, quando race é OUTRA, e classe da forja, quando alguma das classes é PROPRIA. */
  raceId: string | null;
  classId: string | null;
  /** Preenchido pelo backend. */
  forged: { race: CustomRace | null; characterClass: CustomClass | null; subclasses: CustomSubclass[] } | null;
  inventory: InventoryEntry[];
  coins: Coins;
}

export interface CharacterRequest {
  sheet: CharacterSheet;
  level: number;
  experience: number;
}

export interface Derived {
  armorClass: number;
  speedM: number;
  proficiencyBonus: number;
  initiative: number;
  passivePerception: number;
  attacksPerAction: number;
  hitDice: string;
  kiMax: number;
  abilities: { code: string; score: number; modifier: number; save: number }[];
  skills: { id: string; label: string; ability: string; bonus: number }[];
  attacks: AttackOption[];
  spellAbility: string | null;
  spellSaveDc: number | null;
  spellAttackBonus: number | null;
  slots: { level: number; max: number }[];
  preparedLimit: number | null;
  classes: ClassLevel[];
  powers: Power[];
  divinity: DivineTraits | null;
  /** Já com o que os itens equipados mudam. */
  maxHitPoints: number;
  pack: Pack;
}

export interface Character extends CharacterRequest {
  id: string;
  campaignId: string;
  levelExperience: number;
  nextLevelExperience: number | null;
  canLevelUp: boolean;
  hitPoints: number;
  derived: Derived;
  location: { sceneId: string; sceneName: string; tokenId: string } | null;
}

/** Ficha em edição vista pelas regras: os mapas dizem por que cada id não pode ser escolhido. */
export interface SheetCheck {
  derived: Derived;
  suggestedHitPoints: number;
  violations: string[];
  weapons: Record<string, string>;
  spells: Record<string, string>;
  attacks: Record<string, string>;
  powers: Record<string, string>;
}

interface Choice {
  id: string;
  label: string;
}

export interface SheetOptions {
  races: { id: string; label: string; size: CreatureSize; speedM: number }[];
  armors: Choice[];
  skills: Choice[];
  proficiencies: Choice[];
  fightingStyles: Choice[];
}

export interface Feature {
  source: string;
  level: number;
  title: string;
  text: string;
  page: number;
}

export interface LevelUpPreview {
  level: number;
  characterClass: string | null;
  classLevel: number;
  classes: { id: string; label: string; level: number; refusal: string | null }[];
  /** Vazio quando a subclasse já foi escolhida. */
  subclasses: string[];
  hitDie: number;
  averageHitPoints: number;
  constitution: number;
  abilityIncrease: boolean;
  proficiencyBonus: number;
  attacksPerAction: number;
  slots: { level: number; max: number }[];
  features: Feature[];
}

export interface Spoils {
  foes: { tokenId: string; name: string; experience: number }[];
  total: number;
  characters: { id: string; name: string; level: number }[];
  /** Ex.: "Kael: 450 XP"; null quando não há o que desfazer. */
  lastAward: string | null;
}

export interface CustomAttack {
  id: string;
  name: string;
  ability: string | null;
  proficient: boolean;
  attackBonus: number;
  dice: string | null;
  addsAbilityToDamage: boolean;
  damageBonus: number;
  damageType: string | null;
  reachM: number | null;
  rangeM: number | null;
  longRangeM: number | null;
  economy: 'ACTION' | 'BONUS';
  classes: string[];
  minLevel: number;
  description: string | null;
}

export interface CustomPower {
  id: string;
  name: string;
  economy: PowerCost;
  uses: number;
  recovery: 'SHORT' | 'LONG';
  targets: 'SELF' | 'ONE' | 'MANY';
  rangeM: number | null;
  amount: PowerAmount;
  dice: string | null;
  bonus: number;
  damageType: string | null;
  saveAbility: string | null;
  saveDc: number | null;
  saveDcAbility: string | null;
  halfOnSave: boolean;
  condition: string | null;
  effect: ActiveEffect | null;
  extraAction: boolean;
  classes: string[];
  minLevel: number;
  description: string | null;
}

export type CustomPowerRequest = Omit<CustomPower, 'id'>;

/** powerId liga um poder da forja, que chega à mesa junto com a característica. */
export interface CustomFeature {
  level: number;
  title: string;
  text: string | null;
  powerId: string | null;
}

export interface CustomRace {
  id: string;
  name: string;
  size: CreatureSize;
  speedM: number;
  increases: Record<string, number>;
  proficiencies: string[];
  weapons: string[];
  defenses: Defenses;
  hitPointsPerLevel: number;
  features: CustomFeature[];
  description: string | null;
}

export type Casting = 'NONE' | 'FULL' | 'HALF' | 'THIRD' | 'PACT';

export interface CustomClass {
  id: string;
  name: string;
  hitDie: number;
  saves: string[];
  primary: string[];
  casting: Casting;
  spellAbility: string | null;
  spellList: string | null;
  prepares: boolean;
  proficiencies: string[];
  weapons: string[];
  skillChoices: number;
  extraAttacks: number[];
  features: CustomFeature[];
  description: string | null;
}

export interface CustomSubclass {
  id: string;
  name: string;
  ofClass: string;
  proficiencies: string[];
  features: CustomFeature[];
  description: string | null;
}

export interface CustomBackground {
  id: string;
  name: string;
  skills: string[];
  tools: string | null;
  feature: string | null;
  description: string | null;
}

/** O que o Mestre criou para a campanha. */
export interface Forge {
  weapons: Weapon[];
  spells: Spell[];
  attacks: CustomAttack[];
  powers: CustomPower[];
  items: Item[];
  races: CustomRace[];
  classes: CustomClass[];
  subclasses: CustomSubclass[];
  backgrounds: CustomBackground[];
}

export type ForgeKind = keyof Forge;

export const NO_FORGE: Forge = {
  weapons: [], spells: [], attacks: [], powers: [], items: [], races: [], classes: [], subclasses: [], backgrounds: [],
};

export interface WeaponRequest {
  name: string;
  martial: boolean;
  ranged: boolean;
  dice: string;
  damageType: string;
  finesse: boolean;
  light: boolean;
  heavy: boolean;
  twoHanded: boolean;
  loading: boolean;
  reach: boolean;
  versatileDice: string | null;
  rangeM: number | null;
  longRangeM: number | null;
  magicBonus: number;
  extraDice: string | null;
  extraDamageType: string | null;
  classes: string[];
}

export interface CustomSpellRequest {
  name: string;
  level: number;
  school: string;
  castingTime: string;
  rangeM: number;
  components: string | null;
  duration: string;
  concentration: boolean;
  classes: string[];
  shape: Shape | null;
  sizeM: number | null;
  saveAbility: string | null;
  halfOnSave: boolean;
  attackRoll: boolean;
  dice: string | null;
  healing: boolean;
  addsAbilityModifier: boolean;
  flatBonus: number;
  damageType: string | null;
  scalingDice: string | null;
  description: string;
}

export type CustomAttackRequest = Omit<CustomAttack, 'id' | 'economy'> & { bonusAction: boolean };
