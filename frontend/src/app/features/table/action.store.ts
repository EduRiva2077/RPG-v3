import { Injectable, computed, effect, inject, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, Subject, catchError, of, switchMap, throttleTime } from 'rxjs';
import { Api, errorMessage } from '../../core/api';
import {
  ActionOptions, Attack, AttackPreview, AttackRequest, AttackResponse, AttackRoll, Cover, Item, Power, PowerPreview, PowerRequest, RollMode, Spell,
  SpellPreview,
  SpellRequest, Token,
} from '../../core/models';
import { Aim } from './board.component';
import { TableStore } from './table.store';

/** null na prévia do ataque vira pedido sem d20; o backend responde com a próxima etapa. */
type Query = { attack: AttackRequest } | { spell: SpellRequest } | { power: PowerRequest } | null;

/** Uma ação em andamento: o que foi escolhido, onde e o que o backend respondeu. Não calcula regra nenhuma. */
@Injectable()
export class ActionStore {
  private readonly api = inject(Api);
  private readonly table = inject(TableStore);
  private readonly queries = new Subject<Query>();
  private actorId = '';

  readonly open = signal(false);
  readonly options = signal<ActionOptions | null>(null);
  readonly attackIndex = signal<number | null>(null);
  readonly spell = signal<Spell | null>(null);
  readonly power = signal<Power | null>(null);
  /** Poção, pergaminho ou outro item que se gasta; vai para quem estiver em targetId ou, sem alvo, para quem usa. */
  readonly item = signal<{ key: string; item: Item } | null>(null);
  /** Quanto gastar dos usos, nos poderes que deixam escolher. */
  readonly powerCost = signal(1);
  readonly slotLevel = signal<number | null>(null);
  readonly spendSlot = signal(true);
  readonly cover = signal<Cover>('NONE');
  readonly forceMode = signal<RollMode | null>(null);
  /** null aplica as defesas do alvo; um número é a palavra final do Mestre. */
  readonly forceFactor = signal<number | null>(null);
  readonly ignoreDefenses = signal(false);
  /** Parcelas opcionais do dano que o jogador quis usar. */
  readonly riders = signal<string[]>([]);

  readonly targetId = signal<string | null>(null);
  readonly targetIds = signal<string[]>([]);
  readonly point = signal<{ x: number; y: number } | null>(null);
  readonly excluded = signal<string[]>([]);

  readonly attackPreview = signal<AttackPreview | null>(null);
  readonly spellPreview = signal<SpellPreview | null>(null);
  readonly powerPreview = signal<PowerPreview | null>(null);
  readonly roll = signal<AttackRoll | null>(null);
  readonly d20 = signal<number[]>([]);
  /** Muda a cada jogada nova; o painel limpa os campos dos dados. */
  readonly attempt = signal(0);
  /** Resultado da última ação concluída, para o Mestre ler em voz alta. */
  readonly outcome = signal('');
  /** O golpe acertou e traz um efeito a resolver no mesmo alvo. */
  readonly followUp = signal<{ power: Power; targetId: string } | null>(null);

  readonly chosen = computed(() => this.attackIndex() !== null || this.spell() !== null || this.power() !== null || this.item() !== null);
  /** Ataque (arma ou magia com jogada de ataque) tem um alvo; as outras magias têm área ou uma lista de alvos. */
  readonly isAttack = computed(() => this.attackIndex() !== null || !!this.spell()?.attackRoll);
  readonly hasArea = computed(() => !!this.spell()?.shape && !!this.spell()?.sizeM && !this.isAttack());
  readonly attack = computed<Attack | null>(() => this.options()?.attacks[this.attackIndex() ?? -1]?.attack ?? null);
  readonly aiming = computed(() => this.open() && this.chosen() && !this.roll() && this.power()?.targets !== 'SELF');
  readonly area = computed(() => (this.open() && this.hasArea() ? (this.spellPreview()?.area ?? null) : null));
  readonly affected = computed(() =>
    (this.spellPreview()?.targets ?? []).filter((t) => !this.excluded().includes(t.tokenId)));
  readonly highlights = computed(() => {
    if (!this.open()) {
      return [];
    }
    return this.power() ? this.targetIds() : this.isAttack() || this.item() ? [this.targetId()].filter((id): id is string => !!id) : this.affected().map((t) => t.tokenId);
  });

