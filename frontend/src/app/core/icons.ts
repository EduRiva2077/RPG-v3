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
  hammer: { label: 'Martelo', path: 'M11.5 11.5L4 20M9 5.5l4-3 8 8-3 4zM13 6.5l4.5 4.5' },
  spear: { label: 'Lança', path: 'M4 20L15.5 8.5M14 10l-1-5 8-2-2 8z' },
  dagger: { label: 'Adaga', path: 'M19 3l-1 5-7 7-2-2 7-7zM7.5 11.5l5 5M9.5 14.5L5 19' },
  dragon: { label: 'Dragão', path: 'M4 20c0-7 2-10 6-12L9 3l5 3.5c4 .5 6 3 7 6.5l-5 1.5c-2 0-3 1-3 5.5M14.5 9.5h.5M9 12c-1.5 2-1.5 5 0 8' },
  spider: { label: 'Aranha', path: 'M15.5 14a3.5 4 0 1 1-7 0 3.5 4 0 0 1 7 0zM14 8.5a2 2 0 1 1-4 0 2 2 0 0 1 4 0zM8.5 12L4 9.5 3.5 5M15.5 12L20 9.5l.5-4.5M8.5 15.5L4 17l-.5 4M15.5 15.5L20 17l.5 4' },
  serpent: { label: 'Serpente', path: 'M16 5a2.5 2.5 0 0 1 4 2c0 5-13 2-13 7 0 4 10 1 10 4s-5 3-13 2M16 5l-3.5 1.5L16 8M18 6.5h.5' },
  bird: { label: 'Ave', path: 'M12 9c-3-5-7-5-10-4 1 6 4 9 8 9l-2 6 4-3 4 3-2-6c4 0 7-3 8-9-3-1-7-1-10 4zM12 9V6' },
  ghost: { label: 'Fantasma', path: 'M5 20V10a7 7 0 0 1 14 0v10l-2.5-2-2.25 2L12 18l-2.25 2-2.25-2zM9.5 10.5v1M14.5 10.5v1' },
  golem: { label: 'Colosso', path: 'M9 3h6v5H9zM6 8h12v7H6zM6 9H3v7h3M18 9h3v7h-3M7.5 15v6h3.5v-6M13 15v6h3.5v-6' },
  tree: { label: 'Árvore', path: 'M12 21v-8M12 16l3.5-3M12 14.5L9 12M8 13a4 4 0 0 1-1-7.5 5 5 0 0 1 9.5-.5A4.2 4.2 0 0 1 17 13M8.5 21h7' },
  ooze: { label: 'Gosma', path: 'M3 19c0-4 2-4 3.5-6S8 6 12 6s4 4 5.5 7 3.5 2 3.5 6zM10 12.5h.5M14 12.5h.5M9.5 16c1.5 1 3.5 1 5 0' },
  flame: { label: 'Chama', path: 'M12 21c-4 0-6.5-2.5-6.5-6C5.5 10 11 8 10 3c4 2 5 5 4.5 7.5 1 0 1.5-1 1.5-2 2 2 2.5 4 2.5 6.5 0 3.5-2.5 6-6.5 6zM12 21c-3-2-2-5 0-7 2 2 3 5 0 7z' },
};

export const iconPath = (icon: string): string => (ICONS[icon] ?? ICONS['sword']).path;
