import { Injectable, signal } from '@angular/core';

const KEY = 'tebm-vista';

/** Tabuleiro em 3D ou visto de cima. Vale para a mesa e, no mesmo navegador, para a tela dos jogadores. */
@Injectable({ providedIn: 'root' })
export class BoardView {
  readonly solid = signal(read() !== '2d');

  constructor() {
    addEventListener('storage', (e) => e.key === KEY && this.solid.set(e.newValue !== '2d'));
  }

  set(solid: boolean): void {
    this.solid.set(solid);
    try {
      localStorage.setItem(KEY, solid ? '3d' : '2d');
    } catch {
      // Sem armazenamento, a escolha vale só para esta aba.
    }
  }
}

function read(): string | null {
  try {
    return localStorage.getItem(KEY);
  } catch {
    return null;
  }
}
