import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { InventoryEntry, Pack } from '../../core/character.models';
import { Compendium } from '../../core/compendium';
import { Item, NO_DEFENSES } from '../../core/models';
import { newOwn } from '../../core/own-content';
import { InventoryComponent } from './inventory.component';

const item = (id: string, name: string, over: Partial<Item> = {}): Item => ({ ...newOwn('items'), defenses: NO_DEFENSES, id, name, ...over });
const entry = (key: string, it: Item): InventoryEntry => ({ key, item: it, quantity: 1, equipped: false, attuned: false, notes: null });

describe('InventoryComponent', () => {
  function mount(entries: InventoryEntry[], pack: Pack | null = null) {
    TestBed.configureTestingModule({ providers: [{ provide: Compendium, useValue: { items: of([item('livro', 'Água benta'), item('anel', 'Anel de proteção')]) } }] });
    const fixture = TestBed.createComponent(InventoryComponent);
    fixture.componentRef.setInput('entries', entries);
    fixture.componentRef.setInput('coins', { copper: 0, silver: 0, electrum: 0, gold: 5, platinum: 0 });
    fixture.componentRef.setInput('pack', pack);
    fixture.componentRef.setInput('own', [item('forja', 'Anel da Lua')]);
    fixture.detectChanges();
    return { fixture, host: fixture.nativeElement as HTMLElement };
  }

  it('busca no livro e na forja sem ligar para acentos', () => {
    const { fixture } = mount([]);
    fixture.componentInstance.query.set('agua');
    expect(fixture.componentInstance.matches().map((i) => i.id)).toEqual(['livro']);
    fixture.componentInstance.query.set('anel');
    expect(fixture.componentInstance.matches().map((i) => i.id)).toEqual(['forja', 'anel']);
  });

  it('mostra o motivo e não deixa equipar o que as regras recusam', () => {
    const { host } = mount([entry('k', item('placas', 'Placas', { type: 'ARMADURA' }))], {
      weightKg: 32, capacityKg: 60, overloaded: false, attuned: 0, attunementLimit: 3,
      items: [{ key: 'k', active: false, equippable: true, equipRefusal: 'Já veste outra armadura', attuneRefusal: null }],
    });
    const equip = [...host.querySelectorAll('button')].find((b) => b.textContent === 'Equipar')!;
    expect(equip.disabled).toBeTrue();
    expect(host.textContent).toContain('Já veste outra armadura.');
  });

  it('mudar as moedas emite a bolsa inteira', () => {
    const { fixture, host } = mount([]);
    const seen: unknown[] = [];
    fixture.componentInstance.coinsChanged.subscribe((c) => seen.push(c));
    const silver = host.querySelectorAll<HTMLInputElement>('.coins input')[1];
    silver.value = '12';
    silver.dispatchEvent(new Event('change'));
    expect(seen).toEqual([{ copper: 0, silver: 12, electrum: 0, gold: 5, platinum: 0 }]);
  });
});
