import {
  AmbientLight, BoxGeometry, BufferGeometry, CircleGeometry, Color, ConeGeometry, CylinderGeometry, DirectionalLight,
  Group, HemisphereLight, InstancedMesh, Material, Matrix4, Mesh, MeshBasicMaterial, Object3D, PCFShadowMap, PCFSoftShadowMap,
  PerspectiveCamera, Plane, PlaneGeometry, PointLight, Quaternion, Raycaster, RingGeometry, SRGBColorSpace, Scene, SphereGeometry, Texture,
  TextureLoader, Vector2, Vector3, WebGLRenderer, ACESFilmicToneMapping, DoubleSide, AdditiveBlending,
} from 'three';
import { CellTest } from '../../../core/cells';
import { Appearance, Area, BoardToken, Cue, PlayerView, Prop, Terrain, TokenKind } from '../../../core/models';
import { Act, place, pose } from './acting';
import { areaShape } from './area';
import { Director, Pose } from './director';
import { Effects, Struck } from './effects';
import { FIGURE_SIDE, figure, unloadFigures } from './figures';
import { Cells, SQUARE_M, Surface, WALL_M, dots, surface, wallGeometry, wallMaterial } from './ground';
import { scenery, unloadScenery, variant } from './scenery';
import { Timing } from './timing';

export interface Point {
  x: number;
  y: number;
}

export interface FreeArea {
  top: number;
  right: number;
  bottom: number;
  left: number;
}

export interface Ground {
  widthM: number;
  heightM: number;
  terrain: Terrain;
  image: string;
  grid: boolean;
}

export interface Marks {
  activeId: string | null;
  selectedId: string | null;
  targets: string[];
  draggedId: string | null;
}

export interface Trail {
  path: Point[];
  x: number;
  y: number;
  tone: 'ok' | 'danger' | 'blocked';
}

const KIND: Record<TokenKind, string> = { PLAYER: '#6db0c2', ALLY: '#96b86c', ENEMY: '#d2475a' };
const TONE = { ok: '#ecc9a2', danger: '#f2b04e', blocked: '#ff7484' };
const FOV = 34;
const TILT = 0.7;
const MAX_TILT = 1.22;
const AMBIENT_MS = 70;
/** 30 quadros por segundo: bastam para o balanço da câmera e, no leve, para tudo o que não segue o mouse. */
const EASY_MS = 26;
/** Quanto cada nível desenha. O leve é para placa integrada: menos pixels, luzes e sombras, e nada se mexe à toa. */
const FULL = { level: 0, pixels: Infinity, fires: 8, shadow: 2048, anisotropy: 8 };
const LIGHT = { level: 1, pixels: 1_600_000, fires: 3, shadow: 1024, anisotropy: 2 };
/** Resolução em cada degrau de adapt. */
const RATIOS = [1.5, 1, 0.75, 0.6];
/** Quem mexeu na câmera da tela dos jogadores fica com ela por este tempo. */
const HANDS_S = 20;
const DOWN = new Vector3(0, -1, 0);
const SPOT = new Vector3();

interface Piece {
  token: BoardToken;
  look: string;
  root: Group;
  /** Gira e tomba sem levar a base junto. */
  body: Group;
  /** Corpo e braço, cada um com sua parte que brilha. */
  solids: Mesh[];
  glows: Mesh[];
  arm: Group | null;
  life: Mesh;
  rings: { active: Mesh; selected: Mesh; target: Mesh };
  picker: Mesh;
  height: number;
  /** De onde saem as magias, na escala do modelo. */
  tip?: number;
  walk: Vector3[];
  facing: number;
  fall: number;
  hurt: number;
  act: Act | null;
  /** O golpe ainda não chegou: a queda e o susto esperam por ele. */
  held: boolean;
}

/** A mesa em 3D: recebe o estado pronto e desenha. Não conhece regra nem Angular. */
export class Stage {
  private readonly renderer: WebGLRenderer;
  private readonly scene = new Scene();
  private readonly camera = new PerspectiveCamera(FOV, 1, 0.5, 600);
  private readonly ray = new Raycaster();
  private readonly floorPlane = new Plane(new Vector3(0, 1, 0), 0);
  private readonly moon = new DirectionalLight('#ffe9d2', 2.6);
  private readonly fires: { light: PointLight; power: number; phase: number }[] = [];
  private readonly calm = matchMedia('(prefers-reduced-motion: reduce)').matches;

  private readonly pieces = new Map<string, Piece>();
  private readonly pickers = new Group();
  private readonly mapGroup = new Group();
  private readonly wallGroup = new Group();
  private readonly propGroup = new Group();
  private readonly overlay = new Group();
  private readonly trail = new Group();
  private readonly brushProp = new Group();
  private readonly edges = [new Plane(new Vector3(1, 0, 0)), new Plane(new Vector3(-1, 0, 0)), new Plane(new Vector3(0, 0, 1)), new Plane(new Vector3(0, 0, -1))];
  private readonly effects = new Effects(this.edges);
  private readonly propRing: Mesh;
  private trailKey = '';
  private propPickers: { id: string; mesh: InstancedMesh; index: number }[] = [];

  private ground: Ground | null = null;
  private cells = new Cells(1, 1);
  private readonly detail: typeof FULL;
  private readonly base: Surface;
  private walls: { terrain: Terrain; material: Surface } | null = null;
  private readonly areaMaterials = {
    shell: indication('#ff8a3c', 0.13, { blending: AdditiveBlending, side: DoubleSide }), print: indication('#ff8a3c', 0.36, { side: DoubleSide }),
  };
  private readonly trailMaterials = { steps: indication(TONE.ok, 0.95), spot: indication(TONE.ok, 0.35) };
  private areaKey = '';
  private readonly figureMaterials: Record<'solid' | 'faint' | 'fallen' | 'hurt', Surface>;
  private readonly glow = new MeshBasicMaterial({ vertexColors: true, toneMapped: false });
  private readonly faintGlow = new MeshBasicMaterial({ vertexColors: true, transparent: true, opacity: 0.35 });
  private propMaterial: Surface;

