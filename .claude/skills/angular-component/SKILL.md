---
name: angular-component
description: Crea un componente, una pagina o un servizio Angular in src/frontend seguendo le convenzioni del progetto (standalone, signals, OnPush, test). Usala quando serve un nuovo pezzo di UI.
argument-hint: <nome> <feature> [page|component|service]
---

# Nuovo elemento Angular

Richiesta: $ARGUMENTS

1. Consulta il server MCP `angular-cli` per le best practice della versione installata.
2. Genera con `npx ng generate` dentro `src/frontend/src/app/features/<feature>/` (o `shared/`, `core/`).
3. Assicurati che il componente sia standalone, con `ChangeDetectionStrategy.OnPush`, `input()`/`output()`, signals e control flow `@if`/`@for`.
4. Testi visibili all'utente in italiano; nomi di codice in inglese.
5. Se è una pagina, aggiungi la rotta con lazy loading e la guard di ruolo corretta.
6. Scrivi o completa lo `*.spec.ts` ed esegui i test.
