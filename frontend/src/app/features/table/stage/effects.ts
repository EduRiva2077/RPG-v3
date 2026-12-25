import {
  AdditiveBlending, BoxGeometry, BufferGeometry, Color, ConeGeometry, CylinderGeometry, DoubleSide, Group, InstancedMesh,
  Material, Matrix4, Mesh, MeshBasicMaterial, Object3D, OctahedronGeometry, Plane, PointLight, Quaternion, RingGeometry, SphereGeometry, Vector3,
} from 'three';
import { Area, Cue, CueOutcome } from '../../../core/models';
import { areaShape } from './area';
import { Timing, flies } from './timing';

export interface Struck {
  /** Centro do corpo. */
  at: Vector3;
  radius: number;
  outcome: CueOutcome;
}

interface Element {
  color: string;
  core: string;
  /** Para onde as fagulhas vão: fogo sobe, gelo e ácido caem. */
  lift: number;
}

const ELEMENTS: Record<string, Element> = {
  fogo: { color: '#ff7a24', core: '#fff0b0', lift: 2.2 }, frio: { color: '#7fd4ff', core: '#f2fcff', lift: -2 },
  'elétrico': { color: '#7aa8ff', core: '#ffffff', lift: 0 }, 'ácido': { color: '#a6e22e', core: '#f0ffb0', lift: -4 },
  veneno: { color: '#6fbf4a', core: '#d4a0ff', lift: 0.8 }, 'necrótico': { color: '#8a4fd0', core: '#d9c2ff', lift: 0.6 },
  radiante: { color: '#ffd76a', core: '#fffbe6', lift: 1.6 }, energia: { color: '#b28cff', core: '#ffffff', lift: 0 },
  'psíquico': { color: '#ff6ac1', core: '#ffe0f4', lift: 0.4 }, trovejante: { color: '#a8c8e8', core: '#ffffff', lift: 0 },
};
const HEALING: Element = { color: '#9be27a', core: '#fbffd8', lift: 1.8 };
const ARCANE: Element = { color: '#d9b8ff', core: '#fff6e0', lift: 1 };
const IRON: Element = { color: '#ff6a52', core: '#ffe2c4', lift: -5 };

const SPARKS = 480;
const UP = new Vector3(0, 1, 0);

interface Spark {
  at: Vector3;
  speed: Vector3;
  lift: number;
  size: number;
  life: number;
  age: number;
  color: Color;
}

interface Live {
  start: number;
  length: number;
  object: Object3D | null;
  step: (k: number, dt: number) => void;
}

/** Tudo que brilha e some: golpes, projéteis, explosões, auras. As fagulhas dividem uma única chamada de desenho. */
export class Effects {
  readonly group = new Group();
  private readonly sparks: Spark[] = [];
  private readonly pool = new InstancedMesh(new OctahedronGeometry(1), glow('#ffffff', 1), SPARKS);
  /** Sempre na cena: criar e tirar luzes obrigaria a placa a recompilar os materiais no meio do golpe. */
  private readonly light = new PointLight('#ffffff', 0, 14, 1.5);
  private live: Live[] = [];
  private queue: { at: number; run: () => void }[] = [];
  private now = 0;

  /** edges: as quatro bordas do mapa; o que se espalha pelo chão não passa delas. */
  constructor(private readonly edges: Plane[]) {
    this.pool.count = 0;
    this.pool.frustumCulled = false;
    // A cor por instância precisa existir antes do primeiro quadro.
    this.pool.setColorAt(0, new Color());
    this.group.add(this.pool, this.light);
  }

  /** Marca o instante atual, em segundos, antes de agendar. */
  at(now: number): void {
    this.now = now;
  }

  after(delay: number, run: () => void): void {
    this.queue.push({ at: this.now + delay, run });
  }

