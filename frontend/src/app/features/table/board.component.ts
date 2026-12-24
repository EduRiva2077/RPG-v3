import {
  ChangeDetectionStrategy, Component, ElementRef, afterNextRender, computed, inject, input, output, signal, DestroyRef,
} from '@angular/core';
import { assetUrl } from '../../core/api';
import { iconPath } from '../../core/icons';
import { cellsPath, decodeCells } from '../../core/cells';
import { Area, BoardToken, MovePreview, Terrain } from '../../core/models';
import { paintTerrain } from '../../core/terrain';

/** Unidades do desenho por metro. */
const U = 40;
const DRAG_THRESHOLD_PX = 5;
const SQUARE_M = 1.5;

export interface TokenDrag {
  tokenId: string;
  x: number;
  y: number;
}

export interface Insets {
  top: number;
  right: number;
  bottom: number;
  left: number;
}

/** Pincel de quadrados: side é o lado em quadrados e tone só muda a cor do rastro. */
export interface Brush {
  side: number;
  tone: 'light' | 'dark';
}

/** Onde o Mestre clicou enquanto escolhia o alvo de uma ação. */
export interface Aim {
  tokenId: string | null;
  x: number;
  y: number;
}

/**
 * O mapa: desenha a cena e traduz gestos em intenções. Não decide se um movimento vale;
 * emite dragging/dropped e desenha a resposta do backend recebida em preview.
 */
@Component({
  selector: 'tebm-board',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './board.component.html',
  styleUrl: './board.component.scss',
})
export class BoardComponent {
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;

  readonly widthM = input.required<number>();
  readonly heightM = input.required<number>();
  readonly terrain = input.required<Terrain>();
  readonly mapAssetId = input<string | null>(null);
  readonly gridEnabled = input(true);
  readonly tokens = input.required<BoardToken[]>();
  readonly activeId = input<string | null>(null);
  readonly selectedId = input<string | null>(null);
  readonly preview = input<MovePreview | null>(null);
  /** false na tela dos jogadores: sem arrasto, sempre enquadrado. */
  readonly interactive = input(true);

  /** Área livre para enquadrar o mapa; null usa o espaço das barras da mesa. */
  readonly insets = input<Insets | null>(null);
  readonly labelSize = input(1);

  readonly fogEnabled = input(false);
  readonly revealed = input('');
  readonly difficult = input('');
  readonly brush = input<Brush | null>(null);
  /** true enquanto uma ação espera um alvo ou ponto no mapa. */
  readonly aiming = input(false);
  readonly area = input<Area | null>(null);
  readonly targets = input<string[]>([]);

  readonly selected = output<string | null>();
  readonly aimed = output<Aim>();
  readonly hovered = output<Aim>();
  readonly painted = output<number[]>();
  readonly dragging = output<TokenDrag>();
  readonly dropped = output<TokenDrag>();
  readonly cancelled = output<void>();

  readonly drag = signal<TokenDrag | null>(null);
  private readonly size = signal({ w: 0, h: 0 });
  private readonly camera = signal<{ x: number; y: number; k: number } | null>(null);

  readonly w = computed(() => this.widthM() * U);
  readonly h = computed(() => this.heightM() * U);
  readonly background = computed(() => {
    const map = this.mapAssetId();
    return map ? assetUrl(map) : paintTerrain(this.terrain(), this.widthM(), this.heightM());
  });

  readonly columns = computed(() => Math.ceil(this.widthM() / SQUARE_M - 0.001));
  readonly rows = computed(() => Math.ceil(this.heightM() / SQUARE_M - 0.001));
  readonly fog = computed(() => {
    if (!this.fogEnabled()) {
      return '';
    }
    const revealed = decodeCells(this.revealed());
    return cellsPath((n) => !revealed(n), this.columns(), this.rows(), SQUARE_M * U);
  });
  readonly rough = computed(() =>
    this.difficult() ? cellsPath(decodeCells(this.difficult()), this.columns(), this.rows(), SQUARE_M * U) : '');
  private readonly stroke = signal<ReadonlySet<number>>(new Set());
  readonly strokePath = computed(() => {
    const cells = this.stroke();
    return cells.size ? cellsPath((n) => cells.has(n), this.columns(), this.rows(), SQUARE_M * U) : '';
  });

