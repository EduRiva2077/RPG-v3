/** Conjuntos de quadrados do mapa: o bit n (linha * colunas + coluna) fica no byte n/8, menos significativo primeiro. */
export type CellTest = (cell: number) => boolean;

export function decodeCells(base64: string): CellTest {
  const bytes = Uint8Array.from(atob(base64), (c) => c.charCodeAt(0));
  return (n) => ((bytes[n >> 3] ?? 0) >> (n & 7) & 1) === 1;
}

/** Um retângulo por sequência horizontal, para o SVG não ter um elemento por quadrado. */
export function cellsPath(has: CellTest, columns: number, rows: number, side: number): string {
  let path = '';
  for (let r = 0; r < rows; r++) {
    for (let c = 0; c < columns; c++) {
      if (!has(r * columns + c)) {
        continue;
      }
      const from = c;
      while (c + 1 < columns && has(r * columns + c + 1)) {
        c++;
      }
      const w = (c - from + 1) * side;
      path += `M${from * side} ${r * side}h${w}v${side}h${-w}z`;
    }
  }
  return path;
}
