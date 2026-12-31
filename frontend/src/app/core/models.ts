export type Terrain = 'STONE' | 'FOREST' | 'PARCHMENT';
export type TokenKind = 'PLAYER' | 'ALLY' | 'ENEMY';
export type CreatureSize = 'TINY' | 'SMALL' | 'MEDIUM' | 'LARGE' | 'HUGE' | 'GARGANTUAN';
export type Mode = 'MASTER' | 'PLAY';

export interface Campaign {
  id: string;
  name: string;
  createdAt: string;
  updatedAt: string;
  /** Regra da casa: Posto Divino. */
  divineRules: boolean;
}

export interface SceneRequest {
  name: string;
  mapAssetId: string | null;
  terrain: Terrain;
  widthM: number;
  heightM: number;
  gridEnabled: boolean;
}

export interface Scene extends SceneRequest {
  id: string;
  campaignId: string;
  fogEnabled: boolean;
  columns: number;
  rows: number;
  /** Quadrados em base64, um bit cada; ver core/cells.ts */
  revealed: string;
  difficult: string;
  walls: string;
  props: Prop[];
  presented: boolean;
  puzzles: Puzzle[];
  playerView: PlayerView;
  handout: Handout | null;
  experienceAwarded: boolean;
  round: number;
  activeTokenId: string | null;
}

/** Objeto do cenário; x e y em metros, angle em graus. open só importa para portas. */
export interface Prop {
  id: string;
  type: string;
  x: number;
  y: number;
  angle: number;
  open: boolean;
}

export type PropRequest = Omit<Prop, 'id'>;

export type PuzzleKind = 'ENIGMA' | 'COMBINACAO' | 'SEQUENCIA' | 'LUZES';
export type PuzzleStatus = 'OPEN' | 'SOLVED' | 'FAILED';

/** O que o Mestre escreve; o significado de cada campo por tipo está em PuzzleSetup.java. */
export interface PuzzleSetup {
  title: string;
  kind: PuzzleKind;
  text: string | null;
  imageAssetId: string | null;
  answers: string[];
  options: string[];
  order: number[];
  size: number;
  hints: { text: string; dc: number | null }[];
  maxAttempts: number | null;
  failure: string | null;
  reward: string | null;
  propId: string | null;
}

export interface Puzzle {
  id: string;
  setup: PuzzleSetup;
  status: PuzzleStatus;
  shown: boolean;
  hintsRevealed: number;
  attempts: number;
  /** Passos certos na sequência; luzes acesas no painel. */
  entered: number[];
}

/** O puzzle que os jogadores veem: sem a solução. */
export interface DisplayPuzzle {
  id: string;
  title: string;
  kind: PuzzleKind;
  text: string | null;
  imageAssetId: string | null;
  options: string[];
  size: number;
  length: number;
  entered: number[];
  hints: string[];
  attemptsLeft: number | null;
  status: PuzzleStatus;
}

export type ViewMode = 'AUTO' | 'MAP' | 'TURN' | 'FIXED';

/** Câmera da tela dos jogadores; os números só valem em FIXED. */
export interface PlayerView {
  mode: ViewMode;
  x: number;
  y: number;
  distance: number;
  azimuth: number;
  tilt: number;
}

export const viewOf = (mode: ViewMode): PlayerView => ({ mode, x: 0, y: 0, distance: 0, azimuth: 0, tilt: 0 });

/** Cartão na tela dos jogadores: um item, uma carta, um aviso. */
export interface Handout {
  title: string;
  subtitle: string | null;
  text: string | null;
}

export type ItemType = 'EQUIPAMENTO' | 'ARMA' | 'ARMADURA' | 'ESCUDO' | 'ANEL' | 'BASTAO' | 'CAJADO' | 'VARINHA' | 'POCAO' | 'PERGAMINHO' | 'MARAVILHOSO';

export const ITEM_TYPES: Record<ItemType, string> = {
  EQUIPAMENTO: 'Equipamento', ARMA: 'Arma', ARMADURA: 'Armadura', ESCUDO: 'Escudo', ANEL: 'Anel', BASTAO: 'Bastão', CAJADO: 'Cajado',
  VARINHA: 'Varinha', POCAO: 'Poção', PERGAMINHO: 'Pergaminho', MARAVILHOSO: 'Item maravilhoso',
};

