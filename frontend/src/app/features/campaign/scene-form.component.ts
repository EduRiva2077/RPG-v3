import { ChangeDetectionStrategy, Component, OnInit, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, assetUrl, errorMessage } from '../../core/api';
import { Scene, SceneRequest, TERRAINS, Terrain } from '../../core/models';

const SQUARE_M = 1.5;

/** Cria ou ajusta uma cena. O tamanho é pedido em quadrados porque é assim que mapas são publicados. */
@Component({
  selector: 'tebm-scene-form',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form #f="ngForm" (ngSubmit)="submit()">
      <label class="field"><span>Nome da cena</span>
        <input name="name" required maxlength="120" autocomplete="off" [(ngModel)]="name" /></label>

      @if (mapAssetId()) {
        <div class="map">
          <img [src]="url(mapAssetId()!)" alt="Mapa da cena" />
          <button type="button" class="btn quiet" (click)="mapAssetId.set(null); ratio = null">Remover mapa</button>
        </div>
      } @else {
        <fieldset>
          <legend class="muted">Piso</legend>
          @for (t of terrains; track t.id) {
            <label class="btn" [class.on]="terrain === t.id">
              <input class="visually-hidden" type="radio" name="terrain" [value]="t.id" [(ngModel)]="terrain" />
              {{ t.label }}
            </label>
          }
        </fieldset>
      }
      <label class="field"><span>{{ mapAssetId() ? 'Trocar imagem do mapa' : 'Ou use uma imagem (PNG, JPEG, WebP)' }}</span>
        <input type="file" accept="image/png,image/jpeg,image/webp" (change)="upload($event)" [disabled]="uploading()" /></label>
      @if (uploading()) { <p class="muted" role="status">Enviando mapa…</p> }

      <div class="size">
        <label class="field"><span>Largura (quadrados)</span>
          <input type="number" name="cols" required min="4" max="200" [step]="step" [(ngModel)]="cols"
                 (ngModelChange)="followRatio()" /></label>
        <label class="field"><span>Altura (quadrados)</span>
          <input type="number" name="rows" required min="4" max="200" [step]="step" [(ngModel)]="rows" /></label>
      </div>
      <p class="muted small">Cada quadrado vale 1,5 m.</p>
      <label class="check"><input type="checkbox" name="grid" [(ngModel)]="grid" /> Encaixar no grid</label>

      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      <button class="btn primary" [disabled]="f.invalid || uploading() || busy()">{{ scene() ? 'Salvar cena' : 'Criar cena' }}</button>
    </form>
  `,
  styles: `
    form { display: grid; gap: .85rem; }
    fieldset { display: flex; flex-wrap: wrap; gap: .4rem; border: 0; margin: 0; padding: 0; }
    legend { padding: 0 0 .2rem; font-size: .9375rem; }
    fieldset .btn:has(input:focus-visible) { outline: 2px solid var(--moon); outline-offset: 2px; }
    .size { display: grid; grid-template-columns: 1fr 1fr; gap: .6rem; }
    .small { font-size: .9375rem; margin-top: -.5rem; }
    .map { display: flex; align-items: center; gap: .6rem; }
    img { width: 7rem; height: 4.5rem; object-fit: cover; border-radius: var(--radius); }
    input[type=file] { max-width: 100%; }
  `,
})
export class SceneFormComponent implements OnInit {
  private readonly api = inject(Api);

  readonly scene = input<Scene | null>(null);
  readonly busy = input(false);
  readonly save = output<SceneRequest>();

  readonly terrains = TERRAINS;
  readonly url = assetUrl;
  readonly uploading = signal(false);
  readonly error = signal('');
  readonly mapAssetId = signal<string | null>(null);

  readonly step = 'any';
  name = '';
  terrain: Terrain = 'STONE';
  cols = 24;
  rows = 16;
  grid = true;
  /** altura / largura da imagem enviada, para não distorcer o mapa */
  ratio: number | null = null;

  ngOnInit(): void {
    const s = this.scene();
    if (s) {
      this.name = s.name;
      this.terrain = s.terrain;
      this.cols = squares(s.widthM);
      this.rows = squares(s.heightM);
      this.grid = s.gridEnabled;
      this.mapAssetId.set(s.mapAssetId);
      this.ratio = s.mapAssetId ? s.heightM / s.widthM : null;
    }
  }

  followRatio(): void {
    if (this.ratio && this.cols) {
      this.rows = Math.round(this.cols * this.ratio * 100) / 100;
    }
  }

  async upload(event: Event): Promise<void> {
    const field = event.target as HTMLInputElement;
    const file = field.files?.[0];
    if (!file) {
      return;
    }
    this.error.set('');
    this.uploading.set(true);
    try {
      const image = await createImageBitmap(file);
      this.ratio = image.height / image.width;
      image.close();
    } catch {
      this.error.set('Não foi possível abrir essa imagem. Use PNG, JPEG ou WebP.');
      this.uploading.set(false);
      field.value = '';
      return;
    }
    this.api.upload(file).subscribe({
      next: (id) => {
        this.mapAssetId.set(id);
        this.followRatio();
        this.uploading.set(false);
      },
      error: (e) => {
        this.error.set(errorMessage(e));
        this.uploading.set(false);
      },
    });
  }

  submit(): void {
    this.save.emit({
      name: this.name.trim(),
      mapAssetId: this.mapAssetId(),
      terrain: this.terrain,
      widthM: this.cols * SQUARE_M,
      heightM: this.rows * SQUARE_M,
      gridEnabled: this.grid,
    });
  }
}

const squares = (meters: number): number => Math.round((meters / SQUARE_M) * 100) / 100;
