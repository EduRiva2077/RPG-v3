import { Injectable, computed, signal } from '@angular/core';
import { gpuName, modest } from './gpu';

const VIEW = 'tebm-vista';
const QUALITY = 'tebm-qualidade';

/**
 * Tabuleiro em 3D ou visto de cima, e o quanto o 3D capricha. Vale para a mesa e, no mesmo navegador, para a tela
 * dos jogadores. Enquanto o Mestre não escolhe, a qualidade segue a placa de vídeo.
 */
@Injectable({ providedIn: 'root' })
export class BoardView {
  readonly solid = signal(read(VIEW) !== '2d');
  private readonly chosen = signal(read(QUALITY));
  private readonly struggling = signal(false);
  private readonly weakGpu = computed(() => modest(gpuName(), navigator.hardwareConcurrency || 4));
  readonly light = computed(() => {
    const chosen = this.chosen();
    return chosen ? chosen === 'leve' : this.struggling() || this.weakGpu();
  });

  constructor() {
    addEventListener('storage', (e) => {
      if (e.key === VIEW) {
        this.solid.set(e.newValue !== '2d');
      } else if (e.key === QUALITY) {
        this.chosen.set(e.newValue);
      }
    });
  }

  set(solid: boolean): void {
    this.solid.set(solid);
    write(VIEW, solid ? '3d' : '2d');
  }

  setLight(light: boolean): void {
    const choice = light ? 'leve' : 'completo';
    this.chosen.set(choice);
    write(QUALITY, choice);
  }

  /** A placa não acompanhou o 3D completo; a escolha do Mestre, se houver, prevalece. */
  ease(): void {
    this.struggling.set(true);
  }
}

function read(key: string): string | null {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

function write(key: string, value: string): void {
  try {
    localStorage.setItem(key, value);
  } catch {
    // Sem armazenamento, a escolha vale só para esta aba.
  }
}