export interface Item {
  id: string;
  name: string;
  type: ItemType;
  rarity: string | null;
  attunement: boolean;
  weightKg: number;
  price: string | null;
  armorClassBonus: number;
  saveBonus: number;
  speedBonusM: number;
  minimumAbilities: Record<string, number>;
  defenses: Defenses;
  armor: { type: string; base: number; minStrength: number } | null;
  shield: boolean;
  weaponId: string | null;
  powerId: string | null;
  consumable: boolean;
  healDice: string | null;
  healBonus: number;
  description: string | null;
  page: number;
}

/** Resistências, imunidades e vulnerabilidades. conditions são ids de condição, mais EXAUSTAO. */
export interface Defenses {
  resist: string[];
  immune: string[];
  vulnerable: string[];
  /** As defesas a dano físico não valem contra ataques mágicos. */
  onlyNonMagical: boolean;
  magicResistance: boolean;
  conditions: string[];
  /** Aura dos deuses: metade de todo dano e nenhum de armas comuns. Só vem do backend. */
  divine?: boolean;
}

/** Posto Divino escolhido pelo Mestre; null na ficha é um mortal. */
export interface DivineSheet {
  rank: number;
  talents: string[];
  damageType: string | null;
}

/** O que o posto dá, calculado pelo backend. */
export interface DivineTraits {
  rank: number;
  title: string;
  proficiency: number;
  speedM: number;
  regeneration: number;
  actions: number;
  auraDc: number | null;
  auraRadiusM: number | null;
  talentLimit: number;
  abilityPoints: number;
  /** null = sem limite. */
  extraConcentrations: number | null;
}

export interface DivineTalent {
  id: string;
  name: string;
  requirement: string | null;
  text: string;
  page: number;
}

export const NO_DEFENSES: Defenses = {
  resist: [], immune: [], vulnerable: [], onlyNonMagical: false, magicResistance: false, conditions: [],
};

export const DAMAGE_TYPES = ['ácido', 'concussão', 'cortante', 'elétrico', 'energia', 'fogo', 'frio', 'necrótico', 'perfurante',
  'psíquico', 'radiante', 'trovejante', 'veneno'];

export type Edge = 'ADVANTAGE' | 'DISADVANTAGE';

/** Fúria, bênção, um poder da forja: altera as jogadas por um tempo. rounds null dura até o Mestre tirar. */
export interface ActiveEffect {
  id: string | null;
  name: string;
  rounds: number | null;
  attackBonus: number;
  damageBonus: number;
  extraDice: string | null;
  armorBonus: number;
  saveBonus: number;
  speedBonusM: number;
  attacks: Edge | null;
  attackedBy: Edge | null;
  resist: string[];
  strengthOnly: boolean;
  blocksSpells: boolean;
  once: boolean;
  note: string | null;
}

export const newEffect = (): ActiveEffect => ({
  id: null, name: '', rounds: 10, attackBonus: 0, damageBonus: 0, extraDice: null, armorBonus: 0, saveBonus: 0, speedBonusM: 0,
  attacks: null, attackedBy: null, resist: [], strengthOnly: false, blocksSpells: false, once: false, note: null,
});

export interface Condition {
  id: string;
  label: string;
}

/** O que o tabuleiro precisa para desenhar um token (Mestre e tela dos jogadores). */
export interface BoardToken {
  id: string;
  name: string;
  kind: TokenKind;
  spaceM: number;
  icon: string;
  imageAssetId: string | null;
  x: number;
  y: number;
  hidden?: boolean;
  defeated: boolean;
  hitPoints: number | null;
  maxHitPoints: number | null;
  conditions: Condition[];
}

export interface Token extends BoardToken {
  subtitle: string | null;
  size: CreatureSize;
  hidden: boolean;
  hitPoints: number;
  maxHitPoints: number;
  armorClass: number;
  baseSpeedM: number;
  /** Deslocamento do turno, já com a Disparada. */
  speedM: number;
  movementUsedM: number;
  initiative: number | null;
  /** base é o valor da ficha; score já tem o mínimo dos seres divinos. */
  abilities: { code: string; score: number; modifier: number; save: number; base: number }[];
  notes: string | null;
  level: number;
  characterClass: string | null;
  proficiencyBonus: number;
  saveBonuses: Record<string, number>;
  attacks: Attack[];
  weapons: string[];
  spells: string[];
  spellAttackBonus: number;
  spellSaveDc: number;
  slots: { level: number; max: number; used: number }[];
  stance: string | null;
  dead: boolean;
  stable: boolean;
  deathSuccesses: number;
  deathFailures: number;
  concentration: string | null;
  concentrationDc: number | null;
  /** Ficha persistente que este token representa; null para criaturas. */
  characterId: string | null;
  temporaryHitPoints: number;
  experiencePoints: number;
  experienceToGive: boolean;
  /** Os valores da ficha, sem exaustão nem efeitos. */
  baseMaxHitPoints: number;
  currentArmorClass: number;
  defenses: Defenses;
  currentDefenses: Defenses;
  exhaustion: number;
  effects: ActiveEffect[];
  baseProficiencyBonus: number;
  divine: DivineSheet | null;
  divinity: DivineTraits | null;
}

