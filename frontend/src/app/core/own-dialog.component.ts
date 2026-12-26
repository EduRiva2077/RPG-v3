import { ChangeDetectionStrategy, Component, ElementRef, OnInit, afterNextRender, inject, input, output, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorMessage } from './api';
import { Forge } from './character.models';
import { OWN_KINDS, OwnDrafts, OwnKind, newOwn, ownRequest } from './own-content';
import { OwnFormComponent } from './own-form.component';

/** Criar conteúdo próprio sem sair da ficha. O que nasce aqui fica na forja da campanha. */
@Component({
  selector: 'tebm-own-dialog',
  imports: [FormsModule, OwnFormComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dialog #dialog class="panel" aria-labelledby="own-title" (close)="closed.emit()">
      <h2 id="own-title">Criar {{ info().one }}</h2>
      <p class="muted">Fica na forja da campanha, para qualquer ficha usar.</p>
      <form #f="ngForm" (ngSubmit)="save()">
        <tebm-own-form [kind]="kind()" [draft]="draft" [forge]="forge()" />
        @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
        <footer>
          <button type="button" class="btn quiet" (click)="dialog.close()">Cancelar</button>
          <button class="btn primary" [disabled]="f.invalid || busy()">Criar e usar</button>
        </footer>
      </form>
    </dialog>
  `,
  styles: `
    dialog { color: inherit; width: min(48rem, 100% - 2rem); max-height: calc(100% - 3rem); padding: 1.2rem; overflow: auto; }
    dialog::backdrop { background: #070405c0; }
    h2 { font-size: 2rem; }
    form { display: grid; gap: .9rem; margin-top: .9rem; }
    footer { display: flex; justify-content: flex-end; gap: .5rem; }
  `,
})
export class OwnDialogComponent implements OnInit {
  private readonly api = inject(Api);
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  readonly kind = input.required<OwnKind>();
  readonly campaignId = input.required<string>();
  readonly forge = input.required<Forge>();
  /** Classe já escolhida, ao criar uma subclasse. */
  readonly ofClass = input<string | null>(null);
  readonly created = output<string>();
  readonly closed = output<void>();

  readonly busy = signal(false);
  readonly error = signal('');
  draft: OwnDrafts[OwnKind] = newOwn('items');

  constructor() {
    afterNextRender(() => this.dialog().nativeElement.showModal());
  }

  ngOnInit(): void {
    this.draft = newOwn(this.kind());
    if (this.kind() === 'subclasses') {
      (this.draft as OwnDrafts['subclasses']).ofClass = this.ofClass() ?? '';
    }
  }

  info() {
    return OWN_KINDS[this.kind()];
  }

  save(): void {
    this.busy.set(true);
    this.error.set('');
    this.api.saveForged(this.campaignId(), this.kind(), null, ownRequest(this.kind(), this.draft)).subscribe({
      next: ({ id }) => this.created.emit(id),
      error: (e) => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }
}