  // Câmera em órbita do ponto observado.
  private target = new Vector3();
  private distance = 40;
  private azimuth = 0;
  private tilt = TILT;
  private framed = { distance: 40, width: 1, height: 1 };
  private free: FreeArea = { top: 0, right: 0, bottom: 0, left: 0 };
  private touched = false;
  private touchedAt = 0;
  private full: Pose = { x: 0, z: 0, distance: 40, azimuth: 0, tilt: TILT };
  /** Só na tela dos jogadores: a câmera se dirige sozinha. */
  private view: PlayerView | null = null;
  private readonly director = new Director();
  private activeId: string | null = null;
  private opened = false;
  private filming: 'still' | 'glide' | 'drift' = 'still';

  private frame = 0;
  private timer?: ReturnType<typeof setTimeout>;
  private last = 0;
  private slow = 0;
  /** Nem com tudo no mínimo a placa acompanha: a câmera só se move quando precisa. */
  private weak = false;
  private level: number;
  private ratio = 0;
  /** Algo mudou desde o último quadro; sem isso, o relógio só confere se a câmera quer trocar de plano. */
  private dirty = true;
  private closed = false;

  constructor(canvas: HTMLCanvasElement, private readonly light: boolean, private readonly on: { frame: () => void; lost: () => void; heavy: () => void }) {
    // Lança quando o navegador não tem WebGL; o tabuleiro então continua em 2D.
    this.renderer = new WebGLRenderer({ canvas, antialias: !light, powerPreference: 'high-performance' });
    this.detail = light ? LIGHT : FULL;
    this.level = this.detail.level;
    this.renderer.outputColorSpace = SRGBColorSpace;
    this.renderer.toneMapping = ACESFilmicToneMapping;
    this.renderer.toneMappingExposure = 1.15;
    this.renderer.localClippingEnabled = true;
    this.renderer.shadowMap.enabled = true;
    this.renderer.shadowMap.type = light ? PCFShadowMap : PCFSoftShadowMap;
    this.renderer.shadowMap.autoUpdate = false;
    this.scene.background = new Color('#080607');
    canvas.addEventListener('webglcontextlost', (e) => {
      e.preventDefault();
      if (!this.closed) {
        this.on.lost();
      }
    });

    this.base = surface(light, { color: '#1f181c' }, { roughness: 0.55, metalness: 0.25 });
    this.propMaterial = this.propSurface();
    const skin = (o: object) => surface(light, { vertexColors: true, side: FIGURE_SIDE, ...o }, { roughness: 0.72, metalness: 0.08 });
    this.figureMaterials = {
      solid: skin({}), faint: skin({ transparent: true, opacity: 0.42 }), fallen: skin({ color: '#6f6a70' }),
      hurt: skin({ emissive: new Color('#a01020'), emissiveIntensity: 1.2 }),
    };
    this.moon.castShadow = true;
    this.moon.shadow.mapSize.set(this.detail.shadow, this.detail.shadow);
    this.moon.shadow.bias = -0.0006;
    this.moon.shadow.normalBias = 0.03;
    this.propRing = ringMesh(0.92, 1, '#efe6dc', 0.95);
    this.propRing.visible = false;
    this.pickers.visible = false;
    this.scene.add(new HemisphereLight('#c3cce6', '#6a5548', 1.7), new AmbientLight('#ffffff', 0.25), this.moon, this.moon.target,
      this.mapGroup, this.wallGroup, this.propGroup, this.overlay, this.trail, this.brushProp, this.propRing, this.pickers, this.effects.group);
  }

  private propSurface(): Surface {
    return this.cells.weave(surface(this.light, { vertexColors: true, side: DoubleSide }, { roughness: 0.85 }));
  }

  // ---------- cena

  setGround(g: Ground): void {
    this.edges[1].constant = g.widthM;
    this.edges[3].constant = g.heightM;
    const fresh = !this.ground || this.ground.widthM !== g.widthM || this.ground.heightM !== g.heightM;
    this.ground = g;
    if (fresh) {
      this.opened = false; // outra cena: a câmera corta, não atravessa de um mapa ao outro
      this.cells.dispose();
      this.cells = new Cells(Math.ceil(g.widthM / SQUARE_M - 0.001), Math.ceil(g.heightM / SQUARE_M - 0.001));
      this.propMaterial.dispose();
      this.propMaterial = this.propSurface();
      this.dropWalls();
      const half = Math.hypot(g.widthM, g.heightM) / 2;
      this.moon.target.position.set(g.widthM / 2, 0, g.heightM / 2);
      this.moon.position.set(g.widthM / 2 - half * 0.55, half * 1.3, g.heightM / 2 - half * 0.45);
      Object.assign(this.moon.shadow.camera, { left: -half, right: half, top: half, bottom: -half, near: 0.1, far: half * 3.2 });
      this.moon.shadow.camera.updateProjectionMatrix();
    }
    this.cells.uniforms['uGrid'].value = g.grid ? 1 : 0;
    (this.cells.uniforms['uGridColor'].value as Color).set(g.terrain === 'PARCHMENT' ? '#3a2413' : '#f3e6dc');

    empty(this.mapGroup, 'all');
    const material = this.cells.weave(surface(this.light, { color: '#ffffff' }, { roughness: 0.96 }), true);
    const top = new Mesh(new PlaneGeometry(g.widthM, g.heightM).rotateX(-Math.PI / 2), material);
    top.position.set(g.widthM / 2, 0, g.heightM / 2);
    top.receiveShadow = true;
    const slab = new Mesh(new BoxGeometry(g.widthM + 0.5, 0.6, g.heightM + 0.5), surface(this.light, { color: '#2b2226' }, { roughness: 0.9 }));
    slab.position.set(g.widthM / 2, -0.32, g.heightM / 2);
    this.mapGroup.add(slab, top);
    new TextureLoader().load(g.image, (map: Texture) => {
      if (this.closed || this.ground !== g) {
        map.dispose();
        return;
      }
      map.colorSpace = SRGBColorSpace;
      map.anisotropy = this.detail.anisotropy;
      material.map = map;
      if (!this.light) {
        material.bumpMap = map;
        material.bumpScale = 1.2;
      }
      material.needsUpdate = true;
      this.redraw();
    });
    this.frameMap();
    this.redraw(true);
  }