export interface AbilityScores {
  strength: number;
  dexterity: number;
  constitution: number;
  intelligence: number;
  wisdom: number;
  charisma: number;
}

export interface TokenRequest {
  name: string;
  subtitle: string | null;
  kind: TokenKind;
  size: CreatureSize;
  icon: string;
  imageAssetId: string | null;
  hidden: boolean;
  maxHitPoints: number;
  armorClass: number;
  speedM: number;
  initiative: number | null;
  abilities: AbilityScores;
  notes: string | null;
  level: number;
  characterClass: string | null;
  proficiencyBonus: number | null;
  saveBonuses: Record<string, number>;
  attacks: Attack[];
  weapons: string[];
  spells: string[];
  experiencePoints: number;
  defenses: Defenses;
  divine: DivineSheet | null;
}

export interface Board {
  scene: Scene;
  tokens: Token[];
  turnOrder: string[];
  chronicle: { id: number; round: number; message: string }[];
  canUndo: boolean;
  cue: Cue | null;
  /** Por token; só personagens com ficha. */
  looks: Record<string, Appearance>;
}

export type CueKind = 'MELEE' | 'RANGED' | 'SPELL' | 'POWER';
export type CueOutcome = 'HIT' | 'CRITICAL' | 'MISS' | 'SAVED' | 'HEALED' | 'AFFECTED';

/** O último golpe, magia ou poder, para encenar. actorId é null quando os jogadores não veem quem agiu. */
export interface Cue {
  id: string;
  kind: CueKind;
  actorId: string | null;
  damageType: string | null;
  healing: boolean;
  area: Area | null;
  targets: { tokenId: string; outcome: CueOutcome }[];
}

/** O que a ficha revela sobre a aparência: raça, classe e antecedente em text, e o que está equipado. */
export interface Appearance {
  text: string;
  weapon: string | null;
  armor: string | null;
  shield: boolean;
}

export interface Display {
  looks: Record<string, Appearance>;
  cue: Cue | null;
  sceneName: string;
  mapAssetId: string | null;
  terrain: Terrain;
  widthM: number;
  heightM: number;
  gridEnabled: boolean;
  fogEnabled: boolean;
  columns: number;
  rows: number;
  revealed: string;
  walls: string;
  props: Prop[];
  round: number;
  activeTokenId: string | null;
  tokens: BoardToken[];
  turnOrder: string[];
  sceneId: string;
  view: PlayerView;
  puzzle: DisplayPuzzle | null;
  handout: Handout | null;
}

/** Resposta do motor de movimento do backend. O frontend só desenha. */
export interface MovePreview {
  allowed: boolean;
  reason: string | null;
  x: number;
  y: number;
  distanceM: number;
  costM: number;
  usedM: number;
  speedM: number;
  remainingM: number;
  limited: boolean;
  path: { x: number; y: number }[];
  warnings: string[];
}

/** Ataque já calculado: bônus, alcance e dados de dano. */
export interface Attack {
  name: string;
  reachM: number | null;
  rangeM: number | null;
  longRangeM: number | null;
  attackBonus: number;
  dice: string | null;
  damageBonus: number;
  damageType: string | null;
}

export type Shape = 'SPHERE' | 'CONE' | 'CUBE' | 'LINE' | 'CYLINDER';

export interface Spell {
  id: string;
  name: string;
  level: number;
  school: string;
  ritual: boolean;
  castingTime: string;
  range: string;
  rangeM: number | null;
  components: string;
  duration: string;
  concentration: boolean;
  classes: string[];
  shape: Shape | null;
  sizeM: number | null;
  saveAbility: string | null;
  halfOnSave: boolean;
  attackRoll: boolean;
  addsAbilityModifier: boolean;
  flatBonus: number;
  damageType: string | null;
  scalingDice: string | null;
  dice: string | null;
  healing: boolean;
  description: string;
  page: number;
}

