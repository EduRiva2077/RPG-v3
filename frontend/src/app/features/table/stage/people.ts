import { CylinderGeometry, Shape, ShapeGeometry, SphereGeometry } from 'three';
import { Sculpt } from './sculpt';

export const STEEL = '#aab2bd';
export const WOOD = '#6b4a30';
export const LEATHER = '#4a3326';
export const BONE = '#d9cfb4';
export const GOLD = '#c79a4b';
const BLADE = '#d5dce4';
const DARK = '#1c1416';

export type Head = 'person' | 'elf' | 'orc' | 'goblin' | 'dragon' | 'tiefling' | 'lizard' | 'fish' | 'bird' | 'beast' | 'bull' | 'skull' | 'cyclops' | 'squid' | 'snakes';
export type Outfit = 'plate' | 'mail' | 'leather' | 'robe' | 'fur' | 'cloth' | 'rags' | 'bones' | 'wraps';
export type Weapon = 'sword' | 'shortsword' | 'greatsword' | 'rapier' | 'scimitar' | 'dagger' | 'axe' | 'greataxe' | 'mace' | 'hammer' | 'flail' | 'club'
  | 'spear' | 'halberd' | 'trident' | 'sickle' | 'whip' | 'bow' | 'crossbow' | 'staff' | 'moon' | 'fists' | 'claws';
export type Offhand = 'none' | 'round' | 'kite' | 'book' | 'orb' | 'dagger' | 'lantern' | 'claws';
export type Gear = 'none' | 'helm' | 'greathelm' | 'horned' | 'hood' | 'wizard' | 'crown' | 'antlers' | 'veil' | 'band' | 'hat';

export interface Person {
  head: Head;
  skin: string;
  hair: string;
  /** 0 curto, 1 longo, 2 coque, 3 moicano, 4 careca. */
  cut: number;
  beard: number;
  gear: Gear;
  outfit: Outfit;
  color: string;
  trim: string;
  cape: boolean;
  weapon: Weapon;
  off: Offhand;
  back: 'none' | 'quiver' | 'lute' | 'pack' | 'wings' | 'feathers';
  /** Largura e altura em relação a um humano. */
  wide: number;
  high: number;
  tail: boolean;
  /** Só o tronco, para montar sobre outro corpo. */
  bust?: boolean;
  /** Curvado, com os braços à frente. */
  hunched?: boolean;
}

