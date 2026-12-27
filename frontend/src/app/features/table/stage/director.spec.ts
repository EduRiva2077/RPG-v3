import { viewOf } from '../../../core/models';
import { Director, Scenario, Subject } from './director';

const who = (id: string, kind: Subject['kind'], x: number, y: number): Subject => ({ id, kind, x, y, spaceM: 1.5, defeated: false });
const scenario = (over: Partial<Scenario> = {}): Scenario => ({
  view: viewOf('AUTO'), activeId: null, subjects: [who('a', 'PLAYER', 5, 5), who('b', 'ALLY', 8, 5), who('orc', 'ENEMY', 20, 12)],
  full: { x: 15, z: 10, distance: 60, azimuth: 0, tilt: 0.7 }, reach: (r) => r * 3.3, ...over,
});

describe('Director', () => {
  it('fora do combate, enquadra o grupo e muda de ângulo com o tempo', () => {
    const d = new Director();
    const first = d.frame(scenario(), 0);
    expect(first.x).toBeCloseTo(6.5);
    expect(first.distance).toBeLessThan(60);
    const later = d.frame(scenario(), 40);
    expect(Math.abs(later.azimuth - first.azimuth)).toBeGreaterThan(0.5);
  });

  it('no combate, segue quem tem a vez e vê o duelo de lado', () => {
    const s = scenario({ activeId: 'a' });
    const shot = new Director().frame(s, 0, 'still');
    expect([shot.x, shot.z]).toEqual([12.5, 8.5]);
    const duel = Math.atan2(20 - 5, 12 - 5);
    expect(Math.abs(Math.cos(shot.azimuth - duel))).toBeLessThan(0.01);
    const next = new Director().frame({ ...s, activeId: 'orc' }, 0, 'still');
    expect(next.x).toBeCloseTo(14); // o adversário mais perto do orc é b
  });

  it('um golpe chama a câmera por alguns segundos', () => {
    const d = new Director();
    const s = scenario();
    d.frame(s, 0);
    d.cue(['b', 'orc'], 1);
    expect(d.frame(s, 2).x).toBeCloseTo(14);
    expect(d.frame(s, 9).x).toBeCloseTo(6.5);
  });

  it('obedece ao Mestre: mapa inteiro, ângulo fixo e nenhum balanço ao seguir o turno', () => {
    const d = new Director();
    expect(d.frame(scenario({ view: viewOf('MAP'), activeId: 'a' }), 3)).toEqual(scenario().full);
    const fixed = { mode: 'FIXED' as const, x: 3, y: 4, distance: 12, azimuth: 1, tilt: 0.5 };
    expect(d.frame(scenario({ view: fixed }), 3)).toEqual({ x: 3, z: 4, distance: 12, azimuth: 1, tilt: 0.5 });
    const turn = scenario({ view: viewOf('TURN'), activeId: 'a' });
    expect(d.frame(turn, 10)).toEqual(d.frame(turn, 90));
  });

  it('nunca afasta além do mapa inteiro', () => {
    expect(new Director().frame(scenario({ activeId: 'a', reach: (r) => r * 50 }), 0).distance).toBe(60);
  });

  it('no modo leve troca de plano, mas fica parado entre um e outro', () => {
    const d = new Director();
    const first = d.frame(scenario(), 0, 'steady');
    expect(d.frame(scenario(), 9, 'steady')).toEqual(first);
    expect(d.frame(scenario(), 20, 'steady')).not.toEqual(first);
  });
});
