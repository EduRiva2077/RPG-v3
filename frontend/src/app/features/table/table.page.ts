import {
  ChangeDetectionStrategy, Component, HostListener, OnInit, computed, inject, input, signal, viewChild,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { catchError, of } from 'rxjs';
import { Api, errorMessage } from '../../core/api';
import { Character, Forge } from '../../core/character.models';
import { ActiveEffect, CellLayer, Prop, SceneRequest, Token, TokenRequest, TravelingCharacter, TurnAction } from '../../core/models';
import { BoardView } from '../../core/view';
import { media, ultrawide } from '../../core/screen';
import { SceneFormComponent } from '../campaign/scene-form.component';
import { ActionPanelComponent } from './action-panel.component';
import { ActionStore } from './action.store';
import { BestiaryComponent } from './bestiary.component';
import { Aim, BoardComponent, Brush, Placing } from './board.component';
import { ContextBarComponent } from './context-bar.component';
import { ExperienceDialogComponent } from './experience-dialog.component';
import { InitiativeDialogComponent } from './initiative-dialog.component';
import { OraclePanelComponent } from './oracle-panel.component';
import { PackPanelComponent } from './pack-panel.component';
import { PlayersPanelComponent } from './players-panel.component';
import { PuzzlePanelComponent } from './puzzle-panel.component';
import { TableStore } from './table.store';
import { TokenFormComponent, toRequest } from './token-form.component';
import { TurnStripComponent } from './turn-strip.component';

/** Preparação à esquerda, consulta e ação à direita: os dois lados ficam abertos ao mesmo tempo quando cabem. */
type Prep = 'enemies' | 'character' | 'terrain' | 'scenery' | 'scene';
type Side = 'chronicle' | 'sheet' | 'oracle' | 'action' | 'pack' | 'puzzles' | 'players';

const BRUSHES: { id: string; label: string; layer: CellLayer; on: boolean; tone: Brush['tone'] }[] = [
  { id: 'reveal', label: 'Revelar', layer: 'FOG', on: true, tone: 'light' },
  { id: 'cover', label: 'Cobrir', layer: 'FOG', on: false, tone: 'dark' },
  { id: 'rough', label: 'Terreno difícil', layer: 'DIFFICULT', on: true, tone: 'light' },
  { id: 'smooth', label: 'Terreno normal', layer: 'DIFFICULT', on: false, tone: 'dark' },
  { id: 'wall', label: 'Erguer parede', layer: 'WALL', on: true, tone: 'light' },
  { id: 'breach', label: 'Derrubar parede', layer: 'WALL', on: false, tone: 'dark' },
];

@Component({
  selector: 'tebm-table-page',
  imports: [
    RouterLink, ActionPanelComponent, BestiaryComponent, BoardComponent, ContextBarComponent, ExperienceDialogComponent,
    InitiativeDialogComponent, OraclePanelComponent, PackPanelComponent, PlayersPanelComponent, PuzzlePanelComponent, SceneFormComponent, TokenFormComponent, TurnStripComponent,
  ],
  providers: [TableStore, ActionStore],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './table.page.html',
  styleUrl: './table.page.scss',
})
export class TablePage implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly store = inject(TableStore);
  readonly actions = inject(ActionStore);
  readonly wide = ultrawide();
  private readonly roomy = media('(min-width: 75.01rem)');
  readonly sceneId = input.required<string>();
  private readonly map = viewChild(BoardComponent);

  readonly prep = signal<Prep | null>(null);
  readonly side = signal<Side | null>(null);
  readonly travelers = signal<TravelingCharacter[]>([]);
  readonly characters = signal<Character[] | null>(null);
  readonly forge = signal<Forge | null>(null);
  /** A campanha usa Deuses e Divindades. */
  readonly divineRules = signal(false);
  readonly ownCreature = signal(false);
  readonly givingExperience = signal(false);
  readonly spoils = computed(() => !this.store.inCombat() && !!this.store.board()?.tokens.some((t) => t.experienceToGive));
  readonly brushes = BRUSHES.filter((b) => b.layer !== 'WALL');
  readonly wallBrushes = BRUSHES.filter((b) => b.layer === 'WALL');
  readonly view = inject(BoardView);
  readonly propTypes = toSignal(this.api.propTypes().pipe(catchError(() => of([]))), { initialValue: [] });
  /** Na montagem do cenário: um objeto na mão, um pincel de parede ou um objeto escolhido no mapa. */
  readonly placing = signal<Placing | null>(null);
  readonly wallBrush = signal<string | null>(null);
  readonly propId = signal<string | null>(null);
  readonly prop = computed(() => this.store.scene()?.props.find((p) => p.id === this.propId()) ?? null);
  readonly brushId = signal('reveal');
  readonly brushSide = signal(3);
  private readonly activeBrush = computed(() => {
    const id = this.prep() === 'terrain' ? this.brushId() : this.prep() === 'scenery' ? this.wallBrush() : null;
    return BRUSHES.find((b) => b.id === id) ?? null;
  });
  readonly brush = computed<Brush | null>(() => {
    const b = this.activeBrush();
    return b && { side: b.layer === 'WALL' ? 1 : this.brushSide(), tone: b.tone };
  });
  /**
   * No ultrawide as colunas laterais nunca cobrem o mapa. Nas outras telas, ele só cede espaço
   * enquanto o Mestre precisa clicar nele com um painel aberto (pintar ou mirar).
   */
  readonly insets = computed(() => {
    const bars = { top: 76, bottom: 96 };
    return this.wide() ? { ...bars, left: 525, right: 400 }
      : !this.roomy() ? null
      : this.prep() === 'terrain' || this.prep() === 'scenery' ? { ...bars, left: 505, right: 20 }
      : this.side() === 'action' ? { ...bars, left: 20, right: 365 } : null;
  });
  readonly rollingInitiative = signal(false);
  readonly conditions = toSignal(this.api.conditions().pipe(catchError(() => of([]))), { initialValue: [] });
  readonly master = computed(() => this.store.mode() === 'MASTER');

  ngOnInit(): void {
    this.store.load(this.sceneId());
  }

  togglePrep(panel: Prep): void {
    this.prep.update((p) => (p === panel ? null : panel));
    this.emptyHands();
    if (this.prep() && !this.wide()) {
      this.closeSide();
    }
    if (this.prep() === 'character') {
      const scene = this.store.scene()!;
      this.loadCharacters();
      this.api.travelers(scene.campaignId, scene.id).subscribe({
        next: (c) => this.travelers.set(c),
        error: () => this.travelers.set([]),
      });
    }
  }

  private loadCharacters(): void {
    this.api.characters(this.store.scene()!.campaignId).subscribe({
      next: (c) => this.characters.set(c),
      error: (e) => this.store.notify(errorMessage(e)),
    });
  }

  /** Criatura ou aliado sem ficha de jogador; usa também o que foi forjado na campanha. */
  toggleOwnCreature(): void {
    this.ownCreature.update((o) => !o);
    if (this.ownCreature()) {
      this.loadForge();
    }
  }

  private loadForge(): void {
    this.api.campaign(this.store.scene()!.campaignId).subscribe({ next: (c) => this.divineRules.set(c.divineRules), error: () => undefined });
    this.api.forge(this.store.scene()!.campaignId).subscribe({ next: (f) => this.forge.set(f), error: () => undefined });
  }

  place(c: Character): void {
    const at = this.map()!.center();
    this.store.run((api, scene) => api.placeCharacter(scene, c.id, at.x, at.y), (b) => {
      this.loadCharacters();
      this.select(b.tokens[b.tokens.length - 1].id);
    });
  }

  @HostListener('window:focus')
  refresh(): void {
    this.store.reload();
    if (this.prep() === 'character') {
      this.loadCharacters();
    }
  }

  toggleSide(panel: Side): void {
    if (this.side() === panel) {
      this.closeSide();
      return;
    }
    if (!this.wide() || panel === 'action') {
      this.prep.set(null);
    }
    this.actions.close();
    this.side.set(panel);
    if (panel === 'action') {
      this.actions.start(this.store.selected()!);
    } else if (panel === 'sheet' && this.master()) {
      this.loadForge();
    }
  }

  closeSide(): void {
    this.side.set(null);
    this.actions.close();
  }

  setMode(mode: 'MASTER' | 'PLAY'): void {
    this.map()?.cancelDrag();
    this.store.mode.set(mode);
    if (mode === 'PLAY') {
      this.prep.set(null);
    }
  }

  select(id: string | null): void {
    const changed = id !== this.store.selectedId();
    this.store.selectedId.set(id);
    if (!id && ['sheet', 'action', 'pack'].includes(this.side() ?? '')) {
      this.closeSide();
    } else if (changed && this.side() === 'action') {
      this.actions.start(this.store.selected()!);
    }
  }

  /** O mapa pode estar um quadro atrás do painel: um clique rápido depois de escolher o ataque é mira, não troca de token. */
  onSelect(id: string | null): void {
    if (!this.actions.aiming()) {
      this.select(id);
    }
  }

  /** E um clique logo depois de fechar o painel é seleção, não mira. */
  onAim(at: Aim): void {
    if (this.actions.aiming()) {
      this.actions.aim(at);
    } else if (!this.actions.open()) {
      this.select(at.tokenId);
    }
  }

  /** F: névoa e terreno. */
  toggleFogTools(): void {
    if (this.prep() === 'terrain') {
      this.prep.set(null);
    } else {
      this.setMode('MASTER');
      this.togglePrep('terrain');
    }
  }

  paint(cells: number[] | null, id = this.activeBrush()?.id): void {
    const brush = BRUSHES.find((b) => b.id === id);
    if (brush) {
      this.store.run((api, scene) => api.paint(scene, brush.layer, brush.on, cells));
    }
  }

  private emptyHands(): void {
    this.placing.set(null);
    this.wallBrush.set(null);
    this.propId.set(null);
  }

  hold(type: string): void {
    const same = this.placing()?.type === type;
    this.emptyHands();
    this.placing.set(same ? null : { type, angle: 0 });
  }

  holdWall(id: string): void {
    const same = this.wallBrush() === id;
    this.emptyHands();
    this.wallBrush.set(same ? null : id);
  }

  /** Fora da montagem, o clique só abre e fecha portas. */
  pickProp(id: string | null): void {
    const prop = this.store.scene()!.props.find((p) => p.id === id);
    if (this.prep() === 'scenery') {
      this.propId.set(id);
    } else if (prop?.type === 'PORTA') {
      this.changeProp(prop, { open: !prop.open });
    }
  }

  changeProp({ id, ...prop }: Prop, change: Partial<Prop>): void {
    this.store.run((api, scene) => api.changeProp(scene, id, { ...prop, ...change }));
  }

  placeProp(at: { x: number; y: number }): void {
    const p = this.placing();
    // Um clique pode chegar no mapa logo depois de o objeto ser largado.
    if (p) {
      this.store.run((api, scene) => api.addProp(scene, { ...p, ...at, open: false }));
    }
  }

  moveProp({ id, x, y }: { id: string; x: number; y: number }): void {
    this.changeProp(this.store.scene()!.props.find((p) => p.id === id)!, { x, y });
  }

  /** Gira o que está na mão ou o objeto escolhido. */
  turnProp(): void {
    const chosen = this.prop();
    if (this.placing()) {
      this.placing.update((p) => p && { ...p, angle: (p.angle + 45) % 360 });
    } else if (chosen) {
      this.changeProp(chosen, { angle: (chosen.angle + 45) % 360 });
    }
  }

  removeProp(): void {
    const id = this.propId()!;
    this.store.run((api, scene) => api.removeProp(scene, id), () => this.propId.set(null));
  }

  propLabel(type: string): string {
    return this.propTypes().find((t) => t.id === type)?.label ?? type;
  }

  setFog(enabled: boolean): void {
    this.store.run((api, scene) => api.setFog(scene, enabled));
  }

  /** A tela dos jogadores passa a mostrar o mesmo ângulo desta mesa. */
  shareView(): void {
    const view = this.map()!.shot();
    this.store.run((api, scene) => api.setPlayerView(scene, view));
  }

  bring(c: TravelingCharacter): void {
    const at = this.map()!.center();
    this.store.run((api, scene) => api.bring(scene, c.tokenId, at.x, at.y), (b) => {
      this.travelers.update((all) => all.filter((x) => x.name !== c.name));
      this.select(b.tokens[b.tokens.length - 1].id);
    });
  }

  addCreature(sheet: TokenRequest, creature: string | null = null): void {
    const numbers = this.store.board()!.tokens
      .map((t) => (t.name === sheet.name ? 1 : t.name.startsWith(sheet.name + ' ') ? Number(t.name.slice(sheet.name.length + 1)) : 0))
      .filter((n) => !Number.isNaN(n));
    const last = Math.max(0, ...numbers);
    this.add(last ? { ...sheet, name: `${sheet.name} ${last + 1}` } : sheet, creature);
  }

  addOwn(sheet: TokenRequest): void {
    this.addCreature(sheet);
    this.ownCreature.set(false);
  }

  private add(sheet: TokenRequest, creature: string | null): void {
    const at = this.map()!.center();
    this.store.run((api, scene) => api.createToken(scene, sheet, at.x, at.y, creature), (b) => {
      this.select(b.tokens[b.tokens.length - 1].id);
    });
  }

  editSelected(sheet: TokenRequest): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.editToken(scene, id, sheet), () => this.closeSide());
  }

  toggleHidden(): void {
    const token = this.store.selected()!;
    this.store.run((api, scene) => api.editToken(scene, token.id, { ...toRequest(token), hidden: !token.hidden }));
  }

  removeSelected(): void {
    const token = this.store.selected();
    if (token && confirm(token.characterId
      ? `Tirar ${token.name} do mapa? A ficha continua salva na campanha.`
      : `Excluir ${token.name} do mapa? Isso não pode ser desfeito.`)) {
      this.store.run((api, scene) => api.deleteToken(scene, token.id), () => this.select(null));
    }
  }

  changeHitPoints(h: { delta: number; damageType: string | null; magical: boolean }): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.hitPoints(scene, id, h.delta, h.delta < 0 ? h.damageType : null, h.magical));
  }

  setExhaustion(level: number): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.setExhaustion(scene, id, level));
  }

  addEffect(effect: ActiveEffect): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.addEffect(scene, id, effect));
  }

  removeEffect(effectId: string): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.removeEffect(scene, id, effectId));
  }

  temporaryHitPoints(amount: number): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.temporaryHitPoints(scene, id, amount));
  }

  changeConditions(ids: string[]): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.setConditions(scene, id, ids));
  }

  turnAction(action: TurnAction): void {
    const id = this.store.selectedId()!;
    this.store.turnAction(id, action);
  }

  deathSave(d20: number): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.deathSave(scene, id, d20), (b) => this.store.notify(b.chronicle[0].message));
  }

  concentrationSave(d20: number): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.concentrationSave(scene, id, d20), (b) => this.store.notify(b.chronicle[0].message));
  }

  endConcentration(): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.endConcentration(scene, id));
  }

  saveScene(request: SceneRequest): void {
    this.store.run((api, scene) => api.updateScene(scene, request), () => {
      this.prep.set(null);
      this.map()?.recenter();
    });
  }

  deleteScene(): void {
    const scene = this.store.scene()!;
    if (confirm(`Apagar a cena ${scene.name} com todos os tokens? Isso não pode ser desfeito.`)) {
      this.api.deleteScene(scene.id).subscribe({
        next: () => this.router.navigate(['/campanhas', scene.campaignId]),
        error: (e) => this.store.notify(errorMessage(e)),
      });
    }
  }

  nextTurn(): void {
    this.actions.clear();
    this.store.nextTurn((id) => this.select(id));
  }

  startCombat(initiatives: Record<string, number>): void {
    this.store.run((api, scene) => api.startCombat(scene, initiatives), (b) => {
      this.rollingInitiative.set(false);
      this.setMode('PLAY');
      this.select(b.scene.activeTokenId);
    });
  }

  endCombat(): void {
    this.store.run((api, scene) => api.endCombat(scene), () => this.givingExperience.set(this.spoils()));
  }

  /** Uma linha para a ficha: "Resiste a fogo. Imune a veneno." */
  defenses(t: Token): string {
    const d = t.currentDefenses;
    return [d.divine ? 'Metade de todo dano, nenhum de armas comuns' : d.resist.length ? `Resiste a ${d.resist.join(', ')}` : '', d.immune.length ? `Imune a ${d.immune.join(', ')}` : '',
      d.vulnerable.length ? `Vulnerável a ${d.vulnerable.join(', ')}` : '', d.magicResistance ? 'Resistência à magia' : '']
      .filter(Boolean).join('. ');
  }

  signed(n: number): string {
    return n < 0 ? `−${-n}` : `+${n}`;
  }

  @HostListener('document:keydown', ['$event'])
  onKey(e: KeyboardEvent): void {
    const target = e.target as HTMLElement;
    if (this.rollingInitiative() || this.givingExperience() || !this.store.board() || target.closest('input, textarea, select')) {
      return;
    }
    if (e.key === 'Escape') {
      if (this.map()?.drag()) {
        this.map()!.cancelDrag();
      } else if (this.placing() || this.wallBrush() || this.propId()) {
        this.emptyHands();
      } else if (this.actions.chosen()) {
        this.actions.clear();
      } else {
        this.prep.set(null);
        this.closeSide();
        this.select(null);
      }
    } else if ((e.ctrlKey || e.metaKey) && !e.shiftKey && e.key.toLowerCase() === 'z') {
      e.preventDefault();
      this.store.undo();
    } else if (e.key === ' ' && !target.closest('button, a')) {
      e.preventDefault();
      this.setMode(this.master() ? 'PLAY' : 'MASTER');
    } else if (e.ctrlKey || e.metaKey || e.altKey) {
      return;
    } else if (e.key.toLowerCase() === 'f') {
      this.toggleFogTools();
    } else if (e.key.toLowerCase() === 'o') {
      e.preventDefault();
      this.toggleSide('oracle');
    } else if (e.key.toLowerCase() === 'r') {
      this.turnProp();
    } else if (e.key.toLowerCase() === 'q' || e.key.toLowerCase() === 'e') {
      this.map()?.rotate(e.key.toLowerCase() === 'q' ? -Math.PI / 8 : Math.PI / 8);
    } else if (e.key === 'Delete' && this.prop()) {
      this.removeProp();
    } else if (e.key === 'Delete') {
      this.removeSelected();
    }
  }
}
