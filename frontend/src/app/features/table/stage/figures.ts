import { CylinderGeometry, DoubleSide, Shape, ShapeGeometry, SphereGeometry } from 'three';
import { plain } from '../../../core/compendium';
import { TokenKind } from '../../../core/models';
import { Model, Sculpt, hash, pick } from './sculpt';

const STEEL = '#aab2bd';
const WOOD = '#6b4a30';
const LEATHER = '#4a3326';
const BONE = '#d9cfb4';
const GOLD = '#c79a4b';

const CLOAKS: Record<TokenKind, readonly string[]> = {
  PLAYER: ['#2f7f95', '#4b4fa0', '#7b3f7d', '#a8612c', '#2f7a63'],
  ALLY: ['#5f8038', '#7d7a33', '#3f7a55'],
  ENEMY: ['#7a2430', '#5e2a22', '#4f2338', '#6b3a1f'],
};
const SKINS = ['#d9a98a', '#b9835f', '#8a5a40', '#e2bb9e', '#6e4632'];
const HAIR = ['#2b1d18', '#5b3520', '#a9793f', '#8f8a86', '#7a2c1c'];
const HIDES = ['#5a4a42', '#6e5b45', '#4a4a52', '#7a6248'];

interface Look {
  cloak: string;
  skin: string;
  hair: string;
  hide: string;
}

const cache = new Map<string, Model>();

/** Miniatura de um token, com 1,5 m de base; quem usa escala pelo tamanho da criatura. */
export function figure(icon: string, kind: TokenKind, name: string): Model {
  const base = plain(name).replace(/ \d+$/, '');
  const seed = hash(base);
  const key = `${icon}|${kind}|${seed}`;
  const known = cache.get(key);
  if (known) {
    return known;
  }
  const look: Look = {
    cloak: pick(CLOAKS[kind], seed), skin: skin(base, seed), hair: pick(HAIR, seed >>> 5), hide: pick(HIDES, seed >>> 3),
  };
  const model = (BUILDERS[icon] ?? ((l: Look) => soldier(l, 'sword')))(look).done();
  cache.set(key, model);
  return model;
}

function skin(name: string, seed: number): string {
  return /goblin|bugbear/.test(name) ? '#7c8f3f' : /\borc|ogro|troll/.test(name) ? '#66794a'
    : /drow|elfo negro/.test(name) ? '#5a5470' : /gigante do gelo/.test(name) ? '#9db8c9' : pick(SKINS, seed >>> 2);
}

const BUILDERS: Record<string, (look: Look) => Sculpt> = {
  sword: (l) => soldier(l, 'sword'),
  axe: (l) => soldier(l, 'axe'),
  bow: (l) => soldier(l, 'bow'),
  shield: (l) => soldier(l, 'shield'),
  staff: (l) => mage(l, false),
  moon: (l) => mage(l, true),
  skull: skeleton,
  claw: horror,
  paw: beast,
  horns: fiend,
};

function head(s: Sculpt, l: Look, y: number, bearded: boolean): void {
  s.rod(0.05, 0.06, 0.1, l.skin, { at: [0, y - 0.15, 0] })
    .ball(0.135, l.skin, { at: [0, y, 0], size: [0.92, 1.08, 0.96] })
    .add(new SphereGeometry(0.15, 14, 8, 0, Math.PI * 2, 0, Math.PI * 0.55), l.hair, { at: [0, y + 0.02, -0.02], turn: [-0.35, 0, 0] })
    .box(0.03, 0.045, 0.04, l.skin, { at: [0, y - 0.01, 0.14] })
    .ball(0.016, '#1c1416', { at: [0.05, y + 0.02, 0.122] }).ball(0.016, '#1c1416', { at: [-0.05, y + 0.02, 0.122] });
  if (bearded) {
    s.cone(0.085, 0.16, l.hair, { at: [0, y - 0.13, 0.075], turn: [Math.PI, 0, 0], size: [1, 1, 0.6] });
  }
}

function cloak(s: Sculpt, color: string, y: number, h: number): void {
  s.add(new CylinderGeometry(0.17, 0.4, h, 14, 1, true, Math.PI * 0.55, Math.PI * 0.9), color, { at: [0, y - h / 2, -0.03] })
    .ring(0.15, 0.045, color, { at: [0, y, 0], turn: [Math.PI / 2, 0, 0] });
}

