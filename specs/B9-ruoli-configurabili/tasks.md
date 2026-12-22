# B9 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

Spec **approvata** il 2026-12-22. B9a si fa prima del go-live di San Pietro, B9b e B9c dopo. Si sviluppa in baseWebApp, una
PR per parte.

## B9a — Effetto immediato

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `UserAccessService` con cache (60 s, svuotata alle modifiche) e convertitore del JWT che legge ruoli e stato dal database | coder | AC1, AC2, AC4 | — | [ ] | D4 |
| T2 | Protezione dell'ultimo admin in `UserService`, con lock; `409` problem+json | coder | AC3 | — | [ ] | |
| T3 | IT: stesso token prima e dopo la modifica, token alterato nei ruoli, concorrenza, numero di letture; adattare i test con token senza utente; aggiornare `sicurezza.md` | coder | AC1–AC4 | T1, T2 | [ ] | Elencare qui i test toccati e perché |
| T4 | Chiave `error.lastAdmin` | etichette | AC15 | T2 | [ ] | |

## B9b — Permessi e ruoli

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T5 | `PermissionContributor`, catalogo e validazione all'avvio | coder | AC7, AC8 | T1 | [ ] | |
| T6 | Tabelle `app_role` (con padre) e `app_role_permission`, ruoli di sistema, ruoli iniziali creati una volta sola | coder | AC7, AC9 | T5 | [ ] | Changeset append-only (B8) |
| T7 | `RoleService` con albero (permessi entro quelli del padre, spostamento, cicli, cascata, ruoli in radice) e API `/api/v1/permissions`, `/api/v1/roles`; chiusura delle scritture su `/api/authorities`; audit | coder | AC5–AC7, AC10, AC15 | T6 | [ ] | D3, D5 |
| T8 | Permessi, e `ROLE_ADMIN` per i ruoli in radice, nelle authority della richiesta e in `/api/account` | coder | AC5, AC6, AC6b | T5, T6 | [ ] | |
| T9 | Test di matrice di B7 esteso ai permessi | coder | AC11 | T8 | [ ] | |
| T10 | Frontend: `hasPermission`, direttiva, guard, pagina *Ruoli* ad albero, nomi dei ruoli nella gestione utenti | coder | AC6a–AC6c, AC12 | T7, T8 | [ ] | |
| T11 | Chiavi i18n (it, en) | etichette | AC15 | T10 | [ ] | |
| T12 | Prova di aggiornamento di un consumer senza contributor; guida per dichiarare permessi e ruoli iniziali | coder | AC13 | T5–T10 | [ ] | |

## B9c — Gestione utenti delegata

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T13 | Servizio con le regole dell'albero (R18) e facciate `/api/v1/managed-users` | coder | AC14, AC15 | B9b | [ ] | D5 |
| T14 | Frontend: gestione utenti per chi ha `users.manage`, solo con i ruoli assegnabili | coder | AC14 | T13 | [ ] | |
| T15 | Chiavi i18n (it, en) | etichette | AC15 | T14 | [ ] | |

## Verifica finale (per ogni parte)

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato
- [ ] Skill `security-review` sulla PR
- [ ] Prova nel browser: ruolo creato, assegnato, tolto con la sessione aperta (B9b)
- [ ] Revisione del `revisore` senza punti bloccanti