  constructor() {
    // Cada mudança na mesa pode gastar a ação ou liberar um golpe extra.
    effect(() => {
      if (this.table.board() && untracked(this.open)) {
        untracked(() => this.loadOptions());
      }
    });
    this.queries.pipe(
      throttleTime(60, undefined, { leading: true, trailing: true }),
      switchMap((q) => {
        const scene = this.table.scene()?.id;
        if (!q || !scene) {
          return of(null);
        }
        const answer: Observable<AttackResponse | SpellPreview | PowerPreview> = 'attack' in q ? this.api.attack(scene, q.attack)
          : 'spell' in q ? this.api.previewSpell(scene, q.spell) : this.api.previewPower(scene, this.actorId, q.power);
        return answer.pipe(catchError((e) => {
          this.table.notify(errorMessage(e));
          return of(null);
        }));
      }),
      takeUntilDestroyed(),
    ).subscribe((r) => {
      this.attackPreview.set(r && 'preview' in r ? r.preview : null);
      this.powerPreview.set(r && 'power' in r ? r : null);
      this.spellPreview.set(r && 'targets' in r && !('power' in r) ? r : null);
    });
  }

  start(token: Token): void {
    this.open.set(true);
    this.outcome.set('');
    this.clear();
    if (this.actorId !== token.id) {
      this.options.set(null);
    }
    this.actorId = token.id;
    this.loadOptions();
  }

  private loadOptions(): void {
    const id = this.actorId;
    const scene = this.table.scene()!.id;
    this.api.actions(scene, id).subscribe({
      next: (o) => {
        if (this.actorId !== id) {
          return;
        }
        this.options.set(o);
        // Acabaram os ataques desta opção: volta à lista, onde os golpes liberados aparecem.
        if (!this.roll() && this.attackIndex() !== null && o.attacks[this.attackIndex()!]?.blocked) {
          this.clear();
        }
      },
      // O token pode ter saído da mesa entre um comando e outro.
      error: () => this.actorId === id && this.options.set(null),
    });
  }

  close(): void {
    this.open.set(false);
    this.clear();
  }

  /** Volta para a lista de ações. */
  clear(): void {
    this.attackIndex.set(null);
    this.spell.set(null);
    this.power.set(null);
    this.item.set(null);
    this.ignoreDefenses.set(false);
    this.slotLevel.set(null);
    this.spendSlot.set(true);
    this.targetId.set(null);
    this.targetIds.set([]);
    this.point.set(null);
    this.excluded.set([]);
    this.cover.set('NONE');
    this.resetRoll();
    this.queries.next(null);
  }

  chooseAttack(index: number): void {
    this.clear();
    this.outcome.set('');
    this.attackIndex.set(index);
  }

  chooseSpell(spell: Spell): void {
    this.clear();
    this.outcome.set('');
    this.spell.set(spell);
    this.slotLevel.set(spell.level || null);
  }

  choosePower(power: Power): void {
    this.clear();
    this.outcome.set('');
    this.power.set(power);
    this.powerCost.set(power.cost || 1);
    this.refresh();
  }

  chooseItem(entry: { key: string; item: Item }): void {
    this.clear();
    this.outcome.set('');
    this.item.set(entry);
  }

  useItem(amount: number | null): void {
    const [actor, key, target] = [this.actorId, this.item()!.key, this.targetId()];
    this.table.run((api, scene) => api.useItem(scene, actor, key, target, amount), (b) => {
      this.clear();
      this.outcome.set(b.chronicle[0]?.message ?? '');
    });
  }

  applyFollowUp(): void {
    const next = this.followUp();
    if (next) {
      this.choosePower(next.power);
      this.targetIds.set([next.targetId]);
      this.refresh();
    }
  }

  setPowerCost(cost: number): void {
    this.powerCost.set(cost);
    this.refresh();
  }

  toggleRider(id: string): void {
    // Destruição Divina gasta um espaço por golpe: escolher um nível solta o outro.
    const exclusive = (x: string) => x !== id && x.startsWith('destruicao-') && id.startsWith('destruicao-');
    this.riders.update((ids) => (ids.includes(id) ? ids.filter((i) => i !== id) : [...ids.filter((x) => !exclusive(x)), id]));
  }

  usePower(amount: number | null, amounts: Record<string, number>, saves: Record<string, number>): void {
    const request = { ...this.powerRequest(), amount, amounts, saves };
    const actor = this.actorId;
    this.table.run((api, scene) => api.usePower(scene, actor, request), (b) => {
      this.clear();
      this.outcome.set(b.chronicle[0]?.message ?? '');
    });
  }

  aim(at: Aim): void {
    if (this.item()) {
      this.targetId.set(at.tokenId === this.actorId ? null : at.tokenId);
    } else if (this.power()?.targets === 'ONE') {
      if (at.tokenId) {
        this.targetIds.set([at.tokenId]);
        this.refresh();
      }
    } else if (this.isAttack()) {
      if (at.tokenId) {
        this.targetId.set(at.tokenId);
        this.outcome.set('');
        this.resetRoll();
        this.refresh();
      }
    } else if (this.hasArea()) {
      this.point.set({ x: at.x, y: at.y });
      this.excluded.set([]);
      this.refresh();
    } else if (at.tokenId) {
      const id = at.tokenId;
      this.targetIds.update((ids) => (ids.includes(id) ? ids.filter((i) => i !== id) : [...ids, id]));
      this.refresh();
    }
  }

