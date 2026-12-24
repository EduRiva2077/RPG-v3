import { BoardToken, Cue } from '../../../core/models';

/** Em segundos: quando o golpe sai de quem age e quando chega no alvo. Sem Three.js, para o tabuleiro usar sem carregar o palco. */
export interface Timing {
  release: number;
  impact: number;
}

export const CALM = typeof matchMedia === 'function' && matchMedia('(prefers-reduced-motion: reduce)').matches;

const WINDUP = { MELEE: 0.34, RANGED: 0.42, SPELL: 0.55, POWER: 0.45 };

/** Projétil só quando há de onde sair e distância para percorrer. */
export function flies(cue: Cue, distance: number): boolean {
  const shaped = cue.area ? cue.area.shape === 'SPHERE' && !!cue.damageType : true;
  const thrown = cue.kind === 'RANGED' || cue.targets.some((t) => t.outcome !== 'AFFECTED' && t.outcome !== 'HEALED') || !!cue.area;
  return cue.kind !== 'MELEE' && !cue.healing && !!cue.actorId && distance > 2.2 && shaped && thrown;
}

export function timing(cue: Cue, tokens: BoardToken[]): Timing {
  if (CALM) {
    return { release: 0, impact: 0 };
  }
  const release = WINDUP[cue.kind];
  const actor = tokens.find((t) => t.id === cue.actorId);
  const goals = cue.area ? [cue.area] : tokens.filter((t) => cue.targets.some((x) => x.tokenId === t.id));
  const distance = actor ? Math.max(0, ...goals.map((g) => Math.hypot(g.x - actor.x, g.y - actor.y))) : 0;
  return { release, impact: release + (flies(cue, distance) ? Math.min(0.75, Math.max(0.16, distance / 24)) : 0.05) };
}