export function person(p: Person): Sculpt {
  const s = new Sculpt();
  const robe = p.outfit === 'robe';
  const shell = p.outfit === 'plate' || p.outfit === 'mail' ? STEEL : p.outfit === 'leather' ? LEATHER : p.outfit === 'fur' ? p.trim
    : p.outfit === 'bones' ? BONE : p.outfit === 'rags' ? p.skin : p.color;
  const sleeve = p.outfit === 'fur' || p.outfit === 'rags' ? p.skin : p.outfit === 'mail' ? '#7f8791' : shell;

  if (!p.bust) {
    legs(s, p, shell);
  }
  if (p.outfit === 'bones') {
    s.rod(0.03, 0.03, 0.5, BONE, { at: [0, 1.03, -0.04] });
    for (const [y, r] of [[0.95, 0.12], [1.03, 0.145], [1.11, 0.155], [1.19, 0.14]]) {
      s.ring(r, 0.018, BONE, { at: [0, y, 0], turn: [Math.PI / 2, 0, 0], size: [1.1, 0.75, 1] });
    }
  } else {
    s.limb(robe ? 0.175 : 0.19, 0.2, shell, { at: [0, 0.98, 0], size: [1.1, 1, 0.78] })
      .rod(0.2, 0.2, 0.07, robe ? GOLD : LEATHER, { at: [0, 0.79, 0], size: [1, 1, 0.84] });
  }
  if (p.outfit === 'plate') {
    s.ball(0.17, '#c3cad3', { at: [0, 1.05, 0.05], size: [1.1, 0.95, 0.75] }).box(0.05, 0.26, 0.02, GOLD, { at: [0, 1.03, 0.18] });
    for (const x of [-0.27, 0.27]) {
      s.ball(0.125, '#c3cad3', { at: [x, 1.18, 0], size: [1.1, 0.8, 1.05] }).ring(0.1, 0.015, GOLD, { at: [x, 1.14, 0], turn: [Math.PI / 2, 0, 0] });
    }
  } else if (p.outfit === 'mail') {
    s.box(0.3, 0.34, 0.02, p.color, { at: [0, 0.97, 0.155] }).box(0.1, 0.1, 0.025, p.trim, { at: [0, 1.02, 0.16], turn: [0, 0, Math.PI / 4] });
  } else if (p.outfit === 'leather') {
    s.bone([-0.16, 1.16, 0.14], [0.14, 0.82, 0.17], 0.025, 0.025, p.trim).box(0.07, 0.06, 0.03, GOLD, { at: [0, 0.79, 0.17] });
  } else if (p.outfit === 'fur') {
    s.ring(0.17, 0.075, p.trim, { at: [0, 1.17, 0], turn: [Math.PI / 2, 0, 0], size: [1.15, 0.9, 1] }).bone([-0.17, 1.15, 0.12], [0.14, 0.82, 0.16], 0.03, 0.03, LEATHER);
  } else if (p.outfit === 'robe') {
    s.box(0.09, 0.36, 0.02, p.trim, { at: [0, 0.98, 0.145] });
  } else if (p.outfit === 'cloth') {
    s.bone([-0.12, 1.18, 0.13], [0.03, 0.85, 0.165], 0.022, 0.022, p.trim).bone([0.12, 1.18, 0.13], [-0.03, 0.85, 0.165], 0.022, 0.022, p.trim)
      .box(0.07, 0.3, 0.03, p.trim, { at: [0.12, 0.62, 0.17], turn: [-0.1, 0, 0.1] });
  } else if (p.outfit === 'wraps') {
    for (let i = 0; i < 6; i++) {
      s.ring(0.185, 0.02, i % 2 ? p.trim : p.color, { at: [0, 0.8 + i * 0.075, 0], turn: [Math.PI / 2 + (i % 2 ? 0.2 : -0.2), 0, 0], size: [1.1, 0.82, 1] });
    }
  }
  if (p.cape) {
    s.add(new CylinderGeometry(0.17, 0.4, 0.95, 14, 1, true, Math.PI * 0.55, Math.PI * 0.9), p.color, { at: [0, 0.725, -0.03] })
      .ring(0.15, 0.045, p.color, { at: [0, 1.2, 0], turn: [Math.PI / 2, 0, 0] });
  }
  back(s, p);
  head(s, p);

  const hand = p.head === 'person' || p.outfit !== 'plate' ? p.skin : STEEL;
  const limb = (part: Sculpt, x: number) => {
    if (p.outfit === 'bones') {
      part.bone([x * 0.72, 1.18, 0], [x * 0.98, 0.94, 0.02], 0.03, 0.03, BONE).bone([x * 0.98, 0.94, 0.02], [x, 0.87, 0.22], 0.026, 0.026, BONE).ball(0.05, BONE, { at: [x, 0.87, 0.24] });
    } else if (robe) {
      part.rod(0.05, 0.11, 0.36, p.color, { at: [x * 0.87, 0.99, 0.09], turn: [-0.9, 0, x * 0.5] }).ball(0.055, hand, { at: [x, 0.87, 0.25] });
    } else if (p.hunched) {
      part.bone([x * 0.8, 1.14, 0.02], [x * 0.95, 1.02, 0.22], 0.07, 0.06, sleeve).bone([x * 0.95, 1.02, 0.22], [x * 0.75, 1.08, 0.48], 0.055, 0.045, p.skin).ball(0.06, p.skin, { at: [x * 0.75, 1.08, 0.5] });
    } else {
      part.limb(0.06, 0.24, sleeve, { at: [x * 0.94, 0.98, 0.08], turn: [-0.75, 0, x < 0 ? 0.12 : -0.12] }).ball(0.065, hand, { at: [x, 0.87, 0.22] });
    }
  };
  limb(s, 0.31);
  offhand(s, p);
  s.arm([-0.26, 1.14, 0], (a) => {
    limb(a, -0.31);
    weapon(a, p);
  });
  s.tip(p.weapon === 'staff' || p.weapon === 'moon' ? 1.86 : 1.4);
  if (p.tail) {
    s.chain([[0, 0.72, -0.14], [0.03, 0.42, -0.34], [0.12, 0.2, -0.5], [0.26, 0.2, -0.6]], p.head === 'tiefling' ? 0.045 : 0.09, 0.02, p.skin);
  }
  return s.resize(p.wide, p.high, p.wide);
}

