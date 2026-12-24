import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { Api, errorMessage } from '../../core/api';
import { Campaign, Scene, SceneRequest } from '../../core/models';
import { SceneFormComponent } from './scene-form.component';

@Component({
  selector: 'tebm-campaign-page',
  imports: [RouterLink, SceneFormComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="moonlit">
      <div class="shell">
        <a class="muted" routerLink="/">Todas as campanhas</a>
        <h1>{{ campaign()?.name ?? 'Campanha' }}</h1>
        @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
        @if (campaign()) {
          <div class="columns">
            <section class="panel scenes" aria-labelledby="scenes-title">
              <h2 id="scenes-title">Cenas</h2>
              <ul class="entries">
                @for (s of scenes(); track s.id) {
                  <li>
                    <a [routerLink]="['/mesa', s.id]">
                      <strong>{{ s.name }}</strong>
                      <span [class.muted]="!s.round" [class.fight]="s.round">
                        {{ s.round ? 'Em combate, rodada ' + s.round : 'Abrir mesa' }}
                      </span>
                    </a>
                  </li>
                } @empty {
                  <li class="entry muted">Nenhuma cena preparada. Monte a primeira ao lado.</li>
                }
              </ul>
            </section>
            <section class="panel new" aria-labelledby="new-title">
              <h2 id="new-title">Nova cena</h2>
              <tebm-scene-form [busy]="busy()" (save)="create($event)" />
            </section>
          </div>
        }
      </div>
    </main>
  `,
  styles: `
    h1 { font-size: clamp(2.6rem, 7vw, 4.6rem); margin: .4rem 0 clamp(1.5rem, 6vh, 3.5rem); overflow-wrap: anywhere; }
    h2 { font-size: 1.8rem; }
    .columns { display: grid; grid-template-columns: minmax(0, 1fr) 23rem; gap: 1.2rem; align-items: start; }
    .scenes { overflow: hidden; }
    .scenes h2 { padding: 1rem 1.1rem .4rem; }
    .new { padding: 1rem 1.1rem 1.2rem; }
    .new h2 { margin-bottom: .8rem; }
    .fight { color: var(--blood-bright); }
    @media (max-width: 52rem) { .columns { grid-template-columns: minmax(0, 1fr); } }
  `,
})
export class CampaignPage implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);

  readonly campaignId = input.required<string>();
  readonly campaign = signal<Campaign | null>(null);
  readonly scenes = signal<Scene[]>([]);
  readonly busy = signal(false);
  readonly error = signal('');

  ngOnInit(): void {
    const id = this.campaignId();
    forkJoin([this.api.campaign(id), this.api.scenes(id)]).subscribe({
      next: ([campaign, scenes]) => {
        this.campaign.set(campaign);
        this.scenes.set(scenes);
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  create(request: SceneRequest): void {
    this.busy.set(true);
    this.api.createScene(this.campaignId(), request).subscribe({
      next: (scene) => this.router.navigate(['/mesa', scene.id]),
      error: (e) => {
        this.error.set(errorMessage(e));
        this.busy.set(false);
      },
    });
  }
}
