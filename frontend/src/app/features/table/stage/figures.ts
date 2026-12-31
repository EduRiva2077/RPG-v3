import { DoubleSide } from 'three';
import { plain } from '../../../core/compendium';
import { Appearance, TokenKind } from '../../../core/models';
import {
  Quad, automaton, bird, blob, bug, carpet, crawler, dragon, elemental, eyeball, fish, flyingSword, frog, ghost, golem, mimic, mushroom, ooze,
  quadruped, serpent, shrub, swarm, tentacled, theropod, treant, wisp,
} from './creatures';
import { BONE, Gear, Head, Outfit, Person, Weapon, person } from './people';
import { Model, Sculpt, hash, pick, unload } from './sculpt';

const CLOAKS: Record<TokenKind, readonly string[]> = {
  PLAYER: ['#2f7f95', '#4b4fa0', '#7b3f7d', '#a8612c', '#2f7a63', '#9c3b4a', '#3f6fa8', '#8a7a2c'],
  ALLY: ['#5f8038', '#7d7a33', '#3f7a55', '#4f7f86', '#8a6a3a'],
  ENEMY: ['#7a2430', '#5e2a22', '#4f2338', '#6b3a1f', '#3f2f4f', '#54402a'],
};
const TRIMS = ['#c79a4b', '#d8d2c6', '#8a5a34', '#5a6f8a', '#a84a3a', '#3f3a44'];
const SKINS = ['#d9a98a', '#b9835f', '#8a5a40', '#e2bb9e', '#6e4632', '#c89473'];
const HAIR = ['#2b1d18', '#5b3520', '#a9793f', '#8f8a86', '#7a2c1c', '#d8c07a', '#ded8d0'];
const HIDES = ['#5a4a42', '#6e5b45', '#4a4a52', '#7a6248'];

const cache = new Map<string, Model>();

export const unloadFigures = () => unload(cache.values());

/**
 * Miniatura de um token, com 1,5 m de base; quem usa escala pelo tamanho da criatura.
 * Personagens saem da ficha (look); criaturas, do nome; o brasão decide o resto.
 */
export function figure(icon: string, kind: TokenKind, name: string, look?: Appearance): Model {
  const base = plain(name).replace(/ \d+$/, '');
  const key = [icon, kind, base, look?.text, look?.weapon, look?.armor, look?.shield].join('|');
  let model = cache.get(key);
  if (!model) {
    model = sculpt(icon, kind, base, look).done();
    cache.set(key, model);
  }
  return model;
}

function sculpt(icon: string, kind: TokenKind, name: string, look?: Appearance): Sculpt {
  const seed = hash(name);
  // O brasão escolhido para ser um corpo vale mais que o nome; os automáticos do bestiário, não.
  const body = BODIES[icon]?.(seed);
  if (body) {
    return body;
  }
  // Um herói chamado Lobo não é um lobo.
  const creature = kind === 'PLAYER' ? undefined : CREATURES.find(([rule]) => rule.test(name))?.[1](name, seed);
  return creature ?? LEGACY[icon]?.(seed) ?? someone(icon, kind, kind === 'PLAYER' && look ? plain(look.text) : name, seed, look);
}

/** Um corpo por brasão, para o Mestre escolher o de uma criatura inventada. */
const BODIES: Record<string, (seed: number) => Sculpt> = {
  dragon: (n) => scaled(pick(Object.keys(SCALES), n)),
  spider: (n) => bug({ shell: pick(['#2f2a33', '#5a4030', '#4a3a2c'], n), legs: 8, abdomen: 0.32, fuzz: pick(['#7a2430', '#8a6a2c', '#5a5a62'], n >>> 3) }),
  serpent: (n) => serpent({ hide: pick(['#5f7a3a', '#7a5a2c', '#3f5a62', '#6b2f2f'], n), belly: '#d8c58a', thick: 0.1, hood: n % 2 === 0 }),
  bird: (n) => bird(pick(BIRDS, n)),
  ghost: (n) => ghost(pick(['#8f9fb0', '#3a3444', '#a8b8a8'], n), pick(['#8fe0ff', '#ff5a3c', '#b8ff8a'], n >>> 3)),
  golem: (n) => golem(pick(['#7d7881', '#5a5f68', '#8a6a4a'], n), pick(['#5f5a64', '#7f8791', '#a08a68'], n), n % 3 === 0),
  tree: (n) => treant('#5a4230', pick(['#4a6a33', '#8a5a24', '#36502a'], n)),
  ooze: (n) => ooze(...pick<[string, string]>([['#5f9a3a', '#c8ff8a'], ['#a8822c', '#ffe08a'], ['#5a6f8a', '#a8d8ff']], n)),
  flame: (n) => elemental('fire', '#ff7a30', pick(['#ffd27a', '#fff0b8'], n)),
};

/** Os brasões de criatura que já existiam, quando o nome não diz mais nada. */
const LEGACY: Record<string, (seed: number) => Sculpt> = {
  skull: (n) => person({ ...human(n, 'ENEMY'), head: 'skull', outfit: 'bones', weapon: pick(['shortsword', 'scimitar', 'spear', 'axe'], n), off: pick(['none', 'round'], n >>> 2), gear: pick(['none', 'helm', 'hood'], n >>> 4), cape: n % 2 === 0 }),
  claw: (n) => person({ ...human(n, 'ENEMY'), head: pick(['beast', 'lizard', 'orc'], n), skin: pick(HIDES, n >>> 2), outfit: 'rags', weapon: 'claws', off: 'claws', hunched: true, cape: false, wide: 1.25, high: 1 }),
  paw: (n) => quadruped({ ...WOLF, hide: pick(HIDES, n) }),
  horns: (n) => fiend(n),
};

// ---------- gente

function human(seed: number, kind: TokenKind): Person {
  return {
    head: 'person', skin: pick(SKINS, seed >>> 2), hair: pick(HAIR, seed >>> 5), cut: seed % 5, beard: (seed >>> 7) % 3 === 0 ? 1 : 0, gear: 'none', outfit: 'mail',
    color: pick(CLOAKS[kind], seed), trim: pick(TRIMS, seed >>> 9), cape: (seed >>> 4) % 3 > 0, weapon: 'sword', off: 'none', back: 'none',
    wide: 0.96 + ((seed >>> 11) % 5) * 0.02, high: 0.96 + ((seed >>> 13) % 5) * 0.02, tail: false,
  };
}

type Trait = [RegExp, (seed: number) => Partial<Person>];
const some = <T>(...options: T[]) => (n: number): T => pick(options, n);

