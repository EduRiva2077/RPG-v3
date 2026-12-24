import {
  ChangeDetectionStrategy, Component, HostListener, OnInit, computed, inject, input, signal, viewChild,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { catchError, of } from 'rxjs';
import { Api, errorMessage } from '../../core/api';
import { Creature, SceneRequest, TokenRequest } from '../../core/models';
import { SceneFormComponent } from '../campaign/scene-form.component';
import { BoardComponent } from './board.component';
import { ContextBarComponent } from './context-bar.component';
import { InitiativeDialogComponent } from './initiative-dialog.component';
import { TableStore } from './table.store';
import { TokenFormComponent, toRequest } from './token-form.component';
import { TurnStripComponent } from './turn-strip.component';

type Panel = 'enemies' | 'character' | 'scene' | 'chronicle' | 'sheet';

@Component({
  selector: 'tebm-table-page',
  imports: [
    RouterLink, BoardComponent, ContextBarComponent, InitiativeDialogComponent, SceneFormComponent,
    TokenFormComponent, TurnStripComponent,
  ],
  providers: [TableStore],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './table.page.html',
  styleUrl: './table.page.scss',
})
export class TablePage implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly store = inject(TableStore);
  readonly sceneId = input.required<string>();
  private readonly map = viewChild(BoardComponent);

  readonly panel = signal<Panel | null>(null);
  readonly rollingInitiative = signal(false);
  readonly conditions = toSignal(this.api.conditions().pipe(catchError(() => of([]))), { initialValue: [] });
  readonly bestiary = toSignal(this.api.bestiary().pipe(catchError(() => of([]))), { initialValue: [] });
  readonly master = computed(() => this.store.mode() === 'MASTER');

  ngOnInit(): void {
    this.store.load(this.sceneId());
  }

  toggle(panel: Panel): void {
    this.panel.update((p) => (p === panel ? null : panel));
  }

  setMode(mode: 'MASTER' | 'PLAY'): void {
    this.map()?.cancelDrag();
    this.store.mode.set(mode);
    if (mode === 'PLAY' && this.panel() !== 'chronicle' && this.panel() !== 'sheet') {
      this.panel.set(null);
    }
  }

  select(id: string | null): void {
    this.store.selectedId.set(id);
    if (!id && this.panel() === 'sheet') {
      this.panel.set(null);
    }
  }

  addCreature(c: Creature): void {
    const tokens = this.store.board()!.tokens;
    const numbers = tokens
      .map((t) => (t.name === c.name ? 1 : t.name.startsWith(c.name + ' ') ? Number(t.name.slice(c.name.length + 1)) : 0))
      .filter((n) => !Number.isNaN(n));
    const last = Math.max(0, ...numbers);
    this.add({
      name: last ? `${c.name} ${last + 1}` : c.name, subtitle: c.subtitle, kind: 'ENEMY', size: c.size, icon: c.icon,
      imageAssetId: null, hidden: false, maxHitPoints: c.hitPoints, armorClass: c.armorClass, speedM: c.speedM,
      initiative: null, abilities: c.abilities, notes: null,
    });
  }

  addCharacter(sheet: TokenRequest): void {
    this.add(sheet, () => this.panel.set(null));
  }

  private add(sheet: TokenRequest, done?: () => void): void {
    const at = this.map()!.center();
    this.store.run((api, scene) => api.createToken(scene, sheet, at.x, at.y), (b) => {
      this.select(b.tokens[b.tokens.length - 1].id);
      done?.();
    });
  }

  editSelected(sheet: TokenRequest): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.editToken(scene, id, sheet), () => this.panel.set(null));
  }

  toggleHidden(): void {
    const token = this.store.selected()!;
    this.store.run((api, scene) => api.editToken(scene, token.id, { ...toRequest(token), hidden: !token.hidden }));
  }

  removeSelected(): void {
    const token = this.store.selected();
    if (token && confirm(`Remover ${token.name} da cena? Isso não pode ser desfeito.`)) {
      this.store.run((api, scene) => api.deleteToken(scene, token.id), () => this.select(null));
    }
  }

  changeHitPoints(delta: number): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.hitPoints(scene, id, delta));
  }

  changeConditions(ids: string[]): void {
    const id = this.store.selectedId()!;
    this.store.run((api, scene) => api.setConditions(scene, id, ids));
  }

  saveScene(request: SceneRequest): void {
    this.store.run((api, scene) => api.updateScene(scene, request), () => {
      this.panel.set(null);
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

  startCombat(initiatives: Record<string, number>): void {
    this.store.run((api, scene) => api.startCombat(scene, initiatives), (b) => {
      this.rollingInitiative.set(false);
      this.setMode('PLAY');
      this.select(b.scene.activeTokenId);
    });
  }

  endCombat(): void {
    this.store.run((api, scene) => api.endCombat(scene));
  }

  signed(n: number): string {
    return n < 0 ? `−${-n}` : `+${n}`;
  }

  @HostListener('document:keydown', ['$event'])
  onKey(e: KeyboardEvent): void {
    const target = e.target as HTMLElement;
    if (this.rollingInitiative() || !this.store.board() || target.closest('input, textarea, select')) {
      return;
    }
    if (e.key === 'Escape') {
      if (this.map()?.drag()) {
        this.map()!.cancelDrag();
      } else {
        this.panel.set(null);
        this.select(null);
      }
    } else if ((e.ctrlKey || e.metaKey) && !e.shiftKey && e.key.toLowerCase() === 'z') {
      e.preventDefault();
      this.store.undo();
    } else if (e.key === ' ' && !target.closest('button, a')) {
      e.preventDefault();
      this.setMode(this.master() ? 'PLAY' : 'MASTER');
    } else if (e.key === 'Delete' && this.master()) {
      this.removeSelected();
    }
  }
}