  update(now: number, dt: number): boolean {
    this.now = now;
    const due = this.queue.filter((q) => q.at <= now);
    this.queue = this.queue.filter((q) => q.at > now);
    due.forEach((q) => q.run());
    this.live = this.live.filter((l) => {
      const k = Math.min(1, (now - l.start) / l.length);
      l.step(k, dt);
      if (k >= 1 && l.object) {
        this.group.remove(l.object);
        release(l.object);
      }
      return k < 1;
    });
    this.fly(dt);
    this.light.intensity = this.light.intensity < 0.3 ? 0 : this.light.intensity * Math.exp(-dt * 6);
    return this.queue.length + this.live.length + this.sparks.length > 0 || this.light.intensity > 0;
  }

  // ---------- encenação

  play(cue: Cue, from: Vector3 | null, hand: Vector3 | null, struck: Struck[], { release: go, impact }: Timing): void {
    const e = cue.healing ? HEALING : ELEMENTS[cue.damageType?.split(' + ')[0] ?? ''] ?? (cue.kind === 'SPELL' || cue.kind === 'POWER' ? ARCANE : IRON);
    const magic = cue.kind === 'SPELL' || cue.kind === 'POWER';
    if (magic && hand) {
      this.charge(hand, e, go);
    }
    if (cue.area) {
      this.area(cue, cue.area, e, from && hand, go, impact);
    }
    struck.forEach((s, i) => {
      const missed = s.outcome === 'MISS';
      const goal = missed ? s.at.clone().add(new Vector3(0.7, 0.5, 0)) : s.at;
      if (!cue.area && hand && from) {
        const distance = Math.hypot(s.at.x - from.x, s.at.z - from.z);
        if (flies(cue, distance)) {
          this.after(go, () => (cue.kind === 'RANGED' ? this.arrow(hand, goal, impact - go)
            : cue.damageType === 'elétrico' ? this.after(impact - go - 0.05, () => this.bolt(hand, goal, e))
            : cue.damageType === 'radiante' ? undefined : this.orb(hand, goal, e, impact - go, (i % 3) - 1)));
        }
      }
      this.after(impact, () => this.land(cue, s, from, e, magic));
    });
  }

  private land(cue: Cue, s: Struck, from: Vector3 | null, e: Element, magic: boolean): void {
    if (cue.kind === 'MELEE') {
      this.slash(s, from, s.outcome === 'MISS' ? 0.35 : 1, cue.damageType === 'perfurante');
    }
    if (s.outcome === 'MISS') {
      return;
    }
    if (s.outcome === 'HEALED' || s.outcome === 'AFFECTED') {
      this.aura(s, e);
      return;
    }
    const strong = s.outcome === 'CRITICAL' ? 2 : s.outcome === 'SAVED' ? 0.5 : 1;
    this.burst(s.at, e, Math.round(16 * strong), 2.6 + strong, 0.055);
    this.flash(s.at, e.color, magic ? 14 * strong : 5 * strong);
    if (cue.damageType === 'radiante' && !cue.area) {
      this.column(new Vector3(s.at.x, 0, s.at.z), s.radius, e, 0.6);
    }
    if (cue.damageType === 'concussão' || cue.damageType === 'trovejante' || s.outcome === 'CRITICAL') {
      this.wave(s.at.x, s.at.z, s.radius * (s.outcome === 'CRITICAL' ? 3 : 2), e.color, 0.4);
    }
  }

