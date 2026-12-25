import { IcosahedronGeometry, LatheGeometry, SphereGeometry, Vector2 } from 'three';
import { BONE, GOLD, STEEL, WOOD, wing } from './people';
import { Sculpt, Spot } from './sculpt';

const DARK = '#1a1213';
const SIDES = [-1, 1] as const;

export interface Quad {
  hide: string;
  belly?: string;
  /** Comprimento do tronco, grossura e altura das pernas. */
  long: number;
  girth: number;
  leg: number;
  limb?: number;
  neck: number;
  /** 0 aponta para a frente, 1 para cima. */
  rise: number;
  head: number;
  snout: number;
  muzzle?: string;
  ears?: 'point' | 'round' | 'long' | 'flap';
  tail?: 'bushy' | 'thin' | 'tuft' | 'stub' | 'club' | 'sting';
  mane?: string;
  /** Crina só na nuca. */
  crest?: boolean;
  horns?: 'ram' | 'antlers' | 'bull' | 'rhino' | 'unicorn' | 'tusks' | 'trike';
  marks?: { color: string; spots?: boolean };
  wings?: { color: string; feathers: boolean };
  beak?: string;
  trunk?: boolean;
  hump?: boolean;
  hooves?: boolean;
  spikes?: string;
  eyes?: string;
  fire?: boolean;
  necks?: number;
  headless?: boolean;
  tentacles?: string;
  mask?: string;
}

/** Tudo o que anda em quatro patas, de rato a mamute. */
export function quadruped(q: Quad): Sculpt {
  const s = new Sculpt();
  const Y = q.leg + q.girth * 0.85;
  const half = q.long / 2;
  const thin = q.limb ?? q.girth * 0.33;
  s.limb(q.girth, q.long, q.hide, { at: [0, Y, 0], turn: [Math.PI / 2, 0, 0] }).ball(q.girth * 1.12, q.hide, { at: [0, Y + q.girth * 0.08, half], size: [0.95, 1.05, 1] });
  if (q.belly) {
    s.limb(q.girth * 0.85, q.long * 0.9, q.belly, { at: [0, Y - q.girth * 0.22, 0], turn: [Math.PI / 2, 0, 0] });
  }
  if (q.hump) {
    s.ball(q.girth * 0.7, q.hide, { at: [0, Y + q.girth * 0.9, -half * 0.1], size: [0.8, 1.1, 1] });
  }
  for (const x of SIDES) {
    for (const front of [true, false]) {
      const z = front ? half * 1.02 : -half * 1.05;
      const hip: Spot = [x * q.girth * 0.68, Y - q.girth * 0.15, z];
      const knee: Spot = [x * q.girth * 0.74, q.leg * 0.5, z + (front ? 0.02 : -q.leg * 0.14)];
      const foot: Spot = [x * q.girth * 0.74, thin * 0.7, z + 0.02];
      s.ball(thin * 1.55, q.hide, { at: hip, size: [0.8, 1.2, 1.1] }).bone(hip, knee, thin * 1.35, thin, q.hide).ball(thin, q.hide, { at: knee }).bone(knee, foot, thin, thin * 0.8, q.hide);
      if (q.hooves) {
        s.rod(thin * 0.9, thin * 1.15, thin * 1.4, DARK, { at: [foot[0], thin * 0.7, foot[2]] });
      } else {
        s.ball(thin * 1.2, q.hide, { at: [foot[0], thin * 0.6, foot[2] + thin * 0.5], size: [1, 0.6, 1.4] });
      }
    }
  }
  tail(s, q, Y, -half - q.girth * 0.8);
  if (q.marks) {
    marks(s, q, Y, half);
  }
  if (q.wings) {
    wing(s, q.wings.color, [q.girth * 0.6, Y + q.girth * 0.7, half * 0.3], 1.05, q.wings.feathers);
  }
  if (q.spikes) {
    for (let i = 0; i < 7; i++) {
      s.cone(0.035, 0.15, q.spikes, { at: [0, Y + q.girth + 0.04, half - (i * q.long) / 5.5], turn: [-0.35, 0, 0] });
    }
  }
  if (q.tentacles) {
    for (const x of SIDES) {
      s.chain([[x * 0.1, Y + q.girth * 0.8, half * 0.6], [x * 0.35, Y + 0.45, half * 0.7], [x * 0.42, Y + 0.55, half + 0.35], [x * 0.38, Y + 0.45, half + 0.5]], 0.04, 0.02, q.hide).ball(0.055, q.tentacles, { at: [x * 0.38, Y + 0.44, half + 0.52], size: [1, 0.6, 1.4] });
    }
  }
  if (q.fire) {
    for (let i = 0; i < 6; i++) {
      s.cone(0.05, 0.2 + (i % 2) * 0.08, i % 2 ? '#ff7a30' : '#ffb054', { at: [0, Y + q.girth + 0.05, half - i * q.long * 0.2], turn: [-0.5, 0, 0] }, true);
    }
  }
  if (q.headless) {
    return s;
  }
  const count = q.necks ?? 1;
  const root: Spot = [0, Y + q.girth * 0.35, half + q.girth * 0.35];
  const draw = (part: Sculpt, side: number) => {
    const tilt = q.rise * Math.PI * 0.5;
    const spread = side * 0.36;
    const crown: Spot = [spread, root[1] + Math.sin(tilt) * q.neck - Math.abs(side) * 0.05, root[2] + Math.cos(tilt) * q.neck];
    const mid: Spot = [spread * 0.6, root[1] + Math.sin(tilt) * q.neck * 0.5, root[2] + Math.cos(tilt) * q.neck * 0.4 + 0.03];
    part.chain([root, mid, crown], count > 1 ? q.girth * 0.42 : q.girth * 0.72, q.head * 0.72, q.hide);
    face(part, q, crown);
  };
  s.arm(root, (a) => {
    for (let i = 0; i < count; i++) {
      draw(a, i - (count - 1) / 2);
    }
  }, 0.28);
  return s;
}

function tail(s: Sculpt, q: Quad, Y: number, z: number): void {
  const y = Y + q.girth * 0.35;
  switch (q.tail) {
    case 'bushy': s.chain([[0, y, z], [0, y - 0.05, z - 0.14], [0.03, y - 0.16, z - 0.27], [0.05, y - 0.26, z - 0.33]], 0.05, 0.03, q.hide).ball(0.075, q.hide, { at: [0.03, y - 0.13, z - 0.24], size: [0.9, 1, 1.5] }); break;
    case 'thin': s.chain([[0, y, z], [0, y - 0.12, z - 0.12], [0.05, y - 0.2, z - 0.27], [0.1, y - 0.12, z - 0.4]], 0.03, 0.014, q.hide); break;
    case 'tuft': s.chain([[0, y, z], [0.02, y - 0.14, z - 0.1], [0.05, y - 0.28, z - 0.12]], 0.025, 0.016, q.hide).ball(0.05, q.mane ?? DARK, { at: [0.05, y - 0.32, z - 0.12], size: [0.8, 1.5, 0.8] }); break;
    case 'stub': s.ball(q.girth * 0.25, q.hide, { at: [0, y, z] }); break;
    case 'club': s.chain([[0, y - 0.05, z], [0, y - 0.12, z - 0.25], [0.04, y - 0.12, z - 0.45]], q.girth * 0.45, 0.04, q.hide).ball(0.1, BONE, { at: [0.04, y - 0.12, z - 0.5], size: [1.3, 0.8, 1] }); break;
    case 'sting':
      s.chain([[0, y, z], [0, y + 0.12, z - 0.18], [0, y + 0.4, z - 0.22], [0, y + 0.58, z - 0.06]], 0.05, 0.035, q.hide).ball(0.07, q.hide, { at: [0, y + 0.6, z - 0.03] });
      for (const x of [-0.06, 0, 0.06]) {
        s.cone(0.018, 0.18, BONE, { at: [x, y + 0.64, z + 0.08], turn: [1.2, 0, 0] });
      }
      break;
  }
}

