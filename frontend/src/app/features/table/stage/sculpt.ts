import {
  BoxGeometry, BufferAttribute, BufferGeometry, CapsuleGeometry, Color, ConeGeometry, CylinderGeometry, DodecahedronGeometry,
  Euler, Matrix4, Quaternion, SphereGeometry, TorusGeometry, Vector3,
} from 'three';
import { mergeGeometries } from 'three/addons/utils/BufferGeometryUtils.js';

type Triple = [number, number, number];
export type Spot = Triple;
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
  arm?: { solid: BufferGeometry; glow: BufferGeometry | null; at: Triple; swing: number };
  /** Altura de onde saem as magias; sem ela, a mão. */
  tip?: number;
  /** Altura do modelo pronto, para o texto e a mira. */
  tall: number;
}

/** Monta um modelo com formas simples coloridas por vértice, para cada peça custar uma chamada de desenho. */
export class Sculpt {
  private readonly solid: BufferGeometry[] = [];
  private readonly glow: BufferGeometry[] = [];
  private limbs?: { sculpt: Sculpt; at: Triple; swing: number };
  private from?: number;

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

  /** Osso de um ponto a outro: pernas, pescoços, caudas. */
  bone(from: Triple, to: Triple, r: number, tip: number, color: string, glow = false): this {
    const a = new Vector3(...from);
    const way = new Vector3(...to).sub(a);
    const middle = a.addScaledVector(way, 0.5);
    const turn = new Euler().setFromQuaternion(new Quaternion().setFromUnitVectors(new Vector3(0, 1, 0), way.clone().normalize()));
    return this.add(new CylinderGeometry(tip, r, way.length(), 9), color, { at: [middle.x, middle.y, middle.z], turn: [turn.x, turn.y, turn.z] }, glow);
  }

  /** Corrente de ossos que afina de r até tip, com juntas arredondadas. */
  chain(points: Triple[], r: number, tip: number, color: string, glow = false): this {
    const at = (i: number) => r + ((tip - r) * i) / (points.length - 1);
    points.forEach((p, i) => {
      this.add(new SphereGeometry(at(i), 9, 7), color, { at: p }, glow);
      if (i) {
        this.bone(points[i - 1], p, at(i - 1), at(i), color, glow);
      }
    });
    return this;
  }

  /** Junta outra escultura a esta, com o braço dela: um torso sobre um cavalo, por exemplo. */
  graft(other: Sculpt, { at = [0, 0, 0], turn = [0, 0, 0], size = 1 }: Place = {}): this {
    const scale = typeof size === 'number' ? new Vector3(size, size, size) : new Vector3(...size);
    const m = new Matrix4().compose(new Vector3(...at), new Quaternion().setFromEuler(new Euler(...turn)), scale);
    other.transform(m);
    this.solid.push(...other.solid);
    this.glow.push(...other.glow);
    this.limbs = other.limbs ?? this.limbs;
    this.from = other.from ?? this.from;
    return this;
  }

  /** Muda as proporções de tudo o que já foi montado. */
  resize(x: number, y = x, z = x): this {
    this.transform(new Matrix4().makeScale(x, y, z));
    return this;
  }

  private transform(m: Matrix4): void {
    [...this.solid, ...this.glow].forEach((g) => g.applyMatrix4(m));
    if (this.limbs) {
      this.limbs.sculpt.transform(m);
      const { x, y, z } = new Vector3(...this.limbs.at).applyMatrix4(m);
      this.limbs.at = [x, y, z];
    }
    if (this.from !== undefined) {
      this.from = new Vector3(0, this.from, 0).applyMatrix4(m).y;
    }
  }

  tip(y: number): this {
    this.from = y;
    return this;
  }

  /** Peças que se mexem juntas, nas mesmas coordenadas do corpo; at é o ombro e swing, quanto do gesto elas fazem. */
  arm(at: Triple, build: (s: Sculpt) => void, swing = 1): this {
    this.limbs = { sculpt: new Sculpt(), at, swing };
    build(this.limbs.sculpt);
    return this;
  }

  done(): Model {
    const solid = mergeGeometries(this.solid)!;
    solid.computeBoundingBox();
    const model: Model = { solid, glow: this.glow.length ? mergeGeometries(this.glow) : null, tip: this.from, tall: solid.boundingBox!.max.y };
    model.glow?.computeBoundingBox();
    model.tall = Math.max(model.tall, model.glow?.boundingBox?.max.y ?? 0);
    if (this.limbs) {
      const { sculpt, at, swing } = this.limbs;
      const { solid: moving, glow, tall } = sculpt.done();
      const [x, y, z] = at;
      model.tall = Math.max(model.tall, tall);
      model.arm = { solid: moving.translate(-x, -y, -z), glow: glow?.translate(-x, -y, -z) ?? null, at, swing };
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

/**
 * Tira da placa de vídeo modelos que continuam em cache. Sem isto, cada um guarda um aviso para todo palco que já o desenhou,
 * e com ele o palco inteiro: trocar de 3D para 2D várias vezes enchia a memória.
 */
export function unload(models: Iterable<Model>): void {
  for (const m of models) {
    for (const g of [m.solid, m.glow, m.arm?.solid, m.arm?.glow]) {
      g?.dispose();
    }
  }
}