function legs(s: Sculpt, p: Person, shell: string): void {
  if (p.outfit === 'robe') {
    s.rod(0.17, 0.36, 0.78, p.color, { at: [0, 0.4, 0], size: [1, 1, 0.9] }, 16).box(0.1, 0.62, 0.02, p.trim, { at: [0, 0.45, 0.265], turn: [-0.22, 0, 0] });
    return;
  }
  for (const x of [-0.11, 0.11]) {
    if (p.outfit === 'bones') {
      s.limb(0.035, 0.3, BONE, { at: [x, 0.62, 0] }).limb(0.03, 0.3, BONE, { at: [x, 0.24, 0.02] }).ball(0.05, BONE, { at: [x, 0.43, 0.02] }).box(0.08, 0.05, 0.2, BONE, { at: [x, 0.03, 0.05] });
      continue;
    }
    const bare = p.outfit === 'rags' || p.outfit === 'fur';
    const leg = p.outfit === 'plate' ? '#8d95a0' : bare ? p.skin : p.outfit === 'wraps' ? p.color : p.outfit === 'cloth' ? p.trim : x < 0 ? '#3a2f2c' : '#413430';
    s.limb(0.085, 0.34, leg, { at: [x, 0.33, 0] }).box(0.13, 0.1, 0.24, p.outfit === 'plate' ? STEEL : bare ? p.skin : '#2d211c', { at: [x, 0.05, 0.03] });
    if (p.outfit === 'plate') {
      s.ball(0.075, '#c3cad3', { at: [x, 0.38, 0.05] });
    } else if (p.outfit === 'fur') {
      s.rod(0.11, 0.1, 0.16, p.trim, { at: [x, 0.17, 0.01] });
    }
  }
  if (p.outfit === 'bones') {
    s.ball(0.12, BONE, { at: [0, 0.8, 0], size: [1.15, 0.55, 0.7] });
  } else {
    // Saiote: comprido na malha, curto no couro e em trapos.
    const long = p.outfit === 'mail' ? 0.4 : p.outfit === 'rags' || p.outfit === 'fur' ? 0.24 : 0.3;
    s.rod(0.19, 0.2 + long * 0.22, long, p.outfit === 'plate' ? shell : p.outfit === 'rags' ? '#5b4a3a' : p.color, { at: [0, 0.78 - long / 2, 0], size: [1, 1, 0.8] });
  }
}

function back(s: Sculpt, p: Person): void {
  if (p.back === 'quiver') {
    s.rod(0.07, 0.055, 0.42, LEATHER, { at: [-0.1, 1.05, -0.24], turn: [0, 0, 0.35] });
    for (const x of [-0.03, 0, 0.03]) {
      s.box(0.03, 0.1, 0.006, '#d8d0c4', { at: [-0.19 + x, 1.3, -0.24], turn: [0, 0, 0.35] });
    }
  } else if (p.back === 'lute') {
    s.ball(0.17, '#a5703a', { at: [0.05, 0.92, -0.26], size: [1, 1.25, 0.5] }).box(0.05, 0.5, 0.03, WOOD, { at: [-0.13, 1.3, -0.26], turn: [0, 0, 0.5] })
      .ball(0.05, DARK, { at: [0.05, 0.92, -0.34], size: [1, 1, 0.3] });
  } else if (p.back === 'pack') {
    s.box(0.3, 0.32, 0.18, '#6d5237', { at: [0, 1, -0.24] }).rod(0.07, 0.07, 0.36, p.trim, { at: [0, 1.21, -0.24], turn: [0, 0, Math.PI / 2] });
  } else if (p.back !== 'none') {
    wing(s, p.back === 'feathers' ? '#ece6da' : '#3a1c22', [0.1, 1.15, -0.2], 1, p.back === 'feathers');
  }
}

/** Par de asas abertas: de membrana ou de penas. */
export function wing(s: Sculpt, color: string, [x, y, z]: [number, number, number], size: number, feathers = false, lift = 0): void {
  const shape = new Shape();
  shape.moveTo(0, 0);
  if (feathers) {
    shape.quadraticCurveTo(0.2, 0.5, 0.95, 0.52);
    for (const [px, py] of [[0.8, 0.3], [0.84, 0.2], [0.64, 0.08], [0.66, -0.04], [0.44, -0.1], [0.44, -0.2], [0.2, -0.2]]) {
      shape.lineTo(px, py);
    }
  } else {
    shape.lineTo(0.35, 0.5);
    shape.lineTo(0.85, 0.42);
    shape.quadraticCurveTo(0.68, 0.18, 0.74, -0.12);
    shape.quadraticCurveTo(0.5, 0.02, 0.44, -0.28);
    shape.quadraticCurveTo(0.26, -0.08, 0, -0.2);
  }
  for (const side of [-1, 1]) {
    s.add(new ShapeGeometry(shape, 6), color, { at: [side * x, y, z], turn: [lift, side > 0 ? 0.45 : Math.PI - 0.45, 0], size });
  }
}

function eyes(s: Sculpt, y: number, z: number, gap: number, color: string, glow = false): void {
  for (const x of [-gap, gap]) {
    s.ball(glow ? 0.02 : 0.017, color, { at: [x, y, z] }, glow);
  }
}