function marks(s: Sculpt, q: Quad, Y: number, half: number): void {
  const { color, spots } = q.marks!;
  for (let i = 0; i < 6; i++) {
    const z = half - (i / 5) * q.long;
    if (spots) {
      for (const x of SIDES) {
        s.ball(0.035, color, { at: [x * q.girth * 0.92, Y + (i % 2 ? 0.07 : -0.03), z], size: [0.4, 1, 1] });
      }
    } else {
      s.ring(q.girth * 1.005, 0.014, color, { at: [0, Y, z], turn: [0, 0, 0] }, Math.PI);
    }
  }
}

function face(s: Sculpt, q: Quad, [X, y, z]: Spot): void {
  const r = q.head;
  s.ball(r, q.mask ?? q.hide, { at: [X, y, z], size: [0.92, 0.95, 1.08] });
  if (q.beak) {
    s.cone(r * 0.5, r * 1.5, q.beak, { at: [X, y - r * 0.1, z + r * 1.35], turn: [Math.PI / 2 + 0.35, 0, 0] });
  } else if (q.trunk) {
    s.chain([[X, y - r * 0.2, z + r * 0.8], [X, y - r * 1.1, z + r * 1.5], [X, y - r * 2.1, z + r * 1.4], [X, y - r * 2.6, z + r * 1.8]], r * 0.34, r * 0.16, q.hide);
  } else {
    s.rod(r * 0.42, r * 0.66, q.snout, q.muzzle ?? q.hide, { at: [X, y - r * 0.22, z + r * 0.75 + q.snout * 0.4], turn: [Math.PI / 2, 0, 0] }).ball(r * 0.26, DARK, { at: [X, y - r * 0.1, z + r * 0.75 + q.snout * 0.9] });
  }
  for (const x of SIDES) {
    s.ball(r * 0.14, q.eyes ?? DARK, { at: [X + x * r * 0.5, y + r * 0.28, z + r * 0.86] }, !!q.eyes);
    if (q.ears === 'point' || q.ears === 'long') {
      s.cone(r * 0.3, r * (q.ears === 'long' ? 1.3 : 0.85), q.hide, { at: [X + x * r * 0.55, y + r * 1.05, z - r * 0.15], turn: [-0.15, 0, -x * 0.25] });
    } else if (q.ears === 'round') {
      s.ball(r * 0.3, q.hide, { at: [X + x * r * 0.7, y + r * 0.75, z - r * 0.1], size: [1, 1, 0.5] });
    } else if (q.ears === 'flap') {
      s.ball(r * 0.95, q.hide, { at: [X + x * r * 1.2, y, z - r * 0.3], size: [0.75, 1.1, 0.15] });
    }
    horn(s, q, X, x, y, z, r);
  }
  if (q.horns === 'rhino' || q.horns === 'unicorn') {
    const white = q.horns === 'unicorn';
    s.cone(white ? 0.025 : 0.05, white ? 0.38 : 0.24, white ? '#fff3cf' : BONE, { at: [X, white ? y + r * 1.4 : y + r * 0.5, white ? z + r * 1.0 : z + r * 0.8 + q.snout], turn: [white ? 0.6 : 0.25, 0, 0] });
  }
  if (q.mane && !q.crest) {
    s.ball(r * 1.55, q.mane, { at: [X, y - r * 0.15, z - r * 0.75], size: [1, 1.1, 0.75] });
  } else if (q.mane) {
    for (let i = 0; i < 5; i++) {
      s.box(0.03, 0.13, 0.1, q.mane, { at: [X, y + r * 0.85 - i * q.neck * 0.17, z - r * 0.65 - i * q.neck * 0.11], turn: [-0.7, 0, 0] }, q.fire);
    }
  }
}

function horn(s: Sculpt, q: Quad, X: number, x: number, y: number, z: number, r: number): void {
  const at = (a: number, b: number, c: number): Spot => [X + x * r * a, y + r * b, z + r * c];
  switch (q.horns) {
    case 'ram': s.chain([at(0.45, 0.8, 0), at(0.9, 1.1, -0.5), at(1.2, 0.5, -0.8), at(1.25, 0, -0.3)], r * 0.26, r * 0.07, BONE); break;
    case 'antlers':
      s.chain([at(0.4, 0.85, 0), at(1.1, 2, -0.3), at(1.6, 3.2, 0.1)], r * 0.13, r * 0.05, BONE).bone(at(1.1, 2, -0.3), at(1.2, 2.7, 0.8), r * 0.1, r * 0.04, BONE).bone(at(1.35, 2.6, -0.1), at(2.2, 2.9, -0.2), r * 0.09, r * 0.04, BONE);
      break;
    case 'bull': s.chain([at(0.6, 0.65, 0), at(1.5, 0.85, 0.1), at(1.8, 1.6, 0.4)], r * 0.24, r * 0.05, BONE); break;
    case 'tusks': s.chain([at(0.45, -0.5, 0.9), at(0.65, -0.9, 1.7), at(0.6, -0.4, 2.3)], r * 0.13, r * 0.04, '#f0e8d2'); break;
    case 'trike':
      s.cone(r * 0.2, r * 1.8, BONE, { at: at(0.5, 1, 0.9), turn: [1, 0, 0] });
      if (x > 0) {
        s.ball(r * 1.6, q.hide, { at: [X, y + r * 0.6, z - r * 0.6], size: [1, 0.95, 0.18], turn: [-0.4, 0, 0] }).cone(r * 0.2, r * 0.7, BONE, { at: [X, y + r * 0.2, z + r * 0.9 + q.snout], turn: [0.3, 0, 0] });
      }
      break;
  }
}

/** Dragões: asas, pescoço comprido, cauda e espinhos. */
export function dragon(hide: string, belly: string, o: { arms?: boolean; small?: boolean; shell?: boolean } = {}): Sculpt {
  const s = new Sculpt();
  s.limb(0.22, 0.42, hide, { at: [0, 0.55, -0.08], turn: [Math.PI / 2 - 0.25, 0, 0] }).limb(0.18, 0.4, belly, { at: [0, 0.49, -0.04], turn: [Math.PI / 2 - 0.25, 0, 0] });
  s.chain([[0, 0.5, -0.4], [0.06, 0.32, -0.66], [0.24, 0.16, -0.8], [0.48, 0.1, -0.72], [0.62, 0.12, -0.52]], 0.16, 0.025, hide).cone(0.07, 0.16, BONE, { at: [0.64, 0.14, -0.44], turn: [Math.PI / 2, 0, 0], size: [1, 1, 0.3] });
  for (const x of SIDES) {
    s.ball(0.13, hide, { at: [x * 0.2, 0.48, -0.28], size: [0.8, 1.2, 1.2] }).bone([x * 0.22, 0.44, -0.24], [x * 0.27, 0.2, -0.32], 0.09, 0.055, hide).bone([x * 0.27, 0.2, -0.32], [x * 0.27, 0.04, -0.2], 0.055, 0.05, hide);
    talons(s, x * 0.27, -0.17);
    if (o.arms !== false) {
      s.bone([x * 0.19, 0.58, 0.2], [x * 0.27, 0.3, 0.2], 0.08, 0.05, hide).bone([x * 0.27, 0.3, 0.2], [x * 0.26, 0.04, 0.3], 0.05, 0.045, hide);
      talons(s, x * 0.26, 0.34);
    }
  }
  if (o.shell) {
    s.add(new SphereGeometry(0.5, 14, 8, 0, Math.PI * 2, 0, Math.PI / 2), '#5c5a3a', { at: [0, 0.48, -0.08], size: [0.95, 0.75, 1.1] });
    for (let i = 0; i < 9; i++) {
      s.cone(0.06, 0.16, BONE, { at: [Math.cos(i * 0.7) * 0.28, 0.82 - (i % 3) * 0.05, -0.08 + Math.sin(i * 0.7) * 0.32] });
    }
  } else {
    wing(s, belly, [0.12, 0.78, 0], o.small ? 0.9 : 1.08);
    wing(s, hide, [0.12, 0.785, 0.015], o.small ? 0.3 : 0.4);
  }
  const neck: Spot[] = [[0, 0.68, 0.18], [0, 0.92, 0.34], [0, 1.16, 0.34], [0, 1.32, 0.46]];
  for (let i = 0; i < 6; i++) {
    s.cone(0.035, 0.13, BONE, { at: [0, 0.82 - i * 0.055, 0 - i * 0.1], turn: [-0.7, 0, 0] });
  }
  return s.arm([0, 0.68, 0.18], (a) => {
    a.chain(neck, 0.15, 0.09, hide).ball(0.125, hide, { at: [0, 1.36, 0.5], size: [0.95, 0.85, 1.15] }).box(0.13, 0.07, 0.24, hide, { at: [0, 1.34, 0.68], turn: [0.1, 0, 0] })
      .box(0.11, 0.035, 0.2, belly, { at: [0, 1.27, 0.65], turn: [0.25, 0, 0] });
    for (const x of SIDES) {
      a.cone(0.032, 0.26, BONE, { at: [x * 0.07, 1.5, 0.38], turn: [-1, 0, -x * 0.25] }).ball(0.022, '#ffcf3c', { at: [x * 0.085, 1.4, 0.6] }, true)
        .cone(0.012, 0.05, BONE, { at: [x * 0.045, 1.29, 0.77], turn: [Math.PI, 0, 0] }).cone(0.03, 0.12, hide, { at: [x * 0.12, 1.33, 0.44], turn: [-0.6, 0, -x * 1.2] });
    }
    for (let i = 0; i < 4; i++) {
      a.cone(0.026, 0.1, BONE, { at: [0, 0.9 + i * 0.13, 0.22 + (i === 3 ? 0.05 : 0)], turn: [-0.8, 0, 0] });
    }
  }, 0.3).tip(1.35);
}

