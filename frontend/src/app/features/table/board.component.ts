import {
  ChangeDetectionStrategy, Component, ElementRef, afterNextRender, computed, inject, input, output, signal, DestroyRef,
} from '@angular/core';
import { assetUrl } from '../../core/api';
import { iconPath } from '../../core/icons';
import { BoardToken, MovePreview, Terrain } from '../../core/models';
import { paintTerrain } from '../../core/terrain';

/** Unidades do desenho por metro. */
const U = 40;
const DRAG_THRESHOLD_PX = 5;

export interface TokenDrag {
  tokenId: string;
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

  readonly selected = output<string | null>();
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

  readonly fit = computed(() => {
    const { w, h } = this.size();
    // Espaço das barras: elas quebram em mais linhas em telas estreitas (ver table.page.scss).
    const top = !this.interactive() || w > 1200 ? 76 : w > 960 ? 134 : 186;
    const bottom = this.interactive() ? 96 : 28;
    const k = Math.max(0.02, Math.min((w - 40) / this.w(), (h - top - bottom) / this.h()));
    return { k, x: (w - this.w() * k) / 2, y: top + (h - top - bottom - this.h() * k) / 2 };
  });
  readonly view = computed(() => (this.interactive() && this.camera()) || this.fit());
  readonly transform = computed(() => {
    const { x, y, k } = this.view();
    return `translate(${x} ${y}) scale(${k})`;
  });
  readonly labelScale = computed(() => Math.max(1, 1 / this.view().k));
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
        ].filter(Boolean)
      : [];
    return {
      x, y, lines,
      fromX: token.x * U, fromY: token.y * U,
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
    if (this.grab) {
      this.grab = null;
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
    const id = (e.target as Element).closest('[data-token]')?.getAttribute('data-token');
    const token = e.button === 0 && id ? this.tokens().find((t) => t.id === id) : null;
    if (token) {
      const at = this.toMeters(p.x, p.y);
      this.grab = { id: token.id, dx: token.x - at.x, dy: token.y - at.y, startX: p.x, startY: p.y };
      this.selected.emit(token.id);
    }
  }

  onMove(e: PointerEvent): void {
    const before = this.pointers.get(e.pointerId);
    if (!before) {
      return;
    }
    const p = this.local(e);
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
      if (this.panned || Math.hypot(p.x - before.x, p.y - before.y) > 2) {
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
    if (e.type === 'pointercancel') {
      this.cancelDrag();
    } else if (drag) {
      this.dropped.emit(drag);
    } else if (!this.grab && !this.panned && this.pointers.size === 0) {
      this.selected.emit(null);
    }
    this.grab = null;
    this.drag.set(null);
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
    return `${t.name}${hp}${t.hidden ? ', oculto' : ''}${t.defeated ? ', caído' : ''}`;
  }
}

const format = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });
const m = (meters: number): string => format.format(meters);