  /** Antes do clique, a área acompanha o cursor. */
  hover(at: Aim): void {
    if (this.hasArea() && !this.point()) {
      this.queries.next({ spell: this.spellRequest(at) });
    }
  }

  setCover(cover: Cover): void {
    this.cover.set(cover);
    this.resetRoll();
    this.refresh();
  }

  setMode(mode: RollMode | null): void {
    this.resetRoll();
    this.forceMode.set(mode);
    this.refresh();
  }

  setSlot(level: number): void {
    this.slotLevel.set(level);
    this.refresh();
  }

  toggleTarget(id: string): void {
    this.excluded.update((ids) => (ids.includes(id) ? ids.filter((i) => i !== id) : [...ids, id]));
  }

  rollAttack(d20: number[]): void {
    this.d20.set(d20);
    this.resolve({ ...this.attackRequest(), d20 });
  }

  /** damageDice é a soma dos dados da arma; extraDamage traz as outras parcelas por id. */
  applyDamage(damageDice: number, extraDamage: Record<string, number>): void {
    this.resolve({ ...this.attackRequest(), d20: this.d20(), damageDice, extraDamage, forceFactor: this.forceFactor() });
  }

  cast(saves: Record<string, number>, dice: number | null): void {
    const at = this.point() ?? { x: 0, y: 0 };
    const request = { ...this.spellRequest(at), targetIds: this.affected().map((t) => t.tokenId), saves, dice,
      ignoreDefenses: this.ignoreDefenses() };
    this.table.run((api, scene) => api.cast(scene, request), (b) => {
      this.clear();
      this.outcome.set(b.chronicle[0]?.message ?? '');
    });
  }

  private resolve(request: AttackRequest): void {
    const scene = this.table.scene();
    if (!scene || this.table.busy()) {
      return;
    }
    this.table.busy.set(true);
    this.api.attack(scene.id, request).subscribe({
      next: (r) => {
        this.table.busy.set(false);
        this.attackPreview.set(r.preview);
        if (r.board) {
          // Continua no mesmo alvo: quem tem Ataque Extra já pode jogar de novo.
          this.table.board.set(r.board);
          this.outcome.set(r.board.chronicle[0]?.message ?? '');
          this.resetRoll();
          const power = this.options()?.powers.find((p) => p.power.id === r.effect)?.power;
          this.followUp.set(power ? { power, targetId: request.targetId } : null);
          this.refresh();
        } else {
          this.riders.set((r.roll?.parts ?? []).filter((p) => p.optional && p.selected).map((p) => p.id));
          this.roll.set(r.roll);
        }
      },
      error: (e) => {
        this.table.busy.set(false);
        this.table.notify(errorMessage(e));
      },
    });
  }

  private resetRoll(): void {
    this.followUp.set(null);
    this.attempt.update((n) => n + 1);
    this.roll.set(null);
    this.d20.set([]);
    this.forceMode.set(null);
    this.forceFactor.set(null);
    this.riders.set([]);
  }

  private refresh(): void {
    if (this.item()) {
      return; // não tem prévia: a única escolha é em quem usar
    }
    if (this.power()) {
      this.queries.next({ power: this.powerRequest() });
    } else if (this.isAttack()) {
      this.queries.next(this.targetId() ? { attack: this.attackRequest() } : null);
    } else if (this.hasArea()) {
      this.queries.next(this.point() ? { spell: this.spellRequest(this.point()!) } : null);
    } else {
      this.queries.next(this.targetIds().length ? { spell: this.spellRequest({ x: 0, y: 0 }) } : null);
    }
  }

  private attackRequest(): AttackRequest {
    return {
      attackerId: this.actorId, targetId: this.targetId()!, attack: this.attackIndex(), spellId: this.spell()?.id ?? null,
      slotLevel: this.slotLevel(), spendSlot: !!this.spell() && this.spendSlot(), cover: this.cover(), forceMode: this.forceMode(),
    };
  }

  private powerRequest(): PowerRequest {
    const p = this.power()!;
    return { powerId: p.id, cost: p.variableCost ? this.powerCost() : null, targetIds: this.targetIds() };
  }

  private spellRequest(at: { x: number; y: number }): SpellRequest {
    return {
      casterId: this.actorId, spellId: this.spell()!.id, slotLevel: this.slotLevel(), spendSlot: this.spendSlot(),
      x: at.x, y: at.y, targetIds: this.hasArea() ? null : this.targetIds(),
    };
  }
}
