# User Manager

Sample Spring Boot app: add, view, edit and delete users (name, age, address, salary), stored in PostgreSQL, with one outbound **REST** call (World Bank API) and one outbound **SOAP** call (CountryInfoService) to free public services.

Everything is behind a login (Spring Security; see `ARCHITECTURE.md` section 13).

Documents: `ARCHITECTURE.md` (design), `IMPLEMENTATION.md` (build steps and progress tracker), `TESTING.md` (test plan and status), `docs/ui/` (SVG screen mockups).

## Requirements
- Java 21 or newer (built and tested with Java 25)
- Docker running (PostgreSQL, and Testcontainers for the tests)
- Internet access for the external-calls page
- No Maven install needed: use the `./mvnw` wrapper

## Run
```
cp .env.example .env            # first time only; local credentials
# edit .env and set APP_PASSWORD to a password of at least 12 characters (the app will not start without it)
docker compose up -d db         # start PostgreSQL 17 (data is kept in the pgdata volume)
./mvnw spring-boot:run          # then open http://localhost:8080 and sign in
```
Sign in as `APP_USERNAME` (default `admin`) with `APP_PASSWORD`. The `.env` file is git-ignored. After 5 wrong passwords in a row the account is locked for 5 minutes.

Pages: `/login`, `/users` (list, search, sort), `/users/new`, `/users/{id}/edit`, `/external` (REST and SOAP demo).

Stop with Ctrl+C, then `docker compose down` (add `-v` only if you want to delete the database data).

## REST API
Every endpoint needs a login: the browser session, or HTTP Basic credentials (`curl -u`). Without one the answer is 401.

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/users?search=&page=&size=&sort=&dir=` | List users (paged) |
| GET | `/api/users/{id}` | Get one |
| POST | `/api/users` | Create |
| PUT | `/api/users/{id}` | Update |
| DELETE | `/api/users/{id}` | Delete |
| GET | `/api/external/rest/country?code=IN` | World Bank country lookup (REST) |
| GET | `/api/external/soap/country?code=IN` | Capital city lookup (SOAP) |

Errors come back as JSON: 400 for invalid input, 404 for an unknown user or country, 502 when a public service is down or too slow.

Example:
```
curl -u admin:YOUR_PASSWORD -X POST localhost:8080/api/users -H 'Content-Type: application/json' \
  -d '{"name":"Asha Raman","age":34,"address":"12 MG Road, Chennai","salary":72500}'
```

## Configuration
`src/main/resources/application.yml`. The database user and password come from `DB_USER` and `DB_PASSWORD` (defaults match `.env.example`). The login comes from `APP_USERNAME` and `APP_PASSWORD` (no default password). Values in a local `.env` file are picked up automatically. The public service URLs and timeouts are under `external.*`.

## Tests
```
./mvnw test      # 133 tests; needs Docker running
./mvnw verify    # also checks coverage (at least 80% lines); report in target/site/jacoco/index.html
```
Automated tests never call the real public services; WireMock stands in for them.

## Known limitations
One shared account (no roles, no password reset). The login and session cookie travel over plain HTTP, so use the app only on a trusted network or behind HTTPS or a VPN before exposing it to the internet. Two people editing the same user at once is last-write-wins. The REST and SOAP demo services are public and can be slow or offline.

## Database
Schema changes go in a new Flyway migration under `src/main/resources/db/migration` (never edit an applied one). To look at the data:
```
docker compose exec db psql -U usermanager -c 'select * from users;'
```
