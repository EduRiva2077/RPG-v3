import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { Observable } from 'rxjs';
import { Api, errorMessage } from '../../core/api';
import { Character, Forge, NO_FORGE } from '../../core/character.models';
import { Item } from '../../core/models';
import { OwnDialogComponent } from '../../core/own-dialog.component';
import { InventoryComponent } from '../character/inventory.component';
import { TableStore } from './table.store';

export const handoutOf = (i: Item) => ({ title: i.name, subtitle: i.rarity, text: i.description });

/** A mochila de quem está selecionado, durante o jogo: cada mudança já vale na mesa. */
@Component({
  selector: 'tebm-pack-panel',
  imports: [InventoryComponent, OwnDialogComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (character(); as c) {
      <tebm-inventory [entries]="c.sheet.inventory" [coins]="c.sheet.coins" [pack]="c.derived.pack" [own]="forge().items" [companions]="companions()"
        [canShow]="true" [busy]="busy()" (added)="run(api.addItem(c.id, $event.id, 1))" (changed)="run(api.changeItem(c.id, $event))"
        (removed)="run(api.removeItem(c.id, $event))" (given)="run(api.giveItem(c.id, $event.key, $event.to, 1))"
        (coinsChanged)="run(api.setCoins(c.id, $event))" (shown)="show($event)" (create)="creating.set(true)" />
      @if (creating()) {
        <tebm-own-dialog kind="items" [campaignId]="c.campaignId" [forge]="forge()" (created)="born($event)" (closed)="creating.set(false)" />
      }
    } @else { <p class="muted">Abrindo a mochila…</p> }
  `,
})
export class PackPanelComponent {
  readonly api = inject(Api);
  private readonly store = inject(TableStore);
  readonly characterId = input.required<string>();

  readonly character = signal<Character | null>(null);
  readonly forge = signal<Forge>(NO_FORGE);
  private readonly party = signal<Character[]>([]);
  readonly companions = computed(() => this.party().filter((c) => c.id !== this.characterId()).map((c) => ({ id: c.id, name: c.sheet.name })));
  readonly busy = signal(false);
  readonly creating = signal(false);

  constructor() {
    // Beber uma poção ou desfazer na mesa também muda a mochila.
    effect(() => {
      const id = this.characterId();
      if (this.store.board() && !untracked(this.busy)) {
        this.api.character(id).subscribe({ next: (c) => id === this.characterId() && this.character.set(c), error: (e) => this.store.notify(errorMessage(e)) });
      }
    });
    effect(() => {
      const campaign = this.store.scene()!.campaignId;
      untracked(() => {
        if (!this.party().length) {
          this.api.characters(campaign).subscribe({ next: (c) => this.party.set(c), error: () => undefined });
          this.loadForge(campaign);
        }
      });
    });
  }

  private loadForge(campaign: string): void {
    this.api.forge(campaign).subscribe({ next: (f) => this.forge.set(f), error: () => undefined });
  }

  run(command: Observable<Character>): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    command.subscribe({
      next: (c) => {
        this.character.set(c);
        this.busy.set(false);
        this.store.reload(); // CA, PV e poderes do token seguem os itens
      },
      error: (e) => {
        this.busy.set(false);
        this.store.notify(errorMessage(e));
      },
    });
  }

  born(itemId: string): void {
    const c = this.character()!;
    this.creating.set(false);
    this.loadForge(c.campaignId);
    this.run(this.api.addItem(c.id, itemId, 1));
  }

  show(item: Item): void {
    this.store.run((api, scene) => api.setHandout(scene, handoutOf(item)), () => this.store.notify(`${item.name} está na tela dos jogadores.`));
  }
}
