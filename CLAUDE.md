# Recap, Please! — backend

Web app pentru mobil, făcut pentru festivalul Beach, Please!: fanul alege 20 de poze, browserul citește din ele doar ora și GPS-ul, iar backend-ul le potrivește cu programul festivalului și calculează un recap în stil Spotify Wrapped. Festivalul primește statistici anonime. Rezumatul de business: `tasks/00-business.md`.

**Citește `tasks/00-reguli-comune.md` și `tasks/00-reguli-dezvoltare.md` înainte de orice task.**

## Două repo-uri

Task-urile au fost scrise pentru un singur repo. Le citim așa:

| În task-uri | Unde e de fapt |
| --- | --- |
| `backend/` | **acest repo** (rădăcina lui) |
| `web/` | repo-ul `recap-please-frontend` (rădăcina lui) |
| `reference/prototype.html`, `reference/gps-test.html` | în `recap-please-frontend/reference/` |
| `compose.yaml` (Docker) | nu folosim Docker: PostgreSQL 17 instalat local, pe 5432 (`db-setup.sql`) |
| `reference/backend-prototype/` | nu mai există separat: acest repo **a pornit din prototip** (`PhotoMatcher`, `Stage`, `Slot`, testele) |

## Cine deține ce

| Om | Deține |
| --- | --- |
| A — backend | tot acest repo |
| B — experiența vizuală | `web/src/story/`, `web/src/ui/`, `web/src/share/` |
| C — upload, integrare, dashboard | `web/src/upload/`, `web/src/admin/`, `api.ts`, `App.tsx`, `types.ts`, deploy |

- DTO-urile Java (records) au **exact** numele de câmpuri din `types.ts` (frontend). Contractul se schimbă doar cu acordul tuturor: dacă vrei să-l schimbi, te oprești și anunți pe chat.
- Pachete pe funcționalitate (`lineup`, `matching`, `recap`, `stats`, `admin`, `share`), nu pe straturi. Fără Docker, Lombok, Flyway, WebFlux.
- Orice rută nouă se trece în `auth/SecurityConfig` (altfel e închisă). Cine e userul vine din token, niciodată din request.
- Pozele și coordonatele fanilor nu se salvează și nu se loghează niciodată.

## Comenzi

```bash
psql -U postgres -h localhost -f db-setup.sql   # o singură dată: baza și userul recap
./mvnw spring-boot:run        # http://localhost:8080
./mvnw spring-boot:run -Dspring-boot.run.profiles=h2   # fără Postgres
./mvnw test
```

Commit-uri mici pe `main`, cu `git pull --rebase` înainte de push, mesajul începe cu ID-ul task-ului (`A2: ...`).