/** Povos: a primeira regra que combina com a ficha ou o nome. */
const FOLK: Trait[] = [
  [/duergar/, () => ({ skin: '#8a8488', hair: '#d8d2c6', beard: 2, cut: 4, wide: 1.12, high: 0.8 })],
  [/\banao|\bana\b|\bazer/, () => ({ beard: 3, wide: 1.14, high: 0.8 })],
  [/meio-elf/, () => ({ head: 'elf', cut: 1, beard: 0 })],
  [/drow|elfo negro/, () => ({ head: 'elf', skin: '#4f4863', hair: '#e8e4ee', cut: 1, beard: 0, wide: 0.93 })],
  [/\belf/, () => ({ head: 'elf', cut: 1, beard: 0, wide: 0.92, high: 1.03 })],
  [/halfling/, () => ({ wide: 0.86, high: 0.7, beard: 0, cut: 0 })],
  [/gnom/, () => ({ wide: 0.84, high: 0.66, beard: 2, hair: '#ece6da' })],
  [/draconato|meio-dragao/, (n) => ({ head: 'dragon', skin: pick(['#a8402c', '#3f6a9a', '#4a7a3a', '#b8862c', '#c8ccd4', '#3a3a42'], n), tail: true, wide: 1.06, high: 1.04, beard: 0 })],
  [/tiefling/, (n) => ({ head: 'tiefling', skin: pick(['#b04a4a', '#8a4a7a', '#6a5a9a', '#c06a4a'], n), tail: true, beard: 0, cut: 1 })],
  [/meio-orc|\borcs?\b|orog/, () => ({ head: 'orc', skin: '#6f8250', hair: '#2b1d18', cut: 3, beard: 0, wide: 1.1, high: 1.03 })],
  [/bugbear/, () => ({ head: 'goblin', skin: '#a8743a', hair: '#6e4632', cut: 1, beard: 2, wide: 1.2, high: 1.08, outfit: 'fur' })],
  [/hobgoblin/, () => ({ head: 'goblin', skin: '#b8683a', hair: '#2b1d18', cut: 2, beard: 0 })],
  [/goblin/, () => ({ head: 'goblin', skin: '#7c8f3f', cut: 4, beard: 0, wide: 0.86, high: 0.7 })],
  [/kobold/, () => ({ head: 'lizard', skin: '#a85a3a', trim: '#6b3a1f', tail: true, wide: 0.78, high: 0.66 })],
  [/githyanki|githzerai/, () => ({ head: 'elf', skin: '#b8b04a', hair: '#7a2c1c', cut: 2, beard: 0, wide: 0.88, high: 1.06 })],
  [/gnoll/, () => ({ head: 'beast', skin: '#a8854f', hair: '#5b3520', outfit: 'fur', wide: 1.05, high: 1.1 })],
  [/povo lagarto|troglodita|yuan-ti puro/, (n) => ({ head: 'lizard', skin: pick(['#4f7a4a', '#5f6f3a', '#6f7f4a'], n), trim: '#c8a04a', tail: true, outfit: 'rags' })],
  [/sahuagin|kuo-toa|povo do mar/, () => ({ head: 'fish', skin: '#4f8a7a', trim: '#c88a4a', tail: true, outfit: 'rags' })],
  [/bullywug|slaad/, (n) => ({ head: 'fish', skin: pick(['#6f8a3a', '#4a7a5a'], n), outfit: 'rags', wide: 1.15, high: 0.92 })],
  [/kenku/, () => ({ head: 'bird', skin: '#2b2b36', trim: '#4a4a58', gear: 'hood', high: 0.88 })],
  [/aarakocra/, () => ({ head: 'bird', skin: '#c89a5a', trim: '#d8543a', back: 'feathers', outfit: 'rags' })],
  [/grimlock/, () => ({ skin: '#9a9a96', cut: 4, outfit: 'rags', beard: 0 })],
  [/quaggoth/, () => ({ head: 'beast', skin: '#d8d4cc', hair: '#ece8e0', outfit: 'rags', wide: 1.2, high: 1.08 })],
  [/thri-kreen/, () => ({ head: 'fish', skin: '#a8a04a', trim: '#6f7a2c', outfit: 'rags', wide: 0.9 })],
];

/** Ofícios: classe da ficha ou papel no nome. */
const TRADES: Trait[] = [
  [/barbar|furioso|tribal/, (n) => ({ outfit: 'fur', weapon: 'greataxe', gear: some<Gear>('none', 'horned', 'band')(n), trim: pick(['#6e5b45', '#4a4a52', '#8a7a68'], n), cape: false })],
  [/bardo|nobre/, () => ({ outfit: 'cloth', weapon: 'rapier', gear: 'hat', back: 'lute' })],
  [/brux[oa]/, () => ({ outfit: 'robe', weapon: 'staff', gear: 'hood', off: 'orb', color: '#3a2c4a' })],
  [/paladin|cavaleiro/, (n) => ({ outfit: 'plate', weapon: 'sword', off: 'kite', gear: some<Gear>('greathelm', 'none', 'crown')(n), cape: true })],
  [/cleri|sacerdot|acolito|arcebispo/, (n) => ({ outfit: 'mail', weapon: 'mace', off: some<Person['off']>('round', 'book')(n), gear: some<Gear>('veil', 'none')(n), cape: true })],
  [/druid|xama/, () => ({ outfit: 'robe', weapon: 'staff', gear: 'antlers', color: '#4f5f34', trim: '#8a6a3a' })],
  [/feiticeir/, () => ({ outfit: 'robe', weapon: 'fists', off: 'orb', gear: 'none', cape: true, cut: 1 })],
  [/\bmag[oa]\b|arcano|arquimago/, (n) => ({ outfit: 'robe', weapon: 'staff', off: 'book', gear: 'wizard', trim: pick(['#2c2436', '#2f3f6a', '#5a2436'], n), beard: n % 2 ? 3 : 0 })],
  [/monge|zerth/, () => ({ outfit: 'cloth', weapon: 'fists', gear: 'band', cape: false })],
  [/ladin|assassin|espiao|rufiao/, () => ({ outfit: 'leather', weapon: 'dagger', off: 'dagger', gear: 'hood', cape: true, color: '#2f2c38' })],
  [/patrulheir|batedor|arqueir|cacador/, () => ({ outfit: 'leather', weapon: 'bow', back: 'quiver', gear: 'hood', color: '#3f5a34', cape: true })],
  [/cultista|fanatico/, () => ({ outfit: 'robe', weapon: 'sickle', gear: 'hood', color: '#5a1a24' })],
  [/bandid|pirata/, (n) => ({ outfit: 'leather', weapon: some<Weapon>('scimitar', 'crossbow')(n), gear: 'band', cape: false })],
  [/gladiador/, () => ({ outfit: 'fur', weapon: 'trident', off: 'round', gear: 'helm', cape: false })],
  [/guarda/, () => ({ outfit: 'mail', weapon: 'spear', off: 'round', gear: 'helm', cape: false })],
  [/plebeu|aldea|campones/, (n) => ({ outfit: 'cloth', weapon: 'club', gear: some<Gear>('hat', 'none')(n), cape: false, back: 'pack' })],
  [/veteran|guerreir|soldad/, (n) => ({ outfit: some<Outfit>('mail', 'plate')(n), weapon: 'sword', off: some<Person['off']>('round', 'none', 'kite')(n), gear: some<Gear>('helm', 'none')(n >>> 3) })],
  [/comandante|capitao|chefe|lider|barao/, () => ({ outfit: 'plate', gear: 'crown', cape: true })],
  [/olho de/, () => ({ outfit: 'fur', weapon: 'spear' })],
];