  setFog(covered: CellTest | null, opaque: boolean): void {
    this.cells.setFog(covered, opaque);
    this.redraw();
  }

  setRough(has: CellTest): void {
    this.cells.setRough(has);
    this.redraw();
  }

  setStroke(cells: ReadonlySet<number>, tone: 'light' | 'dark'): void {
    this.cells.setStroke(cells, tone);
    this.redraw();
  }

  setWalls(has: CellTest): void {
    empty(this.wallGroup, 'geometry');
    const g = wallGeometry(has, this.cells.columns, this.cells.rows);
    if (g) {
      const terrain = this.ground!.terrain;
      if (this.walls?.terrain !== terrain) {
        this.dropWalls();
        this.walls = { terrain, material: this.cells.weave(wallMaterial(terrain, this.light)) };
      }
      const walls = new Mesh(g, this.walls!.material);
      walls.castShadow = walls.receiveShadow = true;
      this.wallGroup.add(walls);
    }
    this.redraw(true);
  }

  private dropWalls(): void {
    if (this.walls) {
      this.walls.material.map?.dispose();
      this.walls.material.dispose();
      this.walls = null;
    }
  }

  setProps(props: Prop[], selectedId: string | null): void {
    empty(this.propGroup, 'nothing');
    this.propPickers = [];
    this.fires.length = 0;
    const kinds = new Map<string, Prop[]>();
    for (const p of props) {
      const key = `${p.type}|${p.type === 'PORTA' && p.open}|${variant(p)}`;
      kinds.set(key, [...(kinds.get(key) ?? []), p]);
    }
    for (const group of kinds.values()) {
      const look = scenery(group[0].type, group[0].open, variant(group[0]));
      const solid = new InstancedMesh(look.model.solid, this.propMaterial, group.length);
      solid.castShadow = solid.receiveShadow = true;
      const glow = look.model.glow ? new InstancedMesh(look.model.glow, this.glow, group.length) : null;
      group.forEach((p, i) => {
        const m = placement(p);
        solid.setMatrixAt(i, m);
        glow?.setMatrixAt(i, m);
        this.propPickers.push({ id: p.id, mesh: solid, index: i });
        if (look.light && this.fires.length < this.detail.fires) {
          const light = new PointLight(look.light.color, look.light.power, 11, 1.6);
          light.position.set(p.x, look.light.y, p.y);
          this.fires.push({ light, power: look.light.power, phase: p.x * 3 + p.y });
          this.propGroup.add(light);
        }
      });
      solid.computeBoundingSphere();
      this.propGroup.add(solid);
      if (glow) {
        this.propGroup.add(glow);
      }
    }
    const chosen = props.find((p) => p.id === selectedId);
    this.propRing.visible = !!chosen;
    if (chosen) {
      this.propRing.position.set(chosen.x, 0.04, chosen.y);
    }
    this.redraw(true);
  }

  /** Objeto que ainda não foi colocado, seguindo o cursor; ou o que está sendo arrastado. */
  setPropGhost(p: Omit<Prop, 'id'> | null): void {
    this.brushProp.clear();
    if (p) {
      const { model } = scenery(p.type, p.open, variant(p));
      const m = new Mesh(model.solid, this.figureMaterials.faint);
      m.applyMatrix4(placement(p));
      this.brushProp.add(m);
    }
    this.redraw();
  }

  // ---------- tokens

  setTokens(tokens: BoardToken[], marks: Marks, looks: Record<string, Appearance> = {}): void {
    const seen = new Set(tokens.map((t) => t.id));
    this.activeId = marks.activeId;
    for (const [id, piece] of this.pieces) {
      if (!seen.has(id)) {
        this.discard(piece);
        this.pieces.delete(id);
      }
    }
    for (const t of tokens) {
      const sheet = looks[t.id];
      const look = [t.icon, t.kind, t.name, t.spaceM, t.imageAssetId, JSON.stringify(sheet)].join('|');
      let piece = this.pieces.get(t.id);
      if (piece && piece.look !== look) {
        this.discard(piece);
        piece = undefined;
      }
      const isNew = !piece;
      piece ??= this.build(t, look, sheet);
      this.update(piece, t, marks, isNew);
      this.pieces.set(t.id, piece);
    }
    for (const p of this.pieces.values()) {
      if (!p.walk.length && !p.act) {
        p.facing = this.toward(p);
      }
    }
    this.redraw(true);
  }

  /** Tira a peça e libera o que é só dela; o modelo e o material das figuras são de todos. */
  private discard(p: Piece): void {
    this.scene.remove(p.root);
    this.pickers.remove(p.picker);
    p.picker.geometry.dispose();
    const shared = new Set<Object3D>([...p.solids, ...p.glows]);
    p.root.traverse((o) => {
      if (o instanceof Mesh && !shared.has(o)) {
        o.geometry.dispose();
        if (o.material !== this.base) {
          (o.material as MeshBasicMaterial).map?.dispose();
          (o.material as Material).dispose();
        }
      }
    });
  }

