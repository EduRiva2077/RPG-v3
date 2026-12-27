import {
  BufferAttribute, BufferGeometry, CanvasTexture, Color, DataTexture, LinearFilter, Material, MeshLambertMaterial, MeshStandardMaterial, NearestFilter,
  RGBAFormat, RepeatWrapping, SRGBColorSpace, Vector2, Vector3,
} from 'three';
import { CellTest } from '../../../core/cells';
import { Terrain } from '../../../core/models';

export const SQUARE_M = 1.5;

export type Surface = MeshStandardMaterial | MeshLambertMaterial;
type Look = Pick<ConstructorParameters<typeof MeshLambertMaterial>[0] & object, 'color' | 'map' | 'bumpMap' | 'bumpScale' | 'vertexColors' | 'side'
  | 'transparent' | 'opacity' | 'emissive' | 'emissiveIntensity'>;

/** Material que recebe luz. O leve calcula uma iluminação mais simples por pixel, sem brilho nem relevo. */
export function surface(light: boolean, look: Look, shine: { roughness: number; metalness?: number }): Surface {
  if (!light) {
    return new MeshStandardMaterial({ ...look, ...shine });
  }
  const { bumpMap, bumpScale, ...plain } = look;
  return new MeshLambertMaterial(plain);
}

/** Meia parede: marca o cômodo sem esconder quem está atrás. */
export const WALL_M = 1.25;

/**
 * Camadas por quadrado (névoa, terreno difícil, rastro do pincel) numa textura que piso, muros e objetos consultam.
 * Assim pintar a névoa troca alguns bytes em vez de refazer a cena.
 */
export class Cells {
  readonly uniforms: Record<string, { value: unknown }>;
  private readonly fog: DataTexture;
  private readonly marks: DataTexture;

  constructor(readonly columns: number, readonly rows: number) {
    this.fog = texture(columns, rows, true);
    this.marks = texture(columns, rows, false);
    this.uniforms = {
      uFog: { value: this.fog }, uMarks: { value: this.marks }, uSpan: { value: new Vector2(columns * SQUARE_M, rows * SQUARE_M) },
      uFogPower: { value: 0 }, uGrid: { value: 1 }, uGridColor: { value: new Color('#f3e6dc') }, uTime: { value: 0 },
    };
  }

  setFog(covered: CellTest | null, opaque: boolean): void {
    this.uniforms['uFogPower'].value = covered ? (opaque ? 1 : 0.68) : 0;
    if (covered) {
      this.fill(this.fog, 0, covered);
    }
  }

  setRough(has: CellTest): void {
    this.fill(this.marks, 0, has);
  }

  setStroke(cells: ReadonlySet<number>, tone: 'light' | 'dark'): void {
    this.fill(this.marks, 1, (n) => tone === 'light' && cells.has(n));
    this.fill(this.marks, 2, (n) => tone === 'dark' && cells.has(n));
  }

  private fill(t: DataTexture, channel: number, has: CellTest): void {
    const data = t.image.data as Uint8Array;
    for (let n = 0; n < this.columns * this.rows; n++) {
      data[n * 4 + channel] = has(n) ? 255 : 0;
    }
    t.needsUpdate = true;
  }

  /** Faz o material respeitar a névoa; no piso, também desenha grid, terreno difícil e pincel. */
  weave<T extends Material>(material: T, floor = false): T {
    material.onBeforeCompile = (shader) => {
      Object.assign(shader.uniforms, this.uniforms);
      shader.vertexShader = shader.vertexShader.replace('#include <common>', '#include <common>\nvarying vec3 vAt;')
        .replace('#include <project_vertex>', `#include <project_vertex>
          vec4 at4 = vec4(transformed, 1.0);
          #ifdef USE_INSTANCING
            at4 = instanceMatrix * at4;
          #endif
          vAt = (modelMatrix * at4).xyz;`);
      shader.fragmentShader = shader.fragmentShader.replace('#include <common>', `#include <common>\n${HEADER}`)
        .replace('#include <opaque_fragment>', `${floor ? FLOOR : ''}${FOG}\n#include <opaque_fragment>`);
    };
    material.customProgramCacheKey = () => (floor ? 'floor' : 'cover');
    return material;
  }

  dispose(): void {
    this.fog.dispose();
    this.marks.dispose();
  }
}

function texture(columns: number, rows: number, soft: boolean): DataTexture {
  const t = new DataTexture(new Uint8Array(columns * rows * 4), columns, rows, RGBAFormat);
  t.magFilter = t.minFilter = soft ? LinearFilter : NearestFilter;
  t.needsUpdate = true;
  return t;
}

const HEADER = `
varying vec3 vAt;
uniform sampler2D uFog; uniform sampler2D uMarks; uniform vec2 uSpan;
uniform float uFogPower; uniform float uGrid; uniform vec3 uGridColor; uniform float uTime;
float mist(vec2 p) {
  vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
  #define R(v) fract(sin(dot(v, vec2(127.1, 311.7))) * 43758.5453)
  return mix(mix(R(i), R(i + vec2(1, 0)), f.x), mix(R(i + vec2(0, 1)), R(i + vec2(1, 1)), f.x), f.y);
}`;

