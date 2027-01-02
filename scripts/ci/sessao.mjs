// Uma sessão inteira no navegador, com o Mestre e a tela dos jogadores. Cria uma campanha: use só na mesa de laboratório, com os
// livros ou com o almanaque de teste (scripts/ci/compose.almanaque.yaml).
//   npm install --no-save --prefix scripts/ci playwright-core
//   CHROME_BIN=/caminho/do/chrome VISTA=3d node scripts/ci/sessao.mjs http://localhost:14200
// VISTA é 2d (padrão) ou 3d, que usa a qualidade leve. Com PROVAS=pasta, guarda ali uma tela de cada passo que falhar e o rastro da sessão.
import { mkdirSync } from 'node:fs';
import { chromium } from 'playwright-core';

const URL_ = process.argv[2] ?? 'http://localhost:14200';
const VISTA = process.env.VISTA ?? '2d';
const PROVAS = process.env.PROVAS;
if (PROVAS) mkdirSync(PROVAS, { recursive: true });
const open = () => chromium.launch({ executablePath: process.env.CHROME_BIN,
  args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
const api = async (m, p, b) => { const r = await fetch(URL_ + p, { method: m, body: b && JSON.stringify(b), headers: { 'Content-Type': 'application/json' } });
  const t = await r.text(); if (!r.ok) throw Error(`${m} ${p} ${r.status} ${t}`); return t ? JSON.parse(t) : null; };
function watch(page, name, log) {
  page.on('console', (m) => ['error', 'warning'].includes(m.type()) && log.push(`${name} ${m.type()}: ${m.text().slice(0, 200)}`));
  page.on('pageerror', (e) => log.push(`${name} exceção: ${e.message.slice(0, 200)}`));
  page.on('response', (r) => r.status() >= 400 && log.push(`${name} HTTP ${r.status()} ${r.request().method()} ${new URL(r.url()).pathname}`));
}

const log = [], res = [];
const b = await open();
const ctx = await b.newContext({ viewport: { width: 1366, height: 768 }, locale: 'pt-BR' });
if (PROVAS) await ctx.tracing.start({ screenshots: true, snapshots: true });
await ctx.addInitScript((v) => { localStorage.setItem('tebm-vista', v); localStorage.setItem('tebm-qualidade', 'leve'); }, VISTA);
const m = await ctx.newPage(); watch(m, 'mestre', log); m.setDefaultTimeout(8000);
let sceneId, ana, campaignId, players;
const btn = (n, exact = true) => m.getByRole('button', { name: n, exact });
const board = () => api('GET', `/api/v1/scenes/${sceneId}`);
const tok = async (n) => (await board()).tokens.find((t) => t.name === n);
const click = async (id) => { await m.locator(`[data-token="${id}"]`).first().dispatchEvent('focus'); await m.locator(`[data-token="${id}"] .disc`).click({ force: true }); };
const ok = (c, msg) => { if (!c) throw Error(msg); };
const until = async (f, msg) => { for (let i = 0; i < 40; i++) { if (await f()) return; await m.waitForTimeout(100); } throw Error(msg); };
async function step(name, f) { try { const x = await f(); res.push(['OK', name, x ?? '']); } catch (e) {
    res.push(['FALHOU', name, e.message.split('\n').slice(0, 3).join(' ')]);
    if (PROVAS) await m.screenshot({ path: `${PROVAS}/${VISTA}-${String(res.length).padStart(2, '0')}.png` }).catch(() => {});
  } }

await step('criar campanha e cena pela tela', async () => {
  await m.goto(URL_); await m.fill('#name', 'Laboratório BloodMoon'); await btn('Criar campanha').click();
  await m.waitForURL(/campanhas\/[0-9a-f-]{36}/); campaignId = m.url().split('/').at(-1);
  const c = await api('POST', `/api/v1/campaigns/${campaignId}/characters`, { level: 3, experience: 0, sheet: { name: 'Ana', characterClass: 'GUERREIRO', icon: 'sword', maxHitPoints: 28, speedM: 9,
    weapons: ['espada-longa'], abilities: { strength: 16, dexterity: 12, constitution: 14, intelligence: 10, wisdom: 10, charisma: 10 } } });
  await api('POST', `/api/v1/characters/${c.id}/inventory`, { itemId: 'item-pocao-de-cura', quantity: 3 });
  await m.reload(); await m.locator('tebm-scene-form input[name=name]').fill('Cripta'); await btn('Criar cena').click();
  await until(async () => (await api('GET', `/api/v1/campaigns/${campaignId}/scenes`)).length, 'cena não criada');
  sceneId = (await api('GET', `/api/v1/campaigns/${campaignId}/scenes`))[0].id;
  await m.goto(`${URL_}/mesa/${sceneId}`); await m.locator('h1').waitFor();
});
await step('colocar personagem e criatura do bestiário', async () => {
  await btn('Personagem').click(); await m.locator('aside button', { hasText: 'Ana' }).click(); await until(() => tok('Ana'), 'Ana não entrou'); ana = await tok('Ana');
  await btn('Inimigos').click(); await m.getByLabel('Procurar criatura').fill('orc'); await m.locator('tebm-bestiary li button').first().click();
  await until(async () => (await board()).tokens.length === 2, 'criatura não entrou');
  const foe = (await board()).tokens.find((t) => t.name !== 'Ana');
  await api('PATCH', `/api/v1/scenes/${sceneId}/tokens/${foe.id}/position`, { x: ana.x + 1.5, y: ana.y, mode: 'MASTER' });
  await btn('Fechar painel').click(); await m.reload(); await m.locator(`[data-token="${foe.id}"]`).waitFor(); return foe.name;
});
const foe = (await board()).tokens.find((t) => t.name !== 'Ana');
await step('tela dos jogadores abre pelo painel', async () => {
  await btn('Jogadores').click();
  [players] = await Promise.all([ctx.waitForEvent('page'), m.getByRole('link', { name: 'Mostrar esta cena' }).click()]);
  watch(players, 'jogadores', log); await players.setViewportSize({ width: 2560, height: 1080 });
  await players.getByText('Cripta').first().waitFor({ timeout: 8000 }); await m.bringToFront();
  const t = await players.locator('body').innerText(); ok(!new RegExp(`${foe.hitPoints}/${foe.maxHitPoints}`).test(t), 'mostrou PV do inimigo');
});
await step('iniciativa e combate', async () => {
  await btn('Jogar').click(); await btn('Iniciar combate').click();
  const f = m.locator('dialog input[type=number]'); for (let i = 0; i < 2; i++) await f.nth(i).fill(String((await f.nth(i).getAttribute('name')) === ana.id ? 18 : 9));
  await btn('Começar combate').click(); await until(async () => (await board()).scene.activeTokenId === ana.id, 'vez errada');
  await players.getByText('Rodada 1').first().waitFor({ timeout: 5000 });
});
await step('clique no alvo antes de a tela se redesenhar não se perde', async () => {
  if (!(await m.locator('tebm-context-bar').count())) await click(ana.id);
  if (!(await m.locator('tebm-action-panel').count())) await btn('Ação').click();
  await m.locator('tebm-action-panel button', { hasText: 'Espada longa' }).first().waitFor(); await m.waitForTimeout(400);
  // Tudo na mesma tarefa: é o que acontece quando um computador lento demora a desenhar o próximo quadro.
  await m.evaluate((id) => {
    const r = document.querySelector(`[data-token="${id}"] .disc`).getBoundingClientRect();
    const at = { clientX: r.x + r.width / 2, clientY: r.y + r.height / 2, pointerId: 1, isPrimary: true, bubbles: true, button: 0 };
    const map = document.querySelector('tebm-board'); map.setPointerCapture = () => {};
    [...document.querySelectorAll('tebm-action-panel button')].find((b) => /espada longa/i.test(b.textContent)).click();
    map.dispatchEvent(new PointerEvent('pointerdown', at)); map.dispatchEvent(new PointerEvent('pointerup', at));
  }, foe.id);
  await m.locator('input[name=first]').waitFor(); await m.getByText('Outras ações').click();
});
await step('ataque: alvo no mapa, d20 e dano', async () => {
  if (!(await m.locator('tebm-context-bar').count())) await click(ana.id);
  if (!(await m.locator('tebm-action-panel').count())) await btn('Ação').click();
  await m.locator('tebm-action-panel button', { hasText: 'Espada longa' }).first().click(); await click(foe.id);
  await m.locator('input[name=first]').fill('19'); await btn('Conferir').click();
  await m.locator('.part input').first().fill('6'); await btn('Aplicar dano').click();
  await until(async () => (await tok(foe.name)).hitPoints === foe.hitPoints - 9, 'dano não baixou'); return `${foe.hitPoints} → ${foe.hitPoints - 9}`;
});
await step('Ctrl+Z desfaz, e não dispara ao digitar', async () => {
  await m.locator('h1').click(); await m.keyboard.press('Control+z'); await until(async () => (await tok(foe.name)).hitPoints === foe.hitPoints, 'não desfez');
  await btn('Oráculo').click(); await m.getByLabel('Qual é a dúvida?').fill('ab'); const n = (await board()).chronicle.length; await m.keyboard.press('Control+z'); await m.keyboard.type('of');
  await m.waitForTimeout(400); ok((await board()).chronicle.length === n && await m.locator('tebm-oracle-panel').count(), 'atalho disparou digitando');
});
await step('Oráculo: regra, não encontrado e decisão', async () => {
  const ask = async (q) => { await m.getByLabel('Qual é a dúvida?').fill(q); await Promise.all([m.waitForResponse((r) => r.url().endsWith('/oracle')), btn('Consultar').click()]); await m.waitForTimeout(150); return m.locator('.verdict').innerText(); };
  const v = [await ask('Como funciona agarrar?'), await ask('Posso hackear o computador do dragão?')];
  await api('POST', `/api/v1/campaigns/${campaignId}/rulings`, { title: 'Beber poção', ruling: 'Custa uma ação bônus nesta campanha.' });
  v.push(await ask('Quanto custa beber uma poção?'), await ask('Magia como ação bônus')); 
  ok(v.join('|').toLowerCase() === 'regra encontrada|não encontrado|regra da campanha|regra encontrada', v.join(' | ')); return v.join(' | ');
});
await step('cair a 0 PV, morte e cura', async () => {
  await click(ana.id); await btn('PV').click(); await m.locator('.hp input[name=amount]').fill('28'); await btn('Dano').click();
  await until(async () => (await tok('Ana')).hitPoints === 0, 'não caiu'); ok((await tok('Ana')).conditions.some((c) => (c.id ?? c) === 'CAIDO'), 'não ficou caída');
  await m.locator('input[name=d20]').fill('12'); await m.locator('tebm-context-bar .ask button').click(); await until(async () => (await tok('Ana')).deathSuccesses === 1, 'sem sucesso anotado');
  if (!(await m.locator('.hp').count())) await btn('PV').click(); await m.locator('.hp input[name=amount]').fill('10'); await btn('Cura').click();
  await until(async () => (await tok('Ana')).hitPoints === 10, 'não curou'); await btn('Levantar').click(); await until(async () => !(await tok('Ana')).conditions.length, 'não levantou');
});
await step('mochila durante o jogo', async () => {
  await btn('Mochila').click(); await m.locator('tebm-inventory .name', { hasText: 'Poção de cura' }).or(m.locator('tebm-inventory .name', { hasText: 'Poção de Cura' })).first().waitFor();
});
await step('próximo turno e rodada', async () => { await btn('Próximo turno').click(); await until(async () => (await board()).scene.activeTokenId === foe.id, 'turno'); await btn('Próximo turno').click(); await until(async () => (await board()).scene.round === 2, 'rodada'); });
await step('puzzle: criar, errar, resolver, mostrar', async () => {
  await btn('Mestre').click(); await btn('Puzzles').first().click(); await btn('Criar puzzle').click();
  await m.locator('input[name=title]').fill('Porta da Lua'); await m.locator('textarea[name=text]').fill('Cresce sem comer.'); await m.locator('textarea[name=answers]').fill('lua');
  const save = m.locator('tebm-puzzle-form button.primary'); await save.scrollIntoViewIfNeeded();
  ok(await save.evaluate((e) => { const r = e.getBoundingClientRect(); return e.contains(document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2)); }), 'algo cobre o botão de salvar');
  await save.click(); await btn('Mostrar aos jogadores').click(); await players.getByText('Porta da Lua').first().waitFor({ timeout: 5000 });
  ok(!/\blua\b/.test((await players.locator('body').innerText())), 'solução vazou');
  await m.locator('input[name=answer]').fill('sol'); await m.locator('tebm-puzzle-panel .row button').click(); await until(async () => (await board()).scene.puzzles[0].attempts === 1, 'erro não contado');
  await until(async () => !(await m.locator('input[name=answer]').inputValue()), 'campo não limpou'); await m.locator('input[name=answer]').fill('A LUA'); await m.locator('tebm-puzzle-panel .row button').click(); await until(async () => (await board()).scene.puzzles[0].status === 'SOLVED', 'não resolveu');
});
await step('névoa esconde o token dos jogadores', async () => {
  await btn('Névoa').click(); await m.getByLabel('Névoa de guerra nesta cena').click(); await until(async () => (await board()).scene.fogEnabled, 'névoa');
  await btn('Cobrir tudo').click(); await m.waitForTimeout(500); ok(!JSON.stringify(await api('GET', '/api/v1/display')).includes(foe.name), 'inimigo na névoa chegou aos jogadores');
  await btn('Revelar tudo').click();
});
await step('recarregar mantém tudo; encerrar', async () => { const x = await board(); await m.reload(); await m.locator(`[data-token="${foe.id}"]`).waitFor(); const y = await board(); ok(JSON.stringify(x.tokens) === JSON.stringify(y.tokens), 'mudou'); if (!(await btn('Encerrar').count())) await btn('Mestre').click(); await btn('Encerrar').click(); await until(async () => !(await board()).scene.round, 'não encerrou'); });
await step('o tabuleiro está na vista pedida', async () => {
  ok((await m.locator('tebm-board canvas').count() > 0) === (VISTA === '3d'), 'a vista trocou sozinha');
});
console.log(`Vista ${VISTA}`);
for (const r of res) console.log(r.join('  '));
console.log('avisos/erros de navegador:', log.length ? '\n' + [...new Set(log)].join('\n') : 'nenhum');
if (PROVAS && res.some((r) => r[0] !== 'OK')) await ctx.tracing.stop({ path: `${PROVAS}/${VISTA}-rastro.zip` });
await b.close();
process.exit(res.some((r) => r[0] !== 'OK') || log.length ? 1 : 0);