  private area(cue: Cue, a: Area, e: Element, hand: Vector3 | null, go: number, impact: number): void {
    const centre = new Vector3(a.x, 0.9, a.y);
    const harmful = !!cue.damageType && !cue.healing;
    if (hand && flies(cue, Math.hypot(hand.x - a.x, hand.z - a.y))) {
      this.after(go, () => this.orb(hand, centre, e, impact - go, 0, 1.5));
    }
    this.after(impact, () => {
      this.stamp(a, e, harmful ? 0.9 : 1.3);
      this.flash(centre, e.color, harmful ? 26 : 14);
      const turn = (-a.angle * Math.PI) / 180;
      const along = new Vector3(1, 0, 0).applyAxisAngle(UP, turn);
      if (a.shape === 'CONE') {
        this.stream(centre, along, a.sizeM, e);
      } else if (a.shape === 'LINE') {
        const end = centre.clone().addScaledVector(along, a.sizeM);
        for (let i = 0; i < 3; i++) {
          this.after(i * 0.09, () => this.bolt(centre, end, e, 1.6));
        }
        for (let i = 0; i < 12; i++) {
          this.burst(centre.clone().lerp(end, i / 11), e, 4, 2, 0.06);
        }
      } else if (a.shape === 'CYLINDER') {
        this.column(new Vector3(a.x, 0, a.y), a.sizeM, e, 1.1);
        this.rain(a, e, harmful ? -9 : 2);
      } else if (a.shape === 'SPHERE' && harmful) {
        this.blast(a, e);
      } else {
        this.rain(a, e, 1.6);
        this.wave(a.x, a.y, a.sizeM, e.color, 0.9);
      }
    });
  }

  // ---------- peças

  /** Fagulhas convergem para a mão enquanto a magia se forma. */
  private charge(hand: Vector3, e: Element, length: number): void {
    const ball = new Mesh(new SphereGeometry(0.11, 12, 10), glow(e.core, 0.95));
    const halo = new Mesh(new SphereGeometry(0.24, 14, 10), glow(e.color, 0.45));
    const group = new Group().add(ball, halo);
    group.position.copy(hand);
    this.add(length, group, (k, dt) => {
      group.scale.setScalar(0.15 + k * 1.05);
      for (let i = k < 0.8 ? emit(70, dt) : 0; i > 0; i--) {
        const off = random(0.9);
        this.spark(hand.clone().add(off), off.multiplyScalar(-3), e.color, 0.035, 0.3, 0);
      }
      this.light.position.copy(hand);
      this.light.color.set(e.color);
      this.light.intensity = Math.max(this.light.intensity, k * 6);
    });
  }

  private orb(from: Vector3, to: Vector3, e: Element, length: number, side: number, size = 1): void {
    const group = new Group().add(new Mesh(new SphereGeometry(0.12 * size, 12, 10), glow(e.core, 1)),
      new Mesh(new SphereGeometry(0.27 * size, 14, 10), glow(e.color, 0.5)));
    const bend = new Vector3(from.z - to.z, 0, to.x - from.x).multiplyScalar(0.12 * side);
    this.add(length, group, (k, dt) => {
      group.position.lerpVectors(from, to, k).addScaledVector(bend, Math.sin(k * Math.PI));
      group.position.y += Math.sin(k * Math.PI) * 0.35;
      for (let i = emit(150, dt); i > 0; i--) {
        this.spark(group.position.clone().add(random(0.1 * size)), random(0.5), i % 3 ? e.color : e.core, 0.05 * size, 0.35, e.lift * 0.4);
      }
    });
  }

  private arrow(from: Vector3, to: Vector3, length: number): void {
    const wood = new MeshBasicMaterial({ color: '#c9a878' });
    const shaft = new Mesh(new CylinderGeometry(0.018, 0.018, 0.6, 6), wood);
    const tip = new Mesh(new ConeGeometry(0.045, 0.14, 6), new MeshBasicMaterial({ color: '#e6ecf4' }));
    tip.position.y = 0.36;
    const feather = new Mesh(new BoxGeometry(0.1, 0.13, 0.01), new MeshBasicMaterial({ color: '#e8e0d4' }));
    feather.position.y = -0.26;
    const streak = new Mesh(new ConeGeometry(0.05, 1.5, 6).rotateX(Math.PI).translate(0, -0.75, 0), glow('#ffe9c4', 0.4));
    const arrow = new Group().add(shaft, tip, feather, streak);
    arrow.scale.setScalar(1.6); // maior que o real, para ser vista com o mapa inteiro na tela
    const arc = from.distanceTo(to) * 0.05;
    const place = (k: number) => new Vector3().lerpVectors(from, to, k).addScaledVector(UP, Math.sin(k * Math.PI) * arc);
    this.add(length, arrow, (k, dt) => {
      arrow.position.copy(place(k));
      arrow.quaternion.setFromUnitVectors(UP, place(Math.min(1, k + 0.02)).sub(place(k - 0.02)).normalize());
      for (let i = emit(60, dt); i > 0; i--) {
        this.spark(place(k - Math.random() * 0.08), new Vector3(), '#d8c8a8', 0.04, 0.25, 0);
      }
    });
  }

