/** Brasões dos tokens: traços em uma área de 24 x 24. */
export const ICONS: Record<string, { label: string; path: string }> = {
  sword: { label: 'Espada', path: 'M20 3l-1 4.5L10.5 16 8 13.5 16.5 4zM6 12l6 6M8.5 15.5L4 20' },
  axe: { label: 'Machado', path: 'M5 21L15.5 5.5M12.5 9.8C10.5 7 11 4 13 2.5 14.5 5 18 7.5 21 8c-1 3-4.5 4.5-8.5 1.8z' },
  bow: { label: 'Arco', path: 'M6 3c9 1 14 6 15 15M6 3l15 15M3.5 20.5L15 9M15 9h-4M15 9v4M3.5 20.5l.5-3M3.5 20.5l3-.5' },
  staff: { label: 'Cajado', path: 'M6 21l8-11.5M19 6.5a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM7.5 4v4M5.5 6h4M19.5 13v3M18 14.5h3' },
  shield: { label: 'Escudo', path: 'M12 3l7 2.5V11c0 5-3 8-7 10-4-2-7-5-7-10V5.5zM12 7v9.5M8.5 10.5h7' },
  moon: { label: 'Lua', path: 'M19 14.5A8 8 0 1 1 9.5 5 6.5 6.5 0 0 0 19 14.5zM17 4v4M15 6h4' },
  skull: { label: 'Caveira', path: 'M5 11a7 7 0 0 1 14 0c0 2.5-1 4-2.5 5v3.5h-9V16C6 15 5 13.5 5 11zM10.5 11.5a1.3 1.3 0 1 1-2.6 0 1.3 1.3 0 0 1 2.6 0zM16.1 11.5a1.3 1.3 0 1 1-2.6 0 1.3 1.3 0 0 1 2.6 0zM10.7 19.5v-2M13.3 19.5v-2' },
  claw: { label: 'Garras', path: 'M7 3c1 6 .5 11-2.5 17M13 3c1 7 0 12-3 18M19 4c.5 6-.5 11-3.5 16' },
  paw: { label: 'Pata', path: 'M12 12c3 0 5.5 3 5.5 5.5S15 20 12 20s-5.5 0-5.5-2.5S9 12 12 12zM5.5 9v2M9.5 5v3M14.5 5v3M18.5 9v2' },
  horns: { label: 'Chifres', path: 'M4 3c-.5 5 1 8 4 9M20 3c.5 5-1 8-4 9M8 12c0 5 1.5 9 4 9s4-4 4-9c-1.5-2.5-6.5-2.5-8 0zM10 15h.5M13.5 15h.5' },
};

export const iconPath = (icon: string): string => (ICONS[icon] ?? ICONS['sword']).path;