  private build(t: BoardToken, look: string, sheet?: Appearance): Piece {
    const scale = t.spaceM / 1.5;
    const r = t.spaceM / 2 - 0.08;
    const root = new Group();
    const body = new Group();
    const base = new Mesh(new CylinderGeometry(r, r * 1.05, 0.09, 40), this.base);
    base.position.y = 0.045;
    base.receiveShadow = base.castShadow = true;
    const solids: Mesh[] = [];
    const glows: Mesh[] = [];
    let arm: Group | null = null;
    let height = 1.6 * scale;
    let tip: number | undefined;
    if (t.imageAssetId) {
      // Retrato enviado: vira um cartão em pé, sempre de frente para a câmera.
      const card = new Mesh(new CircleGeometry(0.62, 48), new MeshBasicMaterial({ color: '#ffffff', side: DoubleSide }));
      card.position.y = 0.78;
      const rim = new Mesh(new RingGeometry(0.6, 0.68, 48), new MeshBasicMaterial({ color: KIND[t.kind], side: DoubleSide }));
      rim.position.set(0, 0.78, 0.004);
      const back = new Mesh(new CylinderGeometry(0.66, 0.66, 0.05, 48).rotateX(Math.PI / 2), this.base);
      back.position.set(0, 0.78, -0.03);
      back.castShadow = true;
      new TextureLoader().load(`/api/v1/assets/${t.imageAssetId}`, (map) => {
        map.colorSpace = SRGBColorSpace;
        const { width, height: h } = map.image as { width: number; height: number };
        map.repeat.set(Math.min(1, h / width), Math.min(1, width / h));
        map.offset.set((1 - map.repeat.x) / 2, (1 - map.repeat.y) / 2);
        card.material.map = map;
        card.material.needsUpdate = true;
        this.redraw();
      });
      body.add(card, rim, back);
      body.userData['card'] = true;
      height = 1.45 * scale;
    } else {
      const model = figure(t.icon, t.kind, t.name, sheet);
      height = Math.max(0.7, model.tall + 0.09) * scale;
      tip = model.tip;
      const join = (to: Group, solid: BufferGeometry, glow: BufferGeometry | null) => {
        const mesh = new Mesh(solid, this.figureMaterials.solid);
        mesh.castShadow = mesh.receiveShadow = true;
        solids.push(mesh);
        to.add(mesh);
        if (glow) {
          glows.push(new Mesh(glow, this.glow));
          to.add(glows.at(-1)!);
        }
      };
      join(body, model.solid, model.glow);
      if (model.arm) {
        arm = new Group();
        arm.position.set(...model.arm.at);
        arm.userData['y'] = model.arm.at[1];
        arm.userData['swing'] = model.arm.swing;
        join(arm, model.arm.solid, model.arm.glow);
        body.add(arm);
      }
    }
    body.rotation.order = 'YXZ';
    body.scale.setScalar(scale);
    body.position.y = 0.09;
    const wane = flat(new RingGeometry(r * 0.84, r, 48), '#40323a', 1);
    wane.position.y = 0.093;
    const life = flat(new BufferGeometry(), KIND[t.kind], 1);
    life.position.y = 0.097;
    const rings = { active: ringMesh(r * 1.08, r * 1.42, '#ecc9a2', 0.8), selected: ringMesh(r * 1.07, r * 1.15, '#efe6dc', 1), target: ringMesh(r * 1.17, r * 1.32, '#ff9d4a', 1) };
    root.add(base, body, wane, life, ...Object.values(rings));
    const picker = new Mesh(new CylinderGeometry(r, r, height, 10), this.base);
    picker.userData['id'] = t.id;
    this.pickers.add(picker);
    this.scene.add(root);
    return { token: t, look, root, body, solids, glows, arm, life, rings, picker, height, tip, walk: [], facing: 0, fall: t.defeated ? 1 : 0, hurt: 0, act: null, held: false };
  }

  private update(p: Piece, t: BoardToken, marks: Marks, isNew: boolean): void {
    const before = p.token;
    p.token = t;
    if (isNew || this.calm) {
      p.root.position.set(t.x, 0, t.y);
      p.walk = [];
    } else if (before.x !== t.x || before.y !== t.y) {
      p.walk = this.route(before, t);
    }
    p.picker.position.set(t.x, p.height / 2, t.y);
    p.picker.updateMatrixWorld();
    if (!isNew && t.hitPoints !== null && before.hitPoints !== null && t.hitPoints < before.hitPoints && !this.calm && !p.held) {
      p.hurt = 1;
    }
    const share = t.maxHitPoints ? (t.hitPoints ?? 0) / t.maxHitPoints : 1;
    if (isNew || share !== p.life.userData['share']) {
      const r = t.spaceM / 2 - 0.08;
      p.life.geometry.dispose();
      p.life.geometry = new RingGeometry(r * 0.84, r, 48, 1, Math.PI / 2 - Math.PI * 2 * share, Math.PI * 2 * share).rotateX(-Math.PI / 2);
      p.life.visible = share > 0;
      p.life.userData['share'] = share;
    }
    p.rings.active.visible = t.id === marks.activeId;
    p.rings.selected.visible = t.id === marks.selectedId;
    p.rings.target.visible = marks.targets.includes(t.id);
    this.dress(p, t.id === marks.draggedId);
  }

  private dress(p: Piece, dragged: boolean): void {
    const m = this.figureMaterials;
    const faint = dragged || !!p.token.hidden;
    const down = p.token.defeated && !p.held;
    for (const solid of p.solids) {
      solid.material = p.hurt > 0 ? m.hurt : faint ? m.faint : down ? m.fallen : m.solid;
      solid.castShadow = !faint;
    }
    for (const eyes of p.glows) {
      eyes.material = faint ? this.faintGlow : this.glow;
      eyes.visible = !down;
    }
  }

  // ---------- golpes e magias