  readonly fit = computed(() => {
    const { w, h } = this.size();
    // Espaço das barras: elas quebram em mais linhas em telas estreitas (ver table.page.scss).
    const free = this.insets()
      ?? { top: w > 1200 ? 76 : w > 960 ? 134 : 186, bottom: 96, left: 20, right: 20 };
    const width = w - free.left - free.right;
    const height = h - free.top - free.bottom;
    const k = Math.max(0.02, Math.min(width / this.w(), height / this.h()));
    return { k, x: free.left + (width - this.w() * k) / 2, y: free.top + (height - this.h() * k) / 2 };
  });
  readonly view = computed(() => (this.interactive() && this.camera()) || this.fit());
  readonly transform = computed(() => {
    const { x, y, k } = this.view();
    return `translate(${x} ${y}) scale(${k})`;
  });
  readonly labelScale = computed(() => Math.max(1, this.labelSize() / this.view().k));
  readonly moved = computed(() => this.camera() !== null);

  readonly pieces = computed(() => {
    // Caídos embaixo, selecionado em cima.
    const order = (t: BoardToken) => (t.id === this.selectedId() ? 2 : t.defeated ? 0 : 1);
    return [...this.tokens()].sort((a, b) => order(a) - order(b)).map((t) => {
      const r = (t.spaceM * U) / 2 - 3;
      const share = t.maxHitPoints ? (t.hitPoints ?? 0) / t.maxHitPoints : 1;
      const ring = 2 * Math.PI * r;
      return {
        t, r, x: t.x * U, y: t.y * U,
        image: t.imageAssetId ? assetUrl(t.imageAssetId) : null,
        icon: iconPath(t.icon),
        iconTransform: `scale(${r / 17}) translate(-12 -12)`,
        life: `${ring * share} ${ring}`,
        conditions: t.conditions.map((c) => c.label).join(' · '),
        label: this.describe(t),
      };
    });
  });

  readonly areaShape = computed(() => {
    const a = this.area();
    if (!a) {
      return null;
    }
    const s = a.sizeM * U;
    const path = {
      SPHERE: `M${-s} 0a${s} ${s} 0 1 0 ${2 * s} 0a${s} ${s} 0 1 0 ${-2 * s} 0z`,
      CYLINDER: `M${-s} 0a${s} ${s} 0 1 0 ${2 * s} 0a${s} ${s} 0 1 0 ${-2 * s} 0z`,
      CUBE: `M${-s / 2} ${-s / 2}h${s}v${s}h${-s}z`,
      CONE: `M0 0L${s} ${-s / 2}L${s} ${s / 2}z`,
      LINE: `M0 ${-0.75 * U}h${s}v${1.5 * U}h${-s}z`,
    }[a.shape];
    return { path, transform: `translate(${a.x * U} ${a.y * U}) rotate(${a.angle})` };
  });

  /** Fantasma, linha e medida durante o arrasto. */
  readonly ghost = computed(() => {
    const drag = this.drag();
    const token = drag && this.tokens().find((t) => t.id === drag.tokenId);
    if (!drag || !token) {
      return null;
    }
    const p = this.preview();
    const x = (p?.x ?? drag.x) * U;
    const y = (p?.y ?? drag.y) * U;
    const lines = p
      ? [
          p.limited ? `${m(p.usedM)} / ${m(p.speedM)} m` : `${m(p.distanceM)} m`,
          p.reason ?? (p.limited ? `${m(p.remainingM)} m restantes` : ''),
          p.costM > p.distanceM ? `Terreno custa ${m(p.costM)} m` : '',
          ...p.warnings,
        ].filter(Boolean)
      : [];
    return {
      x, y, lines,
      line: (p?.path.length ? p.path : [token, drag]).map((q) => `${q.x * U},${q.y * U}`).join(' '),
      danger: !!p?.warnings.length,
      r: (token.spaceM * U) / 2 - 3,
      blocked: p ? !p.allowed : false,
      labelK: 1 / this.view().k,
      labelW: Math.max(...lines.map((l) => l.length), 0) * 8.2 + 24,
      labelH: lines.length * 20 + 12,
    };
  });

