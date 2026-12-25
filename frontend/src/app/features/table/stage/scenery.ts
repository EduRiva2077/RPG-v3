import { IcosahedronGeometry, LatheGeometry, Vector2 } from 'three';
import { Model, Sculpt } from './sculpt';

const STONE = '#77727a';
const STONE_DARK = '#58545c';
const WOOD = '#6e4b30';
const WOOD_DARK = '#4a3222';
const IRON = '#3d3f47';
const GOLD = '#c79a4b';
const FLAME = '#ffb054';
const FLAME_CORE = '#fff0b8';

export interface PropLook {
  model: Model;
  /** Altura da chama em metros, quando ilumina. */
  light?: { y: number; color: string; power: number };
}

const cache = new Map<string, PropLook>();

/** Objeto do cenário pelo tipo do backend. Portas abertas têm modelo próprio. */
export function scenery(type: string, open: boolean): PropLook {
  const key = type === 'PORTA' && open ? 'PORTA_ABERTA' : type;
  let look = cache.get(key);
  if (!look) {
    look = (BUILDERS[key] ?? BUILDERS['CAIXOTE'])();
    cache.set(key, look);
  }
  return look;
}

const plainModel = (build: (s: Sculpt) => Sculpt) => (): PropLook => ({ model: build(new Sculpt()).done() });

function flame(s: Sculpt, y: number, size: number): Sculpt {
  return s.cone(0.11 * size, 0.34 * size, FLAME, { at: [0, y + 0.15 * size, 0] }, true)
    .cone(0.07 * size, 0.24 * size, '#ff7a30', { at: [0.05 * size, y + 0.08 * size, 0.03 * size], turn: [0, 0, -0.3] }, true)
    .cone(0.07 * size, 0.22 * size, '#ff7a30', { at: [-0.05 * size, y + 0.08 * size, -0.02 * size], turn: [0, 0, 0.3] }, true)
    .cone(0.05 * size, 0.18 * size, FLAME_CORE, { at: [0, y + 0.08 * size, 0.05 * size] }, true);
}

function door(open: boolean): PropLook {
  const s = new Sculpt();
  for (const x of [-0.7, 0.7]) {
    s.box(0.14, 1.75, 0.3, STONE, { at: [x, 0.875, 0] });
  }
  s.box(1.54, 0.18, 0.32, STONE, { at: [0, 1.8, 0] });
  // A folha gira na dobradiça da esquerda.
  const a = open ? 1.75 : 0;
  const at = (d: number, y: number, z = 0): [number, number, number] =>
    [-0.62 + d * Math.cos(a) + z * Math.sin(a), y, -d * Math.sin(a) + z * Math.cos(a)];
  for (let i = 0; i < 5; i++) {
    s.box(0.235, 1.68, 0.08, i % 2 ? WOOD : '#7a5437', { at: at(0.125 + i * 0.245, 0.85), turn: [0, a, 0] });
  }
  for (const y of [0.35, 1.35]) {
    s.box(1.2, 0.09, 0.11, IRON, { at: at(0.62, y), turn: [0, a, 0] });
  }
  s.ring(0.07, 0.018, GOLD, { at: at(1.08, 0.85, 0.08), turn: [0, a, 0] }).ring(0.07, 0.018, GOLD, { at: at(1.08, 0.85, -0.08), turn: [0, a, 0] });
  return { model: s.done() };
}

