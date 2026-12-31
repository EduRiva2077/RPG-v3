import { ConeGeometry, IcosahedronGeometry, LatheGeometry, Vector2 } from 'three';
import { Model, Sculpt, hash, unload } from './sculpt';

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

export const unloadScenery = () => unload([...cache.values()].map((look) => look.model));

/** Cada objeto colocado sorteia a sua variação pelo id e fica com ela; o que ainda está na mão mostra a primeira. */
export function variant(p: { type: string; id?: string }): number {
  return p.id ? hash(p.id) % ((VARIANTS[p.type]?.length ?? 0) + 1) : 0;
}

/** Objeto do cenário pelo tipo do backend. Portas abertas têm modelo próprio. */
export function scenery(type: string, open: boolean, n = 0): PropLook {
  const kind = type === 'PORTA' && open ? 'PORTA_ABERTA' : type;
  const key = `${kind}|${n}`;
  let look = cache.get(key);
  if (!look) {
    look = ((n && VARIANTS[kind]?.[n - 1]) || BUILDERS[kind] || BUILDERS['CAIXOTE'])();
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

function crystal([a, b, c]: string[], light: string): PropLook {
  const s = new Sculpt().rock(0.32, STONE_DARK, { at: [0, 0.08, 0], size: [1.4, 0.5, 1.3] });
  for (const [x, z, h, tx, tz, color] of [[0, 0, 1.3, 0.05, 0.05, a], [0.24, 0.1, 0.8, 0.15, -0.4, b], [-0.22, 0.12, 0.9, 0.2, 0.35, a],
    [0.05, -0.24, 0.7, -0.45, 0, c], [-0.05, 0.28, 0.5, 0.55, 0.1, b]] as const) {
    s.add(new IcosahedronGeometry(0.14, 0), color, { at: [x, h * 0.45, z], turn: [tx, 0, tz], size: [1, h * 4, 1] }, true);
  }
  return { model: s.done(), light: { y: 0.9, color: light, power: 7 } };
}

const lathe = (points: [number, number][], sides: number) => new LatheGeometry(points.map(([x, y]) => new Vector2(x, y)), sides);

function tent(s: Sculpt, cloth: string, flag: string): Sculpt {
  return s.add(lathe([[1.25, 0], [0.75, 0.75], [0.06, 1.6], [0, 1.62]], 8), cloth)
    .rod(0.03, 0.03, 0.5, WOOD_DARK, { at: [0, 1.75, 0] }).box(0.55, 0.85, 0.03, '#2b2119', { at: [0, 0.42, 0.98], turn: [-0.55, 0, 0] })
    .add(new IcosahedronGeometry(0.06, 0), flag, { at: [0, 2.02, 0] });
}

function crown(s: Sculpt, blobs: [number, number, number, number][], colors: string[]): Sculpt {
  blobs.forEach(([x, y, z, r], i) => s.add(new IcosahedronGeometry(r, 1), colors[i % colors.length], { at: [x, y, z], size: [1, 0.85, 1] }));
  return s;
}

const CANOPY: [number, number, number, number][] = [[0, 1.9, 0, 0.6], [0.42, 1.6, 0.15, 0.42], [-0.4, 1.62, 0.12, 0.44], [0.05, 1.6, -0.42, 0.42], [-0.05, 1.55, 0.45, 0.36], [0.1, 2.3, 0, 0.4]];

/** Outras formas de cada objeto; a de BUILDERS é sempre a primeira. */
const VARIANTS: Record<string, (() => PropLook)[]> = {
  ARVORE: [
    // Pinheiro
    plainModel((s) => {
      s.rod(0.1, 0.17, 0.7, WOOD_DARK, { at: [0, 0.35, 0] }, 8);
      for (let i = 0; i < 5; i++) {
        s.add(new ConeGeometry(0.72 - i * 0.12, 0.72, 9), i % 2 ? '#2f4a34' : '#37573c', { at: [0, 0.8 + i * 0.38, 0], turn: [0, i, 0] });
      }
      return s;
    }),
    // Outono
    plainModel((s) => crown(s.bone([0, 0, 0], [0.08, 1.3, 0], 0.2, 0.12, '#5a4432').bone([0.05, 1, 0], [-0.35, 1.5, 0.1], 0.07, 0.04, '#5a4432'), CANOPY, ['#a8622c', '#c8822c', '#8a4a24', '#b8742c'])),
    // Seca
    plainModel((s) => {
      s.chain([[0, 0, 0], [0.06, 0.7, 0.02], [-0.04, 1.3, 0], [0.08, 1.9, -0.05]], 0.2, 0.05, '#6a5c50');
      for (const [y, x, z] of [[0.9, 0.55, 0.2], [1.1, -0.6, 0.1], [1.35, 0.3, -0.5], [1.5, -0.3, 0.45], [1.7, 0.45, 0.1]]) {
        s.chain([[0, y, 0], [x * 0.6, y + 0.22, z * 0.6], [x, y + 0.55, z]], 0.06, 0.014, '#6a5c50').bone([x * 0.6, y + 0.22, z * 0.6], [x * 1.15, y + 0.25, z * 1.1], 0.03, 0.01, '#6a5c50');
      }
      return s;
    }),
    // Bétula
    plainModel((s) => {
      s.rod(0.08, 0.12, 1.7, '#ddd6cc', { at: [0, 0.85, 0] }, 10);
      for (let i = 0; i < 6; i++) {
        s.box(0.09, 0.025, 0.03, '#3a3230', { at: [Math.sin(i * 2) * 0.05, 0.25 + i * 0.22, 0.09 - Math.abs(Math.sin(i * 2)) * 0.02] });
      }
      return crown(s, CANOPY.map(([x, y, z, r]) => [x * 0.75, y + 0.15, z * 0.75, r * 0.8]), ['#7a9a44', '#8aa84f', '#6a8a3a']);
    }),
  ],
  ARBUSTO: [
    plainModel((s) => {
      crown(s, [[0, 0.28, 0, 0.34], [0.28, 0.2, 0.1, 0.24], [-0.26, 0.2, 0.12, 0.25]], ['#4a6a4a', '#3f5c40']);
      for (let i = 0; i < 9; i++) {
        s.ball(0.05, ['#d8a8d0', '#e8d86a', '#e8e4ee'][i % 3], { at: [Math.cos(i * 2.4) * 0.3, 0.42 - (i % 3) * 0.08, Math.sin(i * 2.4) * 0.3] });
      }
      return s;
    }),
    // Samambaia
    plainModel((s) => {
      for (let i = 0; i < 11; i++) {
        const a = i * 2.4;
        const r = 0.35 + (i % 3) * 0.1;
        s.chain([[0, 0.05, 0], [Math.cos(a) * r * 0.5, 0.42, Math.sin(a) * r * 0.5], [Math.cos(a) * r, 0.3, Math.sin(a) * r]], 0.06, 0.012, i % 2 ? '#5a7a3a' : '#466330');
      }
      return s;
    }),
  ],
  PEDRA: [
    plainModel((s) => s.rock(0.42, STONE, { at: [-0.12, 0.45, 0], size: [0.85, 1.5, 0.8], turn: [0.1, 0.3, 0.12] }).rock(0.3, STONE_DARK, { at: [0.35, 0.22, 0.1], size: [1, 1.2, 1] })),
    plainModel((s) => crown(s.rock(0.5, '#6f6b66', { at: [0, 0.26, 0], size: [1.25, 0.65, 1] }).rock(0.22, STONE, { at: [0.5, 0.13, 0.35] }).rock(0.16, STONE_DARK, { at: [-0.5, 0.1, -0.3] }), [[-0.1, 0.5, 0.05, 0.2], [0.2, 0.46, -0.1, 0.16]], ['#5f7a3a', '#4f6a33'])),
  ],
  COLUNA: [
    // Partida, com os pedaços no chão
    plainModel((s) => s.box(1, 0.16, 1, STONE_DARK, { at: [0, 0.08, 0] }).rod(0.42, 0.46, 0.12, STONE, { at: [0, 0.22, 0] }, 18).rod(0.33, 0.36, 0.85, '#86818a', { at: [0, 0.7, 0] }, 12)
      .rock(0.27, '#86818a', { at: [0.03, 1.14, 0], size: [1.1, 0.5, 1.1] }).rod(0.31, 0.31, 0.5, '#7d7881', { at: [0.5, 0.3, 0.45], turn: [Math.PI / 2, 0, 0.7] }, 12).rock(0.13, STONE, { at: [-0.5, 0.1, 0.5] })),
    plainModel((s) => {
      s.box(1, 0.16, 1, STONE_DARK, { at: [0, 0.08, 0] }).box(0.62, 2.1, 0.62, STONE, { at: [0, 1.2, 0] }).box(0.94, 0.16, 0.94, STONE_DARK, { at: [0, 2.33, 0] });
      for (const y of [0.55, 1.2, 1.85]) {
        s.box(0.68, 0.05, 0.68, '#8f8a92', { at: [0, y, 0] });
      }
      return s;
    }),
  ],
  BARRIL: [
    plainModel((s) => {
      s.rod(0.36, 0.36, 0.8, '#7a5437', { at: [0, 0.37, 0], turn: [Math.PI / 2, 0, 0] }, 14).box(0.7, 0.12, 0.12, WOOD_DARK, { at: [0, 0.06, 0.25] }).box(0.7, 0.12, 0.12, WOOD_DARK, { at: [0, 0.06, -0.25] });
      for (const z of [-0.28, 0.28]) {
        s.ring(0.36, 0.024, IRON, { at: [0, 0.37, z] });
      }
      return s.rod(0.03, 0.04, 0.12, IRON, { at: [0, 0.24, 0.45], turn: [Math.PI / 2, 0, 0] });
    }),
    // Aberto, com água
    plainModel((s) => {
      s.add(lathe([[0, 0], [0.3, 0], [0.37, 0.24], [0.39, 0.42], [0.35, 0.78], [0.3, 0.78], [0.31, 0.66]], 14), WOOD_DARK).rod(0.31, 0.31, 0.02, '#2f5f7a', { at: [0, 0.67, 0] });
      for (const y of [0.18, 0.62]) {
        s.ring(0.375, 0.022, '#8a6a34', { at: [0, y, 0], turn: [Math.PI / 2, 0, 0] });
      }
      return s;
    }),
  ],
  CAIXOTE: [
    plainModel((s) => s.box(0.8, 0.5, 0.6, '#7a5437', { at: [-0.05, 0.25, 0.05] }).box(0.84, 0.06, 0.64, WOOD_DARK, { at: [-0.05, 0.48, 0.05] }).box(0.46, 0.4, 0.42, WOOD, { at: [0.05, 0.71, 0], turn: [0, 0.5, 0] })
      .box(0.5, 0.05, 0.46, WOOD_DARK, { at: [0.05, 0.89, 0], turn: [0, 0.5, 0] })),
  ],
  ESTATUA: [
    // Anjo de asas fechadas
    plainModel((s) => {
      const c = '#9a959c';
      s.box(0.9, 0.4, 0.9, STONE_DARK, { at: [0, 0.2, 0] }).rod(0.15, 0.34, 1.1, c, { at: [0, 0.95, 0] }).limb(0.16, 0.24, c, { at: [0, 1.55, 0], size: [1.1, 1, 0.8] }).ball(0.14, c, { at: [0, 1.98, 0] }).ring(0.17, 0.015, GOLD, { at: [0, 2.18, 0], turn: [Math.PI / 2, 0, 0] });
      for (const x of [-1, 1]) {
        s.bone([x * 0.2, 1.68, 0.02], [0, 1.5, 0.24], 0.06, 0.05, c).ball(0.24, c, { at: [x * 0.24, 1.45, -0.2], size: [0.6, 2.4, 0.3], turn: [0, 0, x * 0.18] });
      }
      return s;
    }),
    // Fera agachada
    plainModel((s) => {
      const c = '#7f7a82';
      s.box(0.9, 0.5, 1.1, STONE_DARK, { at: [0, 0.25, 0] }).limb(0.22, 0.4, c, { at: [0, 0.82, -0.1], turn: [0.9, 0, 0] }).ball(0.24, c, { at: [0, 1.25, 0.25] }).box(0.2, 0.14, 0.2, c, { at: [0, 1.2, 0.45] });
      for (const x of [-1, 1]) {
        s.bone([x * 0.17, 0.95, 0.2], [x * 0.19, 0.52, 0.38], 0.08, 0.07, c).ball(0.17, c, { at: [x * 0.24, 0.64, -0.3] }).cone(0.05, 0.16, c, { at: [x * 0.13, 1.5, 0.2] });
      }
      return s;
    }),
  ],
  LAPIDE: [
    plainModel((s) => s.box(0.8, 0.1, 1.3, '#4a3d33', { at: [0, 0.03, 0.15] }).box(0.16, 0.95, 0.14, STONE, { at: [0, 0.5, -0.45], turn: [0, 0, 0.06] }).box(0.6, 0.16, 0.14, STONE, { at: [0, 0.7, -0.45], turn: [0, 0, 0.06] })),
    plainModel((s) => s.box(0.95, 0.4, 1.6, STONE_DARK, { at: [0, 0.2, 0] }).box(1.05, 0.13, 1.7, '#8a858c', { at: [0.04, 0.46, 0.03], turn: [0, 0.05, 0] }).box(0.07, 0.03, 0.9, STONE_DARK, { at: [0.04, 0.53, 0] }).box(0.45, 0.03, 0.07, STONE_DARK, { at: [0.04, 0.53, -0.22] })),
  ],
  CRISTAL: [
    () => crystal(['#7ae8c8', '#4ab8a0', '#2f9a8a'], '#5fe0c0'), () => crystal(['#ff9a8a', '#e0604f', '#b83a3a'], '#ff6a5a'), () => crystal(['#9ad0ff', '#5a9ae8', '#3f7ac8'], '#6ab0ff'),
  ],
  TENDA: [plainModel((s) => tent(s, '#5f6f8a', GOLD)), plainModel((s) => tent(s, '#8a4a3a', '#e8dfc8')), plainModel((s) => tent(s, '#5f7a4a', GOLD))],
};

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
  CRISTAL: () => crystal(['#a48cff', '#8a6cf0', '#7d5fe0'], '#8f74ff'),
  POCO: plainModel((s) => {
    for (let i = 0; i < 12; i++) {
      const a = (i / 12) * Math.PI * 2;
      s.box(0.32, 0.3, 0.2, i % 2 ? STONE : '#837e86', { at: [Math.cos(a) * 0.56, 0.15, Math.sin(a) * 0.56], turn: [0, Math.PI / 2 - a, 0] })
        .box(0.32, 0.26, 0.2, i % 2 ? '#837e86' : STONE_DARK, { at: [Math.cos(a + 0.26) * 0.56, 0.43, Math.sin(a + 0.26) * 0.56], turn: [0, Math.PI / 2 - a - 0.26, 0] });
    }
    return s.rod(0.5, 0.5, 0.04, '#16242c', { at: [0, 0.2, 0] }).box(0.09, 1.4, 0.09, WOOD_DARK, { at: [0.6, 0.7, 0] }).box(0.09, 1.4, 0.09, WOOD_DARK, { at: [-0.6, 0.7, 0] })
      .rod(0.05, 0.05, 1.3, WOOD, { at: [0, 1.32, 0], turn: [0, 0, Math.PI / 2] }).rod(0.008, 0.008, 0.5, '#c7b48e', { at: [0, 1.06, 0] }, 5).rod(0.12, 0.09, 0.18, WOOD, { at: [0, 0.75, 0] });
  }),
  TENDA: plainModel((s) => tent(s, '#8d7a58', '#7a2430')),
};