function soldier(l: Look, weapon: 'sword' | 'axe' | 'bow' | 'shield'): Sculpt {
  const s = new Sculpt();
  const armor = weapon === 'bow' ? LEATHER : weapon === 'axe' ? l.hide : STEEL;
  for (const x of [-0.12, 0.12]) {
    s.box(0.13, 0.1, 0.24, '#2d211c', { at: [x, 0.05, 0.03] })
      .limb(0.08, 0.3, x < 0 ? '#3a2f2c' : '#413430', { at: [x, 0.3, 0] })
      .ball(0.1, armor, { at: [x * 2.15, 1.16, 0], size: [1.1, 0.85, 1] });
  }
  s.rod(0.19, 0.27, 0.3, l.cloak, { at: [0, 0.63, 0], size: [1, 1, 0.8] })
    .limb(0.19, 0.2, armor, { at: [0, 0.98, 0], size: [1.1, 1, 0.78] })
    .rod(0.205, 0.205, 0.07, LEATHER, { at: [0, 0.78, 0], size: [1, 1, 0.82] })
    .box(0.07, 0.06, 0.03, GOLD, { at: [0, 0.78, 0.17] });
  cloak(s, l.cloak, 1.2, 0.95);
  head(s, l, 1.44, weapon === 'axe');
  // Braço direito à frente com a arma, esquerdo com escudo ou arco.
  s.arm([-0.27, 1.13, 0], (a) => {
    a.limb(0.06, 0.24, armor, { at: [-0.29, 0.98, 0.08], turn: [-0.75, 0, 0.12] }).ball(0.065, l.skin, { at: [-0.31, 0.87, 0.22] });
    if (weapon === 'sword' || weapon === 'shield') {
      const long = weapon === 'sword' ? 0.8 : 0.55;
      a.rod(0.02, 0.02, 0.16, LEATHER, { at: [-0.31, 0.87, 0.24], turn: [0.35, 0, 0] })
        .box(0.2, 0.035, 0.05, GOLD, { at: [-0.31, 0.96, 0.27], turn: [0.35, 0, 0] })
        .box(0.065, long, 0.018, '#d5dce4', { at: [-0.31, 0.97 + long * 0.47, 0.28 + long * 0.17], turn: [0.35, 0, 0] });
    } else if (weapon === 'axe') {
      a.rod(0.022, 0.026, 1.05, WOOD, { at: [-0.31, 1.05, 0.28], turn: [0.25, 0, 0] })
        .rod(0.2, 0.2, 0.03, STEEL, { at: [-0.31, 1.47, 0.42], turn: [0.25, 0, Math.PI / 2], size: [0.75, 1, 1] }, 6)
        .rod(0.04, 0.04, 0.1, '#5a5f68', { at: [-0.31, 1.47, 0.39], turn: [0, 0, Math.PI / 2] });
    }
  });
  s.limb(0.06, 0.24, armor, { at: [0.29, 0.98, 0.08], turn: [-0.75, 0, -0.12] }).ball(0.065, l.skin, { at: [0.31, 0.87, 0.22] });
  if (weapon === 'sword') {
    s.rod(0.2, 0.2, 0.04, WOOD, { at: [0.36, 0.92, 0.28], turn: [Math.PI / 2, 0, -0.25] }, 18)
      .ring(0.2, 0.02, STEEL, { at: [0.36, 0.92, 0.29], turn: [0, 0.25, 0] }).ball(0.05, STEEL, { at: [0.365, 0.92, 0.31] });
  } else if (weapon === 'shield') {
    s.box(0.42, 0.62, 0.05, l.cloak, { at: [0.3, 0.84, 0.3], turn: [0, 0.2, 0] })
      .box(0.46, 0.05, 0.06, STEEL, { at: [0.3, 1.14, 0.3], turn: [0, 0.2, 0] }).box(0.06, 0.6, 0.07, GOLD, { at: [0.3, 0.84, 0.305], turn: [0, 0.2, 0] })
      .cone(0.21, 0.2, l.cloak, { at: [0.3, 0.46, 0.3], turn: [Math.PI, 0.2, 0], size: [1, 1, 0.14] });
  } else if (weapon === 'bow') {
    s.ring(0.42, 0.02, WOOD, { at: [0.31, 0.95, 0], turn: [0, -Math.PI / 2, -Math.PI * 0.38], size: [0.7, 1, 1] }, Math.PI * 0.76)
      .rod(0.004, 0.004, 0.78, '#e6dcc8', { at: [0.31, 0.95, 0.11] }, 4)
      .rod(0.07, 0.055, 0.42, LEATHER, { at: [-0.1, 1.05, -0.24], turn: [0, 0, 0.35] });
    for (const x of [-0.03, 0, 0.03]) {
      s.box(0.03, 0.1, 0.006, '#d8d0c4', { at: [-0.19 + x, 1.3, -0.24], turn: [0, 0, 0.35] });
    }
  }
  return s;
}

