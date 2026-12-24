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
2. No **modo Mestre**, adicione personagens e inimigos e arraste-os para o lugar.
3. **Iniciar combate** pede a iniciativa rolada nos dados físicos e passa para o **modo Jogar**.
4. **Tela dos jogadores** abre uma página só de leitura para TV ou projetor, sem os tokens ocultos nem os PV dos inimigos.

Atalhos: `Espaço` alterna Mestre/Jogar, `Ctrl+Z` desfaz, `Esc` cancela, `Delete` remove o token no modo Mestre.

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