/** Arma da ficha → o que aparece na mão. */
const ARMS: [RegExp, Weapon][] = [
  [/espada-grande|montante/, 'greatsword'], [/espada-curta/, 'shortsword'], [/rapieira/, 'rapier'], [/cimitarra/, 'scimitar'], [/espada/, 'sword'], [/adaga|dardo/, 'dagger'],
  [/machado-grande/, 'greataxe'], [/machad/, 'axe'], [/mangual/, 'flail'], [/maca/, 'mace'], [/martelo|malho|picareta/, 'hammer'], [/clava|porrete/, 'club'], [/alabarda|glaive/, 'halberd'],
  [/lanca|azagaia/, 'spear'], [/tridente/, 'trident'], [/foice/, 'sickle'], [/chicote/, 'whip'], [/arco/, 'bow'], [/best[ae]|zarabatana/, 'crossbow'], [/bordao/, 'staff'], [/funda/, 'fists'],
];
const HEAVY = /greatsword|greataxe|hammer|halberd|bow|crossbow|staff|moon/;

/** Brasão de arma: escolha explícita de quem montou o token. "sword" é o padrão e deixa a ficha ou o nome decidir. */
const BY_ICON: Record<string, Partial<Person>> = {
  axe: { weapon: 'axe' }, bow: { weapon: 'bow', back: 'quiver', off: 'none' }, shield: { weapon: 'shortsword', off: 'kite' }, staff: { weapon: 'staff', outfit: 'robe', gear: 'wizard' },
  moon: { weapon: 'moon', outfit: 'robe', gear: 'veil' }, hammer: { weapon: 'hammer', off: 'none' }, spear: { weapon: 'spear' }, dagger: { weapon: 'dagger', off: 'dagger', gear: 'hood', outfit: 'leather' },
};

function someone(icon: string, kind: TokenKind, text: string, seed: number, look?: Appearance): Sculpt {
  const base = human(seed, kind);
  if (!look) {
    // Sem ficha nem ofício, cada nome ainda ganha um equipamento próprio.
    Object.assign(base, {
      outfit: pick<Outfit>(['mail', 'leather', 'plate', 'cloth'], seed >>> 6), off: pick<Person['off']>(['round', 'none', 'kite', 'none'], seed >>> 8),
      gear: pick<Gear>(['none', 'helm', 'hood', 'none', 'band'], seed >>> 10), weapon: pick<Weapon>(['sword', 'axe', 'mace', 'spear', 'scimitar'], seed >>> 12),
    });
  }
  const folk = FOLK.find(([rule]) => rule.test(text))?.[1](seed) ?? {};
  const trade = TRADES.find(([rule]) => rule.test(text))?.[1](seed >>> 3) ?? {};
  const p: Person = { ...base, ...folk, ...trade, off: trade.off ?? (trade.weapon ? 'none' : base.off) };
  if (look) {
    dress(p, look, text);
  }
  if (/\borcs?\b|orog|gnoll/.test(text) && !trade.weapon) {
    p.weapon = pick<Weapon>(['axe', 'greataxe', 'spear', 'flail'], seed >>> 3);
    p.outfit = 'fur';
  }
  Object.assign(p, BY_ICON[icon]);
  if (HEAVY.test(p.weapon) && p.off !== 'book' && p.off !== 'orb') {
    p.off = 'none';
  }
  if (p.head !== 'person' && p.head !== 'elf' && p.head !== 'orc' && p.head !== 'goblin' && (p.gear === 'greathelm' || p.gear === 'helm' || p.gear === 'wizard' || p.gear === 'hat' || p.gear === 'veil')) {
    p.gear = 'none';
  }
  return person(p);
}

/** O que a ficha veste manda no que o ofício sugeriu. */
function dress(p: Person, look: Appearance, text: string): void {
  const armor = look.armor ?? 'NENHUMA';
  if (/PLACAS|MEIA_ARMADURA|TALAS|PEITORAL/.test(armor)) {
    p.outfit = 'plate';
  } else if (/MALHA|ANEIS|BRUNEA/.test(armor)) {
    p.outfit = 'mail';
  } else if (/PELES/.test(armor)) {
    p.outfit = 'fur';
  } else if (/COURO|ACOLCHOADA/.test(armor)) {
    p.outfit = 'leather';
  }
  const arm = ARMS.find(([rule]) => rule.test(look.weapon ?? ''))?.[1];
  if (arm) {
    p.weapon = arm;
    p.back = arm === 'bow' ? 'quiver' : p.back === 'quiver' ? 'none' : p.back;
    p.off = p.off === 'dagger' && arm !== 'dagger' && arm !== 'shortsword' ? 'none' : p.off;
  }
  if (look.shield) {
    p.off = /paladin/.test(text) ? 'kite' : 'round';
  } else if (look.armor && (p.off === 'round' || p.off === 'kite')) {
    p.off = 'none';
  }
}

// ---------- criaturas