function mage(l: Look, moon: boolean): Sculpt {
  const s = new Sculpt();
  const robe = moon ? '#d8d2c6' : l.cloak;
  s.rod(0.17, 0.36, 0.78, robe, { at: [0, 0.4, 0], size: [1, 1, 0.9] }, 16)
    .limb(0.175, 0.24, robe, { at: [0, 0.98, 0], size: [1.05, 1, 0.8] })
    .rod(0.19, 0.19, 0.06, GOLD, { at: [0, 0.79, 0], size: [1, 1, 0.86] })
    .box(0.1, 0.62, 0.02, GOLD, { at: [0, 0.45, 0.265], turn: [-0.22, 0, 0] });
  cloak(s, moon ? l.cloak : '#2c2436', 1.2, 1.1);
  head(s, l, 1.42, !moon);
  if (moon) {
    s.add(new SphereGeometry(0.19, 14, 10, Math.PI * 0.08 + Math.PI, Math.PI * 0.84 + Math.PI * 0, 0, Math.PI * 0.8), l.cloak, { at: [0, 1.43, -0.01] })
      .add(new SphereGeometry(0.185, 14, 6, 0, Math.PI * 2, 0, Math.PI * 0.38), l.cloak, { at: [0, 1.45, -0.02], turn: [-0.2, 0, 0] });
  } else {
    s.rod(0.29, 0.31, 0.025, '#2c2436', { at: [0, 1.52, 0], turn: [-0.08, 0, 0] }, 18)
      .cone(0.16, 0.42, '#2c2436', { at: [0, 1.73, -0.03], turn: [-0.16, 0, 0] }).rod(0.158, 0.165, 0.05, GOLD, { at: [0, 1.55, 0], turn: [-0.08, 0, 0] });
  }
  const sleeve = (part: Sculpt, x: number) =>
    part.rod(0.05, 0.11, 0.36, robe, { at: [x, 0.99, 0.09], turn: [-0.9, 0, x * 0.5] }).ball(0.055, l.skin, { at: [x * 1.15, 0.87, 0.25] });
  sleeve(s, 0.27);
  s.arm([-0.25, 1.12, 0], (a) => {
    sleeve(a, -0.27).rod(0.022, 0.028, 1.6, WOOD, { at: [-0.32, 0.8, 0.27] });
    if (moon) {
      a.ring(0.13, 0.025, '#f3dfb2', { at: [-0.32, 1.72, 0.27], turn: [0, 0, Math.PI * 0.6] }, Math.PI * 1.35, true);
    } else {
      a.ring(0.09, 0.02, WOOD, { at: [-0.32, 1.66, 0.27] }).ball(0.065, '#8fd6ff', { at: [-0.32, 1.66, 0.27] }, true);
    }
  });
  return s;
}

