import {
  BoxGeometry, BufferGeometry, CircleGeometry, ConeGeometry, CylinderGeometry, PlaneGeometry, SphereGeometry, Vector3,
} from 'three';
import { Area } from '../../../core/models';

/** Volume e pegada de uma área, com a origem no ponto dela e apontando para +x. */
export function areaShape({ shape, sizeM: s }: Area): { volume: () => BufferGeometry; footprint: () => BufferGeometry } {
  const circle = () => new CircleGeometry(s, 64).rotateX(-Math.PI / 2);
  return {
    SPHERE: { volume: () => new SphereGeometry(s, 40, 16, 0, Math.PI * 2, 0, Math.PI / 2), footprint: circle },
    CYLINDER: { volume: () => new CylinderGeometry(s, s, 4, 48, 1, true).translate(0, 2, 0), footprint: circle },
    CUBE: { volume: () => new BoxGeometry(s, s, s).translate(0, s / 2, 0), footprint: () => new PlaneGeometry(s, s).rotateX(-Math.PI / 2) },
    CONE: { volume: () => new ConeGeometry(s / 2, s, 40, 1, true).rotateZ(Math.PI / 2).translate(s / 2, 0, 0), footprint: () => triangle(s) },
    LINE: {
      volume: () => new BoxGeometry(s, 1.4, 1.5).translate(s / 2, 0.7, 0),
      footprint: () => new PlaneGeometry(s, 1.5).rotateX(-Math.PI / 2).translate(s / 2, 0, 0),
    },
  }[shape];
}

function triangle(s: number): BufferGeometry {
  return new BufferGeometry().setFromPoints([new Vector3(0, 0, 0), new Vector3(s, 0, s / 2), new Vector3(s, 0, -s / 2)]);
}
