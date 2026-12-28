import { PlayerView, TokenKind } from '../../../core/models';

/** Onde a câmera fica: olha para x e z (metros), à distância e nos ângulos dados (radianos). */
export interface Pose {
  x: number;
  z: number;
  distance: number;
  azimuth: number;
  tilt: number;
}

export interface Subject {
  id: string;
  kind: TokenKind;
  x: number;
  y: number;
  spaceM: number;
  defeated: boolean;
}

/** O que está em cena agora. full enquadra o mapa inteiro; reach diz a distância que mostra um círculo desse raio. */
export interface Scenario {
  view: PlayerView;
  activeId: string | null;
  subjects: Subject[];
  full: Pose;
  reach: (radius: number) => number;
}

/** live balança e troca de plano; steady só troca de plano, para o leve não desenhar sem parar; still faz só o necessário. */
export type Motion = 'live' | 'steady' | 'still';

/** Por quanto tempo a câmera fica em quem acabou de agir. */
export const CLOSE_UP_S = 4;
const SHOT_S = { fight: 12, rest: 18 };
const SWAY = { reach: 0.16, speed: 0.12 };

/**
 * Decide o enquadramento da tela dos jogadores. Não anima nem conhece o Three.js: devolve a pose desejada para o
 * instante, e o palco desliza até ela. Só recebe o que os jogadores já enxergam.
 */
export class Director {
  private key = '';
  private since = 0;
  private side = 0;
  private closeUp: { ids: string[]; until: number } | null = null;

  /** Um golpe ou magia chama a câmera para quem participa. */
  cue(ids: string[], now: number): void {
    this.closeUp = { ids, until: now + CLOSE_UP_S };
  }

  frame(s: Scenario, now: number, motion: Motion = 'live'): Pose {
    const { view, full } = s;
    if (view.mode === 'FIXED') {
      return { x: view.x, z: view.y, distance: view.distance, azimuth: view.azimuth, tilt: view.tilt };
    }
    const active = s.subjects.find((t) => t.id === s.activeId);
    if (view.mode === 'MAP' || (view.mode === 'TURN' && !active)) {
      return full;
    }
    const group = active ? null : s.subjects.filter((t) => t.kind !== 'ENEMY' && !t.defeated);
    const key = `${view.mode}|${active?.id ?? 'grupo'}`;
    if (key !== this.key) {
      this.key = key;
      this.since = now;
      this.side++; // cada vez começa por um lado diferente
    }
    const acting = this.acting(s, now);
    if (acting) {
      return acting;
    }
    const shot = motion === 'still' || view.mode === 'TURN' ? 0 : Math.floor((now - this.since) / (active ? SHOT_S.fight : SHOT_S.rest)) % 3;
    const sway = motion !== 'live' || view.mode !== 'AUTO' ? 0 : Math.sin(now * SWAY.speed) * SWAY.reach;
    const lean = this.side % 2 ? 1 : -1;
    if (active) {
      const rival = nearestRival(active, s.subjects);
      if (view.mode === 'TURN' || shot === 0 || !rival) {
        // De lado para o duelo: os dois aparecem de perfil.
        const across = rival ? sideways(active, rival) : lean * 0.5;
        return { ...around(rival ? [active, rival] : [active], s), azimuth: across + sway, tilt: 0.86 };
      }
      return shot === 1
        // Por cima do ombro de quem age, encarando o adversário.
        ? { ...around([active, rival], s), azimuth: Math.atan2(active.x - rival.x, active.y - rival.y) + 0.35 * lean + sway, tilt: 1.02 }
        : { ...around(s.subjects.filter((t) => !t.defeated), s), azimuth: -0.4 * lean + sway, tilt: 0.62 };
    }
    if (!group?.length || shot === 1) {
      return { ...full, distance: full.distance * 1.04, azimuth: 0.45 * lean + sway * 2, tilt: 0.78 };
    }
    return { ...around(group, s), azimuth: (shot === 0 ? 0.6 : -0.9) * lean + sway * 2, tilt: shot === 0 ? 0.98 : 0.8 };
  }

  private acting(s: Scenario, now: number): Pose | null {
    if (!this.closeUp || now >= this.closeUp.until) {
      this.closeUp = null;
      return null;
    }
    const cast = this.closeUp.ids.map((id) => s.subjects.find((t) => t.id === id)).filter((t): t is Subject => !!t);
    if (!cast.length) {
      return null;
    }
    return { ...around(cast, s), azimuth: cast.length > 1 ? sideways(cast[0], cast[1]) : 0.4, tilt: 0.92 };
  }
}

/** Centro e distância para caber todo mundo, sem passar do mapa inteiro. */
function around(who: Subject[], s: Scenario): Pick<Pose, 'x' | 'z' | 'distance'> {
  const xs = who.flatMap((t) => [t.x - t.spaceM / 2, t.x + t.spaceM / 2]);
  const zs = who.flatMap((t) => [t.y - t.spaceM / 2, t.y + t.spaceM / 2]);
  const [left, right, back, front] = [Math.min(...xs), Math.max(...xs), Math.min(...zs), Math.max(...zs)];
  const radius = Math.max(3.6, Math.hypot(right - left, front - back) / 2 + 1.8);
  const distance = s.reach(radius);
  return distance >= s.full.distance ? { x: s.full.x, z: s.full.z, distance: s.full.distance } : { x: (left + right) / 2, z: (back + front) / 2, distance };
}

/** O ângulo que vê os dois de perfil, escolhendo o lado mais perto da frente do mapa. */
function sideways(a: Subject, b: Subject): number {
  const line = Math.atan2(b.x - a.x, b.y - a.y) + Math.PI / 2;
  const options = [line, line + Math.PI].map((n) => Math.atan2(Math.sin(n), Math.cos(n)));
  return Math.abs(options[0]) <= Math.abs(options[1]) ? options[0] : options[1];
}

function nearestRival(of: Subject, all: Subject[]): Subject | null {
  const rivals = all.filter((t) => !t.defeated && (t.kind === 'ENEMY') !== (of.kind === 'ENEMY'));
  const far = (t: Subject) => Math.hypot(t.x - of.x, t.y - of.y);
  return rivals.sort((a, b) => far(a) - far(b))[0] ?? null;
}
