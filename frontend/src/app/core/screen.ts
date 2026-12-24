import { DestroyRef, Signal, inject, signal } from '@angular/core';

/** Monitores ultrawide (21:9 ou mais) têm espaço para colunas ao lado do mapa. A mesma condição está nos SCSS. */
export const ultrawide = (): Signal<boolean> => media('(min-aspect-ratio: 2/1) and (min-width: 100rem)');

export function media(condition: string): Signal<boolean> {
  const query = matchMedia(condition);
  const wide = signal(query.matches);
  const update = () => wide.set(query.matches);
  query.addEventListener('change', update);
  inject(DestroyRef).onDestroy(() => query.removeEventListener('change', update));
  return wide;
}