  /** Relâmpago: um caminho quebrado que muda de forma algumas vezes. */
  private bolt(from: Vector3, to: Vector3, e: Element, thick = 1): void {
    const count = Math.max(6, Math.round(from.distanceTo(to) * 1.8));
    const group = new Group();
    const layers = [[0.03, e.core, 1], [0.1, e.color, 0.4]] as const;
    const lines = layers.map(([w, color, opacity]) => new InstancedMesh(new BoxGeometry(w * thick, 1, w * thick), glow(color, opacity), count));
    lines.forEach((l) => {
      l.frustumCulled = false;
      (l.material as Material).clippingPlanes = this.edges;
    });
    group.add(...lines);
    let shape = -1;
    this.add(0.3, group, (k) => {
      if (Math.floor(k * 5) !== shape) {
        shape = Math.floor(k * 5);
        let last = from;
        for (let i = 1; i <= count; i++) {
          const next = new Vector3().lerpVectors(from, to, i / count);
          if (i < count) {
            next.add(random(0.32));
          }
          const gap = next.clone().sub(last);
          const m = new Matrix4().compose(last.clone().lerp(next, 0.5), new Quaternion().setFromUnitVectors(UP, gap.clone().normalize()), new Vector3(1, gap.length(), 1));
          lines.forEach((l) => l.setMatrixAt(i - 1, m));
          last = next;
        }
        lines.forEach((l) => (l.instanceMatrix.needsUpdate = true));
      }
      lines.forEach((l, i) => ((l.material as MeshBasicMaterial).opacity = layers[i][2] * (1 - k * k)));
    });
    this.flash(to, e.color, 18);
  }

  private slash(s: Struck, from: Vector3 | null, strength: number, thrust: boolean): void {
    const toward = from ? Math.atan2(s.at.x - from.x, s.at.z - from.z) : 0;
    const r = s.radius;
    const shape = thrust ? new ConeGeometry(0.07, r * 2.6, 8).rotateX(Math.PI / 2) : new RingGeometry(r * 0.75, r * 1.25, 28, 1, 0, Math.PI * 0.9).rotateX(-Math.PI / 2);
    const arc = new Mesh(shape, glow('#fff4e0', 0.9 * strength));
    arc.position.copy(s.at);
    arc.rotation.order = 'YXZ';
    this.add(0.26, arc, (k) => {
      if (thrust) {
        arc.rotation.y = toward;
        arc.position.set(s.at.x + Math.sin(toward) * r * (k - 0.6) * 2, s.at.y, s.at.z + Math.cos(toward) * r * (k - 0.6) * 2);
      } else {
        arc.rotation.set(0.55, toward - Math.PI * 0.1 + k * 2.4, 0.35);
      }
      (arc.material as MeshBasicMaterial).opacity = 0.9 * strength * Math.sin(Math.min(1, k * 1.2 + 0.15) * Math.PI);
    });
  }

