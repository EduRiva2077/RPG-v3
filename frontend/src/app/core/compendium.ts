import { Injectable, inject } from '@angular/core';
import { Observable, shareReplay } from 'rxjs';
import { Api } from './api';

/** Livros carregados uma vez por visita, só quando alguém precisa deles. */
@Injectable({ providedIn: 'root' })
export class Compendium {
  private readonly api = inject(Api);

  readonly spells = once(this.api.spells());
  readonly monsters = once(this.api.monsters());
  readonly weapons = once(this.api.weapons());
  readonly items = once(this.api.items());
  readonly classes = once(this.api.classes());
  readonly sheetOptions = once(this.api.sheetOptions());
  readonly divineTalents = once(this.api.divineTalents());
  readonly book = once(this.api.book());
}

/** shareReplay não guarda erros: a próxima abertura tenta de novo. */
const once = <T>(source: Observable<T>): Observable<T> => source.pipe(shareReplay(1));

/** Busca sem diferenciar acentos nem maiúsculas. */
export const plain = (text: string): string => text.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();

/** Para listas curtas em formulários. */
export const ABILITY_CODES = ['FOR', 'DES', 'CON', 'INT', 'SAB', 'CAR'] as const;

/** Quando a reserva volta. */
export const RECOVERY = {
  SHORT: 'descanso curto', LONG: 'descanso longo', TURN: 'volta no próprio turno', RECHARGE: 'recarrega no d6',
} as const;

export const signed = (n: number): string => (n < 0 ? `−${-n}` : `+${n}`);

export const damageText = (a: { dice: string | null; damageBonus: number }): string =>
  a.dice ? a.dice + (a.damageBonus ? signed(a.damageBonus) : '') : String(a.damageBonus);

export const spellLevel = (level: number): string => (level === 0 ? 'Truque' : `${level}º nível`);
