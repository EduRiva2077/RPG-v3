import {
  ChangeDetectionStrategy, Component, HostListener, OnInit, computed, inject, input, signal,
} from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Subject, catchError, debounceTime, forkJoin, of, switchMap } from 'rxjs';
import { Api, assetUrl, errorMessage } from '../../core/api';
import { Character, CharacterRequest, CharacterSheet, Feature, Forge, SheetCheck } from '../../core/character.models';
import { Compendium, RECOVERY, damageText, signed, spellLevel } from '../../core/compendium';
import { ICONS } from '../../core/icons';
import { DivineFormComponent } from '../../core/divine-form.component';
import { DefensesFormComponent } from '../../core/defenses-form.component';
import { AbilityScores, NO_DEFENSES, SIZES } from '../../core/models';
import { Option, PickerComponent } from '../../core/picker.component';
import { LevelUpComponent } from './level-up.component';

const ABILITIES: { key: keyof AbilityScores; code: string; label: string }[] = [
  { key: 'strength', code: 'FOR', label: 'Força' }, { key: 'dexterity', code: 'DES', label: 'Destreza' },
  { key: 'constitution', code: 'CON', label: 'Constituição' }, { key: 'intelligence', code: 'INT', label: 'Inteligência' },
  { key: 'wisdom', code: 'SAB', label: 'Sabedoria' }, { key: 'charisma', code: 'CAR', label: 'Carisma' },
];

const STORY = [
  { key: 'equipment', label: 'Equipamento' }, { key: 'treasure', label: 'Dinheiro e tesouro' },
  { key: 'traits', label: 'Traços de personalidade' }, { key: 'ideals', label: 'Ideais' },
  { key: 'bonds', label: 'Ligações' }, { key: 'flaws', label: 'Defeitos' },
  { key: 'backstory', label: 'História' }, { key: 'proficiencies', label: 'Idiomas e ferramentas' },
];

const EMPTY: CharacterSheet = {
  name: '', playerName: null, race: 'HUMANO', background: null, alignment: null, characterClass: null, subclass: null,
  size: 'MEDIUM', icon: 'sword', imageAssetId: null,
  abilities: { strength: 10, dexterity: 10, constitution: 10, intelligence: 10, wisdom: 10, charisma: 10 },
  maxHitPoints: 10, speedM: 9, armor: 'NENHUMA', shield: false, armorClassBonus: 0, armorClassOverride: null, fightingStyle: null,
  attacksPerAction: null, weapons: [], spells: [], attacks: [], skills: [], expertise: [], extraProficiencies: [],
  extraWeapons: [], anySpell: false, story: {}, notes: null,
  otherClasses: [], powers: [], defenses: NO_DEFENSES, divine: null,
};

type PickField = 'weapons' | 'spells' | 'attacks' | 'extraWeapons' | 'powers';

