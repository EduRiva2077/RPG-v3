import { newOwn, ownRequest } from './own-content';

describe('conteúdo próprio', () => {
  it('um item gasto ao usar não leva bônus contínuo', () => {
    const potion = { ...newOwn('items'), name: 'Elixir', consumable: true, healDice: '2d4', healBonus: 2, armorClassBonus: 1, attunement: true, price: '' };
    expect(ownRequest('items', potion)).toEqual(jasmine.objectContaining({ healDice: '2d4', healBonus: 2, armorClassBonus: 0, attunement: false, price: null }));
  });

  it('um item que fica não cura, e só armaduras têm CA própria', () => {
    const cloak = { ...newOwn('items'), name: 'Manto', healDice: '2d4', armor: { type: 'ARMADURA_LEVE', base: 11, minStrength: 0 }, armorClassBonus: 1, minimumAbilities: { FOR: 19, DES: null as never } };
    expect(ownRequest('items', cloak)).toEqual(jasmine.objectContaining({ healDice: null, armor: null, armorClassBonus: 1, minimumAbilities: { FOR: 19 } }));
  });

  it('aumentos zerados saem da raça, e conjurador completo não leva Ataque Extra', () => {
    expect(ownRequest('races', { ...newOwn('races'), increases: { FOR: 2, DES: 0 } })).toEqual(jasmine.objectContaining({ increases: { FOR: 2 } }));
    expect(ownRequest('classes', { ...newOwn('classes'), casting: 'FULL', extraAttacks: [5] })).toEqual(jasmine.objectContaining({ extraAttacks: [] }));
  });
});