  private aura(s: Struck, e: Element): void {
    this.wave(s.at.x, s.at.z, s.radius * 1.7, e.color, 0.8);
    this.column(new Vector3(s.at.x, 0, s.at.z), s.radius * 0.95, e, 0.9, 0.22);
    this.flash(s.at, e.color, 9);
    let turn = 0;
    this.add(0.8, null, (_, dt) => {
      const count = emit(50, dt);
      for (let i = 0; i < count * 2; i++) {
        turn += (dt * 9) / (count * 2);
        const half = i % 2 ? Math.PI : 0;
        const at = new Vector3(s.at.x + Math.cos(turn + half) * s.radius, 0.15, s.at.z + Math.sin(turn + half) * s.radius);
        this.spark(at, new Vector3(0, 1.6, 0), half ? e.core : e.color, 0.05, 0.8, 0.4);
      }
    });
  }

  private blast(a: Area, e: Element): void {
    const layers = [[1, e.color, 0.3], [0.6, e.core, 0.22]] as const;
    const group = new Group().add(...layers.map(([size, color, opacity]) =>
      new Mesh(new SphereGeometry(a.sizeM * size, 32, 14, 0, Math.PI * 2, 0, Math.PI / 2), glow(color, opacity))));
    group.position.set(a.x, 0.02, a.y);
    this.add(0.62, group, (k) => {
      group.scale.setScalar(0.12 + 0.88 * (1 - (1 - k) ** 3));
      group.children.forEach((m, i) => (((m as Mesh).material as MeshBasicMaterial).opacity = layers[i][2] * (1 - k) ** 1.4));
    });
    this.wave(a.x, a.y, a.sizeM, e.color, 0.55);
    for (let i = 0; i < 170; i++) {
      const out = random(1).normalize();
      out.y = Math.abs(out.y) * 0.8;
      this.spark(new Vector3(a.x, 0.5, a.y).addScaledVector(out, 0.4), out.multiplyScalar(a.sizeM * (0.8 + Math.random() * 1.4)),
        i % 3 ? e.color : e.core, 0.05 + Math.random() * 0.09, 0.5 + Math.random() * 0.6, e.lift);
    }
  }

  private stream(from: Vector3, along: Vector3, size: number, e: Element): void {
    this.add(0.5, null, (_, dt) => {
      for (let i = emit(620, dt); i > 0; i--) {
        const way = along.clone().applyAxisAngle(UP, (Math.random() - 0.5) * 0.92);
        way.y = (Math.random() - 0.4) * 0.25;
        this.spark(from.clone().addScaledVector(way, Math.random() * size * 0.12), way.multiplyScalar(size * (1.6 + Math.random() * 0.6)), i % 3 ? e.color : e.core, 0.06 + Math.random() * 0.1, 0.45, e.lift * 0.5);
      }
    });
  }

  /** Fagulhas espalhadas pela área, subindo ou caindo do alto. */
  private rain(a: Area, e: Element, fall: number): void {
    this.add(0.7, null, (_, dt) => {
      for (let i = emit(360, dt); i > 0; i--) {
        const turn = Math.random() * Math.PI * 2;
        const far = Math.sqrt(Math.random()) * a.sizeM * (a.shape === 'CUBE' ? 0.5 : 1);
        this.spark(new Vector3(a.x + Math.cos(turn) * far, fall < 0 ? 5 : 0.1, a.y + Math.sin(turn) * far), new Vector3(0, fall, 0), i % 3 ? e.color : e.core, 0.07, fall < 0 ? 0.5 : 0.9, 0);
      }
    });
  }

  private column(at: Vector3, radius: number, e: Element, length: number, opacity = 0.34): void {
    const beam = new Mesh(new CylinderGeometry(radius, radius, 6, 28, 1, true).translate(0, 3, 0), glow(e.color, 0));
    beam.position.copy(at);
    this.add(length, beam, (k) => ((beam.material as MeshBasicMaterial).opacity = opacity * Math.sin(Math.min(1, k * 1.15) * Math.PI)));
  }