function talons(s: Sculpt, x: number, z: number): void {
  for (const f of [-0.035, 0, 0.035]) {
    s.cone(0.014, 0.08, BONE, { at: [x + f, 0.03, z + 0.05], turn: [1.6, 0, 0] });
  }
}

export interface Bug {
  shell: string;
  legs: number;
  abdomen: number;
  tail?: boolean;
  pincers?: boolean;
  wings?: boolean;
  glow?: string;
  fuzz?: string;
  flat?: boolean;
  feelers?: boolean;
  headless?: boolean;
}

/** Aranhas, escorpiões, caranguejos, besouros e vespas. */
export function bug(b: Bug): Sculpt {
  const s = new Sculpt();
  const Y = b.flat ? 0.28 : 0.36;
  s.ball(0.2, b.shell, { at: [0, Y, 0.08], size: b.flat ? [1.7, 0.75, 1.2] : [1, 0.8, 1.1] });
  if (b.abdomen) {
    s.ball(b.abdomen, b.shell, { at: [0, Y + b.abdomen * 0.35, -0.12 - b.abdomen * 0.85], size: [1, 0.9, 1.2] });
    if (b.fuzz) {
      s.ball(b.abdomen * 0.55, b.fuzz, { at: [0, Y + b.abdomen * 0.95, -0.12 - b.abdomen * 0.95], size: [0.8, 0.5, 1.3] });
    }
  }
  const pairs = b.legs / 2;
  for (const x of SIDES) {
    for (let i = 0; i < pairs; i++) {
      const a = 0.75 - (i / (pairs - 1)) * 1.65;
      const [dx, dz] = [Math.cos(a) * x, Math.sin(a)];
      s.chain([[dx * 0.16, Y, 0.05 + dz * 0.12], [dx * 0.42, Y + 0.3, 0.05 + dz * 0.4], [dx * 0.7, 0.02, 0.05 + dz * 0.68]], 0.042, 0.014, b.shell);
    }
    if (b.feelers) {
      s.chain([[x * 0.05, Y + 0.1, 0.3], [x * 0.16, Y + 0.32, 0.45], [x * 0.24, Y + 0.3, 0.62]], 0.016, 0.008, b.shell);
    }
  }
  if (b.wings) {
    for (const x of SIDES) {
      s.ball(0.3, '#cfd8d8', { at: [x * 0.32, Y + 0.28, -0.15], size: [1.2, 0.04, 0.5], turn: [0, x * 0.5, x * 0.35] });
    }
  }
  if (b.tail) {
    s.chain([[0, Y + 0.05, -0.3], [0, Y + 0.2, -0.6], [0, Y + 0.55, -0.62], [0, Y + 0.8, -0.35]], 0.12, 0.06, b.shell).ball(0.08, b.shell, { at: [0, Y + 0.82, -0.3] }).cone(0.035, 0.2, DARK, { at: [0, Y + 0.76, -0.18], turn: [2, 0, 0] });
  }
  if (b.headless) {
    return s;
  }
  const front = b.flat ? 0.28 : 0.3;
  return s.arm([0, Y, 0.2], (a) => {
    a.ball(0.12, b.shell, { at: [0, Y + 0.02, front] });
    for (const [x, y, r] of [[0.045, 0.08, 0.024], [0.09, 0.05, 0.018], [0.025, 0.04, 0.014]]) {
      for (const side of SIDES) {
        a.ball(r, b.glow ?? '#ff4a3c', { at: [side * x, Y + y, front + 0.09] }, true);
      }
    }
    for (const x of SIDES) {
      if (b.pincers) {
        a.chain([[x * 0.18, Y, 0.22], [x * 0.38, Y + 0.08, 0.4], [x * 0.34, Y + 0.08, 0.56]], 0.05, 0.045, b.shell).ball(0.1, b.shell, { at: [x * 0.32, Y + 0.08, 0.64], size: [0.9, 0.6, 1.2] })
          .cone(0.045, 0.2, b.shell, { at: [x * 0.37, Y + 0.09, 0.8], turn: [1.57, 0, 0] }).cone(0.03, 0.17, b.shell, { at: [x * 0.27, Y + 0.09, 0.79], turn: [1.57, 0, 0] });
      } else {
        a.cone(0.025, 0.14, DARK, { at: [x * 0.045, Y - 0.07, front + 0.11], turn: [2.7, 0, 0] });
      }
    }
  }, 0.35);
}

export interface Snake {
  hide: string;
  belly: string;
  thick: number;
  hood?: boolean;
  /** Boca redonda de verme. */
  maw?: boolean;
  legs?: boolean;
  wings?: boolean;
  feelers?: boolean;
  bone?: boolean;
  fire?: boolean;
  horns?: boolean;
  bust?: Sculpt;
}

