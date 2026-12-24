import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { catchError, forkJoin, of } from 'rxjs';
import { Api, errorMessage } from '../../core/api';
import { Character } from '../../core/character.models';
import { Compendium } from '../../core/compendium';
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
            <div class="left">
            <section class="panel scenes" aria-labelledby="characters-title">
              <h2 id="characters-title">Personagens</h2>
              <ul class="entries">
                @for (c of characters(); track c.id) {
                  <li>
                    <a [routerLink]="['personagens', c.id]">
                      <strong>{{ c.sheet.name }}</strong>
                      <span class="muted">{{ classLabel(c) }} {{ c.level }}, {{ c.experience.toLocaleString('pt-BR') }} XP</span>
                      @if (c.canLevelUp) { <span class="ready">Pode subir de nível</span> }
                    </a>
                  </li>
                } @empty { <li class="entry muted">Nenhuma ficha ainda.</li> }
              </ul>
              <div class="links">
                <a class="btn" routerLink="personagens/novo">Criar personagem</a>
                <a class="btn quiet" routerLink="forja">Forja de armas, magias e ataques</a>
              </div>
            </section>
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
            </div>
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
    .left { display: grid; gap: 1.2rem; }
    .links { display: flex; flex-wrap: wrap; gap: .5rem; padding: .8rem 1.1rem 1.1rem; }
    .entries a { flex-wrap: wrap; }
    .entries strong { flex: 1; }
    .ready { color: var(--moon); font-weight: 700; }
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
  readonly characters = signal<Character[]>([]);
  private readonly classes = toSignal(inject(Compendium).classes.pipe(catchError(() => of([]))), { initialValue: [] });
  readonly busy = signal(false);
  readonly error = signal('');

  ngOnInit(): void {
    const id = this.campaignId();
    forkJoin([this.api.campaign(id), this.api.scenes(id), this.api.characters(id)]).subscribe({
      next: ([campaign, scenes, characters]) => {
        this.characters.set(characters);
        this.campaign.set(campaign);
        this.scenes.set(scenes);
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  classLabel(c: Character): string {
    return this.classes().find((x) => x.id === c.sheet.characterClass)?.label ?? 'Nível';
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
