import { ComponentFixture, TestBed } from '@angular/core/testing';
import { BoardToken, Cue, MovePreview } from '../../core/models';
import { BoardView } from '../../core/view';
import { BoardComponent, TokenDrag } from './board.component';

const hero: BoardToken = {
  id: 'hero', name: 'Laufey', kind: 'PLAYER', spaceM: 1.5, icon: 'sword', imageAssetId: null,
  x: 3.75, y: 3.75, defeated: false, hitPoints: 14, maxHitPoints: 28, conditions: [],
};

describe('BoardComponent', () => {
  let fixture: ComponentFixture<BoardComponent>;
  let drops: TokenDrag[];

  beforeEach(async () => {
    TestBed.inject(BoardView).solid.set(false);
    fixture = TestBed.createComponent(BoardComponent);
    const host = fixture.nativeElement as HTMLElement;
    host.style.cssText = 'position:fixed;left:0;top:0;width:900px;height:700px';
    fixture.componentRef.setInput('widthM', 30);
    fixture.componentRef.setInput('heightM', 21);
    fixture.componentRef.setInput('terrain', 'STONE');
    fixture.componentRef.setInput('tokens', [hero]);
    drops = [];
    fixture.componentInstance.dropped.subscribe((d) => drops.push(d));
    fixture.detectChanges();
    await new Promise((r) => setTimeout(r, 60));
    fixture.detectChanges();
  });

  const fire = (type: string, x: number, y: number) => {
    const target = type === 'pointerdown' ? document.elementFromPoint(x, y)! : fixture.nativeElement.querySelector('svg');
    // Eventos sintéticos não têm ponteiro ativo para capturar.
    fixture.nativeElement.setPointerCapture = () => undefined;
    target.dispatchEvent(new PointerEvent(type, { pointerId: 1, clientX: x, clientY: y, bubbles: true }));
    fixture.detectChanges();
  };
  const center = () => {
    const box = fixture.nativeElement.querySelector('.disc').getBoundingClientRect();
    return { x: box.x + box.width / 2, y: box.y + box.height / 2, square: box.width };
  };

  it('arrastar emite a posição em metros', () => {
    const c = center();
    const k = fixture.componentInstance.view().k * 40;
    fire('pointerdown', c.x, c.y);
    fire('pointermove', c.x + 6 * k, c.y);
    fire('pointerup', c.x + 6 * k, c.y);
    expect(drops.length).toBe(1);
    expect(drops[0].x).toBeCloseTo(9.75, 1);
    expect(drops[0].y).toBeCloseTo(3.75, 1);
  });

  it('um clique sem arrasto só seleciona', () => {
    const c = center();
    fire('pointerdown', c.x, c.y);
    fire('pointerup', c.x, c.y);
    expect(drops).toEqual([]);
  });

  it('mostra a medida e a recusa devolvidas pelo backend', () => {
    const c = center();
    fire('pointerdown', c.x, c.y);
    fire('pointermove', c.x + 200, c.y);
    const preview: MovePreview = {
      allowed: false, reason: 'Além do deslocamento', x: 15.75, y: 3.75, distanceM: 12, costM: 12, usedM: 12,
      speedM: 9, remainingM: -3, limited: true, path: [{ x: 3.75, y: 3.75 }, { x: 15.75, y: 3.75 }], warnings: [],
    };
    fixture.componentRef.setInput('preview', preview);
    fixture.detectChanges();
    const ghost = fixture.nativeElement.querySelector('.ghost');
    expect(ghost.classList).toContain('blocked');
    expect(ghost.textContent).toContain('12 / 9 m');
    expect(ghost.textContent).toContain('Além do deslocamento');
  });

  it('o pincel pinta os quadrados do caminho sem arrastar tokens', () => {
    const painted: number[][] = [];
    fixture.componentInstance.painted.subscribe((c) => painted.push(c));
    fixture.componentRef.setInput('brush', { side: 1, tone: 'light' });
    fixture.detectChanges();
    const c = center();
    const k = fixture.componentInstance.view().k * 40;
    fire('pointerdown', c.x, c.y);
    fire('pointermove', c.x + 4.5 * k, c.y);
    fire('pointerup', c.x + 4.5 * k, c.y);
    // 20 colunas; o token está na coluna 2 da linha 2
    expect(painted.map((p) => p.sort((a, b) => a - b))).toEqual([[42, 43, 44, 45]]);
    expect(drops).toEqual([]);
  });

  it('mirando, o clique devolve o token em vez de selecionar', () => {
    const aims: (string | null)[] = [];
    fixture.componentInstance.aimed.subscribe((a) => aims.push(a.tokenId));
    fixture.componentRef.setInput('aiming', true);
    fixture.detectChanges();
    const c = center();
    fire('pointerdown', c.x, c.y);
    fire('pointerup', c.x, c.y);
    fire('pointerdown', c.x + 200, c.y);
    fire('pointerup', c.x + 200, c.y);
    expect(aims).toEqual(['hero', null]);
  });

  it('com um objeto na mão, o clique devolve o ponto encaixado no grid', () => {
    const placed: { x: number; y: number }[] = [];
    fixture.componentInstance.propPlaced.subscribe((p) => placed.push(p));
    fixture.componentRef.setInput('placing', { type: 'BARRIL', angle: 0 });
    fixture.detectChanges();
    const c = center();
    const k = fixture.componentInstance.view().k * 40;
    fire('pointerdown', c.x + 3.2 * k, c.y + 0.2 * k);
    fire('pointerup', c.x + 3.2 * k, c.y + 0.2 * k);
    expect(placed).toEqual([{ x: 6.75, y: 3.75 }]);
    expect(drops).toEqual([]);
  });

  it('a névoa cobre tudo menos os quadrados revelados', () => {
    fixture.componentRef.setInput('fogEnabled', true);
    fixture.componentRef.setInput('revealed', btoa(String.fromCharCode(0b101)));
    fixture.detectChanges();
    const path: string = fixture.componentInstance.fog();
    expect(path.startsWith('M60 0h60v60h-60zM180 0h1020')).toBeTrue();
    expect(fixture.nativeElement.querySelector('.fog')).not.toBeNull();
  });
});

