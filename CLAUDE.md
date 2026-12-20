# MyPersonalChef

Webapp per prenotare uno chef privato per eventi privati.

## Stato del progetto
Fase iniziale: stack scelto, codice applicativo non ancora creato.

## Stack
- Frontend: Angular (standalone components, signals) in `src/frontend`
- Backend: NestJS (TypeScript) in `src/backend`
- Database: MongoDB con Mongoose
- Test: Jest/runner Angular per unit, supertest per API, Playwright per e2e

## Struttura cartelle
- `src/frontend/` — app Angular
- `src/backend/` — API NestJS
- `tests/e2e/` — test end-to-end Playwright (i test unitari stanno accanto al codice)
- `docs/` — documentazione, requisiti, decisioni architetturali (`docs/adr/`)
- `.claude/` — configurazione di Claude Code (settings, sottoagenti, skill)
- `.mcp.json` — server MCP condivisi del progetto

## Comandi
_Da compilare dopo la creazione dei progetti Angular e NestJS_ (install, dev, build, test, lint).

## Sottoagenti (`.claude/agents/`)
| Agente | Compito |
|---|---|
| `architetto` | Piano della feature, contratto API, task per agente (sola lettura) |
| `mongodb-data` | Schemi Mongoose, indici, seed, query |
| `nestjs-backend` | Moduli, controller, servizi, DTO, auth |
| `angular-frontend` | Componenti, pagine, routing, form |
| `test-engineer` | Unit, API ed e2e test |
| `code-reviewer` | Review di correttezza e convenzioni (sola lettura) |
| `security-reviewer` | Review di auth, pagamenti, dati personali (sola lettura) |

Flusso tipico: `/nuova-feature <descrizione>` → architetto → dati → backend → contratto → frontend → test → review → commit/PR.

## Skill (`.claude/skills/`)
- `nuova-feature`: orchestrazione completa di una funzionalità
- `angular-component`: nuovo componente/pagina/servizio Angular
- `nestjs-module`: nuovo modulo di dominio NestJS
- `api-contract`: allineamento DTO backend ↔ modelli frontend
- `commit-pr`: commit e PR secondo le convenzioni

## Server MCP (`.mcp.json`)
- `angular-cli`: documentazione e best practice Angular (`ng mcp`)
- `mongodb`: ispezione del DB locale in sola lettura (`MONGODB_URI`)
- `playwright`: verifica delle pagine nel browser
- `github`: issue e PR (richiede `GITHUB_PERSONAL_ACCESS_TOKEN` nell'ambiente)

Le variabili vanno esportate nella shell prima di avviare Claude Code (vedi `.env.example`).

## Convenzioni
- Lingua: documentazione e commit in italiano; codice (nomi di variabili, funzioni, commenti) in inglese.
- Commit piccoli e focalizzati; messaggi chiari all'imperativo.
- Non committare segreti: usare `.env` (ignorato da git) e mantenere `.env.example` aggiornato.
- Ogni nuova funzionalità deve avere test.

## Dominio
Attori principali: clienti (prenotano), chef (offrono servizi, gestiscono disponibilità), admin.
Concetti chiave: evento, prenotazione, menù, disponibilità, pagamento, recensione.
