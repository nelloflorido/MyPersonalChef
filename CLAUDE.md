# MyPersonalChef

Webapp per prenotare uno chef privato per eventi privati.

## Stato del progetto
Fase iniziale: stack tecnologico non ancora scelto. Aggiornare questa sezione (stack, comandi di build/test/lint) appena definito.

## Struttura cartelle
- `src/` — codice sorgente dell'applicazione
- `tests/` — test automatici
- `docs/` — documentazione, requisiti, decisioni architetturali
- `.claude/` — configurazione di Claude Code (settings, comandi custom)

## Comandi
_Da compilare dopo la scelta dello stack_ (install, dev, build, test, lint).

## Convenzioni
- Lingua: documentazione e commit in italiano; codice (nomi di variabili, funzioni, commenti) in inglese.
- Commit piccoli e focalizzati; messaggi chiari all'imperativo.
- Non committare segreti: usare `.env` (ignorato da git) e mantenere `.env.example` aggiornato.
- Ogni nuova funzionalità deve avere test.

## Dominio
Attori principali: clienti (prenotano), chef (offrono servizi, gestiscono disponibilità), admin.
Concetti chiave: evento, prenotazione, menù, disponibilità, pagamento, recensione.
