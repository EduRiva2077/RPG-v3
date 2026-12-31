import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import {
  ActionOptions, ActiveEffect, AttackRequest, AttackResponse, Board, Campaign, CellLayer, CharacterClass, Condition, Display, DivineTalent, Handout, Health, Item, Mode,
  Monster, MovePreview, OracleAnswer, PlayerView, PowerPreview, PowerRequest, PropRequest, PuzzleSetup, Ruling, Scene, SceneRequest, Section, Spell, SpellPreview, SpellRequest,
  TokenRequest, TravelingCharacter, TurnAction, Weapon,
} from './models';
import {
  Character, CharacterRequest, Coins, Feature, Forge, ForgeKind, InventoryEntry, LevelUpPreview, SheetCheck, SheetOptions, Spoils,
} from './character.models';

/** Só conversa com a API; nenhum estado de tela mora aqui. */
@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  /** O que já funciona. Falha enquanto o sistema inicia ou está sem banco. */
  health(): Observable<Health> {
    return this.http.get<Health>('/api/health');
  }

  campaigns(): Observable<Campaign[]> {
    return this.http.get<Campaign[]>('/api/v1/campaigns');
  }
  campaign(id: string): Observable<Campaign> {
    return this.http.get<Campaign>(`/api/v1/campaigns/${id}`);
  }
  createCampaign(name: string): Observable<Campaign> {
    return this.http.post<Campaign>('/api/v1/campaigns', { name });
  }
  editCampaign(id: string, name: string, divineRules: boolean): Observable<Campaign> {
    return this.http.put<Campaign>(`/api/v1/campaigns/${id}`, { name, divineRules });
  }
  deleteCampaign(id: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/campaigns/${id}`);
  }

  scenes(campaignId: string): Observable<Scene[]> {
    return this.http.get<Scene[]>(`/api/v1/campaigns/${campaignId}/scenes`);
  }
  createScene(campaignId: string, scene: SceneRequest): Observable<Scene> {
    return this.http.post<Scene>(`/api/v1/campaigns/${campaignId}/scenes`, scene);
  }
  updateScene(id: string, scene: SceneRequest): Observable<Board> {
    return this.http.put<Board>(this.scene(id), scene);
  }
  deleteScene(id: string): Observable<void> {
    return this.http.delete<void>(this.scene(id));
  }

  board(sceneId: string): Observable<Board> {
    return this.http.get<Board>(this.scene(sceneId));
  }
  /** Sem cena, devolve a que o Mestre está mostrando (null se nenhuma). */
  display(sceneId?: string): Observable<Display | null> {
    return this.http.get<Display | null>(sceneId ? `${this.scene(sceneId)}/display` : '/api/v1/display');
  }
  present(sceneId: string): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/present`, null);
  }
  setFog(sceneId: string, enabled: boolean): Observable<Board> {
    return this.http.put<Board>(`${this.scene(sceneId)}/fog`, { enabled });
  }
  /** cells null vale para o mapa inteiro. */
  paint(sceneId: string, layer: CellLayer, on: boolean, cells: number[] | null): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/cells`, { layer, on, everything: !cells, cells: cells ?? [] });
  }
  undo(sceneId: string): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/undo`, null);
  }

  createToken(sceneId: string, sheet: TokenRequest, x: number, y: number, creature: string | null = null): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/tokens`, { sheet, x, y, creature });
  }
  editToken(sceneId: string, tokenId: string, sheet: TokenRequest): Observable<Board> {
    return this.http.put<Board>(this.token(sceneId, tokenId), sheet);
  }
  deleteToken(sceneId: string, tokenId: string): Observable<Board> {
    return this.http.delete<Board>(this.token(sceneId, tokenId));
  }
  hitPoints(sceneId: string, tokenId: string, delta: number, damageType: string | null = null, magical = false): Observable<Board> {
    return this.http.post<Board>(`${this.token(sceneId, tokenId)}/hit-points`, { delta, damageType, magical });
  }
  setExhaustion(sceneId: string, tokenId: string, level: number): Observable<Board> {
    return this.http.put<Board>(`${this.token(sceneId, tokenId)}/exhaustion`, { level });
  }
  addEffect(sceneId: string, tokenId: string, effect: ActiveEffect): Observable<Board> {
    return this.http.post<Board>(`${this.token(sceneId, tokenId)}/effects`, effect);
  }
  removeEffect(sceneId: string, tokenId: string, effectId: string): Observable<Board> {
    return this.http.delete<Board>(`${this.token(sceneId, tokenId)}/effects/${effectId}`);
  }
  /** Traz do livro os poderes de uma criatura que já estava no mapa. */
  adoptCreature(sceneId: string, tokenId: string, creature: string): Observable<Board> {
    return this.http.put<Board>(`${this.token(sceneId, tokenId)}/creature`, { creature });
  }
  setResource(sceneId: string, tokenId: string, pool: string, used: number): Observable<Board> {
    return this.http.put<Board>(`${this.token(sceneId, tokenId)}/resources`, { pool, used });
  }
  previewPower(sceneId: string, tokenId: string, request: PowerRequest): Observable<PowerPreview> {
    return this.http.post<PowerPreview>(`${this.token(sceneId, tokenId)}/powers/preview`, request);
  }
  usePower(sceneId: string, tokenId: string, request: PowerRequest): Observable<Board> {
    return this.http.post<Board>(`${this.token(sceneId, tokenId)}/powers`, request);
  }

  propTypes(): Observable<{ id: string; label: string; solid: boolean }[]> {
    return this.http.get<{ id: string; label: string; solid: boolean }[]>('/api/v1/scene-props');
  }
  addProp(sceneId: string, prop: PropRequest): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/props`, prop);
  }
  changeProp(sceneId: string, id: string, prop: PropRequest): Observable<Board> {
    return this.http.put<Board>(`${this.scene(sceneId)}/props/${id}`, prop);
  }
  removeProp(sceneId: string, id: string): Observable<Board> {
    return this.http.delete<Board>(`${this.scene(sceneId)}/props/${id}`);
  }

  /** id null cria. */
  savePuzzle(sceneId: string, id: string | null, setup: PuzzleSetup): Observable<Board> {
    return id ? this.http.put<Board>(this.puzzle(sceneId, id), setup) : this.http.post<Board>(`${this.scene(sceneId)}/puzzles`, setup);
  }
  deletePuzzle(sceneId: string, id: string): Observable<Board> {
    return this.http.delete<Board>(this.puzzle(sceneId, id));
  }
  attemptPuzzle(sceneId: string, id: string, attempt: { text: string } | { press: number }): Observable<Board> {
    return this.http.post<Board>(`${this.puzzle(sceneId, id)}/attempt`, attempt);
  }
  advancePuzzle(sceneId: string, id: string, step: 'solve' | 'hint' | 'reset'): Observable<Board> {
    return this.http.post<Board>(`${this.puzzle(sceneId, id)}/${step}`, null);
  }
  showPuzzle(sceneId: string, id: string, shown: boolean): Observable<Board> {
    return this.http.put<Board>(`${this.puzzle(sceneId, id)}/shown`, { shown });
  }

  setPlayerView(sceneId: string, view: PlayerView): Observable<Board> {
    return this.http.put<Board>(`${this.scene(sceneId)}/player-view`, view);
  }
  setHandout(sceneId: string, handout: Handout): Observable<Board> {
    return this.http.put<Board>(`${this.scene(sceneId)}/handout`, handout);
  }
  clearHandout(sceneId: string): Observable<Board> {
    return this.http.delete<Board>(`${this.scene(sceneId)}/handout`);
  }

  setConditions(sceneId: string, tokenId: string, conditions: string[]): Observable<Board> {
    return this.http.put<Board>(`${this.token(sceneId, tokenId)}/conditions`, { conditions });
  }

  previewMove(sceneId: string, tokenId: string, x: number, y: number, mode: Mode): Observable<MovePreview> {
    return this.http.post<MovePreview>(`${this.token(sceneId, tokenId)}/position/preview`, { x, y, mode });
  }
  move(sceneId: string, tokenId: string, x: number, y: number, mode: Mode): Observable<Board> {
    return this.http.patch<Board>(`${this.token(sceneId, tokenId)}/position`, { x, y, mode });
  }

  startCombat(sceneId: string, initiatives: Record<string, number>): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/combat/start`, { initiatives });
  }
  nextTurn(sceneId: string): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/combat/next-turn`, null);
  }
  endCombat(sceneId: string): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/combat/end`, null);
  }

  conditions(): Observable<Condition[]> {
    return this.http.get<Condition[]>('/api/v1/conditions');
  }

  /** Aliados sem ficha que estão em outra cena. */
  travelers(campaignId: string, exceptScene: string): Observable<TravelingCharacter[]> {
    return this.http.get<TravelingCharacter[]>(`/api/v1/campaigns/${campaignId}/travelers`, { params: { exceptScene } });
  }
  bring(sceneId: string, tokenId: string, x: number, y: number): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/tokens/import`, { tokenId, x, y });
  }

  characters(campaignId: string): Observable<Character[]> {
    return this.http.get<Character[]>(`/api/v1/campaigns/${campaignId}/characters`);
  }
  character(id: string): Observable<Character> {
    return this.http.get<Character>(`/api/v1/characters/${id}`);
  }
  /** id null cria. */
  saveCharacter(campaignId: string, id: string | null, request: CharacterRequest): Observable<Character> {
    return id ? this.http.put<Character>(`/api/v1/characters/${id}`, request)
      : this.http.post<Character>(`/api/v1/campaigns/${campaignId}/characters`, request);
  }
  deleteCharacter(id: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/characters/${id}`);
  }
  checkSheet(campaignId: string, request: CharacterRequest): Observable<SheetCheck> {
    return this.http.post<SheetCheck>(`/api/v1/campaigns/${campaignId}/characters/check`, request);
  }
  addItem(characterId: string, itemId: string, quantity: number): Observable<Character> {
    return this.http.post<Character>(`/api/v1/characters/${characterId}/inventory`, { itemId, quantity });
  }
  changeItem(characterId: string, { key, quantity, equipped, attuned, notes }: InventoryEntry): Observable<Character> {
    return this.http.put<Character>(`/api/v1/characters/${characterId}/inventory/${key}`, { quantity, equipped, attuned, notes });
  }
  removeItem(characterId: string, key: string): Observable<Character> {
    return this.http.delete<Character>(`/api/v1/characters/${characterId}/inventory/${key}`);
  }
  giveItem(characterId: string, key: string, to: string, quantity: number): Observable<Character> {
    return this.http.post<Character>(`/api/v1/characters/${characterId}/inventory/${key}/give`, { characterId: to, quantity });
  }
  setCoins(characterId: string, coins: Coins): Observable<Character> {
    return this.http.put<Character>(`/api/v1/characters/${characterId}/coins`, coins);
  }
  features(id: string): Observable<Feature[]> {
    return this.http.get<Feature[]>(`/api/v1/characters/${id}/features`);
  }
  gainExperience(id: string, amount: number): Observable<Character> {
    return this.http.post<Character>(`/api/v1/characters/${id}/experience`, { amount });
  }
  /** characterClass null mostra a classe principal. */
  levelUpPreview(id: string, characterClass: string | null): Observable<LevelUpPreview> {
    return this.http.get<LevelUpPreview>(`/api/v1/characters/${id}/level-up`, { params: characterClass ? { characterClass } : {} });
  }
  /** hitDie null usa o valor médio. */
  levelUp(id: string, hitDie: number | null, increases: Record<string, number>, characterClass: string | null, subclass: string | null): Observable<Character> {
    return this.http.post<Character>(`/api/v1/characters/${id}/level-up`, { hitDie, increases, characterClass, subclass });
  }
  placeCharacter(sceneId: string, characterId: string, x: number, y: number): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/characters`, { characterId, x, y });
  }
  spoils(sceneId: string): Observable<Spoils> {
    return this.http.get<Spoils>(`${this.scene(sceneId)}/experience`);
  }
  award(sceneId: string, total: number, characterIds: string[], foeIds: string[]): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/experience`, { total, characterIds, foeIds });
  }
  undoAward(sceneId: string): Observable<Board> {
    return this.http.delete<Board>(`${this.scene(sceneId)}/experience`);
  }
  temporaryHitPoints(sceneId: string, tokenId: string, amount: number): Observable<Board> {
    return this.http.post<Board>(`${this.token(sceneId, tokenId)}/temporary-hit-points`, { amount });
  }
  sheetOptions(): Observable<SheetOptions> {
    return this.http.get<SheetOptions>('/api/v1/compendium/sheet-options');
  }

  forge(campaignId: string): Observable<Forge> {
    return this.http.get<Forge>(`/api/v1/campaigns/${campaignId}/homebrew`);
  }
  /** id null cria. */
  saveForged(campaignId: string, kind: ForgeKind, id: string | null, request: object): Observable<{ id: string }> {
    const url = `/api/v1/campaigns/${campaignId}/homebrew/${kind}`;
    return id ? this.http.put<{ id: string }>(`${url}/${id}`, request) : this.http.post<{ id: string }>(url, request);
  }
  deleteForged(campaignId: string, id: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/campaigns/${campaignId}/homebrew/${id}`);
  }

  actions(sceneId: string, tokenId: string): Observable<ActionOptions> {
    return this.http.get<ActionOptions>(`${this.token(sceneId, tokenId)}/actions`);
  }
  attack(sceneId: string, request: AttackRequest): Observable<AttackResponse> {
    return this.http.post<AttackResponse>(`${this.scene(sceneId)}/attack`, request);
  }
  previewSpell(sceneId: string, request: SpellRequest): Observable<SpellPreview> {
    return this.http.post<SpellPreview>(`${this.scene(sceneId)}/spell/preview`, request);
  }
  cast(sceneId: string, request: SpellRequest): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/spell`, request);
  }
  turnAction(sceneId: string, tokenId: string, action: TurnAction): Observable<Board> {
    return this.http.post<Board>(`${this.token(sceneId, tokenId)}/turn-action`, { action });
  }
  /** targetId null usa em si; amount é a soma dos dados de cura. */
  useItem(sceneId: string, tokenId: string, key: string, targetId: string | null, amount: number | null): Observable<Board> {
    return this.http.post<Board>(`${this.token(sceneId, tokenId)}/items`, { key, targetId, amount });
  }
  deathSave(sceneId: string, tokenId: string, d20: number): Observable<Board> {
    return this.http.post<Board>(`${this.token(sceneId, tokenId)}/death-save`, { d20 });
  }
  concentrationSave(sceneId: string, tokenId: string, d20: number): Observable<Board> {
    return this.http.post<Board>(`${this.token(sceneId, tokenId)}/concentration`, { d20 });
  }
  endConcentration(sceneId: string, tokenId: string): Observable<Board> {
    return this.http.delete<Board>(`${this.token(sceneId, tokenId)}/concentration`);
  }
  setSlots(sceneId: string, tokenId: string, level: number, used: number): Observable<Board> {
    return this.http.put<Board>(`${this.token(sceneId, tokenId)}/slots`, { level, used });
  }

  spells(): Observable<Spell[]> {
    return this.http.get<Spell[]>('/api/v1/compendium/spells');
  }
  monsters(): Observable<Monster[]> {
    return this.http.get<Monster[]>('/api/v1/compendium/monsters');
  }
  divineTalents(): Observable<DivineTalent[]> {
    return this.http.get<DivineTalent[]>('/api/v1/compendium/divine-talents');
  }
  weapons(): Observable<Weapon[]> {
    return this.http.get<Weapon[]>('/api/v1/compendium/weapons');
  }
  items(): Observable<Item[]> {
    return this.http.get<Item[]>('/api/v1/compendium/items');
  }
  book(): Observable<Section[]> {
    return this.http.get<Section[]>('/api/v1/compendium/book');
  }
  classes(): Observable<CharacterClass[]> {
    return this.http.get<CharacterClass[]>('/api/v1/compendium/classes');
  }

  ask(campaignId: string, question: string): Observable<OracleAnswer> {
    return this.http.post<OracleAnswer>(`/api/v1/campaigns/${campaignId}/oracle`, { question });
  }
  rulings(campaignId: string): Observable<Ruling[]> {
    return this.http.get<Ruling[]>(`/api/v1/campaigns/${campaignId}/rulings`);
  }
  addRuling(campaignId: string, title: string, ruling: string): Observable<Ruling> {
    return this.http.post<Ruling>(`/api/v1/campaigns/${campaignId}/rulings`, { title, ruling });
  }
  deleteRuling(campaignId: string, id: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/campaigns/${campaignId}/rulings/${id}`);
  }

  upload(file: File): Observable<string> {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<{ id: string }>('/api/v1/assets', body).pipe(map((r) => r.id));
  }

  private scene(id: string): string {
    return `/api/v1/scenes/${id}`;
  }
  private puzzle(sceneId: string, id: string): string {
    return `${this.scene(sceneId)}/puzzles/${id}`;
  }
  private token(sceneId: string, tokenId: string): string {
    return `${this.scene(sceneId)}/tokens/${tokenId}`;
  }
}

export const assetUrl = (id: string): string => `/api/v1/assets/${id}`;

/** O sistema está iniciando, parado ou sem banco: vale tentar de novo. */
export const unavailable = (e: unknown): boolean => e instanceof HttpErrorResponse && (e.status === 0 || e.status >= 502);

/** As regras recusaram antes de o comando ser enviado; a mensagem já é para o Mestre. */
export class Refusal extends Error {}

export function errorMessage(e: unknown): string {
  if (e instanceof Refusal) {
    return e.message;
  }
  if (e instanceof HttpErrorResponse) {
    if (e.error?.detail) {
      return e.error.detail;
    }
    if (e.status === 413) {
      return 'A imagem passa do limite de 20 MB.';
    }
    if (e.status === 403) {
      return 'O servidor recusou este endereço, e nada foi salvo. Abra pelo endereço local ou libere-o em ALLOWED_ORIGINS.';
    }
    if (unavailable(e)) {
      return 'Sem conexão com o servidor. Confira se o backend está no ar e tente de novo.';
    }
  }
  return 'O servidor não conseguiu concluir a ação. Tente de novo.';
}
