import {
  ApplicationRef,
  ChangeDetectionStrategy, Component, DestroyRef, ElementRef, NgZone, afterNextRender, computed, effect, inject, input, output, signal,
  untracked, viewChild,
} from '@angular/core';
import { assetUrl } from '../../core/api';
import { iconPath } from '../../core/icons';
import { cellsPath, decodeCells } from '../../core/cells';
import { Appearance, Area, BoardToken, Cue, MovePreview, PlayerView, Prop, Terrain } from '../../core/models';
import { paintTerrain } from '../../core/terrain';
import { BoardView } from '../../core/view';
import type { Stage } from './stage/stage';
import { timing } from './stage/timing';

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

/** Objeto na mão do Mestre, pronto para ser colocado. */
export interface Placing {
  type: string;
  angle: number;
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
 * O desenho é 3D (stage/, carregado sob demanda) ou o SVG visto de cima, que também cobre quem não tem WebGL.
 */
@Component({
  selector: 'tebm-board',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './board.component.html',
  styleUrl: './board.component.scss',
  host: {
    '(wheel)': 'onWheel($event)', '(pointerdown)': 'onDown($event)',
    '(pointerup)': 'onUp($event)', '(pointercancel)': 'onUp($event)', '(contextmenu)': '(interactive() || filmed()) && $event.preventDefault()',
    '[class.interactive]': 'interactive()', '[class.filmed]': 'filmed()', '[class.aiming]': 'aiming() || !!brush() || !!placing()',
  },
})
export class BoardComponent {
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  private readonly zone = inject(NgZone);
  private readonly app = inject(ApplicationRef);
  private readonly boardView = inject(BoardView);
  /** Trocar a qualidade refaz o canvas: a suavização de bordas só é escolhida ao criá-lo. */
  readonly light = this.boardView.light;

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

  /** Na tela dos jogadores, a câmera se dirige sozinha conforme isto; o mouse só gira e aproxima. */
  readonly cinematic = input<PlayerView | null>(null);

  /** Área livre para enquadrar o mapa; null usa o espaço das barras da mesa. */
  readonly insets = input<Insets | null>(null);
  readonly labelSize = input(1);

  readonly fogEnabled = input(false);
  readonly revealed = input('');
  readonly difficult = input('');
  readonly walls = input('');
  readonly props = input<Prop[]>([]);
  readonly selectedPropId = input<string | null>(null);
  /** true na montagem do cenário: objetos podem ser escolhidos e arrastados. */
  readonly editingProps = input(false);
  readonly placing = input<Placing | null>(null);
  readonly brush = input<Brush | null>(null);
  /** true enquanto uma ação espera um alvo ou ponto no mapa. */
  readonly aiming = input(false);
  readonly area = input<Area | null>(null);
  readonly targets = input<string[]>([]);
  /** O último golpe ou magia; o 3D encena cada um uma vez. */
  readonly cue = input<Cue | null>(null);
  /** Raça, classe e equipamento de quem tem ficha, para a miniatura em 3D. */
  readonly looks = input<Record<string, Appearance>>({});

  readonly selected = output<string | null>();
  readonly aimed = output<Aim>();
  readonly hovered = output<Aim>();
  readonly painted = output<number[]>();
  readonly dragging = output<TokenDrag>();
  readonly dropped = output<TokenDrag>();
  readonly cancelled = output<void>();
  readonly propPicked = output<string | null>();
  readonly propMoved = output<{ id: string; x: number; y: number }>();
  readonly propPlaced = output<{ x: number; y: number }>();

