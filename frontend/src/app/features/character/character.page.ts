import {
  ChangeDetectionStrategy, Component, HostListener, OnInit, computed, inject, input, signal,
} from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Subject, catchError, debounceTime, forkJoin, of, switchMap } from 'rxjs';
import { Api, assetUrl, errorMessage } from '../../core/api';
import {
  Character, CharacterRequest, CharacterSheet, CustomClass, Feature, Forge, InventoryEntry, NO_FORGE, OWN_CLASS, OWN_RACE, SheetCheck,
} from '../../core/character.models';
import { Compendium, RECOVERY, damageText, signed, spellLevel } from '../../core/compendium';
import { ICONS } from '../../core/icons';
import { DivineFormComponent } from '../../core/divine-form.component';
import { DefensesFormComponent } from '../../core/defenses-form.component';
import { AbilityScores, Item, NO_DEFENSES, SIZES } from '../../core/models';
import { OwnKind } from '../../core/own-content';
import { OwnDialogComponent } from '../../core/own-dialog.component';
import { Option, PickerComponent } from '../../core/picker.component';
import { InventoryComponent } from './inventory.component';
import { LevelUpComponent } from './level-up.component';

const ABILITIES: { key: keyof AbilityScores; code: string; label: string }[] = [
  { key: 'strength', code: 'FOR', label: 'Força' }, { key: 'dexterity', code: 'DES', label: 'Destreza' },
  { key: 'constitution', code: 'CON', label: 'Constituição' }, { key: 'intelligence', code: 'INT', label: 'Inteligência' },
  { key: 'wisdom', code: 'SAB', label: 'Sabedoria' }, { key: 'charisma', code: 'CAR', label: 'Carisma' },
];

const STORY = [
  { key: 'equipment', label: 'Outros pertences' }, { key: 'treasure', label: 'Tesouros e propriedades' },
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
  raceId: null, classId: null, forged: null, inventory: [], coins: { copper: 0, silver: 0, electrum: 0, gold: 0, platinum: 0 },
};

type PickField = 'weapons' | 'spells' | 'attacks' | 'extraWeapons' | 'powers';

