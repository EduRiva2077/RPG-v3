import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, Subject, catchError, of, switchMap, throttleTime, throwError } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Api, Refusal, errorMessage } from '../../core/api';
import { Board, Mode, MovePreview, TurnAction } from '../../core/models';
import { TokenDrag } from './board.component';

/** Estado da mesa aberta. A verdade é sempre a última Board devolvida pelo backend. */
@Injectable()
export class TableStore {
  private readonly api = inject(Api);
  private readonly drags = new Subject<TokenDrag | null>();
  private noticeTimer?: ReturnType<typeof setTimeout>;

  readonly board = signal<Board | null>(null);
  readonly mode = signal<Mode>('PLAY');
  readonly selectedId = signal<string | null>(null);
  readonly preview = signal<MovePreview | null>(null);
  readonly busy = signal(false);
  readonly notice = signal('');
  readonly loadError = signal('');

  readonly scene = computed(() => this.board()?.scene ?? null);
  readonly inCombat = computed(() => (this.scene()?.round ?? 0) > 0);
  readonly selected = computed(() => this.board()?.tokens.find((t) => t.id === this.selectedId()) ?? null);

  constructor() {
    this.drags.pipe(
      throttleTime(45, undefined, { leading: true, trailing: true }),
      switchMap((d) => d
        ? this.api.previewMove(this.scene()!.id, d.tokenId, d.x, d.y, this.mode()).pipe(catchError(() => of(null)))
        : of(null)),
      takeUntilDestroyed(),
    ).subscribe((p) => this.preview.set(p));
  }

  load(sceneId: string): void {
    this.api.board(sceneId).subscribe({
      next: (board) => {
        this.board.set(board);
        this.mode.set(board.tokens.length ? 'PLAY' : 'MASTER');
      },
      error: (e) => this.loadError.set(errorMessage(e)),
    });
  }

  /** Volta da ficha ou de outra aba: o que mudou lá aparece aqui. */
  reload(): void {
    const scene = this.scene();
    if (scene && !this.busy() && !this.preview()) {
      this.api.board(scene.id).subscribe({ next: (b) => this.busy() || this.board.set(b), error: () => undefined });
    }
  }

  /** Um comando por vez; o resultado substitui a mesa inteira. */
  run(command: (api: Api, sceneId: string) => Observable<Board>, done?: (board: Board) => void): void {
    const scene = this.scene();
    if (!scene || this.busy()) {
      return;
    }
    this.busy.set(true);
    command(this.api, scene.id).subscribe({
      next: (board) => {
        this.board.set(board);
        this.busy.set(false);
        this.notice.set('');
        done?.(board);
      },
      error: (e) => {
        this.busy.set(false);
        this.notify(errorMessage(e));
      },
    });
  }

  drag(d: TokenDrag): void {
    this.drags.next(d);
  }

  endDrag(): void {
    this.drags.next(null);
    this.preview.set(null);
  }

  /** Soltar pergunta antes: um destino impossível só avisa, sem mandar um comando que o servidor recusaria. */
  drop(d: TokenDrag): void {
    const mode = this.mode();
    this.endDrag();
    this.run((api, scene) => api.previewMove(scene, d.tokenId, d.x, d.y, mode).pipe(
      switchMap((p) => (p.allowed ? api.move(scene, d.tokenId, d.x, d.y, mode) : refuse(p.reason ?? 'Movimento impossível')))));
  }

  turnAction(tokenId: string, action: TurnAction): void {
    this.run((api, scene) => api.actions(scene, tokenId).pipe(
      switchMap(({ refusals }) => (refusals[action] ? refuse(refusals[action]) : api.turnAction(scene, tokenId, action)))));
  }

  undo(): void {
    if (this.board()?.canUndo) {
      this.run((api, scene) => api.undo(scene));
    }
  }

  nextTurn(select: (id: string | null) => void): void {
    this.run((api, scene) => api.nextTurn(scene), (b) => select(b.scene.activeTokenId));
  }

  notify(message: string): void {
    clearTimeout(this.noticeTimer);
    this.notice.set(message);
    this.noticeTimer = setTimeout(() => this.notice.set(''), 6000);
  }
}

const refuse = (reason: string): Observable<never> => throwError(() => new Refusal(reason.replace(/\.?$/, '.')));