const WOLF: Quad = { hide: '#6b6660', long: 0.5, girth: 0.17, leg: 0.34, neck: 0.2, rise: 0.55, head: 0.13, snout: 0.16, ears: 'point', tail: 'bushy' };
const CAT: Quad = { hide: '#c89a52', long: 0.55, girth: 0.16, leg: 0.32, neck: 0.16, rise: 0.4, head: 0.14, snout: 0.08, ears: 'round', tail: 'thin', eyes: '#d8ff6a' };
const BEAR: Quad = { hide: '#5b4030', long: 0.48, girth: 0.25, leg: 0.28, limb: 0.1, neck: 0.16, rise: 0.35, head: 0.17, snout: 0.13, ears: 'round', tail: 'stub' };
const HORSE: Quad = { hide: '#7a4f30', long: 0.5, girth: 0.17, leg: 0.52, limb: 0.045, neck: 0.42, rise: 0.75, head: 0.105, snout: 0.22, ears: 'point', tail: 'tuft', mane: '#2b1d18', crest: true, hooves: true };
const OX: Quad = { hide: '#5b4030', long: 0.52, girth: 0.25, leg: 0.34, limb: 0.075, neck: 0.16, rise: 0.25, head: 0.16, snout: 0.16, ears: 'round', tail: 'tuft', hooves: true };
const DEER: Quad = { hide: '#a8743f', belly: '#d8c4a0', long: 0.44, girth: 0.14, leg: 0.5, limb: 0.035, neck: 0.36, rise: 0.8, head: 0.095, snout: 0.14, ears: 'point', tail: 'stub', horns: 'antlers', hooves: true };
const RODENT: Quad = { hide: '#6b5a50', long: 0.36, girth: 0.18, leg: 0.13, neck: 0.08, rise: 0.2, head: 0.13, snout: 0.15, ears: 'round', tail: 'thin' };

const BIRDS = [
  { plume: '#6b4a30', wing: '#4f3626', beak: '#e0b040', head: '#ece6da' }, { plume: '#2b2b36', wing: '#1f1f28', beak: '#4a4a52' },
  { plume: '#a8825a', wing: '#7a5a3a', beak: '#d8a83a' }, { plume: '#8a7a68', wing: '#5f5348', beak: '#d8c08a', owl: true },
];

const SCALES: Record<string, [string, string]> = {
  azul: ['#2f5fa8', '#8fb0d8'], branco: ['#dfe6ea', '#a8c4d0'], negro: ['#2b2a30', '#6a5a70'], verde: ['#3f7a3f', '#a8b85a'], vermelho: ['#a82c24', '#e08a4a'],
  bronze: ['#8a6a34', '#5fa08a'], cobre: ['#b8683a', '#e0a87a'], latao: ['#c8a04a', '#e8d8a0'], ouro: ['#d8a82c', '#f3dc8a'], prata: ['#b8c0cc', '#e8eef4'], sombras: ['#3f2430', '#6a4a7a'],
};

function scaled(name: string, o: Parameters<typeof dragon>[2] = {}): Sculpt {
  const known = /sombras/.test(name) ? 'sombras' : Object.keys(SCALES).find((k) => name.includes(k));
  const [hide, belly] = SCALES[known ?? pick(Object.keys(SCALES), hash(name))];
  return dragon(hide, belly, { small: /filhote|pseudo/.test(name), ...o });
}

const monster = (head: Head, skin: string, more: Partial<Person> = {}) => (_: string, n: number): Sculpt =>
  person({ ...human(n, 'ENEMY'), head, skin, beard: 0, cut: 4, outfit: 'rags', cape: false, weapon: 'claws', off: 'claws', ...more });

/** Tronco de gente sobre outro corpo. */
const bust = (n: number, more: Partial<Person>): Sculpt => person({ ...human(n, 'ENEMY'), beard: 0, outfit: 'rags', cape: false, ...more, bust: true });

const giant = (skin: string, hair: string, more: Partial<Person> = {}) => monster('person', skin, { hair, cut: 1, beard: 2, outfit: 'fur', weapon: 'club', off: 'none', wide: 1.22, high: 1.04, ...more });

const horse = (o: Partial<Quad> = {}) => () => quadruped({ ...HORSE, ...o });

const demon = (n: number, skin: string, more: Partial<Person> = {}) => person({
  ...human(n, 'ENEMY'), head: 'tiefling', skin, beard: 0, cut: 4, outfit: 'rags', cape: false, weapon: 'claws', off: 'claws', back: 'wings', tail: true, wide: 1.12, high: 1.03, ...more,
});
const fiend = (n: number): Sculpt => demon(n, pick(['#8a2c2c', '#5a2a3a', '#7a4a2c', '#4a3a5a'], n), { weapon: pick<Weapon>(['claws', 'trident', 'whip', 'scimitar'], n >>> 3) });