/** Enrolada na base, com a frente erguida: serpentes, nagas, centopeias e vermes. */
export function serpent(o: Snake): Sculpt {
  const s = new Sculpt();
  const t = o.thick;
  const coil: Spot[] = [];
  for (let i = 0; i <= 20; i++) {
    const k = i / 20;
    const a = k * Math.PI * 3.3 + 0.4;
    const r = 0.6 - k * 0.36;
    coil.push([Math.cos(a) * r, t * (0.9 + k * 1.4), Math.sin(a) * r]);
  }
  s.chain(coil, t * 0.25, t, o.hide);
  coil.forEach(([x, y, z], i) => {
    if (o.legs && i % 2) {
      for (const side of [0.8, 1.35]) {
        s.bone([x, y, z], [x * side * 1.15, 0.02, z * side * 1.15], 0.02, 0.008, o.belly);
      }
    } else if (i % 3 === 0 && i) {
      s.ball(t * 0.5, o.belly, { at: [x, y + t * 0.72, z], size: [1, 0.3, 1] }, o.fire);
    }
  });
  const root = coil.at(-1)!;
  if (o.bust) {
    s.chain([root, [0, 0.42, 0.02], [0, 0.72, 0]], t, 0.17, o.hide);
    return s.graft(o.bust, { at: [0, -0.02, 0] });
  }
  if (o.wings) {
    wing(s, '#d9b24a', [0.08, 0.75, -0.05], 1, true);
  }
  const top: Spot = [0, 1.02, 0.28];
  return s.chain([root, [0, 0.5, -0.02]], t, t, o.hide).arm([0, 0.5, 0], (a) => {
    a.chain([[0, 0.5, -0.02], [0, 0.78, 0.02], [0, 0.97, 0.12], top], t, t * 0.85, o.hide);
    if (o.maw) {
      a.ball(t * 1.25, o.hide, { at: top }).add(new SphereGeometry(t * 1.05, 12, 8), '#5a1620', { at: [0, 1.04, 0.28 + t * 0.55], size: [1, 1, 0.75] });
      for (let i = 0; i < 10; i++) {
        const k = (i / 10) * Math.PI * 2;
        a.cone(t * 0.16, t * 0.75, BONE, { at: [Math.cos(k) * t * 0.95, 1.04 + Math.sin(k) * t * 0.95, 0.3 + t * 1.05], turn: [Math.PI / 2, 0, 0] });
      }
    } else {
      a.ball(t * 1.25, o.hide, { at: [0, 1.04, 0.33], size: [1, 0.75, 1.4] }).box(t * 0.1, 0.01, t * 1.6, '#c8283c', { at: [0, 1.0, 0.33 + t * 2.1] });
      for (const x of SIDES) {
        a.ball(t * 0.2, '#ffd23c', { at: [x * t * 0.75, 1.09, 0.33 + t] }, true).cone(t * 0.1, t * 0.5, BONE, { at: [x * t * 0.4, 0.97, 0.33 + t * 1.5], turn: [Math.PI, 0, 0] });
      }
    }
    if (o.hood) {
      a.ball(0.24, o.hide, { at: [0, 0.88, 0.1], size: [1.05, 1.2, 0.25], turn: [0.2, 0, 0] }).ball(0.17, o.belly, { at: [0, 0.86, 0.14], size: [0.9, 1.25, 0.25], turn: [0.2, 0, 0] });
    }
    if (o.bone) {
      for (let i = 0; i < 5; i++) {
        a.ring(t * 1.25, 0.018, BONE, { at: [0, 0.55 + i * 0.09, 0.02 + i * 0.02], turn: [Math.PI / 2, 0, 0] });
      }
    }
    if (o.feelers || o.horns) {
      for (const x of SIDES) {
        a.chain([[x * t * 0.7, 1.08, 0.4], [x * 0.28, 1.28, o.horns ? 0.2 : 0.55], [x * 0.38, o.horns ? 1.4 : 1.1, o.horns ? 0.1 : 0.72]], 0.025, 0.01, o.horns ? BONE : o.belly);
      }
    }
  }, 0.4).tip(1.05);
}

export interface Bird {
  plume: string;
  wing: string;
  beak: string;
  head?: string;
  bat?: boolean;
  owl?: boolean;
  bald?: boolean;
  long?: boolean;
  crest?: string;
}

/** De asas abertas, pousado. */
export function bird(b: Bird): Sculpt {
  const s = new Sculpt();
  const h = b.head ?? b.plume;
  s.ball(0.2, b.plume, { at: [0, 0.55, 0], size: [0.95, 1.25, 1.1], turn: [0.35, 0, 0] });
  wing(s, b.wing, [0.12, 0.66, -0.02], 0.95, !b.bat);
  if (!b.bat) {
    s.box(0.2, 0.025, 0.34, b.wing, { at: [0, 0.36, -0.3], turn: [-0.5, 0, 0] });
  }
  for (const x of SIDES) {
    s.bone([x * 0.08, 0.36, 0.02], [x * 0.09, 0.03, 0.04], 0.025, 0.018, b.beak);
    talons(s, x * 0.09, 0.05);
  }
  return s.arm([0, 0.72, 0.05], (a) => {
    a.bone([0, 0.68, 0.05], [0, 0.9, 0.12], b.bald ? 0.06 : 0.12, b.bald ? 0.05 : 0.1, h).ball(b.owl ? 0.17 : 0.125, h, { at: [0, 0.96, 0.14] });
    const reach = b.long ? 0.42 : b.owl || b.bat ? 0.09 : 0.18;
    if (b.bat) {
      a.ball(0.07, b.plume, { at: [0, 0.93, 0.25] });
    } else {
      a.cone(b.owl ? 0.035 : 0.05, reach, b.beak, { at: [0, 0.94, 0.24 + reach / 2], turn: [Math.PI / 2 + 0.25, 0, 0] });
    }
    for (const x of SIDES) {
      if (b.owl) {
        a.ball(0.065, '#f1e6c8', { at: [x * 0.07, 0.99, 0.265], size: [1, 1, 0.4] }).ball(0.032, '#ffb52e', { at: [x * 0.07, 0.99, 0.295] }, true);
      } else {
        a.ball(0.02, b.bat ? '#ff5a3c' : '#ffcf3c', { at: [x * 0.075, 1.0, 0.235] }, true);
      }
      if (b.bat || b.owl) {
        a.cone(b.bat ? 0.06 : 0.035, b.bat ? 0.22 : 0.12, h, { at: [x * 0.1, 1.12, 0.12], turn: [0, 0, -x * 0.3], size: [1, 1, 0.4] });
      }
    }
    if (b.crest) {
      a.cone(0.05, 0.36, b.crest, { at: [0, 1.06, -0.04], turn: [-1.1, 0, 0] });
    }
  }, 0.4);
}

/** Tiranossauros e parentes: duas pernas fortes, cauda reta e muita boca. */
export function theropod(hide: string, belly: string): Sculpt {
  const s = new Sculpt();
  s.limb(0.21, 0.36, hide, { at: [0, 0.72, -0.05], turn: [1.2, 0, 0] }).limb(0.17, 0.34, belly, { at: [0, 0.67, -0.01], turn: [1.2, 0, 0] })
    .chain([[0, 0.68, -0.3], [0, 0.66, -0.55], [0.05, 0.62, -0.8]], 0.16, 0.025, hide);
  for (const x of SIDES) {
    s.ball(0.15, hide, { at: [x * 0.17, 0.6, -0.12], size: [0.75, 1.3, 1.1] }).bone([x * 0.19, 0.52, -0.08], [x * 0.2, 0.27, -0.16], 0.09, 0.05, hide).bone([x * 0.2, 0.27, -0.16], [x * 0.2, 0.04, 0], 0.05, 0.05, hide);
    talons(s, x * 0.2, 0.04);
    s.bone([x * 0.16, 0.82, 0.2], [x * 0.18, 0.7, 0.34], 0.03, 0.02, hide);
  }
  return s.arm([0, 0.88, 0.15], (a) => {
    a.chain([[0, 0.86, 0.14], [0, 1.08, 0.26]], 0.17, 0.13, hide).box(0.22, 0.17, 0.4, hide, { at: [0, 1.18, 0.44] }).box(0.18, 0.06, 0.34, belly, { at: [0, 1.02, 0.42], turn: [0.25, 0, 0] });
    for (const x of SIDES) {
      a.ball(0.025, '#ffcf3c', { at: [x * 0.11, 1.24, 0.42] }, true);
      for (let i = 0; i < 4; i++) {
        a.cone(0.015, 0.06, BONE, { at: [x * 0.09, 1.08, 0.36 + i * 0.08], turn: [Math.PI, 0, 0] });
      }
    }
  }, 0.4);
}

