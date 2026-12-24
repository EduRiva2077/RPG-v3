import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, errorMessage } from '../../core/api';
import { Campaign } from '../../core/models';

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

        <section class="panel" aria-label="Campanhas">
          @if (campaigns(); as list) {
            <ul class="entries">
              @for (c of list; track c.id) {
                <li>
                  <a [routerLink]="['/campanhas', c.id]">
                    <strong>{{ c.name }}</strong>
                    <span class="muted">{{ c.updatedAt | date: "d 'de' MMMM" }}</span>
                  </a>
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
    p.entry { padding: .9rem 1.1rem; }
    @media (max-width: 32rem) { form { flex-direction: column; } }
  `,
})
export class LobbyPage {
  private readonly api = inject(Api);
  private readonly router = inject(Router);

  readonly campaigns = signal<Campaign[] | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');
  name = '';

  constructor() {
    this.api.campaigns().subscribe({
      next: (list) => this.campaigns.set(list),
      error: (e) => this.error.set(errorMessage(e)),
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