const FLOOR = `
  vec4 marks = texture2D(uMarks, vAt.xz / uSpan);
  vec2 cell = fract(vAt.xz / 1.5);
  if (marks.r > 0.5) {
    float stripe = smoothstep(0.42, 0.5, abs(fract((vAt.x + vAt.z) * 1.1) - 0.5));
    outgoingLight = mix(outgoingLight, vec3(0.75, 0.46, 0.13), 0.16 + 0.3 * stripe);
  }
  vec2 edge = min(cell, 1.0 - cell) * 1.5;
  vec2 wide = max(fwidth(vAt.xz), vec2(0.004));
  float line = 1.0 - min(smoothstep(wide.x * 0.6, wide.x * 1.6, edge.x), smoothstep(wide.y * 0.6, wide.y * 1.6, edge.y));
  outgoingLight = mix(outgoingLight, uGridColor * 0.55, line * uGrid * 0.34);
  outgoingLight = mix(outgoingLight, vec3(0.86, 0.6, 0.36), marks.g * 0.5);
  outgoingLight = mix(outgoingLight, vec3(0.01), marks.b * 0.8);
`;

/** A transição fica do lado revelado: nenhum pedaço de quadrado coberto aparece para os jogadores. */
const FOG = `
  float veil = smoothstep(0.0, 0.5, texture2D(uFog, vAt.xz / uSpan).r) * uFogPower;
  if (veil > 0.0) {
    float cloud = mist(vAt.xz * 0.5 + uTime * 0.06) * 0.6 + mist(vAt.xz * 1.3 - uTime * 0.04) * 0.4;
    outgoingLight = mix(outgoingLight, vec3(0.014, 0.010, 0.014) + vec3(0.030, 0.022, 0.034) * cloud, veil);
  }
`;

/** Um bloco por quadrado de parede, só com as faces que aparecem. */
export function wallGeometry(has: CellTest, columns: number, rows: number): BufferGeometry | null {
  const position: number[] = [];
  const normal: number[] = [];
  const uv: number[] = [];
  const s = SQUARE_M;
  const face = (corners: number[][], n: number[], width: number, height: number, u0: number) => {
    for (const i of [0, 1, 2, 0, 2, 3]) {
      position.push(...corners[i]);
      normal.push(...n);
      uv.push((u0 + (i === 1 || i === 2 ? width : 0)) / 3, (i > 1 ? height : 0) / 1.7);
    }
  };
  const wall = (c: number, r: number) => c >= 0 && r >= 0 && c < columns && r < rows && has(r * columns + c);
  for (let r = 0; r < rows; r++) {
    for (let c = 0; c < columns; c++) {
      if (!wall(c, r)) {
        continue;
      }
      const [x0, x1, z0, z1, h] = [c * s, (c + 1) * s, r * s, (r + 1) * s, WALL_M];
      face([[x0, h, z1], [x1, h, z1], [x1, h, z0], [x0, h, z0]], [0, 1, 0], s, s, x0);
      if (!wall(c, r + 1)) { face([[x0, 0, z1], [x1, 0, z1], [x1, h, z1], [x0, h, z1]], [0, 0, 1], s, h, x0); }
      if (!wall(c, r - 1)) { face([[x1, 0, z0], [x0, 0, z0], [x0, h, z0], [x1, h, z0]], [0, 0, -1], s, h, x0); }
      if (!wall(c + 1, r)) { face([[x1, 0, z1], [x1, 0, z0], [x1, h, z0], [x1, h, z1]], [1, 0, 0], s, h, z0); }
      if (!wall(c - 1, r)) { face([[x0, 0, z0], [x0, 0, z1], [x0, h, z1], [x0, h, z0]], [-1, 0, 0], s, h, z0); }
    }
  }
  if (!position.length) {
    return null;
  }
  const g = new BufferGeometry();
  g.setAttribute('position', new BufferAttribute(new Float32Array(position), 3));
  g.setAttribute('normal', new BufferAttribute(new Float32Array(normal), 3));
  g.setAttribute('uv', new BufferAttribute(new Float32Array(uv), 2));
  return g;
}

/** Fiadas de pedra; a cor segue o piso da cena. */
export function wallMaterial(terrain: Terrain, light: boolean): Surface {
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = 256;
  const ctx = canvas.getContext('2d')!;
  ctx.fillStyle = '#5d5d5d';
  ctx.fillRect(0, 0, 256, 256);
  const courses = 6;
  const h = 256 / courses;
  for (let row = 0; row < courses; row++) {
    for (let i = 0; i < 4; i++) {
      const light = 150 + ((row * 37 + i * 61) % 60);
      ctx.fillStyle = `rgb(${light} ${light} ${light})`;
      const x = i * 64 + (row % 2) * 32;
      for (const shift of [0, -256]) {
        ctx.beginPath();
        ctx.roundRect(x + shift + 2, row * h + 2, 60, h - 4, 5);
        ctx.fill();
      }
    }
  }
  const map = new CanvasTexture(canvas);
  map.wrapS = map.wrapT = RepeatWrapping;
  map.colorSpace = SRGBColorSpace;
  map.anisotropy = 4;
  const color = { STONE: '#8c8590', FOREST: '#7c8570', PARCHMENT: '#c4a67c' }[terrain];
  return surface(light, { map, bumpMap: map, bumpScale: 1.5, color }, { roughness: 0.95 });
}

/** Pontos ao longo do caminho, a cada passo; usados para desenhar o rastro do movimento. */
export function dots(path: { x: number; y: number }[], step: number): Vector3[] {
  const out: Vector3[] = [];
  let carry = step;
  for (let i = 1; i < path.length; i++) {
    const [a, b] = [path[i - 1], path[i]];
    const length = Math.hypot(b.x - a.x, b.y - a.y);
    for (; carry <= length; carry += step) {
      out.push(new Vector3(a.x + ((b.x - a.x) * carry) / length, 0.05, a.y + ((b.y - a.y) * carry) / length));
    }
    carry -= length;
  }
  return out;
}
