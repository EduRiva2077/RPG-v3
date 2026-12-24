# TEBM V3 — The Elden BloodMoon

> Tabuleiro tático digital para D&D. Limpo, rápido, focado em combate presencial.

## Stack

| Camada     | Tecnologia                      |
|------------|---------------------------------|
| Frontend   | Angular 19.2 (SPA, SCSS)        |
| Backend    | Spring Boot 3.4 / Java 21       |
| Banco      | PostgreSQL 17                   |
| Migrations | Flyway                          |
| Infra      | Docker Compose                  |

## Subir tudo

```bash
cp .env.example .env   # apenas na primeira vez
docker compose up --build
```

- Frontend: http://localhost:4200  
- Backend:  http://localhost:8080  
- Health:   http://localhost:8080/api/health  

## Usar a mesa

1. Crie uma campanha e uma cena (piso pronto ou imagem de mapa).
2. Na campanha, crie as fichas em **Personagens** e, se quiser, armas, magias e ataques próprios na **Forja**.
3. No **modo Mestre**, coloque os personagens no mapa e os inimigos do Manual dos Monstros.
4. Em **Névoa**, cubra o mapa, revele aos poucos e marque terreno difícil arrastando o pincel.
5. **Iniciar combate** pede a iniciativa rolada nos dados físicos e passa para o **modo Jogar**.
6. **Ação** conduz ataques e magias: escolha, clique no alvo ou na área, digite os dados. O sistema confere
   alcance, vantagem, cobertura, CA, resistências, espaços de magia e concentração.
7. **Encerrar** o combate divide o XP dos derrotados entre as fichas; quem alcança o próximo nível sobe pela ficha.
8. **Oráculo** procura nos livros com a página e guarda as decisões do Mestre para a campanha.
   É uma busca no texto, não uma IA: quando não acha, diz que não achou.

| Atalho   | O que faz                    | Atalho   | O que faz                      |
|----------|------------------------------|----------|--------------------------------|
| `Espaço` | Alterna Mestre/Jogar         | `F`      | Névoa e terreno                |
| `Ctrl+Z` | Desfaz a última ação         | `O`      | Oráculo                        |
| `Esc`    | Cancela o que está em curso  | `Delete` | Remove o token (modo Mestre)   |

### Notebook com monitor ultrawide

1. Deixe o monitor em **estender** (não duplicar).
2. Na mesa, clique em **Mostrar aos jogadores**, arraste a janela nova para o monitor e clique em **Tela cheia**.

Essa janela acompanha sozinha a cena que o Mestre mostrar e esconde tokens ocultos, o que está na névoa e os PV
dos inimigos. Em 21:9 ou mais, a ordem de turnos e o grupo ficam nas laterais do mapa.

### Fichas

A ficha pertence à campanha, não à cena: PV, chi e espaços de magia acompanham o personagem de um mapa para outro.
O backend calcula CA, deslocamento, perícias, ataques e CD, e recusa arma, armadura ou magia que a classe não usa.
Em **Exceções** ficam as liberações por raça, talento ou decisão do Mestre.

Em combate, quem tem ficha gasta ação, ação bônus e reação: Ataque Extra, Artes Marciais, Rajada de Golpes, segunda
arma, Ação Ardilosa e tempo de conjuração. Criaturas sem ficha não são cobradas.

### Regras

Ao iniciar, o backend lê os textos em `docs/rules/source`: magias, monstros, armas e o Livro do Jogador em seções.
Ficam de fora do cálculo automático (o Mestre decide): resistências e imunidades a dano, níveis de exaustão,
fúria, características de subclasse, multiclasse e o texto livre de cada magia.

Para abrir de outro aparelho pela rede, inclua o endereço em `ALLOWED_ORIGINS` no `.env`
(ex.: `ALLOWED_ORIGINS=http://localhost:4200,http://192.168.0.10:4200`).

> Não há login: quem alcança a porta 4200 pode editar a mesa. Use só em rede de confiança.

## Parar

```bash
docker compose down
```

## Apagar banco local

```bash
docker compose down -v
```

## Desenvolvimento local (sem Docker)

### Backend

```bash
cd backend
mvn spring-boot:run
```

> Requer PostgreSQL local ou `docker compose up database`.

### Frontend

```bash
cd frontend
npm install
npm run dev
```

## Documentação

- [`docs/TEBM_V3_BOOTSTRAP.md`](docs/TEBM_V3_BOOTSTRAP.md) — Visão de produto e arquitetura
- [`docs/rules/README.md`](docs/rules/README.md) — Pacote de regras
- [`docs/rules/INTEGRATION.md`](docs/rules/INTEGRATION.md) — Integração do motor de regras
