import {
  BoxGeometry, BufferAttribute, BufferGeometry, CapsuleGeometry, Color, ConeGeometry, CylinderGeometry, DodecahedronGeometry,
  Euler, Matrix4, Quaternion, SphereGeometry, TorusGeometry, Vector3,
} from 'three';
import { mergeGeometries } from 'three/addons/utils/BufferGeometryUtils.js';

type Triple = [number, number, number];
export interface Place {
  at?: Triple;
  turn?: Triple;
  size?: Triple | number;
}

/** solid recebe luz e sombra; glow brilha sozinho (chamas, olhos, orbes). */
export interface Model {
  solid: BufferGeometry;
  glow: BufferGeometry | null;
  /** O braço da arma, que gira em torno do ombro. */
  arm?: { solid: BufferGeometry; glow: BufferGeometry | null; at: Triple };
}

/** Monta um modelo com formas simples coloridas por vértice, para cada peça custar uma chamada de desenho. */
export class Sculpt {
  private readonly solid: BufferGeometry[] = [];
  private readonly glow: BufferGeometry[] = [];
  private limbs?: { sculpt: Sculpt; at: Triple };

  add(shape: BufferGeometry, color: string, { at = [0, 0, 0], turn = [0, 0, 0], size = 1 }: Place = {}, glow = false): this {
    const g = shape.index ? shape.toNonIndexed() : shape;
    const scale = typeof size === 'number' ? new Vector3(size, size, size) : new Vector3(...size);
    g.applyMatrix4(new Matrix4().compose(new Vector3(...at), new Quaternion().setFromEuler(new Euler(...turn)), scale));
    for (const name of Object.keys(g.attributes)) {
      if (name !== 'position' && name !== 'normal') {
        g.deleteAttribute(name);
      }
    }
    const c = new Color(color);
    const colors = new Float32Array(g.attributes['position'].count * 3);
    for (let i = 0; i < colors.length; i += 3) {
      c.toArray(colors, i);
    }
    g.setAttribute('color', new BufferAttribute(colors, 3));
    (glow ? this.glow : this.solid).push(g);
    return this;
  }

  box(w: number, h: number, d: number, color: string, place?: Place, glow = false): this {
    return this.add(new BoxGeometry(w, h, d), color, place, glow);
  }

  ball(r: number, color: string, place?: Place, glow = false): this {
    return this.add(new SphereGeometry(r, 14, 10), color, place, glow);
  }

  rod(top: number, bottom: number, h: number, color: string, place?: Place, sides = 12): this {
    return this.add(new CylinderGeometry(top, bottom, h, sides), color, place);
  }

  cone(r: number, h: number, color: string, place?: Place, glow = false): this {
    return this.add(new ConeGeometry(r, h, 10), color, place, glow);
  }

  limb(r: number, length: number, color: string, place?: Place): this {
    return this.add(new CapsuleGeometry(r, length, 4, 10), color, place);
  }

  ring(r: number, tube: number, color: string, place?: Place, arc = Math.PI * 2, glow = false): this {
    return this.add(new TorusGeometry(r, tube, 8, 20, arc), color, place, glow);
  }

  rock(r: number, color: string, place?: Place): this {
    return this.add(new DodecahedronGeometry(r, 0), color, place);
  }

  /** Peças que se mexem juntas, nas mesmas coordenadas do corpo; at é o ombro. */
  arm(at: Triple, build: (s: Sculpt) => void): this {
    this.limbs = { sculpt: new Sculpt(), at };
    build(this.limbs.sculpt);
    return this;
  }

  done(): Model {
    const model: Model = { solid: mergeGeometries(this.solid)!, glow: this.glow.length ? mergeGeometries(this.glow) : null };
    if (this.limbs) {
      const { sculpt, at } = this.limbs;
      const { solid, glow } = sculpt.done();
      const [x, y, z] = at;
      model.arm = { solid: solid.translate(-x, -y, -z), glow: glow?.translate(-x, -y, -z) ?? null, at };
    }
    return model;
  }
}

/** Mesmo texto, mesmo número: a aparência não muda entre uma visita e outra. */
export function hash(text: string): number {
  let h = 2166136261;
  for (let i = 0; i < text.length; i++) {
    h = Math.imul(h ^ text.charCodeAt(i), 16777619);
  }
  return h >>> 0;
}

export const pick = <T>(list: readonly T[], seed: number): T => list[seed % list.length];