/** Ficha completa de um personagem. Tudo que é calculado vem do backend a cada mudança. */
@Component({
  selector: 'tebm-character-page',
  imports: [DefensesFormComponent, DivineFormComponent, FormsModule, InventoryComponent, LevelUpComponent, OwnDialogComponent, PickerComponent, RouterLink],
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
  readonly companions = signal<{ id: string; name: string }[]>([]);
  /** O que está sendo criado sem sair da ficha; slot é a classe extra, ou null para a principal. */
  readonly creating = signal<{ kind: OwnKind; slot: number | null; ofClass: string | null } | null>(null);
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
  readonly forge = signal<Forge>(NO_FORGE);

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
        if (character) {
          this.api.characters(this.campaignId()).subscribe({
            next: (all) => this.companions.set(all.filter((c) => c.id !== character.id).map((c) => ({ id: c.id, name: c.sheet.name }))),
            error: () => undefined,
          });
        }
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

  /** Raças e classes da forja, mais a cópia que a ficha guardou de algo já apagado de lá. */
  ownRaces() {
    const kept = this.s.forged?.race;
    const all = this.forge().races;
    return kept && !all.some((r) => r.id === kept.id) ? [kept, ...all] : all;
  }

  ownClasses(): CustomClass[] {
    const kept = this.s.forged?.characterClass;
    const all = this.forge().classes;
    return kept && !all.some((c) => c.id === kept.id) ? [kept, ...all] : all;
  }

  raceValue(): string {
    return this.s.race === OWN_RACE && this.s.raceId ? own(this.s.raceId) : this.s.race;
  }

  ownRace() {
    return this.s.race === OWN_RACE ? this.ownRaces().find((r) => r.id === this.s.raceId) : undefined;
  }

  increases(): string {
    return Object.entries(this.ownRace()?.increases ?? {}).map(([a, n]) => `${a} +${n}`).join(', ');
  }

  pickRace(value: string): void {
    const id = ownId(value);
    this.s.race = id ? OWN_RACE : value;
    this.s.raceId = id;
    const race = id ? this.ownRace() : this.options()?.races.find((r) => r.id === value);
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

  /** Os antecedentes da forja trazem as perícias; os do livro são texto livre. */
  pickBackground(): void {
    const found = this.forge().backgrounds.find((b) => b.name === this.s.background?.trim());
    if (found) {
      this.s.skills = [...new Set([...this.s.skills, ...found.skills])];
    }
  }

  background() {
    return this.forge().backgrounds.find((b) => b.name === this.s.background?.trim());
  }

  classValue(id: string | null): string | null {
    return id === OWN_CLASS && this.s.classId ? own(this.s.classId) : id;
  }

  /** slot null é a classe principal. */
  pickClass(value: string | null, slot: number | null = null): void {
    const id = ownId(value);
    const target = slot === null ? this.s : this.s.otherClasses[slot];
    target.characterClass = id ? OWN_CLASS : value!;
    target.subclass = null;
    if (id) {
      this.s.classId = id;
    } else if (!this.hasOwnClass()) {
      this.s.classId = null;
    }
  }

  private hasOwnClass(): boolean {
    return [this.s, ...this.s.otherClasses].some((c) => c.characterClass === OWN_CLASS);
  }

  private className(classId: string | null): string | undefined {
    return classId === OWN_CLASS ? this.ownClasses().find((c) => c.id === this.s.classId)?.name : this.classes().find((c) => c.id === classId)?.label;
  }

  classInfo(): { label: string; skillChoices: number } | undefined {
    const mine = this.s.characterClass === OWN_CLASS ? this.ownClasses().find((c) => c.id === this.s.classId) : undefined;
    return mine ? { label: mine.name, skillChoices: mine.skillChoices } : this.classes().find((c) => c.id === this.s.characterClass);
  }

  /** As do livro, as da forja para esta classe e o texto que a ficha já tinha. */
  subclasses(classId: string | null, current: string | null): string[] {
    const name = this.className(classId);
    const list = [...(this.classes().find((c) => c.id === classId)?.subclasses ?? []), ...this.forge().subclasses.filter((s) => s.ofClass === name).map((s) => s.name)];
    return current && !list.includes(current) ? [current, ...list] : list;
  }

  /** Uma ficha tem no máximo uma classe própria. */
  freeClasses(current: string): { id: string; label: string }[] {
    const taken = [this.s.characterClass, ...this.s.otherClasses.map((c) => c.characterClass)];
    return [
      ...(current === OWN_CLASS || !this.hasOwnClass() ? this.ownClasses().map((c) => ({ id: own(c.id), label: c.name })) : []),
      ...this.classes().filter((c) => c.id === current || !taken.includes(c.id)),
    ];
  }

  startCreating(kind: OwnKind, slot: number | null = null): void {
    const id = slot === null ? this.s.characterClass : this.s.otherClasses[slot].characterClass;
    this.creating.set({ kind, slot, ofClass: this.className(id) ?? null });
  }

  /** O que acabou de nascer na forja já entra na ficha. */
  born(id: string): void {
    const { kind, slot } = this.creating()!;
    this.creating.set(null);
    this.api.forge(this.campaignId()).subscribe({
      next: (forge) => {
        this.forge.set(forge);
        if (kind === 'races') {
          this.pickRace(own(id));
        } else if (kind === 'classes') {
          this.pickClass(own(id), slot);
        } else if (kind === 'subclasses') {
          const made = forge.subclasses.find((x) => x.id === id)!;
          const target = slot === null ? this.s : this.s.otherClasses[slot];
          if (this.className(target.characterClass) === made.ofClass) {
            target.subclass = made.name;
          }
        } else if (kind === 'backgrounds') {
          this.s.background = forge.backgrounds.find((x) => x.id === id)!.name;
          this.pickBackground();
        } else {
          this.addItem(forge.items.find((x) => x.id === id)!);
        }
        this.touch();
      },
      error: (e) => this.fail(e),
    });
  }

  addItem(item: Item): void {
    const same = this.s.inventory.find((e) => e.item.id === item.id && !e.equipped && !e.attuned);
    this.s.inventory = same ? this.s.inventory.map((e) => (e === same ? { ...e, quantity: e.quantity + 1 } : e))
      : [...this.s.inventory, { key: newKey(), item, quantity: 1, equipped: false, attuned: false, notes: null }];
    this.touch();
  }

  changeItem(entry: InventoryEntry): void {
    this.s.inventory = this.s.inventory.map((e) => (e.key === entry.key ? entry : e));
    this.touch();
  }

  removeItem(key: string): void {
    this.s.inventory = this.s.inventory.filter((e) => e.key !== key);
    this.touch();
  }

  /** Mexe em duas fichas, então vale na hora e pede esta salva. */
  giveItem({ key, to }: { key: string; to: string }): void {
    if (this.dirty()) {
      this.error.set('Salve a ficha antes de entregar um item.');
      return;
    }
    this.api.giveItem(this.character()!.id, key, to, 1).subscribe({ next: (c) => this.show(c), error: (e) => this.fail(e) });
  }

  showItem(item: Item): void {
    this.api.setHandout(this.character()!.location!.sceneId, { title: item.name, subtitle: item.rarity, text: item.description }).subscribe({
      next: () => this.saved.set(`${item.name} está na tela dos jogadores.`),
      error: (e) => this.fail(e),
    });
  }

  addClass(): void {
    this.s.otherClasses = [...this.s.otherClasses, { characterClass: this.freeClasses('').find((c) => !ownId(c.id))!.id, subclass: null, level: 1 }];
    this.level = Math.min(20, this.level + 1);
    this.touch();
  }

  removeClass(index: number): void {
    const [gone] = this.s.otherClasses.splice(index, 1);
    this.s.otherClasses = [...this.s.otherClasses];
    if (!this.hasOwnClass()) {
      this.s.classId = null;
    }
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

  wears(): boolean {
    return this.s.inventory.some((e) => e.equipped && (e.item.armor || e.item.shield));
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

/** Valor de opção para o que vem da forja, que divide a lista com os ids do livro. */
const own = (id: string): string => `forja:${id}`;
const ownId = (value: string | null): string | null => (value?.startsWith('forja:') ? value.slice(6) : null);

/** randomUUID só existe em endereço seguro, e a mesa também abre pelo IP da rede local. */
const newKey = (): string => crypto.randomUUID?.()
  ?? '10000000-1000-4000-8000-100000000000'.replace(/[018]/g, (c) => (Number(c) ^ (crypto.getRandomValues(new Uint8Array(1))[0] & (15 >> (Number(c) / 4)))).toString(16));