describe('BoardComponent em 3D', () => {
  afterEach(() => localStorage.clear());

  it('no modo leve, a mesa parada não gasta placa de vídeo', async () => {
    const view = TestBed.inject(BoardView);
    view.solid.set(true);
    view.setLight(true);
    const fixture = TestBed.createComponent(BoardComponent);
    (fixture.nativeElement as HTMLElement).style.cssText = 'position:fixed;left:0;top:0;width:640px;height:480px';
    const torch = { id: 'tocha', type: 'TOCHA', x: 3, y: 3, angle: 0, open: false };
    for (const [name, value] of Object.entries({ widthM: 30, heightM: 21, terrain: 'STONE', tokens: [hero], activeId: 'hero', props: [torch] })) {
      fixture.componentRef.setInput(name, value);
    }
    for (let i = 0; i < 100 && fixture.componentInstance.solid() && !fixture.componentInstance['stage'](); i++) {
      fixture.detectChanges();
      await new Promise((r) => setTimeout(r, 50));
    }
    const stage = fixture.componentInstance['stage']();
    if (!stage) {
      pending('Este navegador não tem WebGL.');
    }
    fixture.detectChanges();
    const render = spyOn(stage!['renderer'], 'render').and.callThrough();
    let still = 0;
    for (let i = 0, last = -1; i < 60 && still < 8; i++) {
      await new Promise((r) => setTimeout(r, 100));
      still = render.calls.count() === last ? still + 1 : 0;
      last = render.calls.count();
    }
    expect(still).toBe(8);
    // A área de uma magia segue a mira sem ser refeita a cada passo do mouse.
    const cone = { shape: 'CONE', sizeM: 4.5, x: 3, y: 3, angle: 0 };
    fixture.componentRef.setInput('area', cone);
    fixture.detectChanges();
    const print = stage!['overlay'].children[0];
    fixture.componentRef.setInput('area', { ...cone, x: 6, angle: 90 });
    fixture.detectChanges();
    expect(stage!['overlay'].children[0]).toBe(print);
    expect(stage!['overlay'].position.x).toBe(6);
    fixture.componentRef.setInput('area', null);
    fixture.detectChanges();
    expect(stage!['overlay'].children.length).toBe(0);
    // Uma lista nova com o mesmo conteúdo não refaz o cenário.
    const props = spyOn(stage!, 'setProps').and.callThrough();
    fixture.componentRef.setInput('props', [{ ...torch }]);
    fixture.detectChanges();
    expect(props).not.toHaveBeenCalled();
  }, 20000);

  it('escolhe e arrasta a miniatura pelo piso', async () => {
    TestBed.inject(BoardView).solid.set(true);
    const fixture = TestBed.createComponent(BoardComponent);
    const host = fixture.nativeElement as HTMLElement;
    host.style.cssText = 'position:fixed;left:0;top:0;width:640px;height:480px';
    host.setPointerCapture = () => undefined;
    for (const [name, value] of Object.entries({ widthM: 30, heightM: 21, terrain: 'STONE', tokens: [hero] })) {
      fixture.componentRef.setInput(name, value);
    }
    const drops: TokenDrag[] = [];
    const selected: (string | null)[] = [];
    fixture.componentInstance.dropped.subscribe((d) => drops.push(d));
    fixture.componentInstance.selected.subscribe((id) => selected.push(id));
    const disc = () => host.querySelector('.disc')?.getBoundingClientRect();
    for (let i = 0; i < 100 && fixture.componentInstance.solid() && !((disc()?.x ?? 0) > 0); i++) {
      fixture.detectChanges();
      await new Promise((r) => setTimeout(r, 50));
    }
    if (!fixture.componentInstance.solid()) {
      pending('Este navegador não tem WebGL.');
    }
    // A câmera assentou quando as leituras seguidas concordam; o tempo depende da máquina.
    let box = disc()!;
    for (let i = 0, still = 0; i < 60 && still < 3; i++) {
      await new Promise((r) => setTimeout(r, 100));
      const next = disc()!;
      still = next.x === box.x && next.y === box.y ? still + 1 : 0;
      box = next;
    }
    const [x, y] = [box.x + box.width / 2, box.y + box.height / 2];
    const fire = (type: string, px: number, py: number) => {
      host.querySelector('canvas')!.dispatchEvent(new PointerEvent(type, { pointerId: 1, clientX: px, clientY: py, bubbles: true }));
      fixture.detectChanges();
    };
    fire('pointerdown', x, y);
    fire('pointermove', x + 100, y);
    fire('pointerup', x + 100, y);
    expect(selected).toEqual(['hero']);
    expect(drops.length).toBe(1);
    expect(drops[0].x).toBeGreaterThan(6);
    expect(drops[0].y).toBeCloseTo(3.75, 1);
  }, 20000);

  it('encena o golpe uma vez e só mostra o dano quando ele chega', async () => {
    TestBed.inject(BoardView).solid.set(true);
    TestBed.inject(BoardView).setLight(false);
    const fixture = TestBed.createComponent(BoardComponent);
    const host = fixture.nativeElement as HTMLElement;
    host.style.cssText = 'position:fixed;left:0;top:0;width:640px;height:480px';
    const archer: BoardToken = { ...hero, id: 'archer', name: 'Orc', kind: 'ENEMY', icon: 'bow', x: 15.75 };
    for (const [name, value] of Object.entries({ widthM: 30, heightM: 21, terrain: 'STONE', tokens: [hero, archer] })) {
      fixture.componentRef.setInput(name, value);
    }
    for (let i = 0; i < 100 && fixture.componentInstance.solid() && !fixture.componentInstance['stage'](); i++) {
      fixture.detectChanges();
      await new Promise((r) => setTimeout(r, 50));
    }
    const stage = fixture.componentInstance['stage']();
    if (!stage) {
      pending('Este navegador não tem WebGL.');
    }
    fixture.detectChanges();
    const play = spyOn(stage!, 'play').and.callThrough();
    const shot: Cue = {
      id: 'um', kind: 'RANGED', actorId: 'archer', damageType: 'perfurante', healing: false, area: null, targets: [{ tokenId: 'hero', outcome: 'HIT' }],
    };
    fixture.componentRef.setInput('cue', shot);
    fixture.componentRef.setInput('tokens', [{ ...hero, hitPoints: 6 }, archer]);
    fixture.detectChanges();
    // A tela dos jogadores recebe o mesmo sinal a cada consulta.
    fixture.componentRef.setInput('cue', { ...shot });
    fixture.detectChanges();
    expect(play).toHaveBeenCalledTimes(1);
    if (!matchMedia('(prefers-reduced-motion: reduce)').matches) {
      expect(host.querySelector('.float')).toBeNull();
    }
    for (let i = 0; i < 80 && !host.querySelector('.float'); i++) {
      await new Promise((r) => setTimeout(r, 50));
      fixture.detectChanges();
    }
    expect(host.querySelector('.float')?.textContent).toContain('8');
  }, 20000);
});