/** Lagartos e crocodilos, rente ao chão. */
export function crawler(hide: string, belly: string, o: { snout?: number; frill?: string; eyes?: string; many?: boolean; plates?: string } = {}): Sculpt {
  const s = new Sculpt();
  s.limb(0.18, 0.5, hide, { at: [0, 0.24, 0], turn: [Math.PI / 2, 0, 0], size: [1.15, 1, 0.8] }).chain([[0, 0.24, -0.38], [0.08, 0.16, -0.62], [0.26, 0.09, -0.74], [0.45, 0.06, -0.66]], 0.14, 0.02, hide);
  for (const z of o.many ? [0.26, 0.05, -0.12, -0.3] : [0.22, -0.26]) {
    for (const x of SIDES) {
      s.chain([[x * 0.16, 0.24, z], [x * 0.38, 0.24, z + 0.04], [x * 0.42, 0.04, z + 0.1]], 0.06, 0.04, hide);
      talons(s, x * 0.42, z + 0.12);
    }
  }
  for (let i = 0; i < 7; i++) {
    s.cone(0.035, o.plates ? 0.16 : 0.08, o.plates ?? belly, { at: [0, 0.42, 0.3 - i * 0.11], turn: [-0.3, 0, 0] });
  }
  const long = o.snout ?? 0.2;
  return s.arm([0, 0.26, 0.3], (a) => {
    a.ball(0.15, hide, { at: [0, 0.29, 0.42], size: [1, 0.8, 1.1] }).box(0.17, 0.07, long, hide, { at: [0, 0.29, 0.52 + long / 2] }).box(0.15, 0.04, long, belly, { at: [0, 0.22, 0.51 + long / 2], turn: [0.12, 0, 0] });
    for (const x of SIDES) {
      a.ball(0.04, hide, { at: [x * 0.09, 0.4, 0.45] }).ball(0.024, o.eyes ?? '#ffcf3c', { at: [x * 0.1, 0.41, 0.48] }, true);
      for (let i = 0; i < Math.round(long / 0.07); i++) {
        a.cone(0.012, 0.045, BONE, { at: [x * 0.075, 0.25, 0.56 + i * 0.07], turn: [Math.PI, 0, 0] });
      }
    }
    if (o.frill) {
      a.ball(0.26, o.frill, { at: [0, 0.36, 0.32], size: [1.1, 0.9, 0.12] });
    }
  }, 0.4);
}

export function frog(hide: string, belly: string): Sculpt {
  const s = new Sculpt().ball(0.34, hide, { at: [0, 0.36, -0.05], size: [1.05, 0.85, 1.15], turn: [-0.35, 0, 0] }).ball(0.29, belly, { at: [0, 0.31, 0.06], size: [1, 0.85, 1.05] });
  for (const x of SIDES) {
    s.ball(0.17, hide, { at: [x * 0.34, 0.22, -0.18], size: [0.7, 1, 1.4] }).box(0.16, 0.04, 0.3, hide, { at: [x * 0.4, 0.03, 0.02], turn: [0, x * 0.4, 0] })
      .bone([x * 0.24, 0.3, 0.2], [x * 0.3, 0.04, 0.34], 0.06, 0.045, hide).ball(0.085, hide, { at: [x * 0.17, 0.66, 0.14] }).ball(0.05, '#ffcf3c', { at: [x * 0.2, 0.68, 0.19] }).ball(0.025, DARK, { at: [x * 0.215, 0.69, 0.232] });
  }
  return s.box(0.4, 0.02, 0.05, DARK, { at: [0, 0.42, 0.36] });
}

/** Nada sobre um disco de água, para caber em um tabuleiro de terra. */
export function fish(hide: string, belly: string, o: { fin?: number; patch?: string; teeth?: boolean } = {}): Sculpt {
  const s = water(new Sculpt());
  s.ball(0.24, hide, { at: [0, 0.52, 0], size: [0.85, 0.95, 2.5] }).ball(0.215, belly, { at: [0, 0.46, 0.05], size: [0.85, 0.85, 2.3] })
    .cone(0.13, 0.12 + (o.fin ?? 0.2), hide, { at: [0, 0.78, -0.05], turn: [-0.35, 0, 0], size: [0.25, 1, 1] }).bone([0, 0.52, -0.5], [0.06, 0.55, -0.74], 0.08, 0.035, hide)
    .cone(0.12, 0.34, hide, { at: [0.06, 0.7, -0.82], turn: [-0.6, 0, 0], size: [0.2, 1, 1] }).cone(0.12, 0.28, hide, { at: [0.06, 0.42, -0.8], turn: [Math.PI + 0.6, 0, 0], size: [0.2, 1, 1] });
  for (const x of SIDES) {
    s.cone(0.12, 0.34, hide, { at: [x * 0.3, 0.42, 0.1], turn: [0, 0.4 * x, -x * 2], size: [1, 1, 0.2] }).ball(0.025, DARK, { at: [x * 0.15, 0.58, 0.42] });
    if (o.patch) {
      s.ball(0.07, o.patch, { at: [x * 0.165, 0.63, 0.3], size: [0.4, 0.7, 1.4] });
    }
    if (o.teeth) {
      for (let i = 0; i < 4; i++) {
        s.cone(0.014, 0.055, BONE, { at: [x * (0.03 + i * 0.028), 0.4, 0.55 - i * 0.035], turn: [Math.PI, 0, 0] });
      }
    }
  }
  return s;
}

export function water(s: Sculpt): Sculpt {
  return s.rod(0.62, 0.64, 0.05, '#2f6f86', { at: [0, 0.03, 0] }, 28).ring(0.4, 0.016, '#9ccfda', { at: [0, 0.06, 0], turn: [Math.PI / 2, 0, 0] }).ring(0.56, 0.014, '#7db9c8', { at: [0, 0.06, 0], turn: [Math.PI / 2, 0, 0] });
}

/** Corpo redondo com tentáculos: polvos, monstros de esgoto, cérebros flutuantes. */
export function tentacled(hide: string, o: { y: number; arms: number; maw?: boolean; beak?: string; stalk?: boolean; brain?: boolean; legs?: boolean }): Sculpt {
  const s = new Sculpt().ball(0.32, hide, { at: [0, o.y, -0.03], size: [1, o.brain ? 0.85 : 1.1, 1] });
  for (let i = 0; i < o.arms; i++) {
    const a = ((i + 0.5) / o.arms) * Math.PI * 2;
    const [x, z] = [Math.sin(a), Math.cos(a)];
    const curl = i % 2 ? 0.16 : 0.04;
    s.chain([[x * 0.18, o.y - 0.16, z * 0.18], [x * 0.4, o.y * 0.42, z * 0.4], [x * 0.58, 0.07, z * 0.58], [x * 0.7 + z * curl, 0.05 + curl, z * 0.7 - x * curl]], 0.075, 0.02, hide);
  }
  if (o.brain) {
    for (const x of [-0.12, 0, 0.12]) {
      s.ring(0.27, 0.035, '#c98b96', { at: [x, o.y + 0.03, -0.03], turn: [0, Math.PI / 2 + x, 0] }, Math.PI);
    }
  }
  if (o.maw) {
    s.ball(0.2, '#5a1620', { at: [0, o.y - 0.02, 0.2], size: [1.1, 0.6, 0.6] });
    for (let i = 0; i < 6; i++) {
      s.cone(0.022, 0.09, BONE, { at: [-0.14 + i * 0.056, o.y + (i % 2 ? 0.09 : -0.12), 0.3], turn: [i % 2 ? Math.PI : 0, 0, 0] });
    }
  }
  if (o.beak) {
    s.cone(0.08, 0.2, o.beak, { at: [0, o.y - 0.12, 0.34], turn: [Math.PI / 2 + 0.4, 0, 0] });
  }
  if (o.stalk) {
    s.chain([[0, o.y + 0.25, 0], [0.05, o.y + 0.5, 0.05], [0, o.y + 0.62, 0.15]], 0.05, 0.05, hide).ball(0.06, '#ffcf3c', { at: [0, o.y + 0.63, 0.19] }, true);
  } else if (!o.brain) {
    for (const x of SIDES) {
      s.ball(0.07, '#f3e6b8', { at: [x * 0.16, o.y + 0.12, 0.25] }).box(0.09, 0.02, 0.02, DARK, { at: [x * 0.17, o.y + 0.12, 0.315] });
    }
  }
  return s;
}

