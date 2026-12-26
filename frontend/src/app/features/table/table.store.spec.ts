import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { Api } from '../../core/api';
import { Board, MovePreview } from '../../core/models';
import { TableStore } from './table.store';

const board = { scene: { id: 'cena', round: 1 }, tokens: [{ id: 'heroi' }], chronicle: [] } as unknown as Board;
const answer = (allowed: boolean, reason: string | null) => of({ allowed, reason } as MovePreview);

describe('TableStore', () => {
  let api: jasmine.SpyObj<Api>;
  let store: TableStore;

  beforeEach(() => {
    api = jasmine.createSpyObj<Api>('Api', ['board', 'previewMove', 'move', 'actions', 'turnAction']);
    api.board.and.returnValue(of(board));
    api.move.and.returnValue(of(board));
    api.turnAction.and.returnValue(of(board));
    TestBed.configureTestingModule({ providers: [TableStore, { provide: Api, useValue: api }] });
    store = TestBed.inject(TableStore);
    store.load('cena');
  });

  it('um destino impossível avisa sem mandar o movimento', () => {
    api.previewMove.and.returnValue(answer(false, 'Além do deslocamento'));
    store.drop({ tokenId: 'heroi', x: 30, y: 3 });
    expect(api.move).not.toHaveBeenCalled();
    expect(store.notice()).toBe('Além do deslocamento.');
    expect(store.busy()).toBeFalse();
  });

  it('um destino possível move', () => {
    api.previewMove.and.returnValue(answer(true, null));
    store.drop({ tokenId: 'heroi', x: 3, y: 3 });
    expect(api.move).toHaveBeenCalledOnceWith('cena', 'heroi', 3, 3, 'PLAY');
    expect(store.notice()).toBe('');
  });

  it('uma ação de turno que não cabe agora avisa sem ser enviada', () => {
    api.actions.and.returnValue(of({ refusals: { STAND_UP: 'Falta deslocamento' } }) as never);
    store.turnAction('heroi', 'STAND_UP');
    expect(api.turnAction).not.toHaveBeenCalled();
    expect(store.notice()).toBe('Falta deslocamento.');
    store.turnAction('heroi', 'DASH');
    expect(api.turnAction).toHaveBeenCalledOnceWith('cena', 'heroi', 'DASH');
  });
});
