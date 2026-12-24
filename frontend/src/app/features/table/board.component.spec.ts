import { ComponentFixture, TestBed } from '@angular/core/testing';
import { BoardToken, MovePreview } from '../../core/models';
import { BoardComponent, TokenDrag } from './board.component';

const hero: BoardToken = {
  id: 'hero', name: 'Laufey', kind: 'PLAYER', spaceM: 1.5, icon: 'sword', imageAssetId: null,
  x: 3.75, y: 3.75, defeated: false, hitPoints: 14, maxHitPoints: 28, conditions: [],
};

describe('BoardComponent', () => {
  let fixture: ComponentFixture<BoardComponent>;
  let drops: TokenDrag[];

  beforeEach(async () => {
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
    fixture.nativeElement.querySelector('svg').setPointerCapture = () => undefined;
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
      speedM: 9, remainingM: -3, limited: true,
    };
    fixture.componentRef.setInput('preview', preview);
    fixture.detectChanges();
    const ghost = fixture.nativeElement.querySelector('.ghost');
    expect(ghost.classList).toContain('blocked');
    expect(ghost.textContent).toContain('12 / 9 m');
    expect(ghost.textContent).toContain('Além do deslocamento');
  });
});
