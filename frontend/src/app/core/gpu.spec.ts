import { modest } from './gpu';

describe('modest', () => {
  it('reconhece a placa integrada de um i3 de 6ª geração, mesmo com o nome genérico do Firefox', () => {
    expect(modest('ANGLE (Intel, Intel(R) HD Graphics 520 (0x00001916) Direct3D11 vs_5_0 ps_5_0, D3D11)', 4)).toBeTrue();
    expect(modest('Intel(R) HD Graphics, or similar', 4)).toBeTrue();
    expect(modest('ANGLE (Google, Vulkan 1.3.0 (SwiftShader Device), SwiftShader driver)', 16)).toBeTrue();
  });

  it('deixa o 3D completo para placa dedicada, mesmo com poucos núcleos', () => {
    expect(modest('ANGLE (NVIDIA, NVIDIA GeForce GTX 1050 Direct3D11 vs_5_0 ps_5_0, D3D11)', 4)).toBeFalse();
    expect(modest('ANGLE (Intel, Intel(R) Arc(TM) A750 Graphics Direct3D11)', 12)).toBeFalse();
  });

  it('sem saber a placa, decide pelos núcleos', () => {
    expect(modest('', 4)).toBeTrue();
    expect(modest('', 12)).toBeFalse();
  });
});