function head(s: Sculpt, p: Person): void {
  const y = p.hunched ? 1.38 : 1.44;
  const z = p.hunched ? 0.1 : 0;
  const c = p.skin;
  const neck = () => s.rod(0.05, 0.065, 0.12, c, { at: [0, y - 0.15, z * 0.5] });
  switch (p.head) {
    case 'dragon':
    case 'lizard':
      neck().ball(0.13, c, { at: [0, y, z], size: [0.95, 1, 1.1] }).box(0.13, 0.08, 0.2, c, { at: [0, y - 0.03, z + 0.18] }).box(0.11, 0.03, 0.16, '#e6d9b8', { at: [0, y - 0.085, z + 0.17] });
      eyes(s, y + 0.05, z + 0.11, 0.08, '#ffcf3c', true);
      for (let i = 0; i < 4; i++) {
        s.cone(0.03, 0.12, p.head === 'dragon' ? BONE : p.trim, { at: [0, y + 0.14 - i * 0.07, z - 0.05 - i * 0.045], turn: [-0.5 - i * 0.3, 0, 0] });
      }
      if (p.head === 'dragon') {
        for (const x of [-0.09, 0.09]) {
          s.cone(0.03, 0.22, BONE, { at: [x, y + 0.11, z - 0.12], turn: [-1, 0, -x] });
        }
      }
      break;
    case 'fish':
      neck().ball(0.15, c, { at: [0, y, z + 0.02], size: [0.85, 1, 1.15] }).box(0.12, 0.02, 0.05, DARK, { at: [0, y - 0.06, z + 0.16] })
        .cone(0.1, 0.22, p.trim, { at: [0, y + 0.13, z - 0.05], turn: [-0.5, 0, 0], size: [0.2, 1, 1.2] });
      for (const x of [-1, 1]) {
        s.ball(0.04, '#f0e6a0', { at: [x * 0.11, y + 0.05, z + 0.09] }).ball(0.02, DARK, { at: [x * 0.135, y + 0.05, z + 0.115] })
          .cone(0.07, 0.18, p.trim, { at: [x * 0.17, y, z - 0.04], turn: [0, 0, -x * 1.5], size: [1, 1, 0.2] });
      }
      break;
    case 'bird':
      neck().ball(0.13, c, { at: [0, y, z] }).cone(0.055, 0.22, '#d9a441', { at: [0, y - 0.02, z + 0.2], turn: [Math.PI / 2 + 0.2, 0, 0] });
      eyes(s, y + 0.04, z + 0.11, 0.07, '#ffcf3c', true);
      for (const x of [-0.05, 0, 0.05]) {
        s.cone(0.03, 0.2, p.trim, { at: [x, y + 0.13, z - 0.08], turn: [-0.8, 0, -x * 6] });
      }
      break;
    case 'beast':
      neck().ball(0.14, c, { at: [0, y, z], size: [1, 1, 1.05] }).rod(0.045, 0.075, 0.18, c, { at: [0, y - 0.03, z + 0.17], turn: [Math.PI / 2, 0, 0] }).ball(0.03, DARK, { at: [0, y - 0.01, z + 0.27] })
        .add(new SphereGeometry(0.17, 10, 8, 0, Math.PI * 2, 0, Math.PI * 0.6), p.hair, { at: [0, y - 0.02, z - 0.05], turn: [-0.9, 0, 0] });
      eyes(s, y + 0.045, z + 0.12, 0.06, '#ffcf5a', true);
      for (const x of [-1, 1]) {
        s.cone(0.05, 0.14, c, { at: [x * 0.09, y + 0.16, z - 0.02], turn: [0, 0, -x * 0.25] });
      }
      break;
    case 'bull':
      neck().ball(0.17, c, { at: [0, y, z], size: [0.95, 1, 1] }).box(0.17, 0.15, 0.2, c, { at: [0, y - 0.06, z + 0.17] }).ring(0.045, 0.012, GOLD, { at: [0, y - 0.12, z + 0.28] })
        .ball(0.2, p.hair, { at: [0, y - 0.05, z - 0.1] });
      eyes(s, y + 0.06, z + 0.15, 0.085, '#ff5a3c', true);
      for (const x of [-1, 1]) {
        s.chain([[x * 0.12, y + 0.1, z], [x * 0.3, y + 0.13, z + 0.02], [x * 0.36, y + 0.28, z + 0.08]], 0.05, 0.012, BONE);
      }
      break;
    case 'skull':
      s.ball(0.135, BONE, { at: [0, y, z], size: [0.92, 1, 1] }).box(0.13, 0.07, 0.1, BONE, { at: [0, y - 0.12, z + 0.06] });
      eyes(s, y, z + 0.1, 0.05, DARK);
      eyes(s, y, z + 0.115, 0.05, '#ff5a3c', true);
      break;
    case 'squid':
      neck().ball(0.17, c, { at: [0, y + 0.06, z - 0.03], size: [0.9, 1.1, 1.15] });
      eyes(s, y + 0.03, z + 0.13, 0.07, '#e9f0ff', true);
      for (const x of [-0.07, -0.025, 0.025, 0.07]) {
        s.chain([[x, y - 0.06, z + 0.13], [x * 1.4, y - 0.2, z + 0.2], [x * 1.9, y - 0.32, z + 0.15]], 0.03, 0.012, c);
      }
      break;
    default:
      face(s, p, y, z);
  }
  gear(s, p, y, z);
}

