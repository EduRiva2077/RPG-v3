/** Placa integrada ou desenho por software: pedem o 3D leve. Sem saber qual é, decide pelos núcleos do processador. */
export function modest(renderer: string, threads: number): boolean {
  if (/swiftshader|llvmpipe|basic render|software/i.test(renderer)) {
    return true;
  }
  if (/nvidia|geforce|quadro|radeon (rx|pro)|apple m\d/i.test(renderer)) {
    return false;
  }
  if (/intel/i.test(renderer)) {
    return !/\barc\b|iris.*xe/i.test(renderer);
  }
  return threads <= 4;
}

/** O nome da placa, segundo o navegador; vazio quando ele não conta ou não tem WebGL. */
export function gpuName(): string {
  const gl = document.createElement('canvas').getContext('webgl');
  if (!gl) {
    return '';
  }
  const info = gl.getExtension('WEBGL_debug_renderer_info');
  const name = String(gl.getParameter(info ? info.UNMASKED_RENDERER_WEBGL : gl.RENDERER) ?? '');
  gl.getExtension('WEBGL_lose_context')?.loseContext();
  return name;
}
