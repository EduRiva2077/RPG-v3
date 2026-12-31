import { BoardToken } from '../../../core/models';
import { figure } from './figures';
import { scenery } from './scenery';
import { Stage } from './stage';

const orc: BoardToken = {
  id: 'orc', name: 'Orc', kind: 'ENEMY', spaceM: 1.5, icon: 'sword', imageAssetId: null, x: 3.75, y: 3.75, defeated: false, hitPoints: null,
  maxHitPoints: null, conditions: [],
};

/** Quem espera ser avisado quando a geometria sair da placa: um por palco que a desenhou. */
const watchers = (g: unknown) => (g as { _listeners?: { dispose?: unknown[] } })._listeners?.dispose?.length ?? 0;

describe('Palco 3D', () => {
  it('fechar o palco não deixa os modelos em cache segurando-o na memória', async () => {
    const body = figure(orc.icon, orc.kind, orc.name).solid;
    const crate = scenery('CAIXOTE', false).model.solid;
    for (let i = 0; i < 2; i++) {
      const canvas = document.createElement('canvas');
      const stage = new Stage(canvas, true, { frame: () => undefined, lost: () => undefined, heavy: () => undefined });
      stage.setGround({ widthM: 15, heightM: 15, terrain: 'STONE', image: '', grid: false });
      stage.setTokens([orc], { activeId: null, selectedId: null, targets: [], draggedId: null });
      stage.setProps([{ id: 'c', type: 'CAIXOTE', x: 6.75, y: 6.75, angle: 0, open: false }], null);
      stage.resize(300, 200, { top: 0, right: 0, bottom: 0, left: 0 });
      for (let n = 0; n < 60 && !watchers(body); n++) {
        await new Promise((r) => setTimeout(r, 50));
      }
      expect(watchers(body)).withContext('desenhou').toBe(1);
      stage.dispose();
    }
    expect(watchers(body)).toBe(0);
    expect(watchers(crate)).toBe(0);
  });
});