function face(s: Sculpt, p: Person, y: number, z: number): void {
  const c = p.skin;
  s.rod(0.05, 0.06, 0.1, c, { at: [0, y - 0.15, z * 0.6] }).ball(0.135, c, { at: [0, y, z], size: p.head === 'goblin' ? [1.1, 0.95, 0.96] : [0.92, 1.08, 0.96] })
    .box(0.03, 0.045, p.head === 'goblin' ? 0.09 : 0.04, c, { at: [0, y - 0.01, z + 0.14] });
  if (p.head === 'cyclops') {
    s.ball(0.05, '#f3ead2', { at: [0, y + 0.045, z + 0.105] }).ball(0.024, DARK, { at: [0, y + 0.045, z + 0.147] });
  } else {
    eyes(s, y + 0.02, z + 0.122, 0.05, p.head === 'goblin' || p.head === 'snakes' ? '#ffd23c' : DARK, p.head === 'goblin' || p.head === 'snakes');
  }
  const ear = p.head === 'elf' ? 0.2 : p.head === 'goblin' ? 0.3 : p.head === 'orc' ? 0.14 : 0;
  for (const x of [-1, 1]) {
    if (ear) {
      s.cone(0.035, ear, c, { at: [x * (0.12 + ear * 0.35), y + 0.03 + ear * 0.12, z - 0.02], turn: [-0.2, 0, -x * 1.15], size: [1, 1, 0.5] });
    }
    if (p.head === 'orc') {
      s.cone(0.016, 0.075, BONE, { at: [x * 0.045, y - 0.055, z + 0.13] });
    }
    if (p.head === 'tiefling') {
      s.chain([[x * 0.07, y + 0.1, z + 0.06], [x * 0.13, y + 0.21, z], [x * 0.15, y + 0.25, z - 0.13]], 0.032, 0.01, '#3a2a2a');
    }
  }
  if (p.head === 'orc') {
    s.box(0.13, 0.06, 0.06, c, { at: [0, y - 0.09, z + 0.09] });
  }
  if (p.head === 'snakes') {
    for (let i = 0; i < 11; i++) {
      const a = (i / 11) * Math.PI * 2;
      const [x, d] = [Math.cos(a), Math.sin(a)];
      s.chain([[x * 0.08, y + 0.1, z + d * 0.07], [x * 0.18, y + 0.2, z + d * 0.14], [x * 0.24, y + 0.12 + (i % 3) * 0.06, z + d * 0.22]], 0.026, 0.02, p.hair);
    }
    return;
  }
  const covered = p.gear === 'hood' || p.gear === 'greathelm' || p.gear === 'veil' || p.gear === 'helm';
  if (!covered && p.cut !== 4) {
    if (p.cut === 3) {
      for (let i = 0; i < 6; i++) {
        s.box(0.035, 0.11, 0.07, p.hair, { at: [0, y + 0.16 - Math.abs(i - 2) * 0.018, z + 0.09 - i * 0.05], turn: [-i * 0.25 + 0.4, 0, 0] });
      }
    } else {
      s.add(new SphereGeometry(0.15, 14, 8, 0, Math.PI * 2, 0, Math.PI * 0.55), p.hair, { at: [0, y + 0.02, z - 0.02], turn: [-0.35, 0, 0] });
      if (p.cut === 1) {
        s.limb(0.1, 0.2, p.hair, { at: [0, y - 0.12, z - 0.09], size: [1.25, 1, 0.6] });
      } else if (p.cut === 2) {
        s.ball(0.065, p.hair, { at: [0, y + 0.13, z - 0.11] });
      }
    }
  }
  if (p.beard) {
    s.cone(0.095, 0.1 + p.beard * 0.12, p.hair, { at: [0, y - 0.1 - p.beard * 0.05, z + 0.075], turn: [Math.PI, 0, 0], size: [1, 1, 0.6] })
      .box(0.11, 0.025, 0.03, p.hair, { at: [0, y - 0.045, z + 0.135] });
  }
}

