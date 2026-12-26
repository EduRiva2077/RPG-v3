import { ChangeDetectionStrategy, Component, inject, output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ViewMode, viewOf } from '../../core/models';
import { TableStore } from './table.store';

const MODES: { id: ViewMode; label: string; hint: string }[] = [
  { id: 'AUTO', label: 'Automática', hint: 'Muda de ângulo sozinha: segue quem tem a vez e aproxima nos golpes. Fora do combate, passeia pelo grupo.' },
  { id: 'TURN', label: 'Seguir o turno', hint: 'Fica em quem tem a vez, sem trocar de plano.' },
  { id: 'MAP', label: 'Mapa inteiro', hint: 'Parada, mostrando a cena toda.' },
];

/** O que os jogadores veem na tela deles: câmera e cartões. */
@Component({
  selector: 'tebm-players-panel',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let s = store.scene()!;
    <a class="btn" [class.primary]="!s.presented" href="/exibicao" target="tebm-exibicao" (click)="present()">{{ s.presented ? 'Abrir a tela dos jogadores' : 'Mostrar esta cena' }}</a>
    <h3>Câmera</h3>
    <div class="modes" role="group" aria-label="Câmera dos jogadores">
      @for (m of modes; track m.id) {
        <button type="button" class="btn" [class.on]="s.playerView.mode === m.id" [attr.aria-pressed]="s.playerView.mode === m.id" [disabled]="store.busy()" (click)="film(m.id)">{{ m.label }}</button>
      }
      <button type="button" class="btn" [class.on]="s.playerView.mode === 'FIXED'" [disabled]="store.busy()" (click)="mine.emit()">Mostrar daqui</button>
    </div>
    <p class="muted">{{ hint(s.playerView.mode) }}</p>

    <h3>Cartão</h3>
    @if (s.handout; as h) {
      <p>Na tela: <strong>{{ h.title }}</strong></p>
      <button type="button" class="btn" [disabled]="store.busy()" (click)="clear()">Tirar da tela</button>
    }
    <form #f="ngForm" (ngSubmit)="send()">
      <label class="field"><span>Título</span><input name="title" required maxlength="120" autocomplete="off" placeholder="Carta encontrada no altar" [(ngModel)]="title" /></label>
      <label class="field"><span>Texto</span><textarea name="text" rows="4" maxlength="6000" [(ngModel)]="text"></textarea></label>
      <button class="btn" [disabled]="f.invalid || store.busy()">Mostrar aos jogadores</button>
    </form>
  `,
  styles: `
    :host, form { display: grid; gap: .7rem; }
    h3 { font-size: 1rem; color: var(--moon); margin-top: .4rem; }
    .modes { display: grid; grid-template-columns: 1fr 1fr; gap: .4rem; }
  `,
})
export class PlayersPanelComponent {
  readonly store = inject(TableStore);
  /** Pede o ângulo que o Mestre está vendo. */
  readonly mine = output<void>();
  readonly modes = MODES;
  title = '';
  text = '';

  hint(mode: ViewMode): string {
    return MODES.find((m) => m.id === mode)?.hint ?? 'Parada no ângulo que você mandou. Gire o seu mapa e clique de novo para trocar.';
  }

  present(): void {
    if (!this.store.scene()!.presented) {
      this.store.run((api, scene) => api.present(scene));
    }
  }

  film(mode: ViewMode): void {
    this.store.run((api, scene) => api.setPlayerView(scene, viewOf(mode)));
  }

  send(): void {
    const handout = { title: this.title.trim(), subtitle: null, text: this.text.trim() || null };
    this.store.run((api, scene) => api.setHandout(scene, handout), () => {
      this.title = '';
      this.text = '';
    });
  }

  clear(): void {
    this.store.run((api, scene) => api.clearHandout(scene));
  }
}
