// Usa a mesa como o navegador usa, passando pelo Nginx.
//   node scripts/ci/smoke.mjs create http://localhost:14200 estado.json   joga um pouco e anota como ficou
//   node scripts/ci/smoke.mjs check  http://localhost:14200 estado.json   confere que nada mudou (reinício, atualização, restauração)
import assert from 'node:assert/strict';
import { readFileSync, writeFileSync } from 'node:fs';
import { deflateSync, crc32 } from 'node:zlib';

const [mode, base, file] = process.argv.slice(2);

async function call(method, path, body, status = 200) {
  const form = body instanceof FormData;
  const r = await fetch(base + path, {
    method, body: form ? body : body && JSON.stringify(body), headers: body && !form ? { 'Content-Type': 'application/json' } : {},
  });
  const text = await r.text();
  assert.equal(r.status, status, `${method} ${path} → ${r.status} ${text.slice(0, 300)}`);
  return text && r.headers.get('content-type')?.includes('json') ? JSON.parse(text) : text;
}

function png() {
  const chunk = (type, data) => {
    const body = Buffer.concat([Buffer.from(type), data]);
    const out = Buffer.alloc(8 + body.length);
    out.writeUInt32BE(data.length);
    body.copy(out, 4);
    out.writeUInt32BE(crc32(body), 4 + body.length);
    return out;
  };
  const head = Buffer.alloc(13);
  head.writeUInt32BE(2, 0);
  head.writeUInt32BE(2, 4);
  head[8] = 8;
  head[9] = 2;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head),
    chunk('IDAT', deflateSync(Buffer.from([0, 90, 30, 30, 30, 90, 30, 0, 30, 30, 90, 90, 90, 30]))), chunk('IEND', Buffer.alloc(0))]);
}

/** O que precisa sobreviver. Só campos que existem em todas as versões: o resto pode crescer. */
async function snapshot({ campaign, scene, hero, image }) {
  const board = await call('GET', scene);
  const sheet = await call('GET', hero);
  const bytes = Buffer.from(await (await fetch(`${base}/api/v1/assets/${image}`)).arrayBuffer());
  return {
    campaigns: (await call('GET', '/api/v1/campaigns')).length,
    rulings: (await call('GET', `${campaign}/rulings`)).map((r) => r.title),
    round: board.scene.round, active: board.scene.activeTokenId, fog: board.scene.fogEnabled, puzzles: board.scene.puzzles.map((p) => p.setup.title),
    tokens: board.tokens.map((t) => [t.id, t.name, t.x, t.y, t.hitPoints, t.initiative, t.conditions.map((c) => c.id ?? c)]),
    chronicle: board.chronicle.map((c) => c.message),
    bag: sheet.sheet.inventory.map((e) => [e.item.id, e.quantity]), coins: sheet.sheet.coins, image: bytes.toString('base64'),
  };
}