  private wave(x: number, z: number, radius: number, color: string, length: number): void {
    const ring = new Mesh(new RingGeometry(0.9, 1, 64).rotateX(-Math.PI / 2), glow(color, 0.8));
    ring.position.set(x, 0.12, z);
    this.add(length, ring, (k) => {
      ring.scale.setScalar(Math.max(0.05, radius * (1 - (1 - k) ** 2)));
      (ring.material as MeshBasicMaterial).opacity = 0.8 * (1 - k);
    });
  }

  /** A área exata da regra acende no chão, para todos verem quem estava dentro. */
  private stamp(a: Area, e: Element, length: number): void {
    const mark = new Mesh(areaShape(a).footprint(), glow(e.color, 0.3));
    mark.material.clippingPlanes = this.edges;
    mark.position.set(a.x, 0.045, a.y);
    mark.rotation.y = (-a.angle * Math.PI) / 180;
    this.add(length, mark, (k) => ((mark.material as MeshBasicMaterial).opacity = 0.3 * (1 - k)));
  }

  private burst(at: Vector3, e: Element, count: number, speed: number, size: number): void {
    for (let i = 0; i < count; i++) {
      this.spark(at.clone(), random(1).normalize().multiplyScalar(speed * (0.4 + Math.random())), i % 3 ? e.color : e.core, size * (0.6 + Math.random()), 0.3 + Math.random() * 0.35, e.lift);
    }
  }

  private flash(at: Vector3, color: string, power: number): void {
    this.light.position.set(at.x, at.y + 0.6, at.z);
    this.light.color.set(color);
    this.light.intensity = Math.max(this.light.intensity, power);
  }

  private spark(at: Vector3, speed: Vector3, color: string, size: number, life: number, lift: number): void {
    if (this.sparks.length < SPARKS) {
      this.sparks.push({ at, speed, lift, size, life, age: 0, color: new Color(color) });
    }
  }

  private fly(dt: number): void {
    const none = new Quaternion();
    let n = 0;
    for (let i = this.sparks.length - 1; i >= 0; i--) {
      const s = this.sparks[i];
      s.age += dt;
      if (s.age >= s.life) {
        this.sparks.splice(i, 1);
        continue;
      }
      s.speed.y += s.lift * dt;
      s.at.addScaledVector(s.speed, dt);
      if (s.at.y < 0.03) {
        s.at.y = 0.03;
        s.speed.multiplyScalar(0.5);
      }
      this.pool.setMatrixAt(n, new Matrix4().compose(s.at, none, new Vector3().setScalar(s.size * (1 - s.age / s.life))));
      this.pool.setColorAt(n++, s.color);
    }
    this.pool.count = n;
    this.pool.instanceMatrix.needsUpdate = true;
    this.pool.instanceColor!.needsUpdate = true;
  }

  private add(length: number, object: Object3D | null, step: Live['step']): void {
    if (object) {
      this.group.add(object);
    }
    step(0, 0);
    this.live.push({ start: this.now, length: Math.max(0.01, length), object, step });
  }

  dispose(): void {
    release(this.group);
    this.pool.dispose();
  }
}

function glow(color: string, opacity: number): MeshBasicMaterial {
  return new MeshBasicMaterial({ color, transparent: true, opacity, depthWrite: false, side: DoubleSide, forceSinglePass: true, blending: AdditiveBlending, toneMapped: false });
}

/** Quantas fagulhas cabem neste quadro; igual em qualquer placa. */
const emit = (perSecond: number, dt: number) => Math.floor(perSecond * dt + Math.random());
const random = (size: number) => new Vector3(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).multiplyScalar(size * 2);

function release(object: Object3D): void {
  object.traverse((o) => {
    if (o instanceof Mesh) {
      (o.geometry as BufferGeometry).dispose();
      (o.material as Material).dispose();
    }
    if (o instanceof InstancedMesh) {
      o.dispose();
    }
  });
}