  readonly drag = signal<TokenDrag | null>(null);
  /** Objeto em arrasto ou, com um tipo na mão, a posição sob o cursor. */
  readonly propGhost = signal<Omit<Prop, 'id'> | null>(null);
  readonly floats = signal<{ key: number; tokenId: string; text: string; heal: boolean }[]>([]);
  private readonly failed = signal(false);
  readonly solid = computed(() => this.boardView.solid() && !this.failed());
  readonly filmed = computed(() => !!this.cinematic() && this.solid());
  private readonly canvas = viewChild<ElementRef<HTMLCanvasElement>>('canvas');
  private readonly overlay = viewChild<ElementRef<HTMLElement>>('overlay');
  private readonly stage = signal<Stage | null>(null);
  private readonly turned = signal(false);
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
  readonly wallPath = computed(() =>
    this.walls() ? cellsPath(decodeCells(this.walls()), this.columns(), this.rows(), SQUARE_M * U) : '');
  readonly flatProps = computed(() => {
    const ghost = this.propGhost();
    const all: Omit<Prop, 'id'>[] = ghost ? [...this.props(), ghost] : this.props();
    return all.map((p) => ({ ...p, id: (p as Prop).id ?? null, ...flatLook(p), transform: `translate(${p.x * U} ${p.y * U}) rotate(${p.angle})` }));
  });
  private readonly stroke = signal<ReadonlySet<number>>(new Set());
  readonly strokePath = computed(() => {
    const cells = this.stroke();
    return cells.size ? cellsPath((n) => cells.has(n), this.columns(), this.rows(), SQUARE_M * U) : '';
  });