/** O globo flutuante de um olho central e muitos outros em hastes. */
export function eyeball(hide: string, iris: string, o: { stalks: boolean; dead?: boolean }): Sculpt {
  const s = new Sculpt().ball(0.42, hide, { at: [0, 0.92, 0] }).ball(0.2, o.dead ? '#2a2326' : '#f3ead2', { at: [0, 1.02, 0.29] }).ball(0.1, iris, { at: [0, 1.03, 0.43] }, true).ball(0.045, DARK, { at: [0, 1.03, 0.515] })
    .ball(0.24, '#5a1620', { at: [0, 0.72, 0.24], size: [1.15, 0.45, 0.8] });
  for (let i = 0; i < 8; i++) {
    s.cone(0.024, 0.1, BONE, { at: [-0.2 + i * 0.057, 0.8 - Math.abs(i - 3.5) * 0.006, 0.4 - Math.abs(i - 3.5) * 0.02], turn: [Math.PI, 0, 0] });
  }
  if (o.stalks) {
    for (let i = 0; i < 9; i++) {
      const a = (i / 9) * Math.PI * 2 + 0.3;
      const [x, z] = [Math.cos(a), Math.sin(a) * 0.8 - 0.1];
      s.chain([[x * 0.2, 1.24, z * 0.2], [x * 0.42, 1.45, z * 0.36], [x * 0.5, 1.62 + (i % 2) * 0.1, z * 0.46 + 0.06]], 0.035, 0.028, hide).ball(0.055, iris, { at: [x * 0.5, 1.65 + (i % 2) * 0.1, z * 0.46 + 0.09] }, true);
    }
  } else {
    for (let i = 0; i < 9; i++) {
      s.bone([Math.cos(i) * 0.2, 0.6, Math.sin(i) * 0.2], [Math.cos(i) * 0.26, 0.2 + (i % 3) * 0.08, Math.sin(i) * 0.26], 0.03, 0.012, hide);
    }
  }
  return s.tip(1.05);
}

export function ooze(color: string, light: string): Sculpt {
  const s = new Sculpt();
  for (const [x, y, z, r] of [[0, 0.2, 0, 0.5], [0.3, 0.14, 0.24, 0.3], [-0.34, 0.12, 0.14, 0.32], [0.08, 0.14, -0.38, 0.32], [-0.05, 0.42, 0.04, 0.32], [0.06, 0.62, 0.1, 0.18]]) {
    s.ball(r, color, { at: [x, y, z], size: [1, 0.72, 1] });
  }
  for (const [x, y, z, r] of [[0.2, 0.45, 0.28, 0.07], [-0.2, 0.5, 0.24, 0.05], [0.02, 0.3, 0.48, 0.08], [-0.36, 0.3, 0.3, 0.05], [0.42, 0.26, 0.36, 0.045]]) {
    s.ball(r, light, { at: [x, y, z] }, true);
  }
  return s.limb(0.03, 0.2, BONE, { at: [0.3, 0.36, 0.16], turn: [0.4, 0, 1] }).ball(0.08, BONE, { at: [-0.22, 0.44, 0.14] });
}

/** Mantos vazios que flutuam. */
export function ghost(color: string, eyes: string, o: { crown?: boolean; hair?: string } = {}): Sculpt {
  const s = new Sculpt().add(new LatheGeometry([[0.04, 0.12], [0.12, 0.3], [0.3, 0.52], [0.25, 0.8], [0.2, 1.1], [0.1, 1.28], [0, 1.3]].map(([x, y]) => new Vector2(x, y)), 14), color, { size: [1, 1, 0.8] })
    .add(new SphereGeometry(0.2, 14, 10, Math.PI * 1.08, Math.PI * 0.84, 0, Math.PI * 0.85), color, { at: [0, 1.4, 0] }).ball(0.14, '#0d0b10', { at: [0, 1.39, 0.03] });
  for (const x of SIDES) {
    s.ball(0.026, eyes, { at: [x * 0.055, 1.42, 0.16] }, true);
  }
  for (let i = 0; i < 6; i++) {
    const a = (i / 6) * Math.PI * 2;
    s.cone(0.06, 0.34, color, { at: [Math.cos(a) * 0.2, 0.36, Math.sin(a) * 0.16], turn: [Math.PI, 0, 0] });
  }
  if (o.hair) {
    s.limb(0.17, 0.4, o.hair, { at: [0, 1.25, -0.1], size: [1.1, 1, 0.5] });
  }
  if (o.crown) {
    s.ring(0.17, 0.02, GOLD, { at: [0, 1.52, 0], turn: [Math.PI / 2, 0, 0] });
  }
  const arm = (part: Sculpt, x: number) => {
    part.bone([x * 0.18, 1.14, 0.02], [x * 0.38, 1.02, 0.36], 0.09, 0.1, color);
    for (const f of [-0.05, 0, 0.05]) {
      part.bone([x * 0.38 + f * 0.6, 1.02, 0.38], [x * 0.38 + f, 0.94, 0.56], 0.014, 0.006, '#c9c2d0');
    }
  };
  arm(s, 1);
  return s.arm([-0.18, 1.14, 0], (a) => arm(a, -1)).tip(1.2);
}

export type Element = 'fire' | 'water' | 'air' | 'earth';

export function elemental(kind: Element, color: string, light: string): Sculpt {
  const s = new Sculpt();
  if (kind === 'earth') {
    return golem(color, light, true);
  }
  if (kind === 'air') {
    for (let i = 0; i < 9; i++) {
      s.ring(0.12 + i * 0.045, 0.045 + i * 0.004, i % 2 ? color : light, { at: [Math.sin(i * 1.3) * 0.06, 0.08 + i * 0.16, Math.cos(i * 1.3) * 0.06], turn: [Math.PI / 2 + Math.sin(i) * 0.2, Math.cos(i) * 0.2, 0] });
    }
  } else if (kind === 'water') {
    water(s).add(new LatheGeometry([[0.5, 0.04], [0.34, 0.2], [0.24, 0.5], [0.3, 0.85], [0.27, 1.15], [0.12, 1.42], [0, 1.5]].map(([x, y]) => new Vector2(x, y)), 16), color);
    for (let i = 0; i < 7; i++) {
      s.ring(0.3 + (i % 2) * 0.05, 0.022, light, { at: [0, 0.3 + i * 0.16, 0], turn: [Math.PI / 2 + 0.25, i, 0] }, Math.PI * 1.1);
    }
  } else {
    s.ball(0.2, '#5a2114', { at: [0, 0.75, 0], size: [1, 1.5, 0.9] }).cone(0.42, 0.5, color, { at: [0, 0.25, 0] }, true);
    for (let i = 0; i < 12; i++) {
      const a = i * 2.4;
      const y = 0.25 + i * 0.095;
      const r = 0.26 - i * 0.012;
      s.cone(0.12, 0.42, i % 3 ? color : light, { at: [Math.cos(a) * r, y + 0.12, Math.sin(a) * r], turn: [Math.sin(a) * 0.3, 0, -Math.cos(a) * 0.3] }, true);
    }
    s.cone(0.16, 0.5, light, { at: [0, 1.45, 0] }, true);
  }
  const eye = kind === 'fire' ? DARK : '#ffffff';
  for (const x of SIDES) {
    s.ball(0.035, eye, { at: [x * 0.1, 1.2, kind === 'air' ? 0.52 : 0.26] }, kind !== 'fire');
  }
  const arm = (part: Sculpt, x: number) => {
    const bones: Spot[] = [[x * 0.24, 1.0, 0], [x * 0.5, 0.95, 0.18], [x * 0.52, 0.85, 0.44]];
    if (kind === 'fire') {
      part.chain(bones, 0.08, 0.1, color, true).ball(0.07, '#5a2114', { at: [x * 0.52, 0.85, 0.5] });
    } else {
      part.chain(bones, 0.09, 0.11, color);
    }
  };
  arm(s, 1);
  return s.arm([-0.24, 1, 0], (a) => arm(a, -1)).tip(1.3);
}