  /** Encena o que acabou de acontecer. Vem antes de setTokens, para as consequências esperarem o impacto. */
  play(cue: Cue, when: Timing): void {
    if (this.calm) {
      return;
    }
    const now = performance.now() / 1000;
    const actor = cue.actorId ? this.pieces.get(cue.actorId) : undefined;
    const from = actor ? new Vector3(actor.token.x, 0, actor.token.y) : null;
    const struck: Struck[] = [];
    this.effects.at(now);
    for (const t of cue.targets) {
      const p = this.pieces.get(t.tokenId);
      if (!p) {
        continue;
      }
      struck.push({ at: new Vector3(p.token.x, p.token.defeated ? 0.4 : p.height * 0.6, p.token.y), radius: p.token.spaceM / 2, outcome: t.outcome });
      const hurts = t.outcome === 'HIT' || t.outcome === 'CRITICAL';
      p.held = true;
      this.effects.after(when.impact, () => {
        p.held = false;
        p.hurt = hurts ? 1 : p.hurt;
        this.dress(p, false);
      });
      if (t.outcome === 'MISS' && from && p !== actor && !p.token.defeated) {
        const way = new Vector3(from.z - p.token.y, 0, p.token.x - from.x).normalize();
        p.act = { kind: 'DODGE', start: now, impact: when.impact, length: when.impact + 0.5, way, reach: 0.34 * (p.token.spaceM / 1.5) };
      }
    }
    let hand: Vector3 | null = null;
    if (actor && from) {
      const first = cue.targets.map((t) => this.pieces.get(t.tokenId)).find((p) => p && p !== actor);
      const a = cue.area;
      const turn = a ? (a.angle * Math.PI) / 180 : 0;
      const centred = a && Math.hypot(a.x - from.x, a.y - from.z) < 0.2;
      const goal = a && (a.shape === 'CONE' || a.shape === 'LINE') ? new Vector3(a.x + Math.cos(turn), 0, a.y + Math.sin(turn))
        : a && !centred ? new Vector3(a.x, 0, a.y) : first ? new Vector3(first.token.x, 0, first.token.y) : null;
      const way = goal ? goal.sub(from) : new Vector3(Math.sin(actor.facing), 0, Math.cos(actor.facing));
      const gap = way.length();
      way.normalize();
      if (goal) {
        actor.facing = Math.atan2(way.x, way.z);
      }
      const scale = actor.token.spaceM / 1.5;
      const room = first ? gap - (actor.token.spaceM + first.token.spaceM) / 2 + 0.45 : 0.45;
      actor.act = {
        kind: cue.kind, start: now, impact: cue.kind === 'MELEE' ? when.impact : when.release,
        length: (cue.kind === 'MELEE' ? when.impact : when.release) + 0.55, way, reach: clamp(room, 0.3, 1.1 * scale),
      };
      const side = new Vector3(-way.z, 0, way.x).multiplyScalar((actor.token.imageAssetId ? 0 : cue.kind === 'RANGED' ? -0.25 : 0.32) * scale);
      hand = from.clone().add(side).addScaledVector(way, 0.4 * scale).setY((cue.kind === 'RANGED' ? 1.05 : actor.tip ?? 1) * scale);
    }
    this.effects.play(cue, from, hand, struck, when);
    this.director.cue([...(cue.actorId ? [cue.actorId] : []), ...cue.targets.map((t) => t.tokenId)], now);
    this.redraw(true);
  }

  /** O caminho mostrado no arrasto, quando termina onde o token foi parar; senão, linha reta. */
  private route(from: BoardToken, to: BoardToken): Vector3[] {
    const path = this.lastPath;
    const end = path.at(-1);
    const fits = end && Math.hypot(end.x - to.x, end.y - to.y) < 0.1 && Math.hypot(path[0].x - from.x, path[0].y - from.y) < 0.1;
    return (fits ? path.slice(1) : [to]).map((p) => new Vector3(p.x, 0, p.y));
  }
  private lastPath: Point[] = [];

  /** Parado, encara o adversário mais próximo. */
  private toward(p: Piece): number {
    let best = Infinity;
    let angle = p.facing;
    for (const o of this.pieces.values()) {
      const rivals = (o.token.kind === 'ENEMY') !== (p.token.kind === 'ENEMY');
      const d = Math.hypot(o.token.x - p.token.x, o.token.y - p.token.y);
      if (rivals && !o.token.defeated && d < best && d > 0) {
        best = d;
        angle = Math.atan2(o.token.x - p.token.x, o.token.y - p.token.y);
      }
    }
    return angle;
  }

  // ---------- indicações

  setArea(a: Area | null): void {
    // Na mira ela segue o mouse: o mesmo formato só muda de lugar.
    const key = a ? `${a.shape}|${a.sizeM}` : '';
    if (key !== this.areaKey) {
      this.areaKey = key;
      empty(this.overlay, 'geometry');
      if (a) {
        const { volume, footprint } = areaShape(a);
        const print = new Mesh(footprint(), this.areaMaterials.print);
        print.position.y = 0.035;
        this.overlay.add(print, new Mesh(volume(), this.areaMaterials.shell));
      }
    }
    if (a) {
      this.overlay.position.set(a.x, 0, a.y);
      this.overlay.rotation.y = (-a.angle * Math.PI) / 180;
    }
    this.redraw();
  }

  setTrail(t: Trail | null, tokenId: string | null): void {
    if (t) {
      this.lastPath = t.path;
    }
    const key = JSON.stringify([t, tokenId]);
    if (key === this.trailKey) {
      return;
    }
    this.trailKey = key;
    empty(this.trail, 'geometry');
    const piece = tokenId && this.pieces.get(tokenId);
    if (t && piece) {
      const material = this.trailMaterials.steps;
      material.color.set(TONE[t.tone]);
      this.trailMaterials.spot.color.set(TONE[t.tone]);
      const marks = dots(t.path, 0.42);
      const steps = new InstancedMesh(new CircleGeometry(0.11, 14).rotateX(-Math.PI / 2), material, Math.max(1, marks.length));
      steps.count = marks.length;
      marks.forEach((at, i) => steps.setMatrixAt(i, new Matrix4().setPosition(at)));
      steps.frustumCulled = false;
      const r = piece.token.spaceM / 2;
      const spot = new Mesh(new CircleGeometry(r, 40).rotateX(-Math.PI / 2), this.trailMaterials.spot);
      spot.position.set(t.x, 0.03, t.y);
      this.trail.add(steps, spot);
      if (piece.solids.length) {
        const ghost = new Group();
        for (const solid of piece.solids) {
          const mesh = new Mesh(solid.geometry, this.figureMaterials.faint);
          mesh.position.copy(solid.parent === piece.arm && piece.arm ? piece.arm.position : solid.position);
          mesh.userData['shared'] = true;
          ghost.add(mesh);
        }
        ghost.position.set(t.x, 0.09, t.y);
        ghost.scale.copy(piece.body.scale);
        ghost.rotation.y = Math.atan2(t.x - piece.token.x, t.y - piece.token.y);
        this.trail.add(ghost);
      }
    }
    this.redraw();
  }

