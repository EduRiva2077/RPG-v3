import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, effect, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Observable, forkJoin, retry, tap, throwError, timer } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Api, errorMessage, unavailable } from '../../core/api';
import { Campaign } from '../../core/models';

const RETRY_MS = 3000;
const STARTUP_MS = 5 * 60_000;

@Component({
  selector: 'tebm-lobby-page',
  imports: [DatePipe, FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="moonlit">
      <div class="shell">
        <h1>The Elden<br />BloodMoon</h1>
        <p class="lead">O tabuleiro do Mestre para a mesa presencial.</p>

        <form (ngSubmit)="create()">
          <label class="visually-hidden" for="name">Nome da nova campanha</label>
          <input id="name" name="name" maxlength="120" autocomplete="off" placeholder="Nome da nova campanha"
                 [(ngModel)]="name" />
          <button class="btn primary" [disabled]="busy() || !name.trim()">Criar campanha</button>
        </form>
        @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
        @if (waiting(); as w) {
          <p class="lead" role="status">{{ w === 'STARTING' ? 'A mesa está iniciando. Em um computador modesto isso leva alguns minutos; esta página abre sozinha.'
            : 'O sistema continua indisponível. Confira no terminal com docker compose ps; esta página segue tentando.' }}</p>
        }

        @if (noBooks()) {
          <p class="error books" role="alert">Faltam livros na pasta <strong>livros</strong>: magias, bestiário, itens e Oráculo ficam incompletos. O README explica como recuperá-los.</p>
        }

        <section class="panel" aria-label="Campanhas">
          @if (campaigns(); as list) {
            <ul class="entries">
              @for (c of list; track c.id) {
                <li class="campaign">
                  @if (editing() === c.id) {
                    <form class="rename" (ngSubmit)="saveEdit(c)" (keydown.escape)="editing.set(null)">
                      <input #field name="rename" maxlength="120" autocomplete="off" aria-label="Nome da campanha" [(ngModel)]="newName" />
                      <label class="check"><input type="checkbox" name="divine" [(ngModel)]="newDivine" /> Usar Deuses e Divindades (Posto Divino)</label>
                      <button class="btn primary" [disabled]="busy() || !newName.trim()">Salvar</button>
                      <button type="button" class="btn quiet" (click)="editing.set(null)">Cancelar</button>
                    </form>
                  } @else {
                    <a [routerLink]="['/campanhas', c.id]">
                      <strong>{{ c.name }}</strong>
                      <span class="muted">{{ c.updatedAt | date: "d 'de' MMMM" }}</span>
                    </a>
                    <button type="button" class="btn quiet" [disabled]="busy()" [attr.aria-label]="'Editar ' + c.name" (click)="edit(c)">Editar</button>
                    <button type="button" class="btn quiet" [disabled]="busy()" [attr.aria-label]="'Excluir ' + c.name" (click)="remove(c)">Excluir</button>
                  }
                </li>
              } @empty {
                <li class="entry muted">Nenhuma campanha ainda. Dê um nome à primeira para começar.</li>
              }
            </ul>
          } @else if (!error()) {
            <p class="entry muted">Carregando campanhas…</p>
          }
        </section>
      </div>
    </main>
  `,
  styles: `
    h1 { font-size: clamp(3.4rem, 10vw, 7rem); line-height: .86; }
    .lead { margin: 1.2rem 0 clamp(2rem, 8vh, 4.5rem); font-size: 1.25rem; color: #cfc0bd; }
    form { display: flex; gap: .6rem; max-width: 38rem; margin-bottom: 1rem; }
    section { max-width: 38rem; margin-top: 1rem; overflow: hidden; }
    .campaign { display: flex; align-items: center; gap: .3rem; padding-right: .6rem; border-bottom: 1px solid var(--line); }
    .campaign:last-child { border-bottom: 0; }
    .campaign a { flex: 1; min-width: 0; border-bottom: 0; }
    .campaign strong { overflow-wrap: anywhere; }
    .campaign a .muted { white-space: nowrap; }
    form.rename { flex: 1; flex-wrap: wrap; margin: 0; max-width: none; padding: .55rem 0 .55rem .6rem; }
    .rename > input { flex: 1; min-width: 0; }
    .rename .check { order: 1; flex-basis: 100%; }
    .books { max-width: 38rem; }
    p.entry { padding: .9rem 1.1rem; }
    @media (max-width: 32rem) {
      form { flex-direction: column; }
      .campaign { flex-wrap: wrap; justify-content: flex-end; padding-bottom: .4rem; }
      .campaign a { flex-basis: 100%; }
    }
  `,
})
export class LobbyPage {
  private readonly api = inject(Api);
  private readonly router = inject(Router);

  readonly campaigns = signal<Campaign[] | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');
  /** Sem resposta do sistema: iniciando ou parado. */
  readonly waiting = signal<'STARTING' | 'DOWN' | null>(null);
  readonly noBooks = signal(false);
  readonly editing = signal<string | null>(null);
  private readonly field = viewChild<ElementRef<HTMLInputElement>>('field');
  name = '';
  newName = '';
  newDivine = false;

  constructor() {
    effect(() => this.field()?.nativeElement.focus());
    const since = Date.now();
    this.api.campaigns().pipe(
      retry({ delay: (e) => {
        if (!unavailable(e)) {
          return throwError(() => e);
        }
        this.error.set(errorMessage(e));
        this.waiting.set(Date.now() - since < STARTUP_MS ? 'STARTING' : 'DOWN');
        return timer(RETRY_MS);
      } }),
      tap(() => this.waiting() && this.error.set('')),
      takeUntilDestroyed(),
    ).subscribe({
      next: (list) => {
        this.waiting.set(null);
        this.campaigns.set(list);
        this.api.health().subscribe({ next: (h) => this.noBooks.set(h.oracle === 'NO_BOOKS'), error: () => undefined });
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  edit(c: Campaign): void {
    this.newName = c.name;
    this.newDivine = c.divineRules;
    this.editing.set(c.id);
  }

  saveEdit(c: Campaign): void {
    const name = this.newName.trim();
    if (!name || this.busy()) {
      return;
    }
    this.run(this.api.editCampaign(c.id, name, this.newDivine), (saved) => {
      this.campaigns.update((list) => list!.map((x) => (x.id === c.id ? saved : x)));
      this.editing.set(null);
    });
  }

  /** Conta o que existe dentro antes de perguntar: o Mestre precisa saber o que vai perder. */
  remove(c: Campaign): void {
    this.run(forkJoin([this.api.scenes(c.id), this.api.characters(c.id)]), ([scenes, sheets]) => {
      const lost = [count(scenes.length, 'cena', 'cenas'), count(sheets.length, 'ficha', 'fichas')].filter(Boolean).join(' e ');
      const message = `Excluir a campanha "${c.name}"${lost ? ` com ${lost}` : ''}? Tudo o que foi criado nela será apagado. Isso não pode ser desfeito.`;
      if (confirm(message)) {
        this.run(this.api.deleteCampaign(c.id), () => this.campaigns.update((list) => list!.filter((x) => x.id !== c.id)));
      }
    });
  }

  private run<T>(call: Observable<T>, done: (result: T) => void): void {
    this.busy.set(true);
    this.error.set('');
    call.subscribe({
      next: (result) => {
        this.busy.set(false);
        done(result);
      },
      error: (e) => {
        this.error.set(errorMessage(e));
        this.busy.set(false);
      },
    });
  }

  create(): void {
    const name = this.name.trim();
    if (!name || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.api.createCampaign(name).subscribe({
      next: (c) => this.router.navigate(['/campanhas', c.id]),
      error: (e) => {
        this.error.set(errorMessage(e));
        this.busy.set(false);
      },
    });
  }
}

const count = (n: number, one: string, many: string) => (n ? `${n} ${n === 1 ? one : many}` : '');
