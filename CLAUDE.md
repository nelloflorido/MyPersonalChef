# MyPersonalChef

Webapp per prenotare uno chef privato per eventi privati.

## Stato del progetto
Fase iniziale: scaffolding di backend e frontend creato; implementata la registrazione/login (ruoli cliente e chef, admin da seed).

## Stack
- Frontend: Angular (standalone components, signals) in `src/frontend`
- Backend: Java 25 + Spring Boot 4 (Maven) in `src/backend`
- Database: MongoDB con Spring Data MongoDB
- Contratto API: spec OpenAPI generata da springdoc (`/v3/api-docs`)
- Test: JUnit 5 + Mockito + Testcontainers (backend), runner Angular (frontend), Playwright (e2e)

## Struttura cartelle
- `src/frontend/` — app Angular
- `src/backend/` — API Spring Boot
- `tests/e2e/` — test end-to-end Playwright (i test unitari stanno accanto al codice)
- `docs/` — documentazione, requisiti, decisioni architetturali (`docs/adr/`)
- `.claude/` — configurazione di Claude Code (settings, sottoagenti, skill)
- `.mcp.json` — server MCP condivisi del progetto

## Comandi
Prerequisiti: Java 25, Node 22 (nvm), Docker (per Testcontainers), MongoDB locale per il dev.

Backend (`src/backend`):
- Dev: `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` (il profilo `dev` va attivato esplicitamente: chiavi JWT in memoria, cookie non Secure)
- Test (serve Docker): `./mvnw verify`; una classe: `./mvnw test -Dtest=NomeClasse`
- Build: `./mvnw -DskipTests package`
- Swagger UI (`/swagger-ui.html`) e spec (`/v3/api-docs`) solo con profilo dev/test
- In produzione: `JWT_PRIVATE_KEY` e `JWT_PUBLIC_KEY` obbligatorie

Frontend (`src/frontend`):
- Install: `npm ci` — Dev: `npm start` (http://localhost:4200, proxy `/api` → `localhost:8080`)
- Build: `npm run build` — Test (Vitest): `npm test`
- Lint: non ancora configurato

E2E (`tests/e2e`, API mockate, avvia il dev server Angular):
- Prima volta: `npm ci && npx playwright install chromium`
- Esecuzione: `npx playwright test`

## Sottoagenti (`.claude/agents/`)
| Agente | Compito |
|---|---|
| `architetto` | Piano della feature, contratto API, task per agente (sola lettura) |
| `mongodb-data` | Documenti Spring Data, indici, seed, query |
| `springboot-backend` | Controller, service, DTO, sicurezza, pagamenti |
| `designer-layout` | Layout da Figma → specifica per il frontend (sola lettura) |
| `angular-frontend` | Componenti, pagine, routing, form |
| `test-engineer` | Unit, API ed e2e test |
| `code-reviewer` | Review di correttezza e convenzioni (sola lettura) |
| `security-reviewer` | Review di auth, pagamenti, dati personali (sola lettura) |

Flusso tipico: `/nuova-feature <descrizione>` → architetto → dati → backend → contratto → designer-layout → frontend → test → review → commit/PR.

## Skill (`.claude/skills/`)
- `nuova-feature`: orchestrazione completa di una funzionalità
- `angular-component`: nuovo componente/pagina/servizio Angular
- `spring-module`: nuovo modulo di dominio Spring Boot
- `api-contract`: allineamento DTO backend ↔ modelli frontend
- `commit-pr`: commit e PR secondo le convenzioni

## Server MCP (`.mcp.json`)
- `angular-cli`: documentazione e best practice Angular (`ng mcp`)
- `mongodb`: ispezione del DB locale in sola lettura (`MONGODB_URI`)
- `playwright`: verifica delle pagine nel browser
- `github`: issue e PR (richiede `GITHUB_PERSONAL_ACCESS_TOKEN` nell'ambiente)
- `figma`: lettura e modifica dei design Figma (richiede autenticazione da `/mcp`)

Le variabili vanno esportate nella shell prima di avviare Claude Code (vedi `.env.example`).

## Convenzioni
- Lingua: documentazione e commit in italiano; codice (nomi di variabili, funzioni, commenti) in inglese.
- Commit piccoli e focalizzati; messaggi chiari all'imperativo.
- Branch: le pull request si aprono sempre verso `svil`, mai verso `main`.
- Non committare segreti: usare `.env` (ignorato da git) e mantenere `.env.example` aggiornato.
- Ogni nuova funzionalità deve avere test.

## Dominio
Attori principali: clienti (prenotano), chef (offrono servizi, gestiscono disponibilità), admin.
Concetti chiave: evento, prenotazione, menù, disponibilità, pagamento, recensione.
