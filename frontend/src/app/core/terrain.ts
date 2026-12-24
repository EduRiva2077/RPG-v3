import { Terrain } from './models';

const SQUARE_M = 1.5;

/** Desenha um piso para cenas sem imagem de mapa. A mesma cena gera sempre o mesmo desenho. */
export function paintTerrain(terrain: Terrain, widthM: number, heightM: number): string {
  const cols = Math.ceil(widthM / SQUARE_M);
  const rows = Math.ceil(heightM / SQUARE_M);
  const cell = Math.max(12, Math.min(48, Math.floor(3600 / Math.max(cols, rows))));
  const canvas = document.createElement('canvas');
  canvas.width = Math.round((widthM / SQUARE_M) * cell);
  canvas.height = Math.round((heightM / SQUARE_M) * cell);
  const ctx = canvas.getContext('2d');
  if (!ctx) {
    return '';
  }
  const random = seeded(cols * 7919 + rows * 104729);
  ({ STONE: stone, FOREST: forest, PARCHMENT: parchment })[terrain](ctx, cols, rows, cell, random);
  vignette(ctx, terrain === 'PARCHMENT' ? '#4a2c1488' : '#050304b0');
  return canvas.toDataURL('image/jpeg', 0.86);
}

type Painter = (ctx: CanvasRenderingContext2D, cols: number, rows: number, cell: number, random: () => number) => void;

const stone: Painter = (ctx, cols, rows, cell, random) => {
  ctx.fillStyle = '#1f1b1f';
  ctx.fillRect(0, 0, ctx.canvas.width, ctx.canvas.height);
  for (let row = 0; row < rows; row++) {
    for (let col = 0; col < cols; ) {
      const span = random() < 0.28 && col + 1 < cols ? 2 : 1;
      const light = 25 + random() * 7;
      const inset = cell * 0.035;
      const x = col * cell + inset;
      const y = row * cell + inset;
      const w = span * cell - inset * 2;
      const h = cell - inset * 2;
      ctx.fillStyle = `hsl(${335 + random() * 25} 5% ${light}%)`;
      ctx.beginPath();
      ctx.roundRect(x, y, w, h, cell * (0.05 + random() * 0.09));
      ctx.fill();
      ctx.strokeStyle = `hsl(340 6% ${light + 6}% / .5)`;
      ctx.lineWidth = cell * 0.025;
      ctx.beginPath();
      ctx.moveTo(x + cell * 0.1, y + ctx.lineWidth);
      ctx.lineTo(x + w - cell * 0.1, y + ctx.lineWidth);
      ctx.stroke();
      if (random() < 0.16) {
        ctx.strokeStyle = '#17131766';
        ctx.beginPath();
        let cx = x + w * random();
        let cy = y;
        ctx.moveTo(cx, cy);
        while (cy < y + h) {
          cx = Math.max(x, Math.min(x + w, cx + (random() - 0.5) * cell * 0.35));
          cy = Math.min(y + h, cy + cell * (0.12 + random() * 0.2));
          ctx.lineTo(cx, cy);
        }
        ctx.stroke();
      }
      col += span;
    }
  }
  blotches(ctx, cell, random, cols * rows * 0.05, ['#4a5a3a22', '#0d090b40', '#5e1f2a20'], 2.6);
};

const forest: Painter = (ctx, cols, rows, cell, random) => {
  ctx.fillStyle = '#2a3524';
  ctx.fillRect(0, 0, ctx.canvas.width, ctx.canvas.height);
  blotches(ctx, cell, random, cols * rows * 0.5, ['#364429aa', '#202b1eaa', '#3f4a2c80', '#3a332480'], 1.8);
  for (let i = 0; i < cols * rows * 7; i++) {
    const x = random() * ctx.canvas.width;
    const y = random() * ctx.canvas.height;
    ctx.strokeStyle = `hsl(${78 + random() * 35} 24% ${20 + random() * 18}% / .7)`;
    ctx.lineWidth = cell * 0.03;
    ctx.beginPath();
    ctx.moveTo(x, y);
    ctx.lineTo(x + (random() - 0.5) * cell * 0.14, y - cell * (0.08 + random() * 0.14));
    ctx.stroke();
  }
  for (let i = 0; i < cols * rows * 0.06; i++) {
    ctx.fillStyle = `hsl(40 5% ${32 + random() * 12}%)`;
    ctx.beginPath();
    ctx.ellipse(random() * ctx.canvas.width, random() * ctx.canvas.height,
      cell * (0.06 + random() * 0.14), cell * (0.05 + random() * 0.08), random() * 3, 0, Math.PI * 2);
    ctx.fill();
  }
};

const parchment: Painter = (ctx, cols, rows, cell, random) => {
  ctx.fillStyle = '#c3a878';
  ctx.fillRect(0, 0, ctx.canvas.width, ctx.canvas.height);
  blotches(ctx, cell, random, cols * rows * 0.25, ['#d2ba8c60', '#a98a5a40', '#b8996850'], 3);
};

function blotches(
  ctx: CanvasRenderingContext2D, cell: number, random: () => number, count: number, colors: string[], size: number,
): void {
  for (let i = 0; i < count; i++) {
    const x = random() * ctx.canvas.width;
    const y = random() * ctx.canvas.height;
    const r = cell * size * (0.4 + random() * 0.8);
    const color = colors[Math.floor(random() * colors.length)];
    const fill = ctx.createRadialGradient(x, y, 0, x, y, r);
    fill.addColorStop(0, color);
    fill.addColorStop(1, color.slice(0, 7) + '00');
    ctx.fillStyle = fill;
    ctx.fillRect(x - r, y - r, r * 2, r * 2);
  }
}

function vignette(ctx: CanvasRenderingContext2D, color: string): void {
  const { width: w, height: h } = ctx.canvas;
  const fill = ctx.createRadialGradient(w / 2, h / 2, Math.min(w, h) * 0.35, w / 2, h / 2, Math.hypot(w, h) * 0.55);
  fill.addColorStop(0, color.slice(0, 7) + '00');
  fill.addColorStop(1, color);
  ctx.fillStyle = fill;
  ctx.fillRect(0, 0, w, h);
}

function seeded(seed: number): () => number {
  let state = seed >>> 0;
  return () => {
    state = (state + 0x6d2b79f5) >>> 0;
    let t = state;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
