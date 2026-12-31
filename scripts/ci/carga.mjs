// Mede a API em três mesas, da leve à de estresse. Cria uma campanha e a apaga no fim.
//   node scripts/ci/carga.mjs http://localhost:14200 [segundos por cenário]
const [base, seconds = '15'] = process.argv.slice(2);
const SCENARIOS = [
  { name: 'leve', heroes: 4, foes: 6, props: 8, walls: 0, fog: false, size: 30 },
  { name: 'intermediário', heroes: 6, foes: 20, props: 40, walls: 120, fog: true, size: 60 },
  { name: 'estresse', heroes: 10, foes: 40, props: 150, walls: 400, fog: true, size: 90, oracle: true },
];
const times = {};

async function call(method, path, body, label) {
  const start = performance.now();
  const r = await fetch(base + path, { method, body: body && JSON.stringify(body), headers: { 'Content-Type': 'application/json' } });
  const text = await r.text();
  if (!r.ok) {
    throw new Error(`${method} ${path} → ${r.status} ${text.slice(0, 200)}`);
  }
  if (label) {
    (times[label] ??= []).push(performance.now() - start);
  }
  return text && JSON.parse(text);
}

const abilities = { strength: 14, dexterity: 12, constitution: 14, intelligence: 10, wisdom: 10, charisma: 10 };
const campaign = `/api/v1/campaigns/${(await call('POST', '/api/v1/campaigns', { name: 'Carga (apagada no fim)' })).id}`;
try {
  for (const s of SCENARIOS) {
    for (const k of Object.keys(times)) {
      delete times[k];
    }
    const scene = `/api/v1/scenes/${(await call('POST', `${campaign}/scenes`,
      { name: s.name, terrain: 'STONE', widthM: s.size, heightM: s.size, gridEnabled: true })).id}`;
    const spot = (i) => ({ x: 0.75 + (i % 15) * 1.5, y: 0.75 + Math.floor(i / 15) * 3 });
    for (let i = 0; i < s.heroes; i++) {
      const { id } = await call('POST', `${campaign}/characters`, { level: 5, experience: 0,
        sheet: { name: `Herói ${s.name} ${i}`, characterClass: 'GUERREIRO', icon: 'sword', maxHitPoints: 44, speedM: 9, abilities } });
      await call('POST', `${scene}/characters`, { characterId: id, ...spot(i) });
    }
    for (let i = 0; i < s.foes; i++) {
      await call('POST', `${scene}/tokens`, { ...spot(s.heroes + i), sheet: { name: `Orc ${i}`, kind: 'ENEMY', size: 'MEDIUM', icon: 'skull',
        hidden: i % 5 === 0, maxHitPoints: 9999, armorClass: 13, speedM: 9, level: 0, proficiencyBonus: 2, abilities } });
    }
    const columns = s.size / 1.5;
    if (s.walls) {
      await call('POST', `${scene}/cells`, { layer: 'WALL', on: true, everything: false, cells: Array.from({ length: s.walls }, (_, i) => columns * (columns - 1) - 1 - i) });
    }
    for (let i = 0; i < s.props; i++) {
      await call('POST', `${scene}/props`, { type: ['PORTA', 'TOCHA', 'ARVORE'][i % 3], x: (i * 1.5) % s.size, y: s.size / 2 + 1.5 * Math.floor(i / columns), angle: 0, open: false });
    }
    if (s.fog) {
      await call('PUT', `${scene}/fog`, { enabled: true });
      await call('POST', `${scene}/cells`, { layer: 'FOG', on: true, everything: false, cells: Array.from({ length: 300 }, (_, i) => i) });
    }
    await call('POST', `${scene}/present`);
    const board = await call('GET', scene);
    const ids = board.tokens.map((t) => t.id);
    await call('POST', `${scene}/combat/start`, { initiatives: Object.fromEntries(ids.map((id, i) => [id, 1 + (i * 7) % 20])) });

    const end = Date.now() + seconds * 1000;
    let playing = true;
    const players = (async () => { // a tela dos jogadores pergunta a cada segundo
      while (playing) {
        await call('GET', '/api/v1/display', null, 'tela dos jogadores');
        await new Promise((r) => setTimeout(r, 1000));
      }
    })();
    let turns = 0;
    while (Date.now() < end) {
      const target = ids[turns % ids.length];
      await call('POST', `${scene}/tokens/${target}/hit-points`, { delta: -1, magical: false }, 'dano');
      await call('GET', `${scene}/tokens/${target}/actions`, null, 'abrir ações');
      await call('POST', `${scene}/tokens/${target}/position/preview`, { x: 10, y: 12, mode: 'MASTER' }, 'prévia do movimento');
      await call('POST', `${scene}/undo`, null, 'desfazer');
      await call('POST', `${scene}/combat/next-turn`, null, 'próximo turno');
      if (s.oracle && turns % 4 === 0) {
        await call('POST', `${campaign}/oracle`, { question: 'como funciona a cobertura contra bola de fogo' }, 'oráculo');
      }
      await call('GET', scene, null, 'abrir a cena');
      turns++;
    }
    playing = false;
    await players;
    console.log(`\n${s.name}: ${ids.length} tokens, ${s.props} objetos, ${turns} turnos, mesa de ${Math.round(JSON.stringify(await call('GET', scene)).length / 1024)} KB`);
    for (const [label, all] of Object.entries(times)) {
      const sorted = all.sort((a, b) => a - b);
      const at = (q) => sorted[Math.min(sorted.length - 1, Math.floor(sorted.length * q))].toFixed(0).padStart(5);
      console.log(`  ${label.padEnd(20)} mediana ${at(0.5)} ms   p95 ${at(0.95)} ms   pior ${at(1)} ms`);
    }
  }
} finally {
  await call('DELETE', campaign);
}