export interface Monster {
  id: string;
  name: string;
  subtitle: string;
  size: CreatureSize;
  armorClass: number;
  hitPoints: number;
  speedM: number;
  abilities: AbilityScores;
  challenge: string;
  experience: number;
  proficiencyBonus: number;
  saves: Record<string, number>;
  attacks: Attack[];
  defenses: Defenses;
  powers: Power[];
  spells: string[];
  details: string;
  page: number;
}

export interface Weapon {
  id: string;
  name: string;
  category: string;
  dice: string;
  damageType: string;
  properties: string;
  ranged: boolean;
  finesse: boolean;
  versatileDice: string | null;
  reachM: number | null;
  rangeM: number | null;
  longRangeM: number | null;
  light: boolean;
  heavy: boolean;
  twoHanded: boolean;
  loading: boolean;
  magicBonus: number;
  extraDice: string | null;
  classes: string[];
}

export interface CharacterClass {
  id: string;
  label: string;
  hitDie: number;
  caster: boolean;
  skillChoices: number;
  saves: string[];
  subclasses: string[];
}

export interface Section {
  id: string;
  source: string;
  chapter: string;
  title: string;
  text: string;
  page: number;
}

export interface TravelingCharacter {
  tokenId: string;
  name: string;
  subtitle: string | null;
  kind: TokenKind;
  sceneName: string;
}

export type Cover = 'NONE' | 'HALF' | 'THREE_QUARTERS';
export type RollMode = 'NORMAL' | 'ADVANTAGE' | 'DISADVANTAGE';
export type TurnAction = 'DASH' | 'DODGE' | 'DISENGAGE' | 'STAND_UP' | 'SHORT_REST' | 'LONG_REST' | 'EXTRA_ACTION';

/** blocked diz por que não pode ser usado agora; null = pode. */
export interface AttackOption {
  attack: Attack;
  economy: 'ACTION' | 'BONUS' | 'MARTIAL_ARTS' | 'FLURRY' | 'OFF_HAND';
  blocked: string | null;
  hint: string | null;
}

export interface ActionOptions {
  attacks: AttackOption[];
  spells: { spell: Spell; blocked: string | null }[];
  /** O que resta do turno; null quando não há cobrança. */
  turn: {
    actionUsed: boolean; attacksLeft: number; attacksPerAction: number; bonusUsed: boolean; reactionUsed: boolean;
    ki: number; kiMax: number;
  } | null;
  powers: PowerOption[];
  /** Criatura do livro com o nome do token, ainda sem os poderes dela. */
  book: { id: string; name: string } | null;
  /** Só as ações que não cabem agora, com o motivo. */
  refusals: Partial<Record<TurnAction, string>>;
  items: { key: string; item: Item; quantity: number; blocked: string | null }[];
}

/** Usos compartilhados que voltam no descanso. */
export interface Pool {
  id: string;
  label: string;
  max: number;
  /** TURN volta no começo do turno; RECHARGE, quando o d6 do Mestre permite. */
  recovery: 'SHORT' | 'LONG' | 'TURN' | 'RECHARGE';
}

export type PowerCost = 'FREE' | 'ACTION' | 'BONUS' | 'REACTION';
export type PowerAmount = 'NONE' | 'HEAL' | 'TEMPORARY' | 'DAMAGE' | 'BUDGET' | 'FELL';

export interface Power {
  id: string;
  name: string;
  source: string;
  economy: PowerCost;
  pool: Pool | null;
  cost: number;
  variableCost: boolean;
  targets: 'SELF' | 'ONE' | 'MANY';
  rangeM: number | null;
  amount: PowerAmount;
  dice: string | null;
  bonus: number;
  damageType: string | null;
  saveAbility: string | null;
  saveDc: number;
  halfOnSave: boolean;
  condition: string | null;
  effect: ActiveEffect | null;
  note: string | null;
}

export interface PowerOption {
  power: Power;
  used: number;
  blocked: string | null;
}

export interface PowerRequest {
  powerId: string;
  cost: number | null;
  targetIds: string[];
  amount?: number | null;
  /** Cura repartida entre os alvos. */
  amounts?: Record<string, number>;
  saves?: Record<string, number>;
}