function gear(s: Sculpt, p: Person, y: number, z: number): void {
  const dome = (color: string, r = 0.16, down = 0.5) => s.add(new SphereGeometry(r, 16, 8, 0, Math.PI * 2, 0, Math.PI * down), color, { at: [0, y + 0.02, z] });
  switch (p.gear) {
    case 'helm':
      dome(STEEL).ring(0.158, 0.014, '#7f8791', { at: [0, y + 0.02, z], turn: [Math.PI / 2, 0, 0] }).box(0.03, 0.13, 0.02, STEEL, { at: [0, y, z + 0.155] });
      break;
    case 'greathelm':
      s.rod(0.15, 0.16, 0.3, STEEL, { at: [0, y, z] }, 16).box(0.2, 0.025, 0.05, DARK, { at: [0, y + 0.03, z + 0.14] }).box(0.025, 0.28, 0.02, GOLD, { at: [0, y, z + 0.158] })
        .cone(0.05, 0.26, p.color, { at: [0, y + 0.22, z - 0.07], turn: [-0.7, 0, 0] });
      break;
    case 'horned':
      dome('#7f8791');
      for (const x of [-1, 1]) {
        s.chain([[x * 0.14, y + 0.08, z], [x * 0.25, y + 0.12, z], [x * 0.28, y + 0.26, z + 0.02]], 0.035, 0.01, BONE);
      }
      break;
    case 'hood':
      s.add(new SphereGeometry(0.19, 14, 10, Math.PI * 0.08 + Math.PI, Math.PI * 0.84, 0, Math.PI * 0.8), p.color, { at: [0, y, z - 0.01] })
        .add(new SphereGeometry(0.185, 14, 6, 0, Math.PI * 2, 0, Math.PI * 0.38), p.color, { at: [0, y + 0.02, z - 0.02], turn: [-0.2, 0, 0] });
      break;
    case 'wizard':
      s.rod(0.29, 0.31, 0.025, p.trim, { at: [0, y + 0.1, z], turn: [-0.08, 0, 0] }, 18).cone(0.16, 0.42, p.trim, { at: [0, y + 0.31, z - 0.03], turn: [-0.16, 0, 0] })
        .rod(0.158, 0.165, 0.05, GOLD, { at: [0, y + 0.13, z], turn: [-0.08, 0, 0] });
      break;
    case 'hat':
      s.rod(0.24, 0.24, 0.02, p.trim, { at: [0, y + 0.1, z], turn: [0, 0, 0.1] }, 18).rod(0.13, 0.15, 0.13, p.trim, { at: [0, y + 0.17, z] }).cone(0.03, 0.3, '#e8dfc8', { at: [0.15, y + 0.24, z - 0.1], turn: [-0.9, 0, -0.3], size: [1, 1, 0.3] });
      break;
    case 'crown':
      s.ring(0.145, 0.018, GOLD, { at: [0, y + 0.1, z], turn: [Math.PI / 2, 0, 0] });
      for (let i = 0; i < 7; i++) {
        const a = (i / 7) * Math.PI * 2;
        s.cone(0.025, 0.1, GOLD, { at: [Math.sin(a) * 0.145, y + 0.15, z + Math.cos(a) * 0.145] });
      }
      break;
    case 'antlers':
      for (const x of [-1, 1]) {
        s.chain([[x * 0.07, y + 0.12, z], [x * 0.17, y + 0.3, z - 0.04], [x * 0.2, y + 0.46, z + 0.03]], 0.02, 0.008, BONE).bone([x * 0.17, y + 0.3, z - 0.04], [x * 0.3, y + 0.38, z + 0.04], 0.014, 0.006, BONE);
      }
      s.ring(0.145, 0.025, '#4a6a33', { at: [0, y + 0.08, z], turn: [Math.PI / 2 - 0.1, 0, 0] });
      break;
    case 'veil':
      s.add(new SphereGeometry(0.17, 14, 10, Math.PI * 1.02, Math.PI * 0.96, 0, Math.PI * 0.85), p.color, { at: [0, y, z] }).ring(0.15, 0.015, GOLD, { at: [0, y + 0.07, z], turn: [Math.PI / 2 - 0.15, 0, 0] });
      break;
    case 'band':
      s.ring(0.137, 0.018, p.color, { at: [0, y + 0.055, z], turn: [Math.PI / 2 - 0.15, 0, 0] }).box(0.04, 0.2, 0.012, p.color, { at: [0.05, y - 0.03, z - 0.15], turn: [0.3, 0, 0.2] });
      break;
  }
}

function claws(s: Sculpt, x: number, y: number, z: number): void {
  for (const f of [-0.04, 0, 0.04]) {
    s.cone(0.014, 0.12, BONE, { at: [x + f, y - 0.01, z + 0.07], turn: [1.8, 0, 0] });
  }
}