  // ---------- câmera e ponteiro

  resize(w: number, h: number, free: FreeArea): void {
    if (!w || !h) {
      return;
    }
    const same = w === this.framed.width && h === this.framed.height;
    if (!same) {
      this.framed.width = w;
      this.framed.height = h;
      this.rescale();
      this.camera.aspect = w / h;
    }
    if (!this.touched || !same) {
      this.free = free;
    }
    this.frameMap();
    this.redraw();
  }

  private rescale(): void {
    const { width, height } = this.framed;
    this.ratio = Math.min(RATIOS[this.level], devicePixelRatio || 1, Math.sqrt(this.detail.pixels / (width * height)));
    this.renderer.setPixelRatio(this.ratio);
    this.renderer.setSize(width, height, false);
  }

  recenter(free: FreeArea): void {
    this.touched = false;
    this.free = free;
    this.azimuth = 0;
    this.tilt = TILT;
    this.frameMap();
    this.redraw();
  }

  /** Afasta até o mapa inteiro caber na área livre, com a perspectiva equilibrada em cima e embaixo. */
  private frameMap(): void {
    const g = this.ground;
    if (!g || this.framed.width < 2) {
      return;
    }
    const { width, height } = this.framed;
    const kept = this.pose();
    this.azimuth = 0;
    this.tilt = TILT;
    const cx = (this.free.left + width - this.free.right) / 2;
    const cy = (this.free.top + height - this.free.bottom) / 2;
    this.camera.setViewOffset(width, height, width / 2 - cx, height / 2 - cy, width, height);
    this.target.set(g.widthM / 2, 0, g.heightM / 2);
    this.distance = Math.hypot(g.widthM, g.heightM) * 1.6;
    const corners = [0, WALL_M].flatMap((y) => [[0, 0], [g.widthM, 0], [0, g.heightM], [g.widthM, g.heightM]].map(([x, z]) => new Vector3(x, y, z)));
    for (let i = 0; i < 14; i++) {
      this.aim();
      const px = corners.map((c) => this.project(c));
      const box = {
        left: Math.min(...px.map((p) => p.x)), right: Math.max(...px.map((p) => p.x)),
        top: Math.min(...px.map((p) => p.y)), bottom: Math.max(...px.map((p) => p.y)),
      };
      const from = this.at((box.left + box.right) / 2, (box.top + box.bottom) / 2);
      const to = this.at(cx, cy);
      this.target.x += from.x - to.x;
      this.target.z += from.y - to.y;
      this.distance *= Math.max((box.right - box.left) / Math.max(80, width - this.free.left - this.free.right),
        (box.bottom - box.top) / Math.max(80, height - this.free.top - this.free.bottom));
    }
    this.framed.distance = this.distance;
    this.full = this.pose();
    if (this.touched || (this.view && this.opened)) {
      this.stand(kept);
    }
    this.aim();
  }

  /** O ângulo de agora, para mandar à tela dos jogadores. */
  pose(): Pose {
    return { x: this.target.x, z: this.target.z, distance: this.distance, azimuth: this.azimuth, tilt: this.tilt };
  }

  private stand(p: Pose): void {
    this.target.set(p.x, 0, p.z);
    this.distance = p.distance;
    this.azimuth = p.azimuth;
    this.tilt = p.tilt;
  }

  /** null devolve a câmera a quem está com o mouse. */
  direct(view: PlayerView | null): void {
    this.view = view;
    this.touched = false;
    this.redraw();
  }

  /** Leva a câmera na direção do plano escolhido. 'glide' ainda está chegando; 'drift' só balança. */
  private film(dt: number, now: number): 'still' | 'glide' | 'drift' {
    const view = this.view;
    if (!view || !this.ground || this.framed.width < 2 || (this.touched && now - this.touchedAt < HANDS_S)) {
      return 'still';
    }
    this.touched = false;
    const motion = this.calm ? 'still' : this.light || this.weak ? 'steady' : 'live';
    const { width, height } = this.framed;
    // Espaço livre de barras: o raio pedido precisa caber na menor dimensão dele.
    const room = Math.min((height - this.free.top - this.free.bottom) / height, (width - this.free.left - this.free.right) / height);
    const goal = this.director.frame({
      view, activeId: this.activeId, full: this.full, reach: (radius) => radius / Math.tan((FOV * Math.PI) / 360) / Math.max(0.2, room),
      subjects: [...this.pieces.values()].map(({ token }) => token),
    }, now, motion);
    goal.azimuth = this.azimuth + wrap(goal.azimuth - this.azimuth);
    const step = this.calm || this.weak || !this.opened ? 1 : 1 - Math.exp(-dt * 1.5);
    this.opened = true;
    const from = this.pose();
    const ease = (a: number, b: number) => a + (b - a) * step;
    this.stand({
      x: ease(from.x, goal.x), z: ease(from.z, goal.z), distance: ease(from.distance, goal.distance),
      azimuth: ease(from.azimuth, goal.azimuth), tilt: ease(from.tilt, goal.tilt),
    });
    const at = this.pose();
    if ((Object.keys(at) as (keyof Pose)[]).some((k) => Math.abs(at[k] - from[k]) > 1e-4)) {
      this.dirty = true;
      this.aim();
    }
    const gap = Math.hypot(goal.x - this.target.x, goal.z - this.target.z) / this.distance + Math.abs(goal.distance / this.distance - 1)
      + Math.abs(goal.azimuth - this.azimuth) + Math.abs(goal.tilt - this.tilt);
    return gap > 0.06 ? 'glide' : motion === 'live' && view.mode === 'AUTO' ? 'drift' : gap > 0.002 ? 'glide' : 'still';
  }