const BUILDERS: Record<string, () => PropLook> = {
  ARVORE: plainModel((s) => {
    s.rod(0.13, 0.22, 1.3, WOOD_DARK, { at: [0, 0.65, 0] }, 8).rod(0.05, 0.08, 0.5, WOOD_DARK, { at: [0.2, 1.25, 0.05], turn: [0, 0, -0.8] }, 6);
    for (const [x, y, z, r, c] of [[0, 1.9, 0, 0.62, '#3f5a2c'], [0.42, 1.6, 0.15, 0.42, '#4a6a33'], [-0.4, 1.62, 0.12, 0.44, '#36502a'],
      [0.05, 1.6, -0.42, 0.42, '#334b28'], [-0.05, 1.55, 0.45, 0.36, '#527238'], [0.1, 2.3, 0, 0.4, '#567a3b']] as const) {
      s.add(new IcosahedronGeometry(r, 1), c, { at: [x, y, z], size: [1, 0.85, 1] });
    }
    return s;
  }),
  ARBUSTO: plainModel((s) => {
    for (const [x, y, z, r, c] of [[0, 0.3, 0, 0.36, '#466330'], [0.3, 0.22, 0.12, 0.26, '#54753a'], [-0.28, 0.22, 0.15, 0.27, '#3b5629'],
      [0.05, 0.2, -0.3, 0.26, '#3f5c2c']] as const) {
      s.add(new IcosahedronGeometry(r, 1), c, { at: [x, y, z], size: [1, 0.85, 1] });
    }
    for (const [x, y, z] of [[0.2, 0.5, 0.2], [-0.2, 0.45, 0.28], [0.35, 0.35, 0.3]] as const) {
      s.ball(0.035, '#b8384a', { at: [x, y, z] });
    }
    return s;
  }),
  PEDRA: plainModel((s) => s.rock(0.55, STONE, { at: [0, 0.32, 0], turn: [0.3, 0.5, 0.1], size: [1.1, 0.8, 0.95] })
    .rock(0.28, STONE_DARK, { at: [0.45, 0.16, 0.3], turn: [1, 0.2, 0] }).rock(0.2, '#8a858c', { at: [-0.45, 0.12, 0.35] })),
  COLUNA: plainModel((s) => s.box(1, 0.16, 1, STONE_DARK, { at: [0, 0.08, 0] }).rod(0.42, 0.46, 0.12, STONE, { at: [0, 0.22, 0] }, 18)
    .rod(0.31, 0.36, 1.9, '#86818a', { at: [0, 1.2, 0] }, 12).rod(0.44, 0.32, 0.18, STONE, { at: [0, 2.2, 0] }, 18).box(0.94, 0.14, 0.94, STONE_DARK, { at: [0, 2.35, 0] })),
  PORTA: () => door(false),
  PORTA_ABERTA: () => door(true),
  TOCHA: () => {
    const s = new Sculpt().rod(0.16, 0.24, 0.07, IRON, { at: [0, 0.035, 0] }).rod(0.03, 0.04, 1.25, IRON, { at: [0, 0.65, 0] })
      .rod(0.13, 0.06, 0.16, IRON, { at: [0, 1.32, 0] });
    return { model: flame(s, 1.38, 1).done(), light: { y: 1.6, color: '#ff9b4a', power: 9 } };
  },
  FOGUEIRA: () => {
    const s = new Sculpt();
    for (let i = 0; i < 9; i++) {
      const a = (i / 9) * Math.PI * 2;
      s.rock(0.12, i % 2 ? STONE : STONE_DARK, { at: [Math.cos(a) * 0.48, 0.07, Math.sin(a) * 0.48], turn: [a, a, 0] });
    }
    for (let i = 0; i < 4; i++) {
      const a = (i / 4) * Math.PI * 2;
      s.rod(0.05, 0.06, 0.62, WOOD_DARK, { at: [Math.cos(a) * 0.15, 0.2, Math.sin(a) * 0.15], turn: [Math.sin(a) * 0.9, 0, -Math.cos(a) * -0.9] }, 7);
    }
    return { model: flame(flame(s, 0.18, 1.9), 0.12, 1.3).done(), light: { y: 0.9, color: '#ff8a3a', power: 16 } };
  },
  BARRIL: plainModel((s) => {
    s.add(new LatheGeometry([[0, 0], [0.3, 0], [0.37, 0.24], [0.39, 0.42], [0.37, 0.6], [0.3, 0.84], [0.27, 0.8], [0, 0.8]].map(([x, y]) => new Vector2(x, y)), 14), WOOD);
    for (const [y, r] of [[0.18, 0.36], [0.66, 0.36]]) {
      s.ring(r, 0.022, IRON, { at: [0, y, 0], turn: [Math.PI / 2, 0, 0] });
    }
    return s;
  }),
  CAIXOTE: plainModel((s) => {
    s.box(0.84, 0.8, 0.84, WOOD, { at: [0, 0.42, 0] });
    for (const x of [-0.4, 0.4]) {
      for (const z of [-0.4, 0.4]) {
        s.box(0.12, 0.86, 0.12, WOOD_DARK, { at: [x, 0.43, z] });
      }
      s.box(0.12, 0.1, 0.8, WOOD_DARK, { at: [x, 0.81, 0] }).box(0.8, 0.1, 0.12, WOOD_DARK, { at: [0, 0.81, x] });
    }
    return s.box(0.05, 0.1, 1, WOOD_DARK, { at: [0.42, 0.42, 0], turn: [0.75, 0, 0] }).box(0.05, 0.1, 1, WOOD_DARK, { at: [-0.42, 0.42, 0], turn: [0.75, 0, 0] });
  }),
  BAU: plainModel((s) => {
    s.box(0.9, 0.38, 0.56, WOOD, { at: [0, 0.21, 0] }).rod(0.28, 0.28, 0.9, '#7a5437', { at: [0, 0.4, 0], turn: [0, 0, Math.PI / 2], size: [0.75, 1, 1] }, 16);
    for (const x of [-0.36, 0, 0.36]) {
      s.box(0.08, 0.4, 0.59, GOLD, { at: [x, 0.21, 0] }).rod(0.29, 0.29, 0.08, GOLD, { at: [x, 0.4, 0], turn: [0, 0, Math.PI / 2], size: [0.77, 1, 1] }, 16);
    }
    return s.box(0.14, 0.16, 0.05, IRON, { at: [0, 0.38, 0.3] });
  }),
  MESA: plainModel((s) => {
    s.box(1.4, 0.08, 0.85, WOOD, { at: [0, 0.72, 0] }).box(1.2, 0.08, 0.6, WOOD_DARK, { at: [0, 0.65, 0] });
    for (const x of [-0.58, 0.58]) {
      for (const z of [-0.32, 0.32]) {
        s.box(0.1, 0.7, 0.1, WOOD_DARK, { at: [x, 0.35, z] });
      }
    }
    return s.rod(0.06, 0.05, 0.13, GOLD, { at: [0.35, 0.83, 0.1] }).rod(0.15, 0.12, 0.03, '#b9b2a8', { at: [-0.1, 0.78, 0.15] })
      .box(0.26, 0.05, 0.2, '#7a2430', { at: [-0.42, 0.79, -0.15], turn: [0, 0.4, 0] });
  }),
  ESTANTE: plainModel((s) => {
    s.box(1.4, 1.8, 0.06, WOOD_DARK, { at: [0, 0.9, -0.18] });
    for (const x of [-0.68, 0.68]) {
      s.box(0.07, 1.85, 0.42, WOOD, { at: [x, 0.92, 0] });
    }
    const books = ['#7a2430', '#2f5f7a', '#4f6b32', '#8a6a2c', '#4b3a6b', '#6b5a48'];
    for (let shelf = 0; shelf < 4; shelf++) {
      s.box(1.36, 0.06, 0.4, WOOD, { at: [0, 0.08 + shelf * 0.46, 0] });
      for (let i = 0; i < 11 && shelf < 4; i++) {
        const n = (shelf * 7 + i * 5) % 13;
        if (n < 11) {
          s.box(0.085, 0.24 + (n % 4) * 0.03, 0.26, books[n % 6], { at: [-0.57 + i * 0.113, 0.24 + shelf * 0.46 + (n % 4) * 0.015, 0], turn: [0, 0, n % 5 ? 0 : 0.12] });
        }
      }
    }
    return s.box(1.44, 0.07, 0.44, WOOD, { at: [0, 1.86, 0] });
  }),
  ALTAR: plainModel((s) => s.box(1.4, 0.14, 0.9, STONE_DARK, { at: [0, 0.07, 0] }).box(1.1, 0.62, 0.62, STONE, { at: [0, 0.44, 0] })
    .box(1.35, 0.13, 0.82, '#8a858c', { at: [0, 0.81, 0] }).box(0.42, 0.015, 0.84, '#7a2430', { at: [0, 0.885, 0] }).box(0.42, 0.34, 0.015, '#7a2430', { at: [0, 0.71, 0.418] })
    .rod(0.09, 0.05, 0.16, GOLD, { at: [0, 0.97, 0] }).rod(0.03, 0.03, 0.2, '#e8dfc8', { at: [0.52, 0.98, 0] }).rod(0.03, 0.03, 0.15, '#e8dfc8', { at: [-0.52, 0.95, 0] })
    .cone(0.025, 0.08, FLAME, { at: [0.52, 1.12, 0] }, true).cone(0.025, 0.08, FLAME, { at: [-0.52, 1.07, 0] }, true)),
  ESTATUA: plainModel((s) => s.box(0.9, 0.4, 0.9, STONE_DARK, { at: [0, 0.2, 0] }).box(0.76, 0.1, 0.76, STONE, { at: [0, 0.45, 0] })
    .rod(0.16, 0.32, 0.9, '#8f8a92', { at: [0, 0.95, 0] }).limb(0.18, 0.28, '#8f8a92', { at: [0, 1.55, 0], size: [1.15, 1, 0.8] }).ball(0.15, '#8f8a92', { at: [0, 2.02, 0] })
    .limb(0.06, 0.3, '#8f8a92', { at: [0.26, 1.5, 0.12], turn: [-0.7, 0, 0] }).limb(0.06, 0.3, '#8f8a92', { at: [-0.26, 1.5, 0.12], turn: [-0.7, 0, 0] })
    .box(0.07, 1.15, 0.03, '#7d7881', { at: [0, 1.05, 0.33] }).box(0.28, 0.05, 0.05, '#7d7881', { at: [0, 1.48, 0.33] })),
  LAPIDE: plainModel((s) => s.box(0.8, 0.1, 1.3, '#4a3d33', { at: [0, 0.03, 0.15] }).box(0.62, 0.62, 0.14, STONE, { at: [0, 0.36, -0.45], turn: [-0.06, 0, 0] })
    .rod(0.31, 0.31, 0.14, STONE, { at: [0, 0.67, -0.47], turn: [Math.PI / 2 - 0.06, 0, 0] }, 20).box(0.05, 0.34, 0.02, STONE_DARK, { at: [0, 0.6, -0.385], turn: [-0.06, 0, 0] })
    .box(0.24, 0.05, 0.02, STONE_DARK, { at: [0, 0.66, -0.385], turn: [-0.06, 0, 0] })),
  CRISTAL: () => {
    const s = new Sculpt().rock(0.32, STONE_DARK, { at: [0, 0.08, 0], size: [1.4, 0.5, 1.3] });
    for (const [x, z, h, a, b, c] of [[0, 0, 1.3, 0.05, 0.05, '#a48cff'], [0.24, 0.1, 0.8, 0.15, -0.4, '#8a6cf0'], [-0.22, 0.12, 0.9, 0.2, 0.35, '#b9a5ff'],
      [0.05, -0.24, 0.7, -0.45, 0, '#7d5fe0'], [-0.05, 0.28, 0.5, 0.55, 0.1, '#9a80fa']] as const) {
      s.add(new IcosahedronGeometry(0.14, 0), c, { at: [x, h * 0.45, z], turn: [a, 0, b], size: [1, h * 4, 1] }, true);
    }
    return { model: s.done(), light: { y: 0.9, color: '#8f74ff', power: 7 } };
  },
  POCO: plainModel((s) => {
    for (let i = 0; i < 12; i++) {
      const a = (i / 12) * Math.PI * 2;
      s.box(0.32, 0.3, 0.2, i % 2 ? STONE : '#837e86', { at: [Math.cos(a) * 0.56, 0.15, Math.sin(a) * 0.56], turn: [0, Math.PI / 2 - a, 0] })
        .box(0.32, 0.26, 0.2, i % 2 ? '#837e86' : STONE_DARK, { at: [Math.cos(a + 0.26) * 0.56, 0.43, Math.sin(a + 0.26) * 0.56], turn: [0, Math.PI / 2 - a - 0.26, 0] });
    }
    return s.rod(0.5, 0.5, 0.04, '#16242c', { at: [0, 0.2, 0] }).box(0.09, 1.4, 0.09, WOOD_DARK, { at: [0.6, 0.7, 0] }).box(0.09, 1.4, 0.09, WOOD_DARK, { at: [-0.6, 0.7, 0] })
      .rod(0.05, 0.05, 1.3, WOOD, { at: [0, 1.32, 0], turn: [0, 0, Math.PI / 2] }).rod(0.008, 0.008, 0.5, '#c7b48e', { at: [0, 1.06, 0] }, 5).rod(0.12, 0.09, 0.18, WOOD, { at: [0, 0.75, 0] });
  }),
  TENDA: plainModel((s) => s.add(new LatheGeometry([[1.25, 0], [0.75, 0.75], [0.06, 1.6], [0, 1.62]].map(([x, y]) => new Vector2(x, y)), 8), '#8d7a58')
    .rod(0.03, 0.03, 0.5, WOOD_DARK, { at: [0, 1.75, 0] }).box(0.55, 0.85, 0.03, '#2b2119', { at: [0, 0.42, 0.98], turn: [-0.55, 0, 0] })
    .add(new IcosahedronGeometry(0.06, 0), '#7a2430', { at: [0, 2.02, 0] })),
};