function offhand(s: Sculpt, p: Person): void {
  if (p.weapon === 'bow') {
    // O arco fica no braço parado; o outro puxa a corda.
    s.ring(0.42, 0.02, WOOD, { at: [0.31, 0.95, 0], turn: [0, -Math.PI / 2, -Math.PI * 0.38], size: [0.7, 1, 1] }, Math.PI * 0.76).rod(0.004, 0.004, 0.78, '#e6dcc8', { at: [0.31, 0.95, 0.11] }, 4);
    return;
  }
  switch (p.off) {
    case 'round':
      s.rod(0.21, 0.21, 0.04, WOOD, { at: [0.36, 0.92, 0.28], turn: [Math.PI / 2, 0, -0.25] }, 18).ring(0.21, 0.02, STEEL, { at: [0.36, 0.92, 0.29], turn: [0, 0.25, 0] }).ball(0.05, STEEL, { at: [0.365, 0.92, 0.31] });
      break;
    case 'kite':
      s.box(0.42, 0.62, 0.05, p.color, { at: [0.3, 0.84, 0.3], turn: [0, 0.2, 0] }).box(0.46, 0.05, 0.06, STEEL, { at: [0.3, 1.14, 0.3], turn: [0, 0.2, 0] })
        .box(0.06, 0.6, 0.07, GOLD, { at: [0.3, 0.84, 0.305], turn: [0, 0.2, 0] }).cone(0.21, 0.2, p.color, { at: [0.3, 0.46, 0.3], turn: [Math.PI, 0.2, 0], size: [1, 1, 0.14] });
      break;
    case 'book':
      s.box(0.2, 0.05, 0.26, p.trim, { at: [0.31, 0.93, 0.29], turn: [0.35, -0.2, 0] }).box(0.17, 0.03, 0.23, '#efe4c8', { at: [0.31, 0.96, 0.285], turn: [0.35, -0.2, 0] });
      break;
    case 'orb':
      s.ball(0.075, '#c79aff', { at: [0.31, 1.0, 0.27] }, true);
      break;
    case 'lantern':
      s.box(0.1, 0.14, 0.1, '#3d3f47', { at: [0.31, 0.72, 0.26] }).ring(0.05, 0.01, '#3d3f47', { at: [0.31, 0.82, 0.26] }).box(0.07, 0.1, 0.112, '#ffc35a', { at: [0.31, 0.72, 0.26] }, true);
      break;
    case 'dagger':
      s.box(0.045, 0.34, 0.014, BLADE, { at: [0.31, 1.07, 0.32], turn: [0.35, 0, 0] }).box(0.12, 0.025, 0.035, GOLD, { at: [0.31, 0.92, 0.26], turn: [0.35, 0, 0] });
      break;
    case 'claws':
      claws(s, 0.31 * (p.hunched ? 0.75 : 1), p.hunched ? 1.08 : 0.87, p.hunched ? 0.5 : 0.24);
      break;
  }
}