  private readonly pointers = new Map<number, { x: number; y: number }>();
  private grab: { id: string; dx: number; dy: number; startX: number; startY: number } | null = null;
  private panned = false;
  private painting: { x: number; y: number } | null = null;

  constructor() {
    const destroyRef = inject(DestroyRef);
    afterNextRender(() => {
      const observer = new ResizeObserver(() =>
        this.size.set({ w: this.host.clientWidth, h: this.host.clientHeight }));
      observer.observe(this.host);
      destroyRef.onDestroy(() => observer.disconnect());
    });
  }

  /** Centro do que está visível, em metros: é onde um token novo aparece. */
  center(): { x: number; y: number } {
    const { w, h } = this.size();
    return this.toMeters(w / 2, h / 2);
  }

  recenter(): void {
    this.camera.set(null);
  }

  zoom(factor: number, atX = this.size().w / 2, atY = this.size().h / 2): void {
    const v = this.view();
    const k = Math.min(6, Math.max(this.fit().k * 0.5, v.k * factor));
    this.camera.set({ k, x: atX - ((atX - v.x) * k) / v.k, y: atY - ((atY - v.y) * k) / v.k });
  }

  cancelDrag(): void {
    this.painting = null;
    this.stroke.set(new Set());
    if (this.grab) {
      this.grab = null;
      this.panned = true; // soltar o botão depois de cancelar não é um clique no vazio
      this.drag.set(null);
      this.cancelled.emit();
    }
  }

  onWheel(e: WheelEvent): void {
    if (!this.interactive()) {
      return;
    }
    e.preventDefault();
    const p = this.local(e);
    this.zoom(Math.exp(-e.deltaY * (e.deltaMode === 1 ? 0.05 : 0.0015)), p.x, p.y);
  }

  onDown(e: PointerEvent): void {
    if (!this.interactive() || e.button > 1) {
      return;
    }
    const p = this.local(e);
    (e.currentTarget as Element).setPointerCapture(e.pointerId);
    this.pointers.set(e.pointerId, p);
    this.panned = false;
    if (this.pointers.size > 1) {
      this.cancelDrag();
      return;
    }
    if (this.brush() && e.button === 0) {
      this.painting = this.toMeters(p.x, p.y);
      this.dab(this.painting);
      return;
    }
    const id = this.tokenAt(e);
    const token = e.button === 0 && id && !this.aiming() ? this.tokens().find((t) => t.id === id) : null;
    if (token) {
      const at = this.toMeters(p.x, p.y);
      this.grab = { id: token.id, dx: token.x - at.x, dy: token.y - at.y, startX: p.x, startY: p.y };
      this.selected.emit(token.id);
    }
  }

