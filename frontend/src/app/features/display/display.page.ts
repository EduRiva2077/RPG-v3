import { ChangeDetectionStrategy, Component, HostListener, computed, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { catchError, exhaustMap, map, of, switchMap, timer } from 'rxjs';
import { Api } from '../../core/api';
import { BoardToken, Display } from '../../core/models';
import { ultrawide } from '../../core/screen';
import { BoardComponent } from '../table/board.component';
import { TurnStripComponent } from '../table/turn-strip.component';

const REFRESH_MS = 1000;

/**
 * Tela dos jogadores: só leitura, e o backend já remove tudo que é segredo do Mestre. Sem sceneId na rota,
 * acompanha a cena que ele estiver mostrando. No ultrawide, turnos e grupo ficam nas laterais do mapa.
 */
@Component({
  selector: 'tebm-display-page',
  imports: [BoardComponent, TurnStripComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (state(); as s) {
      <tebm-board [interactive]="false" [insets]="insets()" [labelSize]="labelSize()" [widthM]="s.widthM" [heightM]="s.heightM"
        [terrain]="s.terrain" [mapAssetId]="s.mapAssetId" [gridEnabled]="s.gridEnabled" [tokens]="s.tokens"
        [activeId]="s.activeTokenId" [fogEnabled]="s.fogEnabled" [revealed]="s.revealed" [walls]="s.walls" [props]="s.props" [cue]="s.cue" [looks]="s.looks" />
      @if (wide()) {
        <section class="rail left">
          <h1>{{ s.sceneName }}</h1>
          @if (s.round) {
            <p class="round">Rodada {{ s.round }}</p>
            <ol class="queue" aria-label="Ordem de iniciativa">
              @for (t of queue(); track t.id) {
                <li [attr.data-kind]="t.kind" [class.active]="t.id === s.activeTokenId" [class.defeated]="t.defeated">{{ t.name }}</li>
              }
            </ol>
          }
        </section>
        <section class="rail right">
          @if (active(); as t) { <p class="turn">Vez de<strong [attr.data-kind]="t.kind">{{ t.name }}</strong></p> }
          <ul class="party" aria-label="Grupo">
            @for (t of party(); track t.id) {
              <li [attr.data-kind]="t.kind" [class.defeated]="t.defeated">
                <span class="name">{{ t.name }}</span><span class="hp">{{ t.hitPoints }}/{{ t.maxHitPoints }}</span>
                <span class="life"><span [style.width.%]="(100 * (t.hitPoints ?? 0)) / (t.maxHitPoints || 1)"></span></span>
                @if (t.conditions.length) { <span class="conditions">{{ conditions(t) }}</span> }
              </li>
            }
          </ul>
        </section>
      } @else {
        <header>
          <h1>{{ s.sceneName }}</h1>
          @if (s.round) {
            <tebm-turn-strip [interactive]="false" [round]="s.round" [order]="s.turnOrder" [tokens]="s.tokens" [activeId]="s.activeTokenId" />
          }
          @if (active(); as t) { <p>Vez de <strong>{{ t.name }}</strong></p> }
        </header>
      }
    } @else if (!offline()) {
      <p class="waiting">Aguardando o Mestre mostrar uma cena</p>
    }
    @if (offline()) { <p class="panel offline" role="status">Sem conexão com a mesa. Tentando de novo…</p> }
    @if (!fullscreen()) { <button type="button" class="btn full" (click)="enterFullscreen()">Tela cheia</button> }
  `,
  styles: `
    :host { display: block; position: fixed; inset: 0; background: #080607; }
    header { position: absolute; inset: 0 0 auto; display: flex; align-items: center; gap: 2rem; padding: .9rem 1.5rem; }
    h1 { font-size: 2.2rem; white-space: nowrap; }
    header p { margin-left: auto; font-size: 1.35rem; white-space: nowrap; }
    header strong { color: var(--moon); }
    .offline { position: absolute; bottom: 1rem; left: 50%; transform: translateX(-50%); padding: .5rem 1rem; }
    .waiting { display: grid; place-content: center; height: 100%; font: 500 2.4rem var(--display); color: var(--ash); }
    .full { position: absolute; left: 1rem; bottom: 1rem; }

    /* Tudo nas laterais escala com a altura: é lido da mesa, a metros de distância. */
    .rail { position: absolute; top: 0; bottom: 0; width: 17vw; padding: 3.2vh 1.6vw; overflow: hidden; display: flex; flex-direction: column; }
    .left { left: 0; }
    .right { right: 0; }
    .rail h1 { font-size: 5vh; white-space: normal; overflow-wrap: anywhere; }
    .round { margin-top: 1.4vh; font-size: 2.6vh; color: var(--moon); }
    .rail ul, .rail ol { list-style: none; margin: 0; padding: 0; }
    [data-kind] { --kind: var(--enemy); }
    [data-kind=PLAYER] { --kind: var(--player); }
    [data-kind=ALLY] { --kind: var(--ally); }
    .queue { margin-top: 2vh !important; display: grid; gap: .5vh; }
    .queue li { padding: .7vh .8vw; border-radius: var(--radius); font-size: 2.7vh; font-weight: 500; line-height: 1.2; color: var(--kind); overflow-wrap: anywhere; }
    .queue .active { background: var(--moon); color: #1c1013; font-weight: 700; }
    .queue .defeated { opacity: .5; text-decoration: line-through; }
    .turn { font-size: 2.6vh; color: var(--ash); }
    .turn strong { display: block; font: 500 6vh/1 var(--display); color: var(--kind); overflow-wrap: anywhere; }
    .party { margin-top: auto !important; display: grid; gap: 2vh; }
    .party li { display: grid; grid-template-columns: 1fr auto; gap: .3vh .6vw; font-size: 2.7vh; line-height: 1.2; }
    .party .name { color: var(--kind); font-weight: 700; overflow-wrap: anywhere; }
    .party .hp { font-weight: 700; font-variant-numeric: tabular-nums; }
    .life { grid-column: 1 / -1; height: .9vh; border-radius: .5vh; background: #2a2025; overflow: hidden; }
    .life span { display: block; height: 100%; background: var(--kind); transition: width .4s ease-out; }
    .conditions { grid-column: 1 / -1; font-size: 2.1vh; color: var(--moon); }
    .party .defeated { opacity: .6; }
  `,
})
export class DisplayPage {
  private readonly api = inject(Api);
  readonly sceneId = input<string>();
  readonly wide = ultrawide();
  readonly state = signal<Display | null>(null);
  readonly offline = signal(false);
  readonly fullscreen = signal(!!document.fullscreenElement);
  private readonly viewport = signal({ w: innerWidth, h: innerHeight });

  readonly insets = computed(() => {
    const { w } = this.viewport();
    return this.wide() ? { top: 24, right: w * 0.17, bottom: 44, left: w * 0.17 } : { top: 76, right: 20, bottom: 28, left: 20 };
  });
  readonly labelSize = computed(() => Math.max(1, this.viewport().h / 900));
  readonly active = computed(() => this.state()?.tokens.find((t) => t.id === this.state()!.activeTokenId));
  readonly queue = computed(() => {
    const s = this.state();
    return (s?.turnOrder ?? []).map((id) => s!.tokens.find((t) => t.id === id)).filter((t): t is BoardToken => !!t);
  });
  readonly party = computed(() => this.state()?.tokens.filter((t) => t.kind !== 'ENEMY') ?? []);
  private last = '';

  constructor() {
    toObservable(this.sceneId).pipe(
      switchMap((id) => timer(0, REFRESH_MS).pipe(
        exhaustMap(() => this.api.display(id).pipe(map((d) => d ?? null), catchError(() => of('offline' as const)))))),
      takeUntilDestroyed(),
    ).subscribe((next) => {
      this.offline.set(next === 'offline');
      const json = JSON.stringify(next);
      if (next !== 'offline' && json !== this.last) {
        this.last = json;
        this.state.set(next);
      }
    });
  }

  conditions(t: BoardToken): string {
    return t.conditions.map((c) => c.label).join(', ');
  }

  enterFullscreen(): void {
    void document.documentElement.requestFullscreen?.();
  }

  @HostListener('window:resize')
  onResize(): void {
    this.viewport.set({ w: innerWidth, h: innerHeight });
  }

  @HostListener('document:fullscreenchange')
  onFullscreen(): void {
    this.fullscreen.set(!!document.fullscreenElement);
  }
}