export interface PowerPreview {
  power: Power;
  blocked: string | null;
  budget: number | null;
  targets: { tokenId: string; name: string; saveBonus: number | null; autoFail: boolean; note: string | null; problem: string | null }[];
}

export interface AttackRequest {
  attackerId: string;
  targetId: string;
  attack: number | null;
  spellId: string | null;
  slotLevel: number | null;
  spendSlot: boolean;
  cover: Cover;
  forceMode: RollMode | null;
  d20?: number[];
  damageDice?: number | null;
  extraDamage?: Record<string, number>;
  /** 0, 0.5, 1 ou 2 no lugar das defesas do alvo. */
  forceFactor?: number | null;
}

export interface AttackPreview {
  name: string;
  distanceM: number;
  rangeText: string;
  allowed: boolean;
  reason: string | null;
  mode: RollMode;
  notes: string[];
  bonus: number;
  targetArmorClass: number;
  dice: string | null;
  damageBonus: number;
  damageType: string | null;
}

export interface AttackRoll {
  d20: number;
  total: number;
  hit: boolean;
  critical: boolean;
  dice: string | null;
  damageBonus: number;
  parts: DamagePart[];
}

/** Parcela do dano com seu tipo; factor é o efeito das defesas do alvo. A primeira é a do ataque. */
export interface DamagePart {
  id: string;
  label: string;
  dice: string | null;
  bonus: number;
  type: string | null;
  factor: number;
  optional: boolean;
  selected: boolean;
}

export interface AttackResponse {
  preview: AttackPreview;
  roll: AttackRoll | null;
  damage: number | null;
  board: Board | null;
  /** Poder que acompanha o golpe, como veneno. */
  effect: string | null;
}

export interface SpellRequest {
  casterId: string;
  spellId: string;
  slotLevel: number | null;
  spendSlot: boolean;
  x: number;
  y: number;
  targetIds: string[] | null;
  saves?: Record<string, number>;
  dice?: number | null;
  ignoreDefenses?: boolean;
}

/** Área de efeito pronta para desenhar; angle em graus, 0 = direita. */
export interface Area {
  shape: Shape;
  sizeM: number;
  x: number;
  y: number;
  angle: number;
}

export interface SpellTarget {
  tokenId: string;
  name: string;
  saveBonus: number | null;
  autoFail: boolean;
  note: string | null;
  factor: number;
}

export interface SpellPreview {
  name: string;
  distanceM: number;
  allowed: boolean;
  reason: string | null;
  area: Area | null;
  targets: SpellTarget[];
  saveAbility: string | null;
  saveDc: number;
  halfOnSave: boolean;
  dice: string | null;
  diceBonus: number;
  damageType: string | null;
  healing: boolean;
  endsConcentration: string | null;
}

export type CellLayer = 'FOG' | 'DIFFICULT' | 'WALL';

export interface Ruling {
  id: string;
  title: string;
  ruling: string;
}

export interface Passage {
  source: string;
  chapter: string;
  title: string;
  text: string;
  page: number;
}

export interface OracleAnswer {
  verdict: 'CAMPAIGN_RULE' | 'RULE_FOUND' | 'RELATED' | 'NOT_FOUND';
  rulings: Ruling[];
  /** Decisões sobre assunto parecido: não respondem à pergunta. */
  similar: Ruling[];
  passages: Passage[];
}

export const SIZES: { id: CreatureSize; label: string }[] = [
  { id: 'TINY', label: 'Miúdo' },
  { id: 'SMALL', label: 'Pequeno' },
  { id: 'MEDIUM', label: 'Médio' },
  { id: 'LARGE', label: 'Grande' },
  { id: 'HUGE', label: 'Enorme' },
  { id: 'GARGANTUAN', label: 'Imenso' },
];

export const TERRAINS: { id: Terrain; label: string }[] = [
  { id: 'STONE', label: 'Masmorra' },
  { id: 'FOREST', label: 'Floresta' },
  { id: 'PARCHMENT', label: 'Pergaminho' },
];

/** oracle LOADING: a mesa já funciona, e os livros ainda estão sendo preparados. NO_BOOKS: falta algum na pasta livros. */
export interface Health {
  status: 'UP' | 'DOWN';
  oracle: 'READY' | 'LOADING' | 'NO_BOOKS';
}