/** Ficha completa de um personagem. Tudo que é calculado vem do backend a cada mudança. */
@Component({
  selector: 'tebm-character-page',
  imports: [DefensesFormComponent, DivineFormComponent, FormsModule, LevelUpComponent, PickerComponent, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './character.page.html',
  styleUrl: './character.page.scss',
})
export class CharacterPage implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly compendium = inject(Compendium);
  private readonly changes = new Subject<void>();

  readonly campaignId = input.required<string>();
  /** 'novo' cria. */
  readonly characterId = input.required<string>();

  readonly abilities = ABILITIES;
  readonly storyFields = STORY;
  readonly sizes = SIZES;
  readonly icons = Object.entries(ICONS).map(([id, i]) => ({ id, ...i }));
  readonly assetUrl = assetUrl;
  readonly signed = signed;
  readonly recovery = RECOVERY;
  /** A campanha usa Deuses e Divindades. */
  readonly divineRules = signal(false);
  readonly damage = damageText;

  readonly character = signal<Character | null>(null);
  readonly check = signal<SheetCheck | null>(null);
  readonly features = signal<Feature[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly uploading = signal(false);
  readonly dirty = signal(false);
  readonly leveling = signal(false);
  readonly error = signal('');
  readonly saved = signal('');
  readonly gain = signal<number | null>(null);

  /** O formulário: ngModel escreve aqui e touch() avisa. */
  s: CharacterSheet = structuredClone(EMPTY);
  level = 1;
  experience = 0;
  /** Sinais só do que os seletores precisam reagir. */
  readonly picked = signal<Pick<CharacterSheet, PickField>>({
    weapons: [], spells: [], attacks: [], extraWeapons: [], powers: [],
  });

  readonly options = toSignal(this.compendium.sheetOptions.pipe(catchError(() => of(null))), { initialValue: null });
  readonly classes = toSignal(this.compendium.classes.pipe(catchError(() => of([]))), { initialValue: [] });
  private readonly bookWeapons = toSignal(this.compendium.weapons.pipe(catchError(() => of([]))), { initialValue: [] });
  private readonly bookSpells = toSignal(this.compendium.spells.pipe(catchError(() => of([]))), { initialValue: [] });
  readonly forge = signal<Forge>({ weapons: [], spells: [], attacks: [], powers: [] });

  /** Exceções de proficiência: qualquer arma pode ser liberada. */
  readonly anyWeapon = computed<Option[]>(() => [...this.forge().weapons, ...this.bookWeapons()]
    .map((w) => ({ id: w.id, label: w.name, hint: `${w.dice} ${w.damageType}` })));
  readonly weaponOptions = computed(() => block(this.anyWeapon(), this.check()?.weapons));
  readonly spellOptions = computed(() => block([...this.forge().spells, ...this.bookSpells()]
    .map((s) => ({ id: s.id, label: s.name, hint: spellLevel(s.level) })), this.check()?.spells));
  readonly attackOptions = computed(() => block(this.forge().attacks
    .map((a) => ({ id: a.id, label: a.name, hint: damageText(a) })), this.check()?.attacks));
  readonly powerOptions = computed(() => block(this.forge().powers
    .map((p) => ({ id: p.id, label: p.name, hint: p.uses ? `${p.uses} por descanso` : 'À vontade' })), this.check()?.powers));
  /** Características agrupadas por classe e subclasse. */
  readonly featureGroups = computed(() => {
    const groups = new Map<string, Feature[]>();
    for (const f of this.features()) {
      groups.set(f.source, [...(groups.get(f.source) ?? []), f]);
    }
    return [...groups].map(([source, items]) => ({ source, items }));
  });

  constructor() {
    this.changes.pipe(
      debounceTime(200),
      switchMap(() => this.api.checkSheet(this.campaignId(), this.request(true)).pipe(catchError(() => of(null)))),
      takeUntilDestroyed(),
    ).subscribe((c) => c && this.check.set(c));
  }

  ngOnInit(): void {
    const isNew = this.characterId() === 'novo';
    this.api.campaign(this.campaignId()).subscribe({ next: (c) => this.divineRules.set(c.divineRules), error: () => undefined });
    forkJoin([this.api.forge(this.campaignId()), isNew ? of(null) : this.api.character(this.characterId())]).subscribe({
      next: ([forge, character]) => {
        this.forge.set(forge);
        this.loading.set(false);
        if (character) {
          this.show(character);
        } else {
          this.changes.next();
        }
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  private show(c: Character): void {
    this.character.set(c);
    this.s = structuredClone(c.sheet);
    this.level = c.level;
    this.experience = c.experience;
    this.picked.set({ weapons: c.sheet.weapons, spells: c.sheet.spells, attacks: c.sheet.attacks, extraWeapons: c.sheet.extraWeapons,
      powers: c.sheet.powers });
    this.dirty.set(false);
    this.changes.next();
    this.api.features(c.id).pipe(catchError(() => of([]))).subscribe((f) => this.features.set(f));
  }

  touch(): void {
    this.dirty.set(true);
    this.saved.set('');
    this.changes.next();
  }

  private request(draft = false): CharacterRequest {
    const text = (v: string | null) => v?.trim() || null;
    const s = this.s;
    return {
      level: draft ? Math.min(20, Math.max(1, this.level || 1)) : this.level,
      experience: Math.max(0, this.experience || 0),
      sheet: {
        ...s, ...this.picked(), name: draft ? s.name.trim() || 'Sem nome' : s.name.trim(), playerName: text(s.playerName),
        background: text(s.background), alignment: text(s.alignment), subclass: text(s.subclass), notes: text(s.notes),
      },
    };
  }

  useSuggestedHitPoints(): void {
    this.s.maxHitPoints = this.check()!.suggestedHitPoints;
    this.touch();
  }

  pickRace(id: string): void {
    const race = this.options()?.races.find((r) => r.id === id);
    if (race) {
      this.s.size = race.size;
      this.s.speedM = race.speedM;
    }
    this.touch();
  }

  pick(field: PickField, ids: string[]): void {
    this.picked.update((p) => ({ ...p, [field]: ids }));
    this.touch();
  }

  toggle(field: 'skills' | 'expertise' | 'extraProficiencies', id: string): void {
    const list = this.s[field];
    this.s[field] = list.includes(id) ? list.filter((x) => x !== id) : [...list, id];
    if (field === 'skills') {
      this.s.expertise = this.s.expertise.filter((x) => this.s.skills.includes(x));
    }
    this.touch();
  }

  classInfo() {
    return this.classes().find((c) => c.id === this.s.characterClass);
  }

  /** A lista do livro, mais o texto que a ficha já tinha. */
  subclasses(classId: string | null, current: string | null): string[] {
    const list = this.classes().find((c) => c.id === classId)?.subclasses ?? [];
    return current && !list.includes(current) ? [current, ...list] : list;
  }

  freeClasses(own: string) {
    const taken = [this.s.characterClass, ...this.s.otherClasses.map((c) => c.characterClass)];
    return this.classes().filter((c) => c.id === own || !taken.includes(c.id));
  }

  addClass(): void {
    this.s.otherClasses = [...this.s.otherClasses, { characterClass: this.freeClasses('')[0].id, subclass: null, level: 1 }];
    this.level = Math.min(20, this.level + 1);
    this.touch();
  }

  removeClass(index: number): void {
    const [gone] = this.s.otherClasses.splice(index, 1);
    this.s.otherClasses = [...this.s.otherClasses];
    this.level = Math.max(1, this.level - (gone.level || 0));
    this.touch();
  }

  mainLevel(): number {
    return (this.level || 0) - this.s.otherClasses.reduce((sum, c) => sum + (c.level || 0), 0);
  }

  usesStyle(): boolean {
    return [this.s.characterClass, ...this.s.otherClasses.map((c) => c.characterClass)]
      .some((c) => ['GUERREIRO', 'PALADINO', 'PATRULHEIRO'].includes(c ?? '')) || !!this.s.fightingStyle;
  }

  exceptions(): boolean {
    return this.s.anySpell || !!this.s.attacksPerAction || !!this.s.armorClassOverride
      || this.s.defenses !== NO_DEFENSES && this.s.defenses.resist.length + this.s.defenses.immune.length + this.s.defenses.vulnerable.length > 0
      || this.s.extraProficiencies.length + this.s.extraWeapons.length > 0;
  }

  skillBonus(id: string): string {
    const skill = this.check()?.derived.skills.find((k) => k.id === id);
    return skill ? `${signed(skill.bonus)} ${skill.ability}` : '';
  }

  ability(code: string) {
    return this.check()?.derived.abilities.find((a) => a.code === code);
  }

  progress(c: Character): number {
    return c.nextLevelExperience === null ? 100
      : Math.min(100, (100 * (c.experience - c.levelExperience)) / (c.nextLevelExperience - c.levelExperience));
  }

  number(n: number): string {
    return n.toLocaleString('pt-BR');
  }

  save(): void {
    const id = this.character()?.id ?? null;
    this.busy.set(true);
    this.error.set('');
    this.api.saveCharacter(this.campaignId(), id, this.request()).subscribe({
      next: (c) => {
        this.busy.set(false);
        this.show(c);
        this.saved.set('Ficha salva.');
        if (!id) {
          this.router.navigate(['/campanhas', this.campaignId(), 'personagens', c.id], { replaceUrl: true });
        }
      },
      error: (e) => this.fail(e),
    });
  }

  addExperience(): void {
    const amount = this.gain();
    if (!amount || this.dirty()) {
      return;
    }
    this.api.gainExperience(this.character()!.id, amount).subscribe({
      next: (c) => {
        this.gain.set(null);
        this.show(c);
      },
      error: (e) => this.fail(e),
    });
  }

  leveled(c: Character): void {
    this.leveling.set(false);
    this.show(c);
    this.saved.set(`${c.sheet.name} chegou ao ${c.level}º nível.`);
  }

  remove(): void {
    const c = this.character()!;
    if (confirm(`Apagar a ficha de ${c.sheet.name}? Isso não pode ser desfeito.`)) {
      this.api.deleteCharacter(c.id).subscribe({
        next: () => {
          this.dirty.set(false);
          this.router.navigate(['/campanhas', this.campaignId()]);
        },
        error: (e) => this.fail(e),
      });
    }
  }

  upload(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) {
      return;
    }
    this.uploading.set(true);
    this.api.upload(file).subscribe({
      next: (id) => {
        this.s.imageAssetId = id;
        this.uploading.set(false);
        this.touch();
      },
      error: (e) => {
        this.uploading.set(false);
        this.fail(e);
      },
    });
  }

  private fail(e: unknown): void {
    this.busy.set(false);
    this.error.set(errorMessage(e));
  }

  @HostListener('window:beforeunload', ['$event'])
  warnUnsaved(e: BeforeUnloadEvent): void {
    if (this.dirty()) {
      e.preventDefault();
    }
  }

  /** Guard da rota. */
  canLeave(): boolean {
    return !this.dirty() || confirm('Sair sem salvar as mudanças da ficha?');
  }
}

const block = (options: Option[], refusals: Record<string, string> = {}): Option[] =>
  options.map((o) => (refusals[o.id] ? { ...o, blocked: refusals[o.id] } : o));
