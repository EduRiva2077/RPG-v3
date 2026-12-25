import { Group, Vector3 } from 'three';
import { CueKind } from '../../../core/models';

/** O gesto de uma miniatura: quem age avança ou lança, quem é errado se esquiva. */
export interface Act {
  kind: CueKind | 'DODGE';
  start: number;
  impact: number;
  length: number;
  /** Direção no chão e quanto o corpo anda nela, em metros. */
  way: Vector3;
  reach: number;
}

const ease = (k: number) => k * k * (3 - 2 * k);
/** 0 → 1 entre a e b, suavizado. */
const ramp = (t: number, a: number, b: number) => ease(Math.min(1, Math.max(0, (t - a) / (b - a))));

export interface Pose {
  push: number;
  lean: number;
  arm: number;
  lift: number;
}

/** t em segundos desde o começo do gesto. */
export function pose(act: Act, t: number): Pose {
  const { impact, length } = act;
  const back = ramp(t, impact + 0.14, length);
  if (act.kind === 'DODGE') {
    const out = ramp(t, impact - 0.16, impact + 0.05) * (1 - ramp(t, impact + 0.2, length));
    return { push: act.reach * out, lean: 0, arm: 0, lift: 0 };
  }
  if (act.kind === 'MELEE') {
    const wind = ramp(t, 0, impact * 0.6);
    const hit = ramp(t, impact * 0.6, impact);
    return {
      push: act.reach * (hit * 1.18 - wind * 0.18) * (1 - back),
      lean: (hit * 0.42 - wind * 0.16) * (1 - back), arm: (hit * 2.5 - wind * 1.35) * (1 - back), lift: 0.08 * wind * (1 - hit),
    };
  }
  // À distância e magia: prepara, solta em impact e volta.
  const wind = ramp(t, 0, impact * 0.75);
  const hit = ramp(t, impact * 0.9, impact + 0.05);
  const magic = act.kind !== 'RANGED';
  return {
    push: 0.1 * (hit - wind) * (1 - back), lean: (hit * 0.24 - wind * 0.12) * (1 - back),
    arm: (magic ? hit * 0.75 - wind * 0.15 : hit * 0.7 - wind * 0.5) * (1 - back), lift: (magic ? 0.2 : 0.06) * wind * (1 - back),
  };
}

export function place(p: Pose, body: Group, arm: Group | null, way: Vector3): void {
  body.position.x += way.x * p.push;
  body.position.z += way.z * p.push;
  if (body.userData['card']) {
    return;
  }
  body.rotation.x += p.lean;
  if (arm) {
    const swing = arm.userData['swing'] as number;
    arm.rotation.x = p.arm * swing;
    arm.position.y = (arm.userData['y'] as number) + p.lift * swing;
  }
}
