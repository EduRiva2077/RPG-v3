# Regras na mesa

Regras de 2014 que o sistema calcula, onde estão e o teste que as prova. LdJ, GdM e MdM são o Livro do Jogador, o Guia do Mestre e o
Manual dos Monstros; as páginas são as do PDF. Os testes ficam em `backend/src/test` e rodam na CI, sem os livros, com o almanaque original
em `backend/src/test/resources/livros-de-teste`.

| Regra | Fonte | Código | Teste |
|---|---|---|---|
| Modificador de habilidade, arredondado para baixo | LdJ cap. 7 | `AbilityScores` | `HandbookRulesTests.abilityModifierRoundsDown` |
| Proficiência por nível | LdJ cap. 1 | `CharacterRules.proficiency` | `CharacterClassTests.proficiencyBonusGrowsEveryFourLevels` |
| 20 acerta e dobra os dados; 1 erra | LdJ cap. 9, p. 194 | `AttackRules` | `HandbookRulesTests.naturalTwentyAndOneIgnoreArmorClass` |
| Vantagem e desvantagem se anulam | LdJ cap. 7 | `AttackRules` | `HandbookRulesTests.advantageAndDisadvantageCancelOut` |
| Cobertura: +2, +5 e total | LdJ p. 196 | `AttackRules, Cover` | `HandbookRulesTests.coverRaisesArmorClass` |
| Alcance longo e inimigo ao lado no ataque à distância | LdJ p. 195 | `AttackRules` | `BoardFlowTests.attackRollModeFollowsConditionsAndDistance` |
| Caído e inconsciente, de perto e de longe | LdJ p. 289 a 291 | `AttackRules` | `HandbookRulesTests.distanceMattersAgainstTheProneAndTheUnconscious` |
| Esquivar exige ver e poder se mover | LdJ p. 192 | `AttackRules` | `HandbookRulesTests.dodgingNeedsSightAndSpeed` |
| Falha automática em Força e Destreza | LdJ p. 289 a 291 | `AttackRules` | `HandbookRulesTests.helplessCreaturesFailStrengthAndDexteritySaves` |
| Resistência, vulnerabilidade e imunidade | LdJ cap. 9 | `Defenses` | `HandbookRulesTests.resistanceHalvesAndVulnerabilityDoubles; MasterRulesTests.defensesSplitMixedDamageAndTheMasterCanOverride` |
| PV temporários não se somam e absorvem antes | LdJ cap. 9 | `Token` | `HandbookRulesTests.temporaryHitPoints*` |
| Morte por dano maciço, falhas a 0 PV e estabilização | LdJ p. 197 e 198 | `Token` | `HandbookRulesTests.massiveDamageKillsAtOnce, damageAtZero*, aStableCreature*; BoardFlowTests.damageThreatens*` |
| Concentração: CD 10 ou metade do dano | LdJ p. 203 | `Token` | `HandbookRulesTests.concentrationDifficulty` |
| Terreno difícil e rastejar se somam | LdJ p. 190 | `MovementRules, PathFinder` | `HandbookRulesTests.crawlingAndDifficultTerrainAddUp` |
| Atravessar o espaço de um inimigo | LdJ cap. 9 | `PathFinder` | `HandbookRulesTests.hostileSpaceDependsOnSize` |
| Levantar custa metade do deslocamento | LdJ p. 190 | `MovementService` | `BoardFlowTests.standingUpCostsHalfTheSpeed` |
| Ataque de oportunidade: aviso, salvo ao desengajar | LdJ p. 195 | `MovementRules` | `BoardFlowTests.leavingReachWarnsAboutOpportunityAttackUnlessDisengaged` |
| Ação, ação bônus, reação e ataques por ação | LdJ cap. 9 | `TurnBudget` | `CharacterFlowTests.monkStrikes*, castingUsesTheAction*` |
| Magia em área, resistência e espaço gasto | LdJ cap. 10, p. 204 | `AreaRules, ActionService` | `BoardFlowTests.fireballHitsTheAreaAndSpendsASlot` |
| Espaços de magia por classe e multiclasse | LdJ cap. 3 e 6 | `CharacterRules.casting` | `CharacterClassTests.spellSlots*; MasterRulesTests.multiclass*` |
| Exaustão por nível | LdJ Apêndice A | `Token` | `MasterRulesTests.exhaustionWeighsLevelByLevelAndRestRemovesOne` |
| Recursos voltam no descanso certo | LdJ cap. 3 e 8 | `Pool, ActionService` | `MasterRulesTests.poolsAreSharedSpentAndRecoveredByTheRightRest` |
| Fúria, Ataque Furtivo, Destruição Divina | LdJ cap. 3 | `ClassPowers, Riders` | `MasterRulesTests.rage*, sneakAttack*, divinePowers*` |
| Armadura, escudo, proficiência e Força mínima | LdJ cap. 5 | `Wardrobe, CharacterRules` | `ItemsAndForgeTests.wornItems*, proficiency*` |
| Até três itens sintonizados | GdM p. 137 | `CharacterRules` | `ItemsAndForgeTests.proficiencyAttunementAndWeightHaveLimits` |
| Capacidade de carga | LdJ cap. 7 | `Packing` | `ItemsAndForgeTests.proficiencyAttunementAndWeightHaveLimits` |
| XP dividido e subida de nível | LdJ cap. 1 | `ExperienceService` | `CharacterFlowTests.defeatedFoesGiveExperience*` |
| Ações lendárias e recarga no d6 | MdM, introdução | `MonsterPowers, Pool` | `CreaturesAndGodsTests.legendaryActions*` |
| Posto divino (opcional por campanha) | Deuses e Divindades | `DivineRules` | `CreaturesAndGodsTests.divineRank*` |

## Fica com o Mestre
O sistema não calcula, e a mesa resolve com os dados e os botões de PV, condição e efeito:

- Agarrar e empurrar, ajudar, preparar uma ação e surpresa.
- Queda, sufocamento, combate montado e combate debaixo d'água. O Oráculo mostra a regra.
- Componentes de magia, rituais e a maioria dos efeitos que não são dano, cura ou condição.
- Características passivas que só existem no texto: aparecem na ficha, sem virar número.

## Testes que precisam dos livros
`CompendiumTests` e `OracleTests` conferem páginas e números dos livros de verdade. Sem eles, são pulados. Para rodar tudo contra os livros:

```bash
cd backend && TEST_RULES_DIR=../livros mvn test
```