/** Colossos de pedra, ferro ou carne. */
export function golem(color: string, light: string, rough = false, stitches = false): Sculpt {
  const s = new Sculpt();
  const block = (part: Sculpt, w: number, h: number, d: number, at: Spot, shade = color) =>
    rough ? part.rock(0.5, shade, { at, size: [w * 1.12, h * 1.08, d * 1.12], turn: [at[0], at[1] * 3, 0.1] }) : part.box(w, h, d, shade, { at });
  block(s, 0.62, 0.5, 0.4, [0, 1.05, 0]);
  block(s, 0.42, 0.26, 0.32, [0, 0.74, 0], light);
  block(s, 0.24, 0.24, 0.26, [0, 1.42, 0.06]);
  for (const x of SIDES) {
    block(s, 0.22, 0.36, 0.26, [x * 0.18, 0.46, 0]);
    block(s, 0.26, 0.26, 0.34, [x * 0.19, 0.14, 0.04], light);
    s.ball(0.028, '#ffb03c', { at: [x * 0.06, 1.45, 0.2] }, true);
  }
  if (stitches) {
    for (let i = 0; i < 5; i++) {
      s.box(0.07, 0.014, 0.02, DARK, { at: [0.05 + (i % 2) * 0.02, 0.88 + i * 0.08, 0.205] });
    }
    s.rod(0.02, 0.02, 0.34, STEEL, { at: [0, 1.36, 0], turn: [0, 0, Math.PI / 2] });
  } else {
    s.ring(0.09, 0.018, '#ffb03c', { at: [0, 1.08, 0.22] }, Math.PI * 2, true);
  }
  const arm = (part: Sculpt, x: number) => {
    block(part, 0.24, 0.24, 0.28, [x * 0.43, 1.2, 0], light);
    block(part, 0.18, 0.34, 0.2, [x * 0.47, 0.94, 0.04]);
    block(part, 0.25, 0.3, 0.28, [x * 0.48, 0.64, 0.12]);
  };
  arm(s, 1);
  return s.arm([-0.4, 1.24, 0], (a) => arm(a, -1));
}

/** Autômatos geométricos de um olho só. */
export function automaton(sides: number): Sculpt {
  const s = new Sculpt();
  s.add(sides === 1 ? new SphereGeometry(0.36, 16, 12) : new IcosahedronGeometry(0.4, sides > 3 ? 1 : 0), '#b08a4a', { at: [0, 0.88, 0] }).ball(0.15, '#f3ead2', { at: [0, 0.95, 0.27] }).ball(0.07, '#6fd0ff', { at: [0, 0.95, 0.38] }, true)
    .ring(0.17, 0.025, '#6d5430', { at: [0, 0.95, 0.29] });
  const legs = Math.max(2, Math.min(5, sides));
  for (let i = 0; i < legs; i++) {
    const a = ((i + 0.5) / legs) * Math.PI * 2;
    s.chain([[Math.sin(a) * 0.2, 0.6, Math.cos(a) * 0.2], [Math.sin(a) * 0.34, 0.36, Math.cos(a) * 0.34], [Math.sin(a) * 0.34, 0.05, Math.cos(a) * 0.34]], 0.045, 0.04, '#7f8791');
  }
  const arm = (part: Sculpt, x: number) => part.chain([[x * 0.33, 0.92, 0.02], [x * 0.52, 0.84, 0.16], [x * 0.48, 0.92, 0.4]], 0.045, 0.04, '#7f8791').ball(0.06, '#b08a4a', { at: [x * 0.48, 0.92, 0.42] });
  arm(s, 1);
  return s.arm([-0.33, 0.92, 0], (a) => arm(a, -1).bone([-0.48, 0.92, 0.42], [-0.48, 1.5, 0.52], 0.018, 0.018, WOOD).cone(0.04, 0.18, STEEL, { at: [-0.48, 1.58, 0.535], turn: [0.17, 0, 0] }));
}

export function treant(bark: string, leaves: string, o: { bare?: boolean } = {}): Sculpt {
  const s = new Sculpt().rod(0.2, 0.28, 0.85, bark, { at: [0, 0.75, 0] }, 9);
  for (const x of SIDES) {
    s.chain([[x * 0.12, 0.42, 0], [x * 0.2, 0.2, 0.04], [x * 0.3, 0.03, 0.14]], 0.12, 0.06, bark).ball(0.032, '#ffd23c', { at: [x * 0.075, 1.0, 0.205] }, true);
    s.bone([x * 0.1, 1.15, 0], [x * 0.25, 1.5, -0.05], 0.06, 0.03, bark);
  }
  s.box(0.14, 0.03, 0.03, DARK, { at: [0, 0.84, 0.225] });
  if (!o.bare) {
    for (const [x, y, z, r] of [[0, 1.5, 0, 0.32], [0.26, 1.38, 0.02, 0.22], [-0.26, 1.4, -0.03, 0.23], [0.02, 1.42, -0.24, 0.24], [0, 1.72, 0, 0.2]]) {
      s.add(new IcosahedronGeometry(r, 1), leaves, { at: [x, y, z], size: [1, 0.85, 1] });
    }
    s.cone(0.09, 0.26, leaves, { at: [0, 0.74, 0.22], turn: [Math.PI, 0, 0], size: [1, 1, 0.5] });
  }
  const arm = (part: Sculpt, x: number) => {
    part.chain([[x * 0.18, 1.05, 0], [x * 0.42, 0.95, 0.12], [x * 0.46, 0.72, 0.32]], 0.075, 0.045, bark);
    for (const f of [-0.06, 0, 0.06]) {
      part.bone([x * 0.46, 0.72, 0.32], [x * 0.46 + f, 0.6, 0.46], 0.02, 0.008, bark);
    }
  };
  arm(s, 1);
  return s.arm([-0.18, 1.05, 0], (a) => arm(a, -1));
}

export function mushroom(cap: string, stem: string, face = true): Sculpt {
  const s = new Sculpt().rod(0.15, 0.24, 0.8, stem, { at: [0, 0.45, 0] }, 14).add(new SphereGeometry(0.46, 18, 8, 0, Math.PI * 2, 0, Math.PI / 2), cap, { at: [0, 0.82, 0], size: [1, 0.85, 1] }).rod(0.46, 0.3, 0.06, '#e6d9b8', { at: [0, 0.8, 0] }, 18);
  for (let i = 0; i < 8; i++) {
    const a = i * 2.4;
    const r = 0.12 + (i % 3) * 0.11;
    s.ball(0.045, '#efe6cf', { at: [Math.cos(a) * r, 0.82 + Math.sqrt(Math.max(0, 0.21 - r * r)) * 0.86, Math.sin(a) * r], size: [1, 0.5, 1] });
  }
  if (face) {
    for (const x of SIDES) {
      s.ball(0.026, '#ffd23c', { at: [x * 0.07, 0.62, 0.16] }, true).chain([[x * 0.15, 0.5, 0.02], [x * 0.3, 0.38, 0.12], [x * 0.3, 0.34, 0.28]], 0.05, 0.04, stem);
    }
  }
  return s;
}