function skeleton(l: Look): Sculpt {
  const s = new Sculpt();
  for (const x of [-0.1, 0.1]) {
    s.limb(0.035, 0.3, BONE, { at: [x, 0.62, 0] }).limb(0.03, 0.3, BONE, { at: [x, 0.24, 0.02] }).ball(0.05, BONE, { at: [x, 0.43, 0.02] })
      .box(0.08, 0.05, 0.2, BONE, { at: [x, 0.03, 0.05] })
      .ball(0.055, BONE, { at: [x * 2.1, 1.2, 0] })
      .ball(0.022, '#ff5a3c', { at: [x * 0.5, 1.44, 0.118] }, true);
  }
  const bones = (part: Sculpt, x: number) => part.limb(0.03, 0.22, BONE, { at: [x * 2.5, 1.05, 0], turn: [0, 0, x * 1.4] })
    .limb(0.026, 0.2, BONE, { at: [x * 2.9, 0.88, 0.13], turn: [-1.1, 0, 0] }).ball(0.05, BONE, { at: [x * 2.9, 0.84, 0.27] });
  bones(s, 0.1);
  s.arm([-0.21, 1.2, 0], (a) => bones(a, -0.1).box(0.06, 0.7, 0.018, '#8d7b66', { at: [-0.29, 1.2, 0.4], turn: [0.35, 0, 0] })
    .box(0.18, 0.03, 0.04, '#6b5a45', { at: [-0.29, 0.88, 0.28], turn: [0.35, 0, 0] }));
  s.ball(0.12, BONE, { at: [0, 0.8, 0], size: [1.15, 0.55, 0.7] }).rod(0.03, 0.03, 0.5, BONE, { at: [0, 1.03, -0.04] });
  for (const [y, r] of [[0.95, 0.12], [1.03, 0.145], [1.11, 0.155], [1.19, 0.14]]) {
    s.ring(r, 0.018, BONE, { at: [0, y, 0], turn: [Math.PI / 2, 0, 0], size: [1.1, 0.75, 1] });
  }
  s.ball(0.135, BONE, { at: [0, 1.45, 0], size: [0.92, 1, 1] }).box(0.13, 0.07, 0.1, BONE, { at: [0, 1.33, 0.06] })
    .ball(0.035, '#1c1416', { at: [0.05, 1.44, 0.1] }).ball(0.035, '#1c1416', { at: [-0.05, 1.44, 0.1] });
  cloak(s, l.cloak, 1.22, 0.7);
  return s;
}

function horror(l: Look): Sculpt {
  const s = new Sculpt();
  s.ball(0.34, l.hide, { at: [0, 0.88, -0.02], size: [1.1, 1, 0.9] }).ball(0.25, l.hide, { at: [0, 0.6, 0], size: [1, 0.9, 0.9] })
    .ball(0.2, l.hide, { at: [0, 1.2, 0.2], size: [1, 0.85, 1.15] })
    .box(0.24, 0.05, 0.18, '#3a1a1c', { at: [0, 1.09, 0.34], turn: [0.2, 0, 0] });
  for (let i = 0; i < 5; i++) {
    s.cone(0.05, 0.22, BONE, { at: [0, 1.28 - i * 0.16, -0.22 - Math.sin(i * 0.8) * 0.12], turn: [-1.1 - i * 0.12, 0, 0] })
      .cone(0.018, 0.07, BONE, { at: [-0.09 + i * 0.045, 1.13, 0.42], turn: [Math.PI, 0, 0] });
  }
  for (const x of [-1, 1]) {
    s.limb(0.1, 0.28, l.hide, { at: [x * 0.17, 0.3, 0.02] }).box(0.18, 0.08, 0.28, l.hide, { at: [x * 0.17, 0.05, 0.07] })
      .ball(0.028, '#ffb03c', { at: [x * 0.08, 1.25, 0.385] }, true);
  }
  const claw = (part: Sculpt, x: number) => {
    part.limb(0.085, 0.32, l.hide, { at: [x * 0.42, 0.92, 0.08], turn: [-0.3, 0, x * 0.35] })
      .limb(0.075, 0.32, l.hide, { at: [x * 0.47, 0.58, 0.27], turn: [-0.6, 0, 0] });
    for (const f of [-0.06, 0, 0.06]) {
      part.cone(0.026, 0.2, BONE, { at: [x * 0.47 + f, 0.33, 0.42], turn: [2.6, 0, 0] });
    }
  };
  claw(s, 1);
  s.arm([-0.36, 1.08, 0.03], (a) => claw(a, -1));
  return s;
}

