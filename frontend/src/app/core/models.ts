export type Terrain = 'STONE' | 'FOREST' | 'PARCHMENT';
export type TokenKind = 'PLAYER' | 'ALLY' | 'ENEMY';
export type CreatureSize = 'TINY' | 'SMALL' | 'MEDIUM' | 'LARGE' | 'HUGE' | 'GARGANTUAN';
export type Mode = 'MASTER' | 'PLAY';

export interface Campaign {
  id: string;
  name: string;
  createdAt: string;
  updatedAt: string;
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
  round: number;
  activeTokenId: string | null;
}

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
  speedM: number;
  movementUsedM: number;
  initiative: number | null;
  abilities: { code: string; score: number; modifier: number }[];
  notes: string | null;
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
}

export interface Board {
  scene: Scene;
  tokens: Token[];
  turnOrder: string[];
  chronicle: { id: number; round: number; message: string }[];
  canUndo: boolean;
}

export interface Display {
  sceneName: string;
  mapAssetId: string | null;
  terrain: Terrain;
  widthM: number;
  heightM: number;
  gridEnabled: boolean;
  round: number;
  activeTokenId: string | null;
  tokens: BoardToken[];
  turnOrder: string[];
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
}

export interface Creature {
  name: string;
  subtitle: string;
  size: CreatureSize;
  icon: string;
  armorClass: number;
  hitPoints: number;
  speedM: number;
  abilities: AbilityScores;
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
