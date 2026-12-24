import { ChangeDetectionStrategy, Component, OnInit, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorMessage } from '../../core/api';
import { ICONS } from '../../core/icons';
import { AbilityScores, SIZES, Token, TokenRequest } from '../../core/models';

const ABILITIES: { key: keyof AbilityScores; code: string }[] = [
  { key: 'strength', code: 'FOR' }, { key: 'dexterity', code: 'DES' }, { key: 'constitution', code: 'CON' },
  { key: 'intelligence', code: 'INT' }, { key: 'wisdom', code: 'SAB' }, { key: 'charisma', code: 'CAR' },
];

/** Ficha editável: serve para criar um token e para ajustar um existente. */
@Component({
  selector: 'tebm-token-form',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form #f="ngForm" (ngSubmit)="save.emit(value())">
      <label class="field"><span>Nome</span>
        <input name="name" required maxlength="80" autocomplete="off" [(ngModel)]="d.name" /></label>
      <label class="field"><span>Raça, classe ou descrição</span>
        <input name="subtitle" maxlength="120" autocomplete="off" [(ngModel)]="d.subtitle" /></label>
      <div class="two">
        <label class="field"><span>Lado</span>
          <select name="kind" [(ngModel)]="d.kind">
            <option value="PLAYER">Personagem</option><option value="ALLY">Aliado</option><option value="ENEMY">Inimigo</option>
          </select></label>
        <label class="field"><span>Tamanho</span>
          <select name="size" [(ngModel)]="d.size">
            @for (s of sizes; track s.id) { <option [value]="s.id">{{ s.label }}</option> }
          </select></label>
      </div>
      <div class="two">
        <label class="field"><span>PV máximo</span>
          <input type="number" name="hp" required min="1" max="9999" [(ngModel)]="d.maxHitPoints" /></label>
        <label class="field"><span>CA</span>
          <input type="number" name="ac" required min="0" max="50" [(ngModel)]="d.armorClass" /></label>
        <label class="field"><span>Deslocamento (m)</span>
          <input type="number" name="speed" required min="0" max="100" step="any" [(ngModel)]="d.speedM" /></label>
        <label class="field"><span>Iniciativa</span>
          <input type="number" name="initiative" min="-20" max="60" placeholder="Fora da ordem" [(ngModel)]="d.initiative" /></label>
      </div>
      <fieldset class="abilities">
        <legend class="visually-hidden">Habilidades</legend>
        @for (a of abilities; track a.key) {
          <label class="field"><span>{{ a.code }}</span>
            <input type="number" [name]="a.key" required min="1" max="30" [(ngModel)]="d.abilities[a.key]" /></label>
        }
      </fieldset>
      <fieldset>
        <legend class="muted">Brasão</legend>
        <div class="icons">
          @for (i of icons; track i.id) {
            <label [title]="i.label" [class.on]="d.icon === i.id && !imageAssetId()">
              <input class="visually-hidden" type="radio" name="icon" [value]="i.id" [(ngModel)]="d.icon"
                     [attr.aria-label]="i.label" (change)="imageAssetId.set(null)" />
              <svg viewBox="0 0 24 24"><path [attr.d]="i.path" /></svg>
            </label>
          }
        </div>
      </fieldset>
      <label class="field"><span>{{ imageAssetId() ? 'Trocar retrato' : 'Ou envie um retrato' }}</span>
        <input type="file" accept="image/png,image/jpeg,image/webp" (change)="upload($event)" /></label>
      <label class="field"><span>Anotações</span>
        <textarea name="notes" maxlength="4000" rows="3" [(ngModel)]="d.notes"></textarea></label>
      <label class="check"><input type="checkbox" name="hidden" [(ngModel)]="d.hidden" /> Oculto para os jogadores</label>
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      <button class="btn primary" [disabled]="f.invalid || uploading() || busy()">
        {{ uploading() ? 'Enviando retrato…' : token() ? 'Salvar ficha' : 'Colocar no mapa' }}
      </button>
    </form>
  `,
  styles: `
    form { display: grid; gap: .75rem; }
    fieldset { border: 0; margin: 0; padding: 0; min-width: 0; }
    legend { padding: 0 0 .2rem; font-size: .9375rem; }
    .two { display: grid; grid-template-columns: 1fr 1fr; gap: .6rem; }
    .abilities { display: grid; grid-template-columns: repeat(3, 1fr); gap: .5rem; }
    .icons { display: grid; grid-template-columns: repeat(5, 1fr); gap: .35rem; }
    .icons label { display: grid; place-items: center; height: 2.6rem; border: 1px solid var(--line); border-radius: var(--radius); cursor: pointer; }
    .icons label:hover { border-color: var(--ash); }
    .icons label.on { border-color: var(--moon); color: var(--moon); }
    .icons label:has(:focus-visible) { outline: 2px solid var(--moon); outline-offset: 2px; }
    svg { width: 1.5rem; fill: none; stroke: currentColor; stroke-width: 1.7; stroke-linecap: round; stroke-linejoin: round; }
    input[type=file] { max-width: 100%; }
  `,
})
export class TokenFormComponent implements OnInit {
  private readonly api = inject(Api);

  readonly token = input<Token | null>(null);
  readonly busy = input(false);
  readonly save = output<TokenRequest>();

  readonly sizes = SIZES;
  readonly abilities = ABILITIES;
  readonly icons = Object.entries(ICONS).map(([id, i]) => ({ id, ...i }));
  readonly uploading = signal(false);
  readonly error = signal('');
  readonly imageAssetId = signal<string | null>(null);

  d: TokenRequest = {
    name: '', subtitle: '', kind: 'PLAYER', size: 'MEDIUM', icon: 'sword', imageAssetId: null, hidden: false,
    maxHitPoints: 10, armorClass: 10, speedM: 9, initiative: null, notes: '',
    abilities: { strength: 10, dexterity: 10, constitution: 10, intelligence: 10, wisdom: 10, charisma: 10 },
  };

  ngOnInit(): void {
    const token = this.token();
    if (token) {
      this.d = toRequest(token);
      this.imageAssetId.set(token.imageAssetId);
    }
  }

  value(): TokenRequest {
    return { ...this.d, name: this.d.name.trim(), imageAssetId: this.imageAssetId() };
  }

  upload(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) {
      return;
    }
    this.error.set('');
    this.uploading.set(true);
    this.api.upload(file).subscribe({
      next: (id) => {
        this.imageAssetId.set(id);
        this.uploading.set(false);
      },
      error: (e) => {
        this.error.set(errorMessage(e));
        this.uploading.set(false);
      },
    });
  }
}

export function toRequest(t: Token): TokenRequest {
  const score = (code: string) => t.abilities.find((a) => a.code === code)!.score;
  return {
    name: t.name, subtitle: t.subtitle, kind: t.kind, size: t.size, icon: t.icon, imageAssetId: t.imageAssetId,
    hidden: t.hidden, maxHitPoints: t.maxHitPoints, armorClass: t.armorClass, speedM: t.speedM,
    initiative: t.initiative, notes: t.notes,
    abilities: {
      strength: score('FOR'), dexterity: score('DES'), constitution: score('CON'),
      intelligence: score('INT'), wisdom: score('SAB'), charisma: score('CAR'),
    },
  };
}