function beast(l: Look): Sculpt {
  const s = new Sculpt();
  s.limb(0.19, 0.5, l.hide, { at: [0, 0.6, -0.08], turn: [Math.PI / 2, 0, 0] }).ball(0.23, l.hide, { at: [0, 0.65, 0.2], size: [0.95, 1.05, 1] })
    .limb(0.13, 0.14, l.hide, { at: [0, 0.82, 0.38], turn: [0.7, 0, 0] })
    .ball(0.15, l.hide, { at: [0, 0.96, 0.48], size: [0.95, 0.95, 1.1] }).rod(0.05, 0.085, 0.2, l.hide, { at: [0, 0.92, 0.66], turn: [Math.PI / 2, 0, 0] })
    .ball(0.032, '#1a1213', { at: [0, 0.94, 0.77] }).limb(0.045, 0.3, l.hide, { at: [0, 0.66, -0.55], turn: [-0.9, 0, 0] });
  for (const x of [-1, 1]) {
    s.cone(0.05, 0.14, l.hide, { at: [x * 0.09, 1.12, 0.43], turn: [-0.15, 0, -x * 0.2] }).ball(0.02, '#ffcf5a', { at: [x * 0.065, 1.0, 0.615] }, true)
      .cone(0.014, 0.05, BONE, { at: [x * 0.035, 0.86, 0.72], turn: [Math.PI, 0, 0] });
    for (const z of [-0.32, 0.26]) {
      s.limb(0.065, 0.2, l.hide, { at: [x * 0.13, 0.42, z] }).limb(0.045, 0.2, l.hide, { at: [x * 0.13, 0.17, z + 0.03] })
        .ball(0.065, l.hide, { at: [x * 0.13, 0.04, z + 0.07], size: [1, 0.6, 1.3] });
    }
  }
  return s;
}

function fiend(l: Look): Sculpt {
  const s = new Sculpt();
  const body = l.cloak;
  const wing = new Shape();
  wing.moveTo(0, 0);
  wing.lineTo(0.35, 0.5);
  wing.lineTo(0.85, 0.42);
  wing.quadraticCurveTo(0.68, 0.18, 0.74, -0.12);
  wing.quadraticCurveTo(0.5, 0.02, 0.44, -0.28);
  wing.quadraticCurveTo(0.26, -0.08, 0, -0.2);
  s.limb(0.21, 0.26, body, { at: [0, 0.98, 0], size: [1.15, 1, 0.85] }).ball(0.2, body, { at: [0, 0.7, 0], size: [1, 0.8, 0.9] })
    .ball(0.145, body, { at: [0, 1.44, 0.05], size: [0.95, 1.05, 1.05] }).cone(0.08, 0.17, body, { at: [0, 1.38, 0.2], turn: [Math.PI / 2, 0, 0] })
    .ring(0.34, 0.045, body, { at: [0, 0.42, -0.34], turn: [0, Math.PI / 2, -0.4] }, Math.PI * 0.9)
    .cone(0.08, 0.16, body, { at: [0, 0.2, -0.68], turn: [-1.9, 0, 0] });
  for (const x of [-1, 1]) {
    s.limb(0.1, 0.24, body, { at: [x * 0.15, 0.42, 0.02] }).limb(0.06, 0.14, body, { at: [x * 0.15, 0.16, -0.03] })
      .box(0.13, 0.07, 0.22, '#241a1c', { at: [x * 0.15, 0.04, 0.04] })
      .cone(0.045, 0.2, BONE, { at: [x * 0.12, 1.6, 0.03], turn: [0, 0, -x * 0.75] }).cone(0.028, 0.2, BONE, { at: [x * 0.2, 1.74, 0.03], turn: [0, 0, -x * 0.1] })
      .ball(0.022, '#ffcf3c', { at: [x * 0.055, 1.47, 0.185] }, true)
      .add(new ShapeGeometry(wing, 6), '#3a1c22', { at: [x * 0.1, 1.15, -0.2], turn: [0, x > 0 ? 0.45 : Math.PI - 0.45, 0] });
  }
  const claw = (part: Sculpt, x: number) => {
    part.limb(0.075, 0.26, body, { at: [x * 0.33, 1.02, 0.06], turn: [-0.6, 0, x * 0.3] })
      .limb(0.065, 0.2, body, { at: [x * 0.38, 0.84, 0.28], turn: [-1.2, 0, 0] });
    for (const f of [-0.045, 0, 0.045]) {
      part.cone(0.018, 0.13, BONE, { at: [x * 0.38 + f, 0.82, 0.47], turn: [1.7, 0, 0] });
    }
  };
  claw(s, 1);
  s.arm([-0.29, 1.16, 0], (a) => claw(a, -1));
  return s;
}

/** Asas e capas são folhas finas: precisam dos dois lados. */
export const FIGURE_SIDE = DoubleSide;
