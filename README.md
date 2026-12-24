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
2. No **modo Mestre**, adicione personagens (classe, nível, armas e magias) e inimigos do Manual dos Monstros.
3. Em **Névoa**, cubra o mapa, revele aos poucos e marque terreno difícil arrastando o pincel.
4. **Iniciar combate** pede a iniciativa rolada nos dados físicos e passa para o **modo Jogar**.
5. **Ação** conduz ataques e magias: escolha, clique no alvo ou na área, digite os dados. O sistema confere
   alcance, vantagem, cobertura, CA, resistências, espaços de magia e concentração.
6. **Oráculo** procura nos livros com a página e guarda as decisões do Mestre para a campanha.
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

### Regras

Ao iniciar, o backend lê os textos em `docs/rules/source`: magias, monstros, armas e o Livro do Jogador em seções.
Ficam de fora do cálculo automático (o Mestre decide): resistências e imunidades a dano, níveis de exaustão,
conjuração de subclasses, multiclasse e o texto livre de cada magia.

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