/** Arbustos, vinhas e galhos que andam. */
export function shrub(leaves: string, bark: string, thorny: boolean): Sculpt {
  const s = new Sculpt();
  for (const [x, y, z, r] of [[0, 0.62, 0, 0.36], [0.24, 0.5, 0.12, 0.24], [-0.25, 0.52, 0.08, 0.25], [0.02, 0.48, -0.26, 0.26], [0, 0.9, 0.02, 0.22]]) {
    s.add(new IcosahedronGeometry(r, 1), leaves, { at: [x, y, z] });
  }
  for (let i = 0; i < 5; i++) {
    const a = (i / 5) * Math.PI * 2 + 0.3;
    s.chain([[Math.cos(a) * 0.12, 0.36, Math.sin(a) * 0.12], [Math.cos(a) * 0.36, 0.2, Math.sin(a) * 0.36], [Math.cos(a) * 0.52, 0.03, Math.sin(a) * 0.52]], 0.05, 0.02, bark);
    if (thorny) {
      s.cone(0.03, 0.28, BONE, { at: [Math.cos(a) * 0.36, 0.78, Math.sin(a) * 0.36], turn: [Math.sin(a) * 1.1, 0, -Math.cos(a) * 1.1] });
    }
  }
  for (const x of SIDES) {
    s.ball(0.035, '#ff9a3c', { at: [x * 0.1, 0.74, 0.34] }, true);
  }
  return s;
}

/** Nuvem de bichos pequenos. */
export function swarm(kind: 'rat' | 'bat' | 'crow' | 'snake' | 'fish' | 'insect'): Sculpt {
  const s = kind === 'fish' ? water(new Sculpt()) : new Sculpt();
  const flies = kind === 'bat' || kind === 'crow' || kind === 'insect';
  const color = { rat: '#5e5048', bat: '#3a2c34', crow: '#23232b', snake: '#5f7a3a', fish: '#7f9a8a', insect: '#2f2a22' }[kind];
  for (let i = 0; i < (kind === 'insect' ? 46 : 15); i++) {
    const a = i * 2.4;
    const r = 0.1 + Math.sqrt(i / (kind === 'insect' ? 46 : 15)) * 0.52;
    const [x, z] = [Math.cos(a) * r, Math.sin(a) * r];
    const y = flies ? 0.25 + ((i * 7) % 11) * 0.1 : kind === 'fish' ? 0.14 + (i % 3) * 0.08 : 0.07;
    if (kind === 'insect') {
      s.ball(0.03, i % 4 ? color : '#8a6a2c', { at: [x, y, z], size: [1, 0.8, 1.5] });
    } else if (kind === 'snake') {
      s.chain([[x, 0.05, z], [x + 0.1, 0.05, z + 0.06], [x + 0.06, 0.05, z + 0.17], [x + 0.14, 0.16, z + 0.22]], 0.022, 0.03, i % 2 ? color : '#7a5a2c');
    } else if (flies) {
      s.ball(0.055, color, { at: [x, y, z], size: [0.8, 0.8, 1.4] });
      for (const side of SIDES) {
        s.cone(0.07, 0.2, color, { at: [x + side * 0.12, y + 0.04, z], turn: [0, 0, -side * 1.2], size: [1, 1, 0.15] });
      }
    } else {
      const turn: Spot = [0, a, 0];
      s.ball(0.085, color, { at: [x, y, z], turn, size: [0.75, 0.75, 1.5] }).ball(0.045, color, { at: [x + Math.sin(a) * 0.13, y + 0.02, z + Math.cos(a) * 0.13] })
        .bone([x - Math.sin(a) * 0.1, y, z - Math.cos(a) * 0.1], [x - Math.sin(a) * 0.27, y, z - Math.cos(a) * 0.27], kind === 'fish' ? 0.045 : 0.012, 0.006, kind === 'fish' ? color : '#b98b80');
    }
  }
  return s;
}

export function flyingSword(): Sculpt {
  return new Sculpt().box(0.1, 0.95, 0.025, '#d5dce4', { at: [0, 0.78, 0.1], turn: [0.35, 0, 0] }).cone(0.05, 0.16, '#d5dce4', { at: [0, 0.27, -0.085], turn: [Math.PI + 0.35, 0, 0], size: [1.35, 1, 0.3] })
    .box(0.36, 0.05, 0.07, GOLD, { at: [0, 1.25, 0.27], turn: [0.35, 0, 0] }).rod(0.025, 0.025, 0.22, '#4a3326', { at: [0, 1.38, 0.32], turn: [0.35, 0, 0] }).ball(0.045, '#8fd6ff', { at: [0, 1.5, 0.36] }, true)
    .ring(0.3, 0.014, '#8fd6ff', { at: [0, 0.12, 0], turn: [Math.PI / 2, 0, 0] }, Math.PI * 2, true);
}

export function carpet(): Sculpt {
  const s = new Sculpt();
  for (let i = 0; i < 9; i++) {
    const z = -0.6 + i * 0.15;
    s.box(0.86, 0.03, 0.17, i === 0 || i === 8 ? GOLD : '#7a2430', { at: [0, 0.45 + Math.sin(i * 0.9) * 0.12, z], turn: [-Math.cos(i * 0.9) * 0.55, 0, 0] }).box(0.3, 0.035, 0.1, i % 2 ? GOLD : '#2f5f7a', { at: [0, 0.455 + Math.sin(i * 0.9) * 0.12, z], turn: [-Math.cos(i * 0.9) * 0.55, 0, 0] });
  }
  return s;
}

export function mimic(): Sculpt {
  const s = new Sculpt().box(0.92, 0.42, 0.62, WOOD, { at: [0, 0.27, 0] }).box(0.84, 0.06, 0.54, '#5a1620', { at: [0, 0.48, 0] });
  for (const x of [-0.36, 0.36]) {
    s.box(0.08, 0.44, 0.65, GOLD, { at: [x, 0.27, 0] });
  }
  for (let i = 0; i < 8; i++) {
    s.cone(0.04, 0.15, BONE, { at: [-0.36 + i * 0.103, 0.55, 0.28] });
  }
  s.chain([[0, 0.5, 0.05], [0.05, 0.58, 0.35], [0.12, 0.36, 0.52], [0.2, 0.14, 0.66]], 0.09, 0.05, '#c0485c');
  return s.arm([0, 0.52, -0.28], (a) => {
    a.rod(0.31, 0.31, 0.92, '#7a5437', { at: [0, 0.76, -0.16], turn: [0.75, 0, Math.PI / 2], size: [0.6, 1, 1] }, 16);
    for (let i = 0; i < 8; i++) {
      a.cone(0.035, 0.14, BONE, { at: [-0.36 + i * 0.103, 0.86, 0.12], turn: [Math.PI - 0.5, 0, 0] });
    }
    for (const x of SIDES) {
      a.ball(0.05, '#ffcf3c', { at: [x * 0.2, 1.0, -0.02] }, true);
    }
  }, 0.4);
}

export function wisp(color: string, core: string): Sculpt {
  const s = new Sculpt().ball(0.13, core, { at: [0, 0.95, 0] }, true).ring(0.27, 0.02, '#4a5a52', { at: [0, 0.05, 0], turn: [Math.PI / 2, 0, 0] });
  for (let i = 0; i < 8; i++) {
    const a = i * 0.8;
    s.ball(0.07 - i * 0.006, color, { at: [Math.cos(a) * (0.14 + i * 0.02), 0.88 - i * 0.09, Math.sin(a) * (0.14 + i * 0.02)] }, true);
  }
  return s;
}

/** Massa de olhos e bocas. */
export function blob(skin: string): Sculpt {
  const s = new Sculpt();
  for (let i = 0; i < 11; i++) {
    const a = i * 2.4;
    const [x, y, z] = [Math.cos(a) * 0.3, 0.2 + (i % 4) * 0.17, Math.sin(a) * 0.3];
    s.ball(0.24, skin, { at: [x, y, z] }).ball(0.055, '#f3ead2', { at: [x * 1.72, y + 0.09, z * 1.72] }).ball(0.026, DARK, { at: [x * 1.88, y + 0.09, z * 1.88] });
    if (i % 2) {
      s.ball(0.075, '#5a1620', { at: [x * 1.7, y - 0.06, z * 1.7], size: [1, 0.55, 1] }).cone(0.018, 0.06, BONE, { at: [x * 1.88, y - 0.05, z * 1.88], turn: [Math.PI, 0, 0] });
    }
  }
  return s;
}
