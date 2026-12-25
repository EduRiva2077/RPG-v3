import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, of } from 'rxjs';
import { Api, errorMessage } from '../../core/api';
import { Compendium, spellLevel } from '../../core/compendium';
import { Forge } from '../../core/character.models';
import { ICONS } from '../../core/icons';
import { PickerComponent } from '../../core/picker.component';
import { DivineFormComponent } from '../../core/divine-form.component';
import { DefensesFormComponent } from '../../core/defenses-form.component';
import { AbilityScores, Attack, NO_DEFENSES, SIZES, Token, TokenRequest } from '../../core/models';

const ABILITIES: { key: keyof AbilityScores; code: string }[] = [
  { key: 'strength', code: 'FOR' }, { key: 'dexterity', code: 'DES' }, { key: 'constitution', code: 'CON' },
  { key: 'intelligence', code: 'INT' }, { key: 'wisdom', code: 'SAB' }, { key: 'charisma', code: 'CAR' },
];

/** Ficha editável: serve para criar um token e para ajustar um existente. */
@Component({
  selector: 'tebm-token-form',
  imports: [DefensesFormComponent, DivineFormComponent, FormsModule, PickerComponent],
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
            @if (d.kind === 'PLAYER') { <option value="PLAYER">Personagem</option> }
            <option value="ALLY">Aliado</option><option value="ENEMY">Inimigo</option>
          </select></label>
        <label class="field"><span>Tamanho</span>
          <select name="size" [(ngModel)]="d.size">
            @for (s of sizes; track s.id) { <option [value]="s.id">{{ s.label }}</option> }
          </select></label>
      </div>
      <div class="two">
        <label class="field"><span>Classe</span>
          <select name="characterClass" [(ngModel)]="d.characterClass">
            <option [ngValue]="null">Sem classe</option>
            @for (c of classes(); track c.id) { <option [ngValue]="c.id">{{ c.label }}</option> }
          </select></label>
        <label class="field"><span>Nível</span>
          <input type="number" name="level" required min="0" max="20" [(ngModel)]="d.level" /></label>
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
        @if (d.kind === 'ENEMY') {
          <label class="field"><span>XP ao derrotar</span>
            <input type="number" name="xp" required min="0" max="1000000" [(ngModel)]="d.experiencePoints" /></label>
        }
      </div>
      <fieldset class="abilities">
        <legend class="visually-hidden">Habilidades</legend>
        @for (a of abilities; track a.key) {
          <label class="field"><span>{{ a.code }}</span>
            <input type="number" [name]="a.key" required min="1" max="30" [(ngModel)]="d.abilities[a.key]" /></label>
        }
      </fieldset>
      <tebm-picker label="Armas" placeholder="Espada longa, arco curto…" [options]="weapons()" [value]="picked().weapons"
                   (valueChange)="pickWeapons($event)" />
      <tebm-picker label="Magias" placeholder="Bola de fogo, bênção…" [options]="spells()" [value]="picked().spells"
                   (valueChange)="pickSpells($event)" />
      <details [open]="picked().attacks.length > 0">
        <summary>Ataques especiais <span class="muted">armas mágicas, garras, mordidas</span></summary>
        @for (a of picked().attacks; track $index) {
          <fieldset class="attack">
            <label class="field wide"><span>Nome</span><input [name]="'an' + $index" required maxlength="80" [(ngModel)]="a.name" /></label>
            <label class="field"><span>Bônus</span><input type="number" [name]="'ab' + $index" required min="-10" max="30" [(ngModel)]="a.attackBonus" /></label>
            <label class="field"><span>Dados</span><input [name]="'ad' + $index" placeholder="1d8" pattern="\\d+d\\d+( \\+ \\d+d\\d+)*" [(ngModel)]="a.dice" /></label>
            <label class="field"><span>Dano fixo</span><input type="number" [name]="'af' + $index" required min="-10" max="99" [(ngModel)]="a.damageBonus" /></label>
            <label class="field"><span>Corpo a corpo (m)</span><input type="number" [name]="'ar' + $index" min="0" max="30" step="any" [(ngModel)]="a.reachM" /></label>
            <label class="field"><span>À distância (m)</span><input type="number" [name]="'ag' + $index" min="0" max="500" step="any" [(ngModel)]="a.rangeM" /></label>
            <label class="field"><span>Longa (m)</span><input type="number" [name]="'al' + $index" min="0" max="500" step="any" [(ngModel)]="a.longRangeM" /></label>
            <button type="button" class="btn quiet" (click)="removeAttack($index)">Tirar ataque</button>
          </fieldset>
        }
        <button type="button" class="btn" (click)="addAttack()">Adicionar ataque</button>
      </details>
      <tebm-defenses-form [value]="d.defenses" (valueChange)="d.defenses = $event" />
      @if (divineRules() || d.divine) {
        <tebm-divine-form [value]="d.divine" [traits]="token()?.divinity ?? null" (valueChange)="d.divine = $event" />
      }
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
    summary { cursor: pointer; }
    details .btn { margin-top: .5rem; }
    .attack { display: grid; grid-template-columns: repeat(3, 1fr); gap: .5rem; align-items: end; padding: .6rem 0; border-bottom: 1px solid var(--line); }
    .attack .wide { grid-column: 1 / -1; }
    .attack .btn { grid-column: 1 / -1; justify-self: start; margin: 0; padding-left: 0; }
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
  private readonly compendium = inject(Compendium);
  readonly classes = toSignal(this.compendium.classes.pipe(catchError(() => of([]))), { initialValue: [] });
  private readonly bookWeapons = toSignal(this.compendium.weapons.pipe(
    catchError(() => of([]))), { initialValue: [] });
  private readonly bookSpells = toSignal(this.compendium.spells.pipe(
    catchError(() => of([]))), { initialValue: [] });
  readonly weapons = computed(() => [...(this.forge()?.weapons ?? []), ...this.bookWeapons()]
    .map((w) => ({ id: w.id, label: w.name, hint: `${w.dice} ${w.damageType}` })));
  readonly spells = computed(() => [...(this.forge()?.spells ?? []), ...this.bookSpells()]
    .map((s) => ({ id: s.id, label: s.name, hint: spellLevel(s.level) })));
  readonly picked = signal<{ weapons: string[]; spells: string[]; attacks: Attack[] }>({ weapons: [], spells: [], attacks: [] });

  /** Armas e magias criadas na campanha. */
  readonly forge = input<Forge | null>(null);
  readonly token = input<Token | null>(null);
  readonly busy = input(false);
  /** A campanha usa Deuses e Divindades. */
  readonly divineRules = input(false);
  readonly save = output<TokenRequest>();

  readonly sizes = SIZES;
  readonly abilities = ABILITIES;
  readonly icons = Object.entries(ICONS).map(([id, i]) => ({ id, ...i }));
  readonly uploading = signal(false);
  readonly error = signal('');
  readonly imageAssetId = signal<string | null>(null);

  d: TokenRequest = {
    name: '', subtitle: '', kind: 'ENEMY', size: 'MEDIUM', icon: 'sword', imageAssetId: null, hidden: false,
    maxHitPoints: 10, armorClass: 10, speedM: 9, initiative: null, notes: '',
    abilities: { strength: 10, dexterity: 10, constitution: 10, intelligence: 10, wisdom: 10, charisma: 10 },
    level: 1, characterClass: null, proficiencyBonus: null, saveBonuses: {}, attacks: [], weapons: [], spells: [],
    experiencePoints: 0, defenses: NO_DEFENSES, divine: null,
  };

  ngOnInit(): void {
    const token = this.token();
    if (token) {
      this.d = toRequest(token);
      this.imageAssetId.set(token.imageAssetId);
      this.picked.set({ weapons: token.weapons, spells: token.spells, attacks: token.attacks.map((a) => ({ ...a })) });
    }
  }

  value(): TokenRequest {
    const { weapons, spells, attacks } = this.picked();
    return {
      ...this.d, name: this.d.name.trim(), imageAssetId: this.imageAssetId(), weapons, spells,
      attacks: attacks.map((a) => ({
        ...a, name: a.name.trim(), dice: a.dice?.trim() || null, reachM: a.reachM || null, rangeM: a.rangeM || null,
        longRangeM: a.longRangeM || null,
      })),
    };
  }

  pickWeapons(weapons: string[]): void {
    this.picked.update((p) => ({ ...p, weapons }));
  }

  pickSpells(spells: string[]): void {
    this.picked.update((p) => ({ ...p, spells }));
  }

  addAttack(): void {
    const attack: Attack = {
      name: '', reachM: 1.5, rangeM: null, longRangeM: null, attackBonus: 0, dice: '1d6', damageBonus: 0, damageType: null,
    };
    this.picked.update((p) => ({ ...p, attacks: [...p.attacks, attack] }));
  }

  removeAttack(index: number): void {
    this.picked.update((p) => ({ ...p, attacks: p.attacks.filter((_, i) => i !== index) }));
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
  const score = (code: string) => t.abilities.find((a) => a.code === code)!.base;
  return {
    name: t.name, subtitle: t.subtitle, kind: t.kind, size: t.size, icon: t.icon, imageAssetId: t.imageAssetId,
    hidden: t.hidden, maxHitPoints: t.baseMaxHitPoints, armorClass: t.armorClass, speedM: t.baseSpeedM,
    initiative: t.initiative, notes: t.notes, level: t.level, characterClass: t.characterClass,
    proficiencyBonus: t.baseProficiencyBonus, saveBonuses: t.saveBonuses, attacks: t.attacks, weapons: t.weapons, spells: t.spells,
    experiencePoints: t.experiencePoints, defenses: t.defenses, divine: t.divine,
    abilities: {
      strength: score('FOR'), dexterity: score('DES'), constitution: score('CON'),
      intelligence: score('INT'), wisdom: score('SAB'), charisma: score('CAR'),
    },
  };
}
