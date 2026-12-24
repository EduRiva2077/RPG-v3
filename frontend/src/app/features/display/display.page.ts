import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { catchError, exhaustMap, of, switchMap, timer } from 'rxjs';
import { Api } from '../../core/api';
import { Display } from '../../core/models';
import { BoardComponent } from '../table/board.component';
import { TurnStripComponent } from '../table/turn-strip.component';

const REFRESH_MS = 1000;

/** Tela para TV ou projetor. Só leitura; o backend já remove tudo que é segredo do Mestre. */
@Component({
  selector: 'tebm-display-page',
  imports: [BoardComponent, TurnStripComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (state(); as s) {
      <tebm-board [interactive]="false" [widthM]="s.widthM" [heightM]="s.heightM" [terrain]="s.terrain"
        [mapAssetId]="s.mapAssetId" [gridEnabled]="s.gridEnabled" [tokens]="s.tokens" [activeId]="s.activeTokenId" />
      <header>
        <h1>{{ s.sceneName }}</h1>
        @if (s.round) {
          <tebm-turn-strip [interactive]="false" [round]="s.round" [order]="s.turnOrder" [tokens]="s.tokens" [activeId]="s.activeTokenId" />
        }
        @if (active(); as t) { <p>Vez de <strong>{{ t.name }}</strong></p> }
      </header>
    }
    @if (offline()) { <p class="panel offline" role="status">Sem conexão com a mesa. Tentando de novo…</p> }
  `,
  styles: `
    :host { display: block; position: fixed; inset: 0; background: #080607; }
    header { position: absolute; inset: 0 0 auto; display: flex; align-items: center; gap: 2rem; padding: .9rem 1.5rem; }
    h1 { font-size: 2.2rem; white-space: nowrap; }
    header p { margin-left: auto; font-size: 1.35rem; white-space: nowrap; }
    header strong { color: var(--moon); }
    .offline { position: absolute; bottom: 1rem; left: 50%; transform: translateX(-50%); padding: .5rem 1rem; }
  `,
})
export class DisplayPage {
  private readonly api = inject(Api);
  readonly sceneId = input.required<string>();
  readonly state = signal<Display | null>(null);
  readonly offline = signal(false);
  readonly active = computed(() => this.state()?.tokens.find((t) => t.id === this.state()!.activeTokenId));
  private last = '';

  constructor() {
    toObservable(this.sceneId).pipe(
      switchMap((id) => timer(0, REFRESH_MS).pipe(
        exhaustMap(() => this.api.display(id).pipe(catchError(() => of(null)))))),
      takeUntilDestroyed(),
    ).subscribe((next) => {
      this.offline.set(!next);
      const json = JSON.stringify(next);
      if (next && json !== this.last) {
        this.last = json;
        this.state.set(next);
      }
    });
  }
}