  /** Espaço das barras: elas quebram em mais linhas em telas estreitas (ver table.page.scss). */
  private readonly free = computed<Insets>(() => {
    const { w } = this.size();
    return this.insets() ?? { top: w > 1200 ? 76 : w > 960 ? 134 : 186, bottom: 96, left: 20, right: 20 };
  });
  readonly fit = computed(() => {
    const { w, h } = this.size();
    const free = this.free();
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
  readonly moved = computed(() => (this.solid() ? this.turned() : this.camera() !== null));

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
      path: p?.path.length ? p.path : [token, drag],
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
  private grab: { id: string; prop?: Prop; dx: number; dy: number; startX: number; startY: number } | null = null;
  private orbiting = false;
  private pinch = 0;
  private readonly hitPoints = new Map<string, number>();
  private floatKey = 0;
  private impactAt = 0;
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
    // Fora do Angular: passar o mouse sobre o mapa ou girar a câmera não muda nenhum texto da página.
    this.zone.runOutsideAngular(() => this.host.addEventListener('pointermove', (e) => {
      const idle = this.pointers.has(e.pointerId) ? this.orbiting : !this.aiming() && !this.placing();
      if (idle) {
        this.onMove(e);
      } else {
        this.zone.run(() => this.onMove(e));
      }
    }));
    this.raise(destroyRef);
    // Dano e cura sobem da miniatura.
    effect(() => {
      const fresh: { key: number; tokenId: string; text: string; heal: boolean }[] = [];
      for (const t of this.tokens()) {
        const before = this.hitPoints.get(t.id);
        if (t.hitPoints !== null) {
          this.hitPoints.set(t.id, t.hitPoints);
          if (before !== undefined && before !== t.hitPoints) {
            fresh.push({ key: ++this.floatKey, tokenId: t.id, text: signed(t.hitPoints - before), heal: t.hitPoints > before });
          }
        }
      }
      if (fresh.length) {
        const wait = Math.max(0, this.impactAt - performance.now());
        const show = () => this.floats.update((f) => [...f, ...fresh]);
        if (wait) {
          setTimeout(show, wait);
        } else {
          untracked(show);
        }
        setTimeout(() => this.floats.update((f) => f.filter((x) => !fresh.includes(x))), wait + 1500);
      }
    });
    // Sem tipo na mão, o fantasma do objeto some.
    effect(() => {
      const type = this.placing();
      untracked(() => this.propGhost.update((g) => (g && type ? { ...g, ...type } : null)));
    });
  }

  /** Liga o estado da mesa ao palco 3D; cada efeito reenvia só o que mudou. */
  private raise(destroyRef: DestroyRef): void {
    effect((onCleanup) => {
      const canvas = this.canvas()?.nativeElement;
      if (!canvas) {
        return;
      }
      let gone = false;
      let made: Stage | null = null;
      onCleanup(() => {
        gone = true;
        made?.dispose();
        this.stage.set(null);
      });
      void this.zone.runOutsideAngular(async () => {
        try {
          const { Stage } = await import('./stage/stage');
          if (!gone) {
            made = new Stage(canvas, untracked(this.light), {
              frame: () => this.place(), lost: () => this.zone.run(() => this.failed.set(true)), heavy: () => this.zone.run(() => this.boardView.ease()),
            });
            this.zone.run(() => this.stage.set(made));
          }
        } catch (e) {
          console.warn('Tabuleiro 3D indisponível, usando a vista de cima.', e);
          this.zone.run(() => this.failed.set(true));
        }
      });
    });
    destroyRef.onDestroy(() => this.stage()?.dispose());

    const send = (work: (stage: Stage) => void) => effect(() => {
      const stage = this.stage();
      if (stage) {
        this.zone.runOutsideAngular(() => work(stage));
      }
    });
    send((s) => s.setGround({
      widthM: this.widthM(), heightM: this.heightM(), terrain: this.terrain(), image: this.background(), grid: this.gridEnabled(),
    }));
    send((s) => s.resize(this.size().w, this.size().h, this.free()));
    // Mudar o tamanho do mapa refaz as camadas de quadrados: por isso todas leem columns e rows.
    send((s) => {
      this.layout();
      const revealed = decodeCells(this.revealed());
      s.setFog(this.fogEnabled() ? (n) => !revealed(n) : null, !this.interactive());
    });
    send((s) => (this.layout(), s.setRough(decodeCells(this.difficult()))));
    send((s) => (this.layout(), this.terrain(), s.setWalls(decodeCells(this.walls()))));
    send((s) => (this.layout(), s.setStroke(this.stroke(), this.brush()?.tone ?? 'light')));
    send((s) => (this.layout(), s.setProps(this.scenery(), this.selectedPropId())));
    send((s) => s.setPropGhost(this.propGhost()));
    // O rastro vem antes: ao soltar, a miniatura anda pelo caminho que ele mostrava.
    send((s) => {
      const g = this.ghost();
      s.setTrail(g && { path: g.path, x: g.x / U, y: g.y / U, tone: g.blocked ? 'blocked' : g.danger ? 'danger' : 'ok' }, this.drag()?.tokenId ?? null);
    });
    // Antes dos tokens: dano e queda esperam o golpe chegar. O que já tinha acontecido ao abrir a mesa não se repete.
    let seen: string | null | undefined;
    send((s) => {
      const cue = this.cue();
      if (seen !== undefined && cue && cue.id !== seen) {
        const when = timing(cue, untracked(this.tokens));
        this.impactAt = performance.now() + when.impact * 1000;
        s.play(cue, when);
      }
      seen = cue?.id ?? seen ?? null;
    });
    send((s) => s.setTokens(this.tokens(), {
      activeId: this.activeId(), selectedId: this.selectedId(), targets: this.targets(), draggedId: this.drag()?.tokenId ?? null,
    }, this.outfits()));
    send((s) => s.setArea(this.area()));
    send((s) => s.direct(this.cinematic()));
  }

  /** Cada resposta do backend traz listas novas; as que vieram iguais não refazem o cenário nem as miniaturas. */
  private readonly scenery = computed(() => this.props(), { equal: sameContent });
  private readonly outfits = computed(() => this.looks(), { equal: sameContent });
  private readonly layout = computed(() => this.columns() * 10000 + this.rows());

  /** A cada quadro, leva nomes, números e medida do arrasto para cima das miniaturas. */
  private place(): void {
    const stage = this.stage();
    const layer = this.overlay()?.nativeElement;
    if (!stage || !layer) {
      return;
    }
    for (const el of Array.from(layer.children) as HTMLElement[]) {
      const id = el.dataset['anchor'];
      const p = id && stage.anchor(id, el.dataset['spot'] as 'base' | 'label' | 'top');
      if (p) {
        el.style.transform = `translate(${p.x.toFixed(1)}px, ${p.y.toFixed(1)}px)`;
      } else if (el.dataset['x']) {
        const p = stage.screen(Number(el.dataset['x']), Number(el.dataset['y']), 1.7);
        el.style.transform = `translate(${p.x.toFixed(1)}px, ${p.y.toFixed(1)}px)`;
      }
    }
  }

  /** Centro do que está visível, em metros: é onde um token novo aparece. */
  center(): { x: number; y: number } {
    const free = this.free();
    const { w, h } = this.size();
    const at = this.toMeters((free.left + w - free.right) / 2, (free.top + h - free.bottom) / 2);
    return { x: clamp(at.x, 0.75, this.widthM() - 0.75), y: clamp(at.y, 0.75, this.heightM() - 0.75) };
  }

  recenter(): void {
    this.stage()?.recenter(this.free());
    this.turned.set(false);
    this.camera.set(null);
  }

  /** O ângulo de agora, para a tela dos jogadores repetir. Visto de cima, vira uma câmera quase vertical. */
  shot(): PlayerView {
    const pose = this.stage()?.pose();
    if (pose) {
      return { mode: 'FIXED', x: clamp(pose.x, 0, this.widthM()), y: clamp(pose.z, 0, this.heightM()), distance: pose.distance, azimuth: pose.azimuth, tilt: pose.tilt };
    }
    const at = this.center();
    return { mode: 'FIXED', ...at, distance: this.size().h / this.view().k / U / 0.61, azimuth: 0, tilt: 0.05 };
  }

  /** Gira a câmera em volta do mapa; só existe no 3D. */
  rotate(radians: number): void {
    this.stage()?.orbit(radians, 0);
    this.turned.set(true);
  }

  zoom(factor: number, atX = this.size().w / 2, atY = this.size().h / 2): void {
    if (this.solid()) {
      this.stage()?.zoom(factor, atX, atY);
      this.turned.set(true);
      return;
    }
    const v = this.view();
    const k = Math.min(6, Math.max(this.fit().k * 0.5, v.k * factor));
    this.camera.set({ k, x: atX - ((atX - v.x) * k) / v.k, y: atY - ((atY - v.y) * k) / v.k });
  }

  cancelDrag(): void {
    this.painting = null;
    this.stroke.set(new Set());
    if (this.grab) {
      const prop = this.grab.prop;
      this.grab = null;
      this.panned = true; // soltar o botão depois de cancelar não é um clique no vazio
      this.drag.set(null);
      this.propGhost.set(null);
      if (!prop) {
        this.cancelled.emit();
      }
    }
  }

  onWheel(e: WheelEvent): void {
    if (!this.interactive() && !this.filmed()) {
      return;
    }
    e.preventDefault();
    const p = this.local(e);
    this.zoom(Math.exp(-e.deltaY * (e.deltaMode === 1 ? 0.05 : 0.0015)), p.x, p.y);
  }

  onDown(e: PointerEvent): void {
    if (this.filmed()) {
      this.pointers.set(e.pointerId, this.local(e));
      (e.currentTarget as Element).setPointerCapture(e.pointerId);
      this.panned = true;
      this.orbiting = this.pointers.size === 1;
      this.pinch = this.orbiting ? 0 : this.pinchAngle();
      return;
    }
    if (!this.interactive() || (e.button > 1 && !this.solid()) || (e.target as Element).closest('button')) {
      return;
    }
    // Em computador lento, o clique pode vir antes do quadro que avisa o mapa da mira ou do pincel recém-escolhidos.
    this.app.tick();
    const p = this.local(e);
    (e.currentTarget as Element).setPointerCapture(e.pointerId);
    this.pointers.set(e.pointerId, p);
    this.panned = false;
    if (this.pointers.size > 1) {
      this.cancelDrag();
      this.pinch = this.pinchAngle();
      return;
    }
    this.orbiting = e.button === 2;
    if (this.orbiting) {
      this.panned = true;
      return;
    }
    if (this.brush() && e.button === 0) {
      this.painting = this.toMeters(p.x, p.y);
      this.dab(this.painting);
      return;
    }
    const id = this.tokenAt(e);
    const free = !this.aiming() && !this.placing();
    const prop = e.button === 0 && free && this.editingProps() && !id ? this.props().find((x) => x.id === this.propAt(e)) : null;
    if (prop) {
      const at = this.toMeters(p.x, p.y);
      this.grab = { id: prop.id, prop, dx: prop.x - at.x, dy: prop.y - at.y, startX: p.x, startY: p.y };
      this.propPicked.emit(prop.id);
      return;
    }
    const token = e.button === 0 && id && free ? this.tokens().find((t) => t.id === id) : null;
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
      const type = this.placing();
      if (type) {
        this.propGhost.set({ ...type, ...this.snap(this.toMeters(p.x, p.y)), open: false });
      }
      return;
    }
    if (this.orbiting) {
      this.stage()?.orbit((before.x - p.x) * 0.006, (before.y - p.y) * 0.005);
      this.turned.set(true);
      this.pointers.set(e.pointerId, p);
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
      if (this.drag() || this.propGhost() || Math.hypot(p.x - this.grab.startX, p.y - this.grab.startY) > DRAG_THRESHOLD_PX) {
        const at = this.toMeters(p.x, p.y);
        if (this.grab.prop) {
          this.propGhost.set({ ...this.grab.prop, ...this.snap({ x: at.x + this.grab.dx, y: at.y + this.grab.dy }) });
          return;
        }
        const drag = { tokenId: this.grab.id, x: at.x + this.grab.dx, y: at.y + this.grab.dy };
        this.drag.set(drag);
        this.dragging.emit(drag);
      }
      return;
    }
    if (this.pointers.size === 1) {
      if (this.panned || Math.hypot(p.x - before.x, p.y - before.y) > (this.aiming() || this.solid() ? DRAG_THRESHOLD_PX : 2)) {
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
    if (this.solid()) {
      const angle = this.pinchAngle();
      this.stage()?.orbit(Math.atan2(Math.sin(angle - this.pinch), Math.cos(angle - this.pinch)), 0);
      this.pinch = angle;
    }
  }

  onUp(e: PointerEvent): void {
    if (!this.pointers.delete(e.pointerId)) {
      return;
    }
    const drag = this.drag();
    const ghost = this.propGhost();
    if (this.orbiting) {
      this.orbiting = false;
    } else if (this.placing() && !this.panned && e.type !== 'pointercancel' && this.pointers.size === 0) {
      const p = this.local(e);
      this.propPlaced.emit(this.snap(this.toMeters(p.x, p.y)));
    } else if (this.grab?.prop && e.type !== 'pointercancel') {
      if (ghost) {
        this.propMoved.emit({ id: this.grab.id, x: ghost.x, y: ghost.y });
      }
      this.propGhost.set(null);
    } else if (this.painting) {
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
      // Uma porta responde ao clique a qualquer hora; fora da montagem, os outros objetos são só cenário.
      this.propPicked.emit(this.propAt(e));
      this.selected.emit(null);
    }
    this.grab = null;
    this.drag.set(null);
  }

  /** A captura do ponteiro troca o alvo do evento para o SVG; por isso o ponto é consultado de novo. */
  private tokenAt(e: PointerEvent): string | null {
    if (this.solid()) {
      const p = this.local(e);
      return this.stage()?.tokenAt(p.x, p.y) ?? null;
    }
    return document.elementFromPoint(e.clientX, e.clientY)?.closest('[data-token]')?.getAttribute('data-token') ?? null;
  }

  private propAt(e: PointerEvent): string | null {
    if (this.solid()) {
      const p = this.local(e);
      return this.stage()?.propAt(p.x, p.y) ?? null;
    }
    return document.elementFromPoint(e.clientX, e.clientY)?.closest('[data-prop]')?.getAttribute('data-prop') ?? null;
  }

  /** Objetos encaixam no centro ou na borda dos quadrados. */
  private snap(at: { x: number; y: number }): { x: number; y: number } {
    const step = this.gridEnabled() ? SQUARE_M / 2 : 0.1;
    const to = (n: number, max: number) => clamp(Math.round(n / step) * step, 0, max);
    return { x: to(at.x, this.widthM()), y: to(at.y, this.heightM()) };
  }

  private pinchAngle(): number {
    const [a, b] = [...this.pointers.values()];
    return Math.atan2(b.y - a.y, b.x - a.x);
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
    if (this.solid()) {
      this.stage()?.pan(dx, dy);
      this.turned.set(true);
      return;
    }
    const v = this.view();
    this.camera.set({ k: v.k, x: v.x + dx, y: v.y + dy });
  }

  private local(e: MouseEvent): { x: number; y: number } {
    const box = this.host.getBoundingClientRect();
    return { x: e.clientX - box.left, y: e.clientY - box.top };
  }

  private toMeters(px: number, py: number): { x: number; y: number } {
    const stage = this.solid() && this.stage();
    if (stage) {
      return stage.at(px, py);
    }
    const { x, y, k } = this.view();
    return { x: (px - x) / k / U, y: (py - y) / k / U };
  }

  private describe(t: BoardToken): string {
    const hp = t.hitPoints === null ? '' : `, ${t.hitPoints} de ${t.maxHitPoints} PV`;
    return `${t.name}${hp}${t.hidden ? ', oculto' : ''}${t.defeated ? ', derrotado' : ''}`;
  }
}

const sameContent = (a: unknown, b: unknown): boolean => JSON.stringify(a) === JSON.stringify(b);
const format = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });
const m = (meters: number): string => format.format(meters);
const signed = (n: number): string => (n < 0 ? `−${-n}` : `+${n}`);
const clamp = (n: number, min: number, max: number): number => Math.min(max, Math.max(min, n));

const FLAT: Record<string, [color: string, w: number, h: number, round: boolean]> = {
  ARVORE: ['#3f5a2c', 1.5, 1.5, true], ARBUSTO: ['#54753a', 1, 1, true], PEDRA: ['#77727a', 1.1, 1.1, true], COLUNA: ['#8f8a92', 0.95, 0.95, true],
  PORTA: ['#8a5f3e', 1.5, 0.3, false], TOCHA: ['#ffb054', 0.4, 0.4, true], FOGUEIRA: ['#ff8a3a', 0.9, 0.9, true], BARRIL: ['#6e4b30', 0.75, 0.75, true],
  CAIXOTE: ['#6e4b30', 0.85, 0.85, false], BAU: ['#c79a4b', 0.9, 0.56, false], MESA: ['#7a5437', 1.4, 0.85, false], ESTANTE: ['#4a3222', 1.4, 0.42, false],
  ALTAR: ['#8a858c', 1.35, 0.82, false], ESTATUA: ['#a5a0a8', 0.9, 0.9, false], LAPIDE: ['#77727a', 0.62, 0.2, false], CRISTAL: ['#a48cff', 0.7, 0.7, true],
  POCO: ['#3d5a68', 1.3, 1.3, true], TENDA: ['#8d7a58', 2.4, 2.4, true],
};

/** O objeto visto de cima. */
function flatLook(p: Omit<Prop, 'id'>): { color: string; w: number; h: number; round: number; open: boolean } {
  const [color, w, h, round] = FLAT[p.type] ?? FLAT['CAIXOTE'];
  return { color, w: w * U, h: h * U, round: round ? w * U : 3, open: p.type === 'PORTA' && p.open };
}