async function create() {
  assert.match(await call('GET', '/'), /<tebm-root|<app-root/, 'o Nginx não serviu a página');
  const campaign = `/api/v1/campaigns/${(await call('POST', '/api/v1/campaigns', { name: 'Laboratório BloodMoon' }, 201)).id}`;
  // Sem os livros, como na CI, não há armas, poções nem Oráculo para conferir.
  const books = (await call('GET', '/api/health')).oracle !== 'NO_BOOKS';
  const upload = new FormData();
  upload.append('file', new Blob([png()], { type: 'image/png' }), 'mapa.png');
  const image = (await call('POST', '/api/v1/assets', upload, 201)).id;
  const scene = `/api/v1/scenes/${(await call('POST', `${campaign}/scenes`,
    { name: 'Cripta', mapAssetId: image, terrain: 'STONE', widthM: 30, heightM: 21, gridEnabled: true }, 201)).id}`;
  const sheet = (name, characterClass) => ({ level: 3, experience: 0, sheet: { name, characterClass, icon: 'sword', maxHitPoints: 28, speedM: 9,
    weapons: books ? ['espada-longa'] : [], abilities: { strength: 16, dexterity: 12, constitution: 14, intelligence: 10, wisdom: 10, charisma: 10 } } });
  const heroId = (await call('POST', `${campaign}/characters`, sheet('Ana', 'GUERREIRO'), 201)).id;
  const hero = `/api/v1/characters/${heroId}`;
  const last = (b) => b.tokens.at(-1).id;
  const ana = last(await call('POST', `${scene}/characters`, { characterId: heroId, x: 0.75, y: 0.75 }, 201));
  const orc = last(await call('POST', `${scene}/tokens`, { x: 2.25, y: 0.75, sheet: { name: 'Orc', kind: 'ENEMY', size: 'MEDIUM', icon: 'skull',
    hidden: false, maxHitPoints: 15, armorClass: 13, speedM: 9, level: 0, proficiencyBonus: 2,
    abilities: { strength: 16, dexterity: 12, constitution: 16, intelligence: 7, wisdom: 11, charisma: 10 } } }, 201));
  if (books) await call('POST', `${hero}/inventory`, { itemId: 'item-pocao-de-cura', quantity: 3 });
  await call('POST', `${scene}/puzzles`, { title: 'Porta da Lua', kind: 'ENIGMA', answers: ['lua'] }, 201);
  await call('POST', `${campaign}/rulings`, { title: 'Beber poção', ruling: 'Custa uma ação bônus nesta campanha.' }, 201);
  await call('POST', `${scene}/combat/start`, { initiatives: { [ana]: 18, [orc]: 9 } });
  const before = await call('GET', scene);
  const hit = await call('POST', `${scene}/tokens/${orc}/hit-points`, { delta: -6, magical: false });
  assert.equal(hit.tokens.find((t) => t.id === orc).hitPoints, 9);
  assert.deepEqual((await call('POST', `${scene}/undo`)).tokens, before.tokens, 'desfazer não devolveu os tokens');
  await call('POST', `${scene}/tokens/${orc}/hit-points`, { delta: -4, magical: false });
  await call('POST', `${scene}/present`);
  const seen = JSON.stringify(await call('GET', '/api/v1/display'));
  assert.ok(seen.includes('Orc') && !seen.includes('"hitPoints":11'), 'a tela dos jogadores mostrou os PV do inimigo');
  if (process.env.PLAYERS_URL) {
    const players = async (method, path) => (await fetch(process.env.PLAYERS_URL + path, { method, redirect: 'manual' })).status;
    assert.equal(await players('GET', '/api/v1/display'), 200);
    assert.equal(await players('GET', `/api/v1/assets/${image}`), 200);
    const hidden = new FormData();
    hidden.append('file', new Blob([png()], { type: 'image/png' }), 'segredo.png');
    const secret = (await call('POST', '/api/v1/assets', hidden, 201)).id;
    assert.equal(await players('GET', `/api/v1/assets/${secret}`), 404, 'a porta dos jogadores entregou uma imagem que não está na tela');
    assert.equal(await players('GET', '/exibicao'), 200);
    for (const [method, path] of [['GET', scene], ['GET', '/api/v1/campaigns'], ['GET', hero], ['POST', `${scene}/undo`], ['DELETE', campaign],
      ['POST', '/api/v1/display'], ['POST', '/api/v1/assets'], ['GET', '/api/v1/display/../campaigns'], ['GET', '/api/v1/assets/..%2fcampaigns']]) {
      assert.equal(await players(method, path), 403, `a porta dos jogadores aceitou ${method} ${path}`);
    }
    assert.equal(await players('GET', '/mesa/x'), 302);
  }
  const answer = await call('POST', `${campaign}/oracle`, { question: 'ataque de oportunidade' });
  assert.equal(answer.verdict, books ? 'RULE_FOUND' : 'NOT_FOUND');
  await call('POST', `${scene}/combat/start`, { initiatives: {} }, 409);
  const refs = { campaign, scene, hero, image };
  return { refs, state: await snapshot(refs) };
}

if (mode === 'create') {
  writeFileSync(file, JSON.stringify(await create(), null, 1));
  console.log('Mesa jogada e anotada.');
} else {
  const { refs, state } = JSON.parse(readFileSync(file, 'utf8'));
  assert.deepEqual(await snapshot(refs), state);
  const move = await call('POST', `${refs.scene}/combat/next-turn`); // continua jogável, e desfazer deixa como estava
  assert.notEqual(move.scene.activeTokenId, state.active);
  await call('POST', `${refs.scene}/undo`);
  assert.deepEqual(await snapshot(refs), state);
  console.log('Tudo como estava, e a mesa continua jogável.');
}
