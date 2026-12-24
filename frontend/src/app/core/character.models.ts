import { AbilityScores, AttackOption, CreatureSize, Shape, Spell, Weapon } from './models';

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
  level: number;
  title: string;
  text: string;
  page: number;
}

export interface LevelUpPreview {
  level: number;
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

/** O que o Mestre criou para a campanha. */
export interface Forge {
  weapons: Weapon[];
  spells: Spell[];
  attacks: CustomAttack[];
}

export type ForgeKind = keyof Forge;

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