/** A primeira regra que combina decide; por isso as mais específicas vêm antes. */
const CREATURES: [RegExp, (name: string, seed: number) => Sculpt][] = [
  [/enxame/, (t) => swarm(/morcego/.test(t) ? 'bat' : /corvo/.test(t) ? 'crow' : /rato/.test(t) ? 'rat' : /serpente|cobra/.test(t) ? 'snake' : /piranha/.test(t) ? 'fish' : 'insect')],
  // Dragões
  [/tartaruga-dragao/, () => dragon('#4f6a4a', '#a8a86a', { shell: true })],
  [/wyvern/, () => dragon('#5f4a3a', '#a8825a', { arms: false })],
  [/meio-dragao/, (_, n) => someone('sword', 'ENEMY', 'meio-dragao guerreiro', n)],
  [/drag(ao|oa|oes)/, (t) => scaled(t)],
  // Mortos-vivos
  [/esqueleto de cavalo/, horse({ hide: BONE, mane: undefined, eyes: '#ff5a3c', girth: 0.13 })],
  [/esqueleto de minotauro/, monster('bull', BONE, { outfit: 'bones', hair: '#8a8478', weapon: 'greataxe', off: 'none', wide: 1.2 })],
  [/esquelet/, (_, n) => LEGACY['skull'](n)],
  [/ogro zumbi/, giant('#7d8a68', '#3a3a34', { hunched: true, weapon: 'claws', off: 'claws', beard: 0, cut: 4, outfit: 'rags' })],
  [/observador zumbi/, () => eyeball('#7d8a68', '#b8ff6a', { stalks: false })],
  [/tirano da morte/, () => eyeball(BONE, '#ff3c3c', { stalks: true, dead: true })],
  [/observador/, () => eyeball('#8a5a6a', '#ffb03c', { stalks: true })],
  [/esporo de gas/, () => eyeball('#a8a08a', '#c8c0a0', { stalks: false })],
  [/zumbi|carnical|livido|inumano|\bmanes|lemure/, (t, n) => monster(/lemure|manes/.test(t) ? 'cyclops' : 'person', pick(['#7d8a68', '#8a9a8a', '#9a8f7a'], n), { hunched: true, cut: n % 5, hair: '#3a3a34' })(t, n)],
  [/mumia/, monster('person', '#c8b88a', { outfit: 'wraps', color: '#d8cba0', trim: '#b8a878', hunched: true })],
  [/\blich/, (_, n) => person({ ...human(n, 'ENEMY'), head: 'skull', outfit: 'robe', color: '#3a2c4a', trim: '#6fa86a', weapon: 'staff', off: 'orb', gear: 'crown', cape: true, high: 1.06 })],
  [/banshee/, () => ghost('#b8c8d0', '#ff5a5a', { hair: '#e8eef4' })],
  [/sombra|espectro|aparicao|fantasma|assombracao/, (t) => ghost(/sombra/.test(t) ? '#25222c' : /aparicao/.test(t) ? '#3a3444' : '#8f9fb0', /sombra|aparicao/.test(t) ? '#ff5a3c' : '#8fe0ff', { crown: /aparicao/.test(t) })],
  [/fogo-fatuo/, () => wisp('#8affc8', '#f0fff8')],
  [/garra rastejante/, () => bug({ shell: '#9a9a86', legs: 6, abdomen: 0, headless: true })],
  [/vampir/, (_, n) => person({ ...human(n, 'ENEMY'), skin: '#d8d0d0', hair: '#1c1416', cut: 1, beard: 0, outfit: 'cloth', color: '#5a1a24', cape: true, weapon: 'rapier' })],
  // Corpos mistos
  [/centaur/, (_, n) => quadruped({ ...HORSE, headless: true }).graft(bust(n, { weapon: 'bow', back: 'quiver', cut: 1, skin: '#b9835f' }), { at: [0, -0.12, 0.3], size: 0.92 })],
  [/drider/, (_, n) => bug({ shell: '#2f2a33', legs: 8, abdomen: 0.32, fuzz: '#7a2430', headless: true }).graft(bust(n, { head: 'elf', skin: '#4f4863', hair: '#e8e4ee', cut: 1, weapon: 'scimitar' }), { at: [0, -0.35, 0.12], size: 0.98 })],
  [/lamia/, (_, n) => quadruped({ ...CAT, headless: true, tail: 'tuft' }).graft(bust(n, { weapon: 'dagger', cut: 1 }), { at: [0, -0.32, 0.3], size: 0.95 })],
  [/marilith/, (_, n) => serpent({ hide: '#6a2f4a', belly: '#c88a8a', thick: 0.12, bust: bust(n, { weapon: 'scimitar', off: 'dagger', cut: 1, skin: '#b8687a', gear: 'crown' }) })],
  [/yuan-ti (abomina|mestic)/, (_, n) => serpent({ hide: '#5f7a3a', belly: '#d8c58a', thick: 0.12, bust: bust(n, { head: 'lizard', skin: '#5f7a3a', weapon: 'scimitar' }) })],
  [/sirenideo|sereia/, (_, n) => serpent({ hide: '#3f7a8a', belly: '#9ccfda', thick: 0.12, bust: bust(n, { skin: '#6fa8a8', hair: '#2f5a4a', cut: 1, weapon: 'trident' }) })],
  [/harpia/, monster('person', '#b89a7a', { hair: '#5b3520', cut: 1, back: 'feathers', weapon: 'claws' })],
  [/androesfinge|esfinge/, () => quadruped({ ...CAT, mane: '#8a5a24', wings: { color: '#d8b87a', feathers: true }, mask: '#d9a98a', snout: 0.03 })],
  // Voadores e montarias aladas
  [/urso-coruja/, () => quadruped({ ...BEAR, hide: '#7a6248', beak: '#d8a83a', mask: '#d8c8a8', ears: 'point', eyes: '#ffb52e' })],
  [/hipogrifo/, horse({ beak: '#d8a83a', mask: '#d8c8a8', wings: { color: '#a8825a', feathers: true }, mane: undefined })],
  [/grifo/, () => quadruped({ ...CAT, beak: '#d8a83a', mask: '#ece6da', wings: { color: '#8a6a44', feathers: true }, ears: 'point', neck: 0.24, rise: 0.7, tail: 'tuft' })],
  [/peryton/, () => quadruped({ ...DEER, wings: { color: '#3f6a4a', feathers: true }, hide: '#4a5a44', eyes: '#ff5a3c' })],
  [/pegaso/, horse({ hide: '#f0ece6', mane: '#d8d2c6', wings: { color: '#faf6ee', feathers: true } })],
  [/pesadelo/, horse({ hide: '#1f1a20', mane: '#ff7a30', fire: true, eyes: '#ff5a3c' })],
  [/unicornio/, horse({ hide: '#f3efe8', mane: '#c8b8e0', horns: 'unicorn' })],
  [/cavalo marinho/, () => serpent({ hide: '#c8944a', belly: '#e8c88a', thick: 0.1, horns: true })],
  [/cavalo|ponei|mula|egua/, (t, n) => quadruped({ ...HORSE, hide: pick(['#7a4f30', '#4a3226', '#a8825a', '#8f8a86', '#2b2422'], n), ...(/mula|ponei/.test(t) ? { ears: 'long' as const, leg: 0.42 } : {}) })],
  [/manticora/, () => quadruped({ ...CAT, hide: '#a8643a', mane: '#5b2c1c', wings: { color: '#5a2a22', feathers: false }, tail: 'sting', eyes: '#ff8a3c' })],
  [/quimera/, () => quadruped({ ...CAT, hide: '#b8823f', necks: 3, horns: 'ram', wings: { color: '#7a2c24', feathers: false }, neck: 0.3, rise: 0.6 })],
  [/hidra/, () => quadruped({ hide: '#4f6a4a', belly: '#a8a86a', long: 0.42, girth: 0.24, leg: 0.22, limb: 0.09, neck: 0.62, rise: 0.8, head: 0.095, snout: 0.15, tail: 'thin', necks: 5, eyes: '#ffcf3c', spikes: '#2f4a34' })],
  [/couatl/, () => serpent({ hide: '#3f8a6a', belly: '#e8c84a', thick: 0.1, wings: true })],
  // Serpentes e vermes
  [/naga dos ossos/, () => serpent({ hide: BONE, belly: '#a89a78', thick: 0.09, bone: true, hood: true })],
  [/\bnaga/, (t) => serpent({ hide: /guardi/.test(t) ? '#3f7a5a' : '#5a3a6a', belly: '#d8b85a', thick: 0.12, hood: true, horns: true })],
  [/serpente de fogo/, () => serpent({ hide: '#7a2c1c', belly: '#ff9a3c', thick: 0.11, fire: true, horns: true })],
  [/verme da carnica/, () => serpent({ hide: '#a8b878', belly: '#d8d8a0', thick: 0.17, legs: true, feelers: true })],
  [/remorhaz/, () => serpent({ hide: '#3f6a8a', belly: '#ff7a4a', thick: 0.17, legs: true, horns: true, maw: true })],
  [/\bverme\b|\blarva/, () => serpent({ hide: '#6a3f6a', belly: '#a87a9a', thick: 0.18, maw: true })],
  [/centopeia/, () => serpent({ hide: '#7a3a24', belly: '#d8a04a', thick: 0.09, legs: true, feelers: true })],
  [/behir/, () => crawler('#2f4f8a', '#a8b8d8', { snout: 0.3, many: true, plates: '#c8d0e0' })],
  [/\bgrick/, () => serpent({ hide: '#6a6f5a', belly: '#a8a88a', thick: 0.13, feelers: true, maw: true })],
  [/serpente|cobra|vibora|jiboia/, (t, n) => serpent({ hide: /constritora/.test(t) ? '#7a6238' : pick(['#5f7a3a', '#7a5a2c', '#8a3a2c'], n), belly: '#d8c58a', thick: /constritora/.test(t) ? 0.13 : 0.085, hood: /venenosa/.test(t) })],
  // Artrópodes
  [/homem-aranha|ettercap/, monster('fish', '#6a5a6a', { hunched: true, wide: 1.1 })],
  [/\baranha/, (t, n) => bug({ shell: /interplanar/.test(t) ? '#4a5a8a' : /lobo/.test(t) ? '#6b5a45' : '#2f2a33', legs: 8, abdomen: 0.32, fuzz: /interplanar/.test(t) ? '#a8c8ff' : pick(['#7a2430', '#8a6a2c'], n) })],
  [/escorpiao/, () => bug({ shell: '#5a3a24', legs: 8, abdomen: 0.2, tail: true, pincers: true })],
  [/caranguejo/, () => bug({ shell: '#b8543a', legs: 8, abdomen: 0, pincers: true, flat: true, glow: '#ffe08a' })],
  [/chuul/, () => bug({ shell: '#4f6a6a', legs: 8, abdomen: 0.3, pincers: true, feelers: true })],
  [/vespa|chasme/, () => bug({ shell: '#c8a02c', legs: 6, abdomen: 0.24, wings: true, fuzz: '#2b2422', feelers: true })],
  [/stirge/, () => bird({ plume: '#7a3f34', wing: '#5a2a24', beak: '#c8a88a', bat: false, long: true })],
  [/besouro|ankheg|monstro da ferrugem|inseto/, (t) => bug({ shell: /fogo/.test(t) ? '#3a2420' : /ferrugem/.test(t) ? '#a8643a' : '#7a6a34', legs: 6, abdomen: 0.32, feelers: true, fuzz: /fogo/.test(t) ? '#ff7a30' : undefined, pincers: /ankheg/.test(t) })],
  [/xorn/, () => tentacled('#7a7268', { y: 0.7, arms: 3, maw: true })],
  // Felinos, ursos, cães
  [/pantera deslocadora/, () => quadruped({ ...CAT, hide: '#2f2c44', tentacles: '#c85a6a' })],
  [/pantera/, () => quadruped({ ...CAT, hide: '#29262e' })],
  [/dentes-de-sabre/, () => quadruped({ ...CAT, hide: '#b8874a', horns: 'tusks', marks: { color: '#7a5230' } })],
  [/tigre/, () => quadruped({ ...CAT, hide: '#d8822c', belly: '#f0e6d4', marks: { color: '#2b1d18' } })],
  [/\bleao|\bleoa/, () => quadruped({ ...CAT, mane: '#7a4a22', tail: 'tuft' })],
  [/\bgat[oa]\b|lince/, (_, n) => quadruped({ ...CAT, hide: pick(['#8f8a86', '#2b2422', '#c8823f'], n), ears: 'point' })],
  [/homem-urso/, monster('beast', '#5b4030', { wide: 1.25 })],
  [/\burs[oa]/, (t) => quadruped({ ...BEAR, hide: /polar/.test(t) ? '#ece8e0' : /negro/.test(t) ? '#2b2624' : '#6b4630' })],
  [/homem-lobo|lobisomem|homem-tigre/, monster('beast', '#6b6660', { hunched: true, hair: '#4a4640', wide: 1.15 })],
  [/homem-(rato|javali)/, (t, n) => monster('beast', /rato/.test(t) ? '#7a6a5c' : '#5b4030', { outfit: 'leather', weapon: /rato/.test(t) ? 'shortsword' : 'hammer', off: 'none', tail: /rato/.test(t), wide: /rato/.test(t) ? 0.95 : 1.2 })(t, n)],
  [/cao infernal/, () => quadruped({ ...WOLF, hide: '#5a1f1a', fire: true, eyes: '#ffb03c', ears: 'point' })],
  [/cao da morte/, () => quadruped({ ...WOLF, hide: '#2b2624', necks: 2, eyes: '#ff5a3c' })],
  [/\bcao\b|mastim|cachorr|chacal/, (_, n) => quadruped({ ...WOLF, hide: pick(['#a8743f', '#4a3a30', '#c8a878'], n), tail: 'thin', ears: n % 2 ? 'round' : 'point' })],
  [/hiena/, () => quadruped({ ...WOLF, hide: '#a8905f', marks: { color: '#4a3a2c', spots: true }, mane: '#5b4630', crest: true, tail: 'stub' })],
  [/\blobo|\bloba\b|worg|raposa/, (t) => quadruped({ ...WOLF, hide: /invernal/.test(t) ? '#e4ebf0' : /worg/.test(t) ? '#3a3230' : /atroz/.test(t) ? '#4f4a48' : /raposa/.test(t) ? '#c8642c' : '#77716a', eyes: /invernal/.test(t) ? '#8fd6ff' : '#ffcf5a', girth: /atroz|worg/.test(t) ? 0.2 : 0.17 })],
  // Outros bichos
  [/gorgon/, () => quadruped({ ...OX, hide: '#5a5f68', horns: 'bull', spikes: '#8d95a0', eyes: '#9aff6a' })],
  [/minotauro/, monster('bull', '#6b4630', { weapon: 'greataxe', off: 'none', hair: '#3a2820', wide: 1.25, high: 1.05, outfit: 'fur' })],
  [/triceratops/, () => quadruped({ ...OX, hide: '#7a7a5a', belly: '#b8b088', horns: 'trike', tail: 'club', hooves: false, girth: 0.28, leg: 0.24 })],
  [/anquilossauro/, () => quadruped({ ...OX, hide: '#6a6244', spikes: BONE, tail: 'club', hooves: false, girth: 0.28, leg: 0.18, horns: undefined })],
  [/bulette/, () => quadruped({ ...OX, hide: '#5f6a78', spikes: '#8a97a8', hooves: false, girth: 0.28, leg: 0.2, tail: 'stub', horns: undefined, snout: 0.24, eyes: '#ffb03c' })],
  [/rinoceronte/, () => quadruped({ ...OX, hide: '#7f7a78', horns: 'rhino', girth: 0.28, leg: 0.24 })],
  [/mamute/, () => quadruped({ ...OX, hide: '#5b3f2c', trunk: true, ears: 'flap', horns: 'tusks', hump: true, girth: 0.3, head: 0.19, rise: 0.5, limb: 0.11, hooves: false })],
  [/elefante/, () => quadruped({ ...OX, hide: '#8a878a', trunk: true, ears: 'flap', horns: 'tusks', girth: 0.3, head: 0.18, rise: 0.4, limb: 0.11, hooves: false })],
  [/camelo/, horse({ hide: '#c8a068', hump: true, mane: undefined, rise: 0.6 })],
  [/javali|porco/, () => quadruped({ ...OX, hide: '#5b4636', horns: 'tusks', girth: 0.22, leg: 0.2, limb: 0.05, head: 0.15, mane: '#2b1d18', crest: true })],
  [/\bbode|cabra|carneiro/, () => quadruped({ ...DEER, hide: '#d8d0c0', horns: 'ram', leg: 0.38, girth: 0.17, neck: 0.24 })],
  [/veado|\balce|cervo/, (t) => quadruped({ ...DEER, ...(/alce/.test(t) ? { hide: '#5b4030', girth: 0.18 } : {}) })],
  [/touro|\bboi\b|vaca|bufalo/, () => quadruped({ ...OX, horns: 'bull' })],
  [/\brato|ratazana/, () => quadruped(RODENT)],
  [/texugo|arminho|doninha|furao/, (t) => quadruped({ ...RODENT, hide: /texugo/.test(t) ? '#4a4648' : '#8a5a34', belly: '#ece6da', mask: /texugo/.test(t) ? '#ece6da' : undefined, tail: 'bushy', long: 0.46, girth: /texugo/.test(t) ? 0.18 : 0.12 })],
  [/gorila|babuino|macaco|yeti/, (t, n) => monster('person', /yeti/.test(t) ? '#e8eef0' : /babuino/.test(t) ? '#8a7a5a' : '#3a3636', { hunched: true, wide: 1.35, high: 0.95, hair: /yeti/.test(t) ? '#f3f6f8' : '#2b2826', cut: 0, beard: 1, outfit: /yeti/.test(t) ? 'fur' : 'rags', trim: '#dfe6ea' })(t, n)],
  [/tiranossauro|alossauro|dinossauro/, (t) => (/tirano/.test(t) ? theropod('#6a5a34', '#b8a878') : theropod('#5a6a3a', '#b8b078'))],
  [/crocodilo|jacare/, () => crawler('#4f5f3a', '#c8c08a', { snout: 0.42 })],
  [/basilisco/, () => crawler('#6a7a5a', '#a8b088', { many: true, plates: '#4a5a44', eyes: '#8affc8' })],
  [/homem-lagarto/, (_, n) => someone('sword', 'ENEMY', 'povo lagarto', n)],
  [/povo lagarto/, (t, n) => someone('sword', 'ENEMY', t, n)],
  [/lagarto|salamandra/, () => crawler('#7a8a4a', '#d8cf9a')],
  [/\bsapo|\bra\b/, (_, n) => frog(pick(['#5f7a34', '#7a6238'], n), '#d8d09a')],
  // Aves e voadores
  [/morcego/, () => bird({ plume: '#4a3a3a', wing: '#33262c', beak: '#2b2422', bat: true })],
  [/coruja/, () => bird({ ...BIRDS[3], owl: true })],
  [/abutre/, () => bird({ plume: '#3a3230', wing: '#2b2422', beak: '#c8a88a', head: '#c8808a', bald: true })],
  [/corvo/, () => bird(BIRDS[1])],
  [/bico de machado/, () => bird({ plume: '#7a6a5a', wing: '#5a4c40', beak: '#d8a83a', bald: true })],
  [/cocatriz/, () => bird({ plume: '#a8743a', wing: '#4a5a3a', beak: '#d8a83a', crest: '#c8283c', head: '#c85a3a' })],
  [/pteranodonte/, () => bird({ plume: '#8a7a5a', wing: '#6a5a40', beak: '#c8a878', long: true, crest: '#b8543a', bat: false })],
  [/aguia|falcao|\broca\b|gaviao|\bave\b/, (t) => bird(/falcao/.test(t) ? BIRDS[2] : BIRDS[0])],
  // Água
  [/tubarao/, () => fish('#6f7f8a', '#e4e8ea', { fin: 0.26, teeth: true })],
  [/baleia|\borca/, () => fish('#1f2228', '#f3f3f0', { fin: 0.34, patch: '#f3f3f0', teeth: true })],
  [/piranha|peixe/, () => fish('#4f7a5a', '#c8543a', { fin: 0.12, teeth: true })],
  [/plesiossauro/, () => serpent({ hide: '#4a6a78', belly: '#a8c0c0', thick: 0.15 })],
  [/polvo|lula|kraken/, () => tentacled('#a8543f', { y: 0.55, arms: 8 })],
  // Aberrações, limos e plantas
  [/abocanhador|matraqueante/, () => blob('#c8988a')],
  [/devorador de mentes|ilitide/, (_, n) => person({ ...human(n, 'ENEMY'), head: 'squid', skin: '#9a7aa8', outfit: 'robe', color: '#2c2436', trim: '#c79a4b', cape: true, weapon: 'fists', off: 'orb' })],
  [/otyugh/, () => tentacled('#7a6a4a', { y: 0.5, arms: 5, maw: true, stalk: true })],
  [/grell/, () => tentacled('#c8a08a', { y: 1, arms: 10, brain: true, beak: '#d8a83a' })],
  [/perfurador/, () => ooze('#6a6460', '#a8a098')],
  [/mantor/, () => bird({ plume: '#3a3a4a', wing: '#2b2b38', beak: '#3a3a4a', bat: true })],
  [/notico/, monster('cyclops', '#8a9a7a', { hunched: true })],
  [/slaad/, (t, n) => monster('fish', /azul/.test(t) ? '#3f6aa8' : /vermelho/.test(t) ? '#b83a2c' : /verde/.test(t) ? '#4f8a3a' : '#7f7f86', { wide: 1.3, high: 0.98, hunched: true })(t, n)],
  [/gosma|\blimo\b|cubo|pudim|geleia/, (t) => (/ocre/.test(t) ? ooze('#b8862c', '#ffe08a') : /cinzento/.test(t) ? ooze('#6f747a', '#b8c4cc') : ooze('#5f9a3a', '#c8ff8a'))],
  [/miconide|fungo|guinchador|cogumelo/, (t) => mushroom(/violeta/.test(t) ? '#7a4a9a' : /guinchador/.test(t) ? '#a87a5a' : /soberano/.test(t) ? '#a83a4a' : '#b86a3a', '#d8cba8', !/violeta|guinchador/.test(t))],
  [/arvore|\bente\b|arvoroso/, () => treant('#5a4230', '#4a6a33')],
  [/arbusto|vinha|galho|espeto|infectad/, (t) => shrub(/infectad/.test(t) ? '#6a7a4a' : '#4a6a33', '#5a4230', /infectad/.test(t))],
  [/horror de gancho/, monster('bird', '#7a7268', { trim: '#5a544c', hunched: true, wide: 1.2 })],
  // Elementais
  [/magmin/, () => elemental('fire', '#ff6a24', '#ffd27a')],
  [/mephit/, (t, n) => demon(n, /gelo/.test(t) ? '#a8d4e4' : /lama/.test(t) ? '#6b5238' : /magma/.test(t) ? '#c8482c' : /poeira/.test(t) ? '#b8a878' : '#8f8f98', { wide: 0.9, high: 0.78 })],
  [/elemental|anomalia|genio|djinn|efreet|cacador invisivel/, (t) => (/fogo|efreet/.test(t) ? elemental('fire', '#ff7a30', '#ffe08a') : /agua/.test(t) ? elemental('water', '#2f7a9a', '#bfe6f0')
    : /terra/.test(t) ? elemental('earth', '#7a6650', '#5f5040') : elemental('air', '#c8d4dc', '#eef4f8'))],
  [/gargula/, (_, n) => demon(n, '#77727a')],
  [/galeb/, () => golem('#7d7881', '#5f5a64', true)],
  // Constructos
  [/golem de carne/, () => golem('#9aa88a', '#7a8a6a', false, true)],
  [/golem|colosso|estatua/, (t) => (/ferro/.test(t) ? golem('#5a5f68', '#3d3f47') : golem('#8a858c', '#6a666e'))],
  [/monodrone/, () => automaton(1)], [/bidrone/, () => automaton(2)], [/tridrone/, () => automaton(3)], [/quadrone/, () => automaton(4)], [/pentadrone/, () => automaton(5)],
  [/espada voadora/, flyingSword], [/tapete/, carpet], [/mimico/, mimic],
  [/armadura animada|horror de elmo/, (t, n) => person({ ...human(n, 'ENEMY'), skin: '#1c1416', beard: 0, outfit: 'plate', gear: 'greathelm', cape: /horror/.test(t), weapon: /horror/.test(t) ? 'greatsword' : 'sword', off: 'none' })],
  [/homunculo/, (_, n) => demon(n, '#a8825a', { wide: 0.75, high: 0.65 })],
  // Gigantes
  [/ciclope/, monster('cyclops', '#c89473', { outfit: 'fur', weapon: 'club', off: 'none', wide: 1.22, beard: 1 })],
  [/ettin|fomori/, giant('#a89a7a', '#3a2820', { head: 'orc', weapon: 'flail', off: 'round' })],
  [/gigante (do|de|da|das) /, (t, n) => (/gelo/.test(t) ? giant('#9db8c9', '#e8eef4', { weapon: 'greataxe', gear: 'horned' }) : /fogo/.test(t) ? giant('#4a3a3a', '#ff7a30', { weapon: 'greatsword', outfit: 'plate' })
    : /pedra/.test(t) ? giant('#8f8a92', '#6a666e', { beard: 0, cut: 4, outfit: 'rags' }) : /nuven/.test(t) ? giant('#d8e0ec', '#f3f6f8', { weapon: 'mace', outfit: 'cloth', color: '#5a7ab0', cape: true })
      : /tempestade/.test(t) ? giant('#8a9ac8', '#d8d2f0', { weapon: 'greatsword', outfit: 'cloth', color: '#3a3f7a', cape: true, gear: 'crown' }) : giant('#c89473', '#5b3520'))(t, n)],
  [/troll/, monster('orc', '#5f7a4a', { hunched: true, hair: '#2f3a24', cut: 3, wide: 1.12, high: 1.12 })],
  [/ogro/, giant('#a89a5a', '#2b1d18', { head: 'orc', beard: 0, cut: 3 })],
  // Corruptores e fadas
  [/bruxa/, monster('goblin', '#6a8a6a', { hair: '#2f3a34', cut: 1, outfit: 'robe', color: '#3a3444', weapon: 'claws', hunched: true })],
  [/erinia/, (_, n) => demon(n, '#d9a98a', { back: 'feathers', head: 'person', cut: 1, hair: '#2b1d18', outfit: 'mail', weapon: 'sword', off: 'none', tail: false, wide: 0.98 })],
  [/arcanaloth/, monster('beast', '#6b5a45', { outfit: 'robe', color: '#5a2436', weapon: 'staff', off: 'book' })],
  [/vrock/, monster('bird', '#7a6a6a', { back: 'feathers', trim: '#4a3a3a', wide: 1.2 })],
  [/hezrou/, monster('fish', '#5f7a3a', { wide: 1.35, hunched: true })],
  [/nalfeshnee/, (_, n) => demon(n, '#8a5a44', { head: 'beast', wide: 1.4 })],
  [/dretch/, monster('goblin', '#a8b08a', { hunched: true, wide: 1.1, high: 0.75 })],
  [/mezzoloth/, () => bug({ shell: '#5a6a4a', legs: 6, abdomen: 0.26, pincers: true, feelers: true })],
  [/demonio das sombras/, () => ghost('#25222c', '#b06aff')],
  [/diabrete/, (_, n) => demon(n, '#a83a2c', { wide: 0.78, high: 0.7 })],
  [/pixie|sprite|\bfada/, (_, n) => person({ ...human(n, 'ALLY'), head: 'elf', beard: 0, cut: 1, outfit: 'cloth', cape: false, back: 'feathers', weapon: 'rapier', color: '#7ab86a', wide: 0.75, high: 0.75 })],
  [/satiro/, monster('tiefling', '#b9835f', { outfit: 'fur', trim: '#5b3520', weapon: 'fists', off: 'none', back: 'lute', cut: 1, hair: '#5b3520', beard: 1 })],
  [/medusa/, monster('snakes', '#8aa87a', { hair: '#4f7a3a', outfit: 'cloth', color: '#5a4a6a', weapon: 'bow', back: 'quiver', off: 'none' })],
  [/duplo/, monster('person', '#b8b4b8', { outfit: 'cloth', color: '#5a5a62', weapon: 'fists', off: 'none' })],
  [/diab|demoni|balor|ultroloth|nycaloth|succub|incubo|corruptor/, (_, n) => fiend(n)],
];

/** Asas e capas são folhas finas: precisam dos dois lados. */
export const FIGURE_SIDE = DoubleSide;
