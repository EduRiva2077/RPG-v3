import { Appearance } from '../../../core/models';
import { ICONS } from '../../../core/icons';
import { figure } from './figures';
import { Model } from './sculpt';

const NAMES = `Dragão Vermelho Adulto|Wyvern|Tartaruga-dragão|Lobo|Cão Infernal|Leão|Tigre|Urso Marrom|Urso-coruja|Cavalo de Guerra|Unicórnio|Pégaso|Grifo|Alce|Bode
|Javali|Rinoceronte|Mamute|Tricerátops|Quimera|Hidra|Manticora|Rato|Aranha Gigante|Escorpião|Caranguejo|Vespa Gigante|Serpente Venenosa|Verme Púrpura|Centopeia|Naga|Couatl|Águia
|Coruja|Morcego|Falcão|Tiranossauro|Crocodilo|Sapo|Tubarão|Polvo|Observador|Gosma Ocre|Espectro|Elemental do Fogo|Elemental da Água|Elemental do Ar|Elemental da Terra|Golem de Ferro
|Tridrone|Árvore Desperta|Miconide Adulto|Arbusto Desperto|Enxame de Ratos|Espada Voadora|Tapete Sufocador|Mímico|Fogo-fátuo|Abocanhador|Otyugh|Grell|Centauro|Drider|Marilith|Zumbi|Múmia
|Lich|Esqueleto|Minotauro|Ciclope|Troll|Ogro|Medusa|Gnoll|Goblin|Orc|Kobold|Slaad Vermelho|Diabo de Chifres|Cavaleiro|Arquimago`.replace(/\n/g, '').split('|');

const print = (m: Model) => [m.solid, m.glow, m.arm?.solid].map((g) => (g ? Array.from(g.attributes['position'].array).reduce((a, n, i) => a + n * ((i % 7) + 1), 0).toFixed(3) : '-')).join('|');
const color = (m: Model) => Array.from(m.solid.attributes['color'].array).reduce((a, n) => a + n, 0).toFixed(2);

describe('Miniaturas', () => {
  it('cada criatura tem um corpo próprio, que cabe na mesa', () => {
    const seen = new Map<string, string>();
    for (const name of NAMES) {
      const m = figure('sword', 'ENEMY', name);
      const key = print(m) + color(m);
      expect(seen.get(key)).withContext(name).toBeUndefined();
      seen.set(key, name);
      expect(m.tall).withContext(name).toBeGreaterThan(0.1);
      expect(m.tall).withContext(name).toBeLessThan(2.6);
      expect(key).withContext(name).not.toContain('NaN');
    }
  });

  it('nomes parecidos não se confundem', () => {
    const body = (name: string) => print(figure('sword', 'ENEMY', name));
    expect(body('Falcão')).not.toBe(body('Cão'));
    expect(body('Lobo')).toBe(body('Lobo 2'));
  });

  it('o personagem sai da ficha, não do nome', () => {
    const look: Appearance = { text: 'Anão da montanha, Guerreiro', weapon: 'machado-de-batalha', armor: 'PLACAS', shield: true };
    const dwarf = figure('sword', 'PLAYER', 'Lobo', look);
    const human = figure('sword', 'PLAYER', 'Lobo', { ...look, text: 'Humano, Guerreiro' });
    expect(dwarf.tall).toBeLessThan(human.tall);
    expect(print(figure('sword', 'PLAYER', 'Lobo', { ...look, weapon: 'lanca' }))).not.toBe(print(dwarf));
    expect(print(figure('sword', 'PLAYER', 'Lobo', { ...look, shield: false }))).not.toBe(print(dwarf));
    expect(print(dwarf)).not.toBe(print(figure('sword', 'ENEMY', 'Lobo')));
  });

  it('todo brasão tem miniatura', () => {
    const bodies = Object.keys(ICONS).map((icon) => print(figure(icon, 'ENEMY', 'Fulano')));
    expect(new Set(bodies).size).toBe(bodies.length);
  });
});
