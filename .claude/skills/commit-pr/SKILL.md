---
name: commit-pr
description: Prepara commit e pull request secondo le convenzioni del progetto (messaggi in italiano all'imperativo, commit piccoli, nessun segreto). Usala per chiudere un lavoro.
---

# Commit e pull request

1. Controlla `git status` e `git diff`: nessun file `.env`, segreti o file generati (`dist/`, `coverage/`).
2. Verifica che lint e test passino.
3. Raggruppa le modifiche in commit piccoli e focalizzati. Messaggio in italiano all'imperativo, es. `Aggiungi endpoint di creazione prenotazione`.
4. Lavora su un branch creato da `svil` e apri la PR con base `svil`. Mai direttamente su `main` né con base `main`.
5. Apri la PR con descrizione in italiano:
   - **Cosa**: riepilogo della modifica;
   - **Perché**: requisito o issue collegata;
   - **Come testare**: passi e comandi;
   - **Checklist**: test aggiunti, lint ok, `.env.example` aggiornato se servono nuove variabili, review fatta.