function weapon(a: Sculpt, p: Person): void {
  const X = -0.31;
  // Para a frente e para fora, sem cobrir o rosto.
  const tilt: [number, number, number] = [0.35, 0, 0.28];
  /** Ponto a d metros da mão, ao longo do cabo inclinado. */
  const along = (d: number): [number, number, number] => [X - d * 0.276, 0.87 + d * 0.903, 0.24 + d * 0.33];
  const blade = (length: number, width: number, thick = 0.018) => a.rod(0.02, 0.02, 0.16, LEATHER, { at: along(0), turn: tilt })
    .box(width * 3, 0.035, 0.05, GOLD, { at: along(0.09), turn: tilt }).box(width, length, thick, BLADE, { at: along(0.1 + length / 2), turn: tilt })
    .cone(width * 0.52, width * 1.6, BLADE, { at: along(0.1 + length + width * 0.7), turn: tilt, size: [1.35, 1, thick / width] });
  const shaft = (below: number, above: number, r = 0.022) => a.bone(along(-below), along(above), r, r, WOOD);
  switch (p.weapon) {
    case 'sword': blade(0.72, 0.065); break;
    case 'shortsword': blade(0.46, 0.07); break;
    case 'greatsword': blade(1.05, 0.1, 0.024); break;
    case 'dagger': blade(0.28, 0.045); break;
    case 'rapier':
      blade(0.85, 0.022, 0.02).ball(0.06, GOLD, { at: along(0.05), size: [1, 0.7, 1] });
      break;
    case 'scimitar':
      a.rod(0.02, 0.02, 0.16, LEATHER, { at: along(0), turn: tilt }).box(0.15, 0.03, 0.05, GOLD, { at: along(0.09), turn: tilt })
        .ring(0.5, 0.032, BLADE, { at: [X + 0.42, 0.9, 0.3], turn: [0.35, 0, Math.PI - 0.95], size: [1, 1, 0.35] }, 1);
      break;
    case 'axe':
    case 'greataxe': {
      const big = p.weapon === 'greataxe';
      const top = big ? 0.85 : 0.52;
      shaft(big ? 0.4 : 0.15, top + 0.06);
      for (const side of big ? [-1, 1] : [1]) {
        a.add(new CylinderGeometry(big ? 0.23 : 0.2, big ? 0.23 : 0.2, 0.03, 12, 1, false, -0.8, 1.6), STEEL, { at: along(top - 0.04), turn: [Math.PI / 2 + 0.35, 0, side > 0 ? 0 : Math.PI] })
          .box(0.07, 0.12, 0.05, '#5a5f68', { at: along(top - 0.04), turn: tilt });
      }
      break;
    }
    case 'mace':
      shaft(0.12, 0.42).ball(0.085, STEEL, { at: along(0.48) });
      for (let i = 0; i < 6; i++) {
        const k = (i / 6) * Math.PI * 2;
        a.box(0.03, 0.15, 0.09, '#8d95a0', { at: [along(0.48)[0] + Math.cos(k) * 0.075, along(0.48)[1], along(0.48)[2] + Math.sin(k) * 0.075], turn: [0, -k + Math.PI / 2, 0] });
      }
      break;
    case 'hammer':
      shaft(0.18, 0.6).box(0.34, 0.17, 0.17, STEEL, { at: along(0.6), turn: tilt }).box(0.06, 0.2, 0.2, GOLD, { at: along(0.6), turn: tilt });
      break;
    case 'flail':
      shaft(0.12, 0.45).chain([along(0.45), [X - 0.2, 1.24, 0.46], [X - 0.22, 1.14, 0.5]], 0.014, 0.014, '#5a5f68').ball(0.08, STEEL, { at: [X - 0.22, 1.06, 0.52] });
      for (const [x, y, z] of [[1, 0, 0], [-1, 0, 0], [0, -1, 0], [0, 0, 1]]) {
        a.cone(0.02, 0.07, STEEL, { at: [X - 0.22 + x * 0.1, 1.06 + y * 0.1, 0.52 + z * 0.1], turn: [z * 1.57, 0, -x * 1.57 + (y ? Math.PI : 0)] });
      }
      break;
    case 'club':
      a.bone(along(-0.12), along(0.62), 0.03, 0.095, WOOD).ball(0.095, WOOD, { at: along(0.62) });
      break;
    case 'spear':
      a.bone([X, 0.05, 0.27], [X, 1.75, 0.27], 0.02, 0.02, WOOD).cone(0.055, 0.24, BLADE, { at: [X, 1.86, 0.27], size: [1, 1, 0.4] });
      break;
    case 'halberd':
      a.bone([X, 0.05, 0.27], [X, 1.75, 0.27], 0.022, 0.022, WOOD).cone(0.035, 0.24, BLADE, { at: [X, 1.86, 0.27] })
        .add(new CylinderGeometry(0.22, 0.22, 0.025, 12, 1, false, -0.75, 1.5), STEEL, { at: [X, 1.6, 0.27], turn: [Math.PI / 2, 0, -Math.PI / 2] });
      break;
    case 'trident':
      a.bone([X, 0.05, 0.27], [X, 1.6, 0.27], 0.02, 0.02, WOOD).box(0.22, 0.03, 0.03, GOLD, { at: [X, 1.6, 0.27] });
      for (const x of [-0.1, 0, 0.1]) {
        a.cone(0.022, 0.26, GOLD, { at: [X + x, 1.73, 0.27] });
      }
      break;
    case 'sickle':
      shaft(0.08, 0.12).ring(0.17, 0.02, BLADE, { at: [X - 0.03, 1.14, 0.33], turn: [0.35, 0, 0.2], size: [1, 1, 0.5] }, Math.PI * 1.1);
      break;
    case 'whip':
      a.bone(along(-0.05), along(0.15), 0.022, 0.018, LEATHER).chain([along(0.15), [X - 0.05, 1.25, 0.5], [X - 0.02, 1.1, 0.75], [X + 0.1, 0.75, 0.85], [X + 0.25, 0.6, 0.75]], 0.016, 0.006, LEATHER);
      break;
    case 'staff':
      a.rod(0.022, 0.028, 1.6, WOOD, { at: [X, 0.8, 0.27] }).ring(0.09, 0.02, WOOD, { at: [X, 1.66, 0.27] }).ball(0.065, '#8fd6ff', { at: [X, 1.66, 0.27] }, true);
      break;
    case 'moon':
      a.rod(0.022, 0.028, 1.6, WOOD, { at: [X, 0.8, 0.27] }).ring(0.13, 0.025, '#f3dfb2', { at: [X, 1.72, 0.27], turn: [0, 0, Math.PI * 0.6] }, Math.PI * 1.35, true);
      break;
    case 'crossbow':
      a.box(0.06, 0.07, 0.55, WOOD, { at: [X, 0.95, 0.42] }).ring(0.26, 0.018, '#5a5f68', { at: [X, 0.96, 0.42], turn: [Math.PI / 2, 0, Math.PI * 0.15] }, Math.PI * 0.7).rod(0.01, 0.01, 0.5, '#c9a878', { at: [X, 1.0, 0.48], turn: [Math.PI / 2, 0, 0] });
      break;
    case 'claws':
      claws(a, X * (p.hunched ? 0.75 : 1), p.hunched ? 1.08 : 0.87, p.hunched ? 0.5 : 0.24);
      break;
  }
}