  private aim(): void {
    const flatness = Math.sin(this.tilt) * this.distance;
    this.camera.position.set(this.target.x + Math.sin(this.azimuth) * flatness, Math.cos(this.tilt) * this.distance,
      this.target.z + Math.cos(this.azimuth) * flatness);
    this.camera.near = Math.max(0.2, this.distance * 0.05);
    this.camera.far = this.distance * 4 + 100;
    this.camera.lookAt(this.target);
    this.camera.updateProjectionMatrix();
    this.camera.updateMatrixWorld();
  }

  pan(dx: number, dy: number): void {
    const { width, height } = this.framed;
    const a = this.at(width / 2, height / 2);
    const b = this.at(width / 2 + dx, height / 2 + dy);
    this.target.x = clamp(this.target.x + a.x - b.x, 0, this.ground!.widthM);
    this.target.z = clamp(this.target.z + a.y - b.y, 0, this.ground!.heightM);
    this.touch();
  }

  zoom(factor: number, px: number, py: number): void {
    const before = this.at(px, py);
    this.distance = clamp(this.distance / factor, 4, this.framed.distance * 1.6);
    this.aim();
    const after = this.at(px, py);
    this.target.x = clamp(this.target.x + before.x - after.x, 0, this.ground!.widthM);
    this.target.z = clamp(this.target.z + before.y - after.y, 0, this.ground!.heightM);
    this.touch();
  }

  orbit(turn: number, lean: number): void {
    this.azimuth += turn;
    this.tilt = clamp(this.tilt + lean, 0.02, MAX_TILT);
    this.touch();
  }

  private touch(): void {
    this.touched = true;
    this.touchedAt = performance.now() / 1000;
    this.aim();
    this.redraw();
  }

  private cast(px: number, py: number): void {
    const { width, height } = this.framed;
    this.ray.setFromCamera(new Vector2((px / width) * 2 - 1, 1 - (py / height) * 2), this.camera);
  }

  /** Ponto do piso sob o pixel, em metros. */
  at(px: number, py: number): Point {
    this.cast(px, py);
    const d = this.ray.ray.direction;
    d.y = Math.min(d.y, -0.04); // acima do horizonte vira um ponto longe, nunca infinito
    const hit = this.ray.ray.intersectPlane(this.floorPlane, new Vector3()) ?? this.target;
    return { x: hit.x, y: hit.z };
  }

  tokenAt(px: number, py: number): string | null {
    this.cast(px, py);
    return (this.ray.intersectObjects(this.pickers.children, false)[0]?.object.userData['id'] as string) ?? null;
  }

  propAt(px: number, py: number): string | null {
    this.cast(px, py);
    const hit = this.ray.intersectObjects(this.propGroup.children.filter((o) => (o as Mesh).material === this.propMaterial), false)[0];
    return (hit && this.propPickers.find((p) => p.mesh === hit.object && p.index === hit.instanceId)?.id) ?? null;
  }

  private project(v: Vector3): Point {
    const p = SPOT.copy(v).project(this.camera);
    return { x: ((p.x + 1) / 2) * this.framed.width, y: ((1 - p.y) / 2) * this.framed.height };
  }

  /** Onde pousar um texto do token, em pixels: centro da base, borda da frente ou topo da cabeça. */
  anchor(id: string, spot: 'base' | 'label' | 'top'): Point | null {
    const p = this.pieces.get(id);
    if (!p) {
      return null;
    }
    const at = p.root.position;
    if (spot === 'top') {
      return this.screen(at.x, at.z, p.token.defeated && !p.held ? 0.6 : p.height + 0.2);
    }
    const r = spot === 'label' ? p.token.spaceM / 2 : 0;
    return this.screen(at.x + Math.sin(this.azimuth) * r, at.z + Math.cos(this.azimuth) * r);
  }

  screen(x: number, y: number, up = 0): Point {
    return this.project(new Vector3(x, up, y));
  }

  // ---------- quadros

  /** Só desenha quando algo muda; shadows quando a mudança mexe em quem faz sombra. */
  private redraw(shadows = false): void {
    if (shadows) {
      this.renderer.shadowMap.needsUpdate = true;
    }
    this.dirty = true;
    this.wake();
  }

  private wake(): void {
    if (!this.frame && !this.closed) {
      this.frame = requestAnimationFrame((t) => this.tick(t));
    }
  }

  private tick(now: number): void {
    this.frame = 0;
    clearTimeout(this.timer);
    const passed = now - this.last;
    const dt = Math.min(0.05, passed / 1000);
    this.last = now;
    const busy = this.animate(dt, now / 1000);
    // Já deslizando, conta o tempo inteiro: com poucos quadros por segundo a câmera chega junto, sem se arrastar.
    const camera = this.film(this.filming === 'glide' ? Math.min(0.3, passed / 1000) : dt, now / 1000);
    this.filming = camera;
    if (busy) {
      this.renderer.shadowMap.needsUpdate = true;
    }
    if (busy || this.dirty) {
      this.dirty = false;
      const start = performance.now();
      this.renderer.render(this.scene, this.camera);
      this.on.frame();
      this.adapt(busy || camera === 'glide' ? passed : 0, performance.now() - start);
    }
    const ambient = !this.calm && !this.light && this.alive();
    if (busy || camera === 'glide') {
      this.later(this.light ? EASY_MS : 0);
    } else if (camera === 'drift' && !document.hidden) {
      this.later(EASY_MS);
    } else if (ambient && !document.hidden) {
      this.later(AMBIENT_MS);
    } else if (ambient || this.view) {
      this.timer = setTimeout(() => this.wake(), 1000);
    }
  }

  private later(ms: number): void {
    if (ms) {
      this.timer = setTimeout(() => this.redraw(), ms);
    } else {
      this.redraw();
    }
  }

  /** Chamas, névoa e o anel da vez continuam se mexendo devagar. */
  private alive(): boolean {
    return this.fires.length > 0 || this.cells.uniforms['uFogPower'].value === 1 || [...this.pieces.values()].some((p) => p.rings.active.visible);
  }