  onMove(e: PointerEvent): void {
    const before = this.pointers.get(e.pointerId);
    const p = this.local(e);
    if (!before) {
      if (this.aiming()) {
        this.hovered.emit({ tokenId: this.tokenAt(e), ...this.toMeters(p.x, p.y) });
      }
      return;
    }
    if (this.painting) {
      // Preenche o caminho entre dois eventos: o mouse anda mais rápido que os quadrados.
      const to = this.toMeters(p.x, p.y);
      const from = this.painting;
      const steps = Math.ceil(Math.hypot(to.x - from.x, to.y - from.y) / (SQUARE_M / 2)) || 1;
      for (let i = 1; i <= steps; i++) {
        this.dab({ x: from.x + ((to.x - from.x) * i) / steps, y: from.y + ((to.y - from.y) * i) / steps });
      }
      this.painting = to;
      return;
    }
    if (this.grab) {
      if (this.drag() || Math.hypot(p.x - this.grab.startX, p.y - this.grab.startY) > DRAG_THRESHOLD_PX) {
        const at = this.toMeters(p.x, p.y);
        const drag = { tokenId: this.grab.id, x: at.x + this.grab.dx, y: at.y + this.grab.dy };
        this.drag.set(drag);
        this.dragging.emit(drag);
      }
      return;
    }
    if (this.pointers.size === 1) {
      if (this.panned || Math.hypot(p.x - before.x, p.y - before.y) > (this.aiming() ? DRAG_THRESHOLD_PX : 2)) {
        this.panned = true;
        this.pan(p.x - before.x, p.y - before.y);
        this.pointers.set(e.pointerId, p);
      }
      return;
    }
    // Pinça
    const other = [...this.pointers].find(([id]) => id !== e.pointerId)![1];
    this.panned = true;
    this.pan((p.x - before.x) / 2, (p.y - before.y) / 2);
    this.zoom(
      Math.hypot(p.x - other.x, p.y - other.y) / Math.max(1, Math.hypot(before.x - other.x, before.y - other.y)),
      (p.x + other.x) / 2, (p.y + other.y) / 2);
    this.pointers.set(e.pointerId, p);
  }

  onUp(e: PointerEvent): void {
    if (!this.pointers.delete(e.pointerId)) {
      return;
    }
    const drag = this.drag();
    if (this.painting) {
      const cells = [...this.stroke()];
      this.painting = null;
      this.stroke.set(new Set());
      if (e.type !== 'pointercancel' && cells.length) {
        this.painted.emit(cells);
      }
    } else if (this.aiming() && !this.panned && e.type !== 'pointercancel' && this.pointers.size === 0) {
      const p = this.local(e);
      this.aimed.emit({ tokenId: this.tokenAt(e), ...this.toMeters(p.x, p.y) });
    } else if (e.type === 'pointercancel') {
      this.cancelDrag();
    } else if (drag) {
      this.dropped.emit(drag);
    } else if (!this.grab && !this.panned && this.pointers.size === 0) {
      this.selected.emit(null);
    }
    this.grab = null;
    this.drag.set(null);
  }

  /** A captura do ponteiro troca o alvo do evento para o SVG; por isso o ponto é consultado de novo. */
  private tokenAt(e: PointerEvent): string | null {
    return document.elementFromPoint(e.clientX, e.clientY)?.closest('[data-token]')?.getAttribute('data-token') ?? null;
  }

  private dab(at: { x: number; y: number }): void {
    const side = this.brush()?.side ?? 1;
    const column = Math.floor(at.x / SQUARE_M - (side - 1) / 2);
    const row = Math.floor(at.y / SQUARE_M - (side - 1) / 2);
    const cells = new Set(this.stroke());
    for (let r = Math.max(0, row); r < Math.min(this.rows(), row + side); r++) {
      for (let c = Math.max(0, column); c < Math.min(this.columns(), column + side); c++) {
        cells.add(r * this.columns() + c);
      }
    }
    this.stroke.set(cells);
  }

  private pan(dx: number, dy: number): void {
    const v = this.view();
    this.camera.set({ k: v.k, x: v.x + dx, y: v.y + dy });
  }

  private local(e: MouseEvent): { x: number; y: number } {
    const box = this.host.getBoundingClientRect();
    return { x: e.clientX - box.left, y: e.clientY - box.top };
  }

  private toMeters(px: number, py: number): { x: number; y: number } {
    const { x, y, k } = this.view();
    return { x: (px - x) / k / U, y: (py - y) / k / U };
  }

  private describe(t: BoardToken): string {
    const hp = t.hitPoints === null ? '' : `, ${t.hitPoints} de ${t.maxHitPoints} PV`;
    return `${t.name}${hp}${t.hidden ? ', oculto' : ''}${t.defeated ? ', derrotado' : ''}`;
  }
}

const format = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });
const m = (meters: number): string => format.format(meters);