  private animate(dt: number, time: number): boolean {
    let busy = this.effects.update(time, dt);
    for (const p of this.pieces.values()) {
      const next = p.walk[0];
      if (next) {
        const left = p.walk.reduce((sum, v, i) => sum + v.distanceTo(i ? p.walk[i - 1] : p.root.position), 0);
        let step = dt * Math.max(7, left * 3.5);
        p.facing = Math.atan2(next.x - p.root.position.x, next.z - p.root.position.z) || p.facing;
        const gap = p.root.position.distanceTo(next);
        if (gap <= step) {
          p.root.position.copy(next);
          p.walk.shift();
          step = 0;
        } else {
          p.root.position.lerp(next, step / gap);
        }
        p.body.position.y = 0.09 + (p.walk.length ? Math.abs(Math.sin(time * 13)) * 0.09 : 0);
        if (!p.walk.length && !p.act) {
          p.facing = this.toward(p);
        }
        busy = true;
      }
      if (p.body.userData['card']) {
        p.body.rotation.y = this.azimuth;
      } else {
        const turn = wrap(p.facing - p.body.rotation.y);
        if (Math.abs(turn) > 0.01) {
          p.body.rotation.y += this.calm ? turn : turn * Math.min(1, dt * 11);
          busy ||= !this.calm;
        }
      }
      const fall = p.token.defeated && !p.held ? 1 : 0;
      if (p.fall !== fall || p.body.userData['fall'] !== fall) {
        p.fall = this.calm ? fall : clamp(p.fall + Math.sign(fall - p.fall) * dt * 2.6, 0, 1);
        p.body.position.y = 0.09 + p.fall * p.fall * 0.14;
        p.body.userData['fall'] = p.fall;
        busy = true;
      }
      p.body.rotation.x = -p.fall * p.fall * 1.45;
      p.body.position.x = p.body.position.z = 0;
      if (p.hurt > 0) {
        p.hurt = Math.max(0, p.hurt - dt * 2.6);
        p.body.position.x = Math.sin(p.hurt * 38) * 0.09 * p.hurt;
        if (!p.hurt) {
          this.dress(p, false);
        }
        busy = true;
      }
      if (p.act) {
        const t = Math.max(0, time - p.act.start);
        place(pose(p.act, t), p.body, p.arm, p.act.way);
        if (t >= p.act.length) {
          p.act = null;
          p.facing = this.toward(p);
        }
        busy = true;
      }
      if (p.rings.active.visible) {
        (p.rings.active.material as MeshBasicMaterial).opacity = this.calm || this.light ? 0.8 : 0.62 + Math.sin(time * 2.6) * 0.26;
      }
    }
    for (const f of this.fires) {
      f.light.intensity = this.calm || this.light ? f.power : f.power * (0.88 + 0.12 * Math.sin(time * 9 + f.phase) * Math.sin(time * 5.3 + f.phase * 2));
    }
    this.cells.uniforms['uTime'].value = this.calm || this.light ? 0 : time;
    return busy;
  }

  /** Placa fraca: pede o leve; se ainda não bastar, baixa a resolução e depois desliga as sombras, em vez de engasgar. */
  private adapt(gap: number, cost: number): void {
    this.slow = gap > 45 || cost > 45 ? this.slow + 1 : Math.max(0, this.slow - 0.5);
    if (this.slow < 8) {
      return;
    }
    this.slow = 0;
    if (this.level < RATIOS.length - 1) {
      // Pula os degraus que não mudariam nada nesta tela.
      while (this.level < RATIOS.length - 1 && RATIOS[++this.level] >= this.ratio);
      this.rescale();
      this.redraw();
      if (!this.light && this.level > 1) {
        this.on.heavy();
      }
    } else if (this.moon.castShadow) {
      this.moon.castShadow = false;
      this.redraw();
    } else {
      this.weak = true;
    }
  }

  dispose(): void {
    this.closed = true;
    cancelAnimationFrame(this.frame);
    clearTimeout(this.timer);
    this.effects.dispose();
    this.cells.dispose();
    unloadFigures();
    unloadScenery();
    this.renderer.dispose();
    this.renderer.forceContextLoss(); // devolve a memória de vídeo já, sem esperar a coleta de lixo
  }
}

/** Marca transparente sobre o piso. */
function indication(color: string, opacity: number, extra: object = {}): MeshBasicMaterial {
  return new MeshBasicMaterial({ color, transparent: true, opacity, depthWrite: false, ...extra });
}

function flat(geometry: BufferGeometry, color: string, opacity: number): Mesh {
  return new Mesh(geometry.rotateX(-Math.PI / 2), new MeshBasicMaterial({ color, transparent: opacity < 1, opacity, depthWrite: opacity === 1 }));
}

function ringMesh(inner: number, outer: number, color: string, opacity: number): Mesh {
  const m = flat(new RingGeometry(inner, outer, 56), color, opacity);
  m.position.y = 0.03;
  m.visible = false;
  return m;
}

function placement(p: Omit<Prop, 'id'>): Matrix4 {
  return new Matrix4().compose(new Vector3(p.x, 0, p.y), new Quaternion().setFromAxisAngle(DOWN, (p.angle * Math.PI) / 180), new Vector3(1, 1, 1));
}

/** Tira tudo do grupo e libera da placa o que era só dele: modelos em cache e materiais fixos são de todos. */
function empty(group: Group, own: 'nothing' | 'geometry' | 'all'): void {
  for (const child of [...group.children]) {
    group.remove(child);
    if (child instanceof InstancedMesh) {
      child.dispose();
    }
    if (own !== 'nothing') {
      child.traverse((o: Object3D) => {
        if (o instanceof Mesh && !o.userData['shared']) {
          (o.geometry as BufferGeometry).dispose();
          if (own === 'all') {
            (o.material as Surface).map?.dispose();
            (o.material as Material).dispose();
          }
        }
      });
    }
  }
}

const clamp = (n: number, min: number, max: number) => Math.min(max, Math.max(min, n));
const wrap = (a: number) => Math.atan2(Math.sin(a), Math.cos(a));
