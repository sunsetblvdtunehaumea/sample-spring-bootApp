# User Manager – Architecture (v0.5 – built, secured, deployed; see IMPLEMENTATION.md for status)

A sample Spring Boot app: add/view/edit/delete users (Name, Age, Address, Salary), persist them in a local database, and demonstrate one outbound **REST** call and one outbound **SOAP** call to free public services.

Items marked **[ASSUMPTION]** are defaults that were used when building; see "Decisions and open questions" at the bottom.

## Revision history
| Version | What changed |
|---|---|
| 0.1 | First draft (H2 as the default database) |
| 0.2 | PostgreSQL 17 in Docker became the only database; Testcontainers for tests |
| 0.3 | Built. The REST demo moved from REST Countries to the World Bank API (REST Countries retired v3.1 and its new version needs a key). Pages bind to `UserForm`. Questions answered with defaults (section 12) |
| 0.4 | Spring Security login added (section 13) |
| 0.5 | Deployed to a second machine (a Mac mini), reached privately over Tailscale with HTTPS (sections 14 and 15); real-server tests for the session cookie and proxy behaviour |

## 1. Goals / non-goals
- Goals: simple CRUD for users, clear layering, runs locally with one command, shows REST + SOAP client integration, everything behind a login (section 13).
- Non-goals: several user accounts or roles, multi-tenant, production deployment, high availability.

## 2. High-level architecture

```
┌──────────────┐   HTTP    ┌────────────────────────────────────────────┐
│   Browser    │ ────────▶ │              Spring Boot app               │
│ (Thymeleaf   │ ◀──────── │  Security    Spring Security filter chain  │
│  pages + JS) │           │  Web layer   UserPageController (HTML)     │
└──────────────┘           │              UserController (REST /api)    │
                           │              ExternalController (REST /api)│
                           │              ExternalPageController (HTML) │
                           │  Service     UserService                   │
                           │              CountryRestClient  ──────────────▶ Public REST API
                           │              CountrySoapClient  ──────────────▶ Public SOAP service
                           │  Data        UserRepository (Spring Data JPA)
                           └───────────────────┬────────────────────────┘
                                               │ JDBC
                                        ┌──────▼───────┐
                                        │  PostgreSQL  │  (local, Docker)
                                        └──────────────┘
```

## 3. Tech stack
| Concern | Choice | Why |
|---|---|---|
| Language / runtime | Java (installed: 25; Java 21 LTS also fine) | Already on your machine |
| Framework | Spring Boot 4.2.1 (as built), Spring Web, Spring Data JPA, Validation | Standard |
| Security | Spring Security 7: form login, HTTP Basic for scripts, CSRF protection, BCrypt, security headers | Standard, built into Boot; see section 13 |
| Remote access | Tailscale (private VPN) with Tailscale Serve for HTTPS | No open router ports, free trusted certificate; see section 14 |
| Source control | Git, hosted on GitHub (public repository, SSH access) | Secrets stay out: `.env` is git-ignored |
| Build | Maven with `mvnw` wrapper **[ASSUMPTION]** | Maven is not installed; wrapper downloads it |
| Front end | Thymeleaf server-rendered pages + small vanilla JS **[ASSUMPTION]** | Node is not installed; one deployable, no JS build |
| Database (local) | **PostgreSQL 17 in Docker** (decided) | Production-like, real server; see §5 |
| DB driver / migrations | `org.postgresql:postgresql` JDBC driver, Flyway (`flyway-core` + `flyway-database-postgresql`) | Standard Postgres setup |
| REST client | Spring `RestClient` | Modern, built into Spring |
| SOAP client | Spring Web Services `WebServiceTemplate` + JAXB classes generated from the WSDL | Standard Spring SOAP approach |
| Tests | JUnit 5, Mockito, AssertJ, Spring Boot Test + MockMvc, Testcontainers (PostgreSQL), WireMock, JaCoCo | Most tests run the whole app against real Postgres and stub the public servers. Needs Docker running |

## 4. Data model

`users` table / `User` entity:

| Field | Java type | DB column | Rules |
|---|---|---|---|
| id | `Long` | `BIGINT GENERATED ALWAYS AS IDENTITY` PK | |
| name | `String` | `VARCHAR(100)` | required, 1–100 chars |
| age | `Integer` | `INTEGER` | required, 0–150 (also a `CHECK` constraint) |
| address | `String` | `VARCHAR(255)` | required (single line) **[ASSUMPTION]** |
| salary | `BigDecimal` | `NUMERIC(12,2)` | required, ≥ 0. Never `double` for money |

Schema is managed by **Flyway** migrations (`V1__create_users.sql`, written in PostgreSQL syntax). Hibernate runs with `ddl-auto: validate` so it never alters the schema itself.

## 5. Database: PostgreSQL (local)

**Decision:** PostgreSQL is the only database. No H2, no profile switching.

How to run it locally:
- **Docker (primary, documented path):** `docker compose up -d db`. Docker is already installed on your machine; it must be running.
- Alternative without Docker: `brew install postgresql@17` and create the database and user by hand. Supported, but not scripted.

`docker-compose.yml` (service `db`):
- Image `postgres:17`, port `5432:5432`
- Database `usermanager`, user `usermanager` (`DB_USER`), password from `DB_PASSWORD`. Local-only values live in `.env` (git-ignored; copy `.env.example`), and the compose file falls back to the same local default
- Named volume `pgdata`, so data survives container restarts
- Healthcheck using `pg_isready`

`application.yml` connection settings:
- `spring.datasource.url: jdbc:postgresql://localhost:5432/usermanager`
- `spring.datasource.username` / `password` read from `DB_USER` / `DB_PASSWORD` environment variables, with local-only defaults
- `spring.jpa.hibernate.ddl-auto: validate`, `spring.flyway.enabled: true`

## 6. Internal API (REST, JSON)
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/users` | List users (paged) |
| GET | `/api/users/{id}` | Get one |
| POST | `/api/users` | Create |
| PUT | `/api/users/{id}` | Update |
| DELETE | `/api/users/{id}` | Delete |
| GET | `/api/external/rest/country?code=IN` | Calls the public REST service |
| GET | `/api/external/soap/country?code=IN` | Calls the public SOAP service |

`GET /api/users` accepts `search`, `page`, `size` (max 100), `sort` (id, name, age, address or salary) and `dir` (asc or desc), and answers `{content, page, size, totalElements, totalPages}`.

Every `/api` endpoint needs a login: either the browser session (same-origin calls from the pages) or HTTP Basic credentials (`curl -u`). Without one the answer is 401. See section 13.

Errors are JSON, produced by one `@RestControllerAdvice`: validation or malformed input → 400 (validation errors carry a field→message map), missing user or unknown country → 404, upstream REST/SOAP failure → 502 ("Service unavailable, please try again"). Entities are never exposed directly: the API uses `UserDto`, and the HTML pages use a mutable `UserForm` (same validation rules) that is converted to a `UserDto`.

## 7. UI pages (Thymeleaf)
- `/login` – sign-in form (the only public page); every other page has a "Sign out" button in the top bar
- `/users` – table of users with search, sortable column headers, paging, edit and delete (delete asks for confirmation)
- `/users/new`, `/users/{id}/edit` – form with the 4 fields and inline validation
- `/external` – demo page with two cards ("Call REST", "Call SOAP"), each taking a two-letter country code, showing the response or a red error banner

## 8. External integrations

**REST – World Bank country API** (`https://api.worldbank.org/v2/country/{iso2}?format=json`): free, no API key; returns name, capital, region and income level for an ISO country code. (REST Countries was the first choice, but its v3.1 API was retired and the new version needs an API key.) Alternative: JSONPlaceholder.

**SOAP – CountryInfoService** (`http://webservices.oorsprong.org/websamples.countryinfo/CountryInfoService.wso?WSDL`): free, no key, operations such as `CapitalCity(sCountryISOCode)` and `FullCountryInfo`. Alternative: DNE Online calculator SOAP service.

Integration points: a timeout (5 s connect / 10 s read), clear error mapping (upstream failure → 502 with a message, unknown country → 404), and the base URLs in `application.yml` so they can be swapped or mocked. The country code is validated (exactly two letters) before any outbound call.
Not built (optional idea): pick a country on the user form and show its capital via these calls.

> Public free SOAP/REST demo servers can be slow or go offline. Tests use WireMock, and the UI shows a friendly error if the upstream is down.

## 9. Project layout
```
skTryOut/
├── ARCHITECTURE.md, IMPLEMENTATION.md, TESTING.md, README.md
├── pom.xml, mvnw, mvnw.cmd
├── docker-compose.yml            # PostgreSQL 17
├── .env.example, .env            # DB_* and APP_* settings (.env is git-ignored, one per machine)
├── docs/ui/                      # SVG mockups (00 flow, 01 list, 02 form, 03 external, 04 login)
└── src/
    ├── main/java/com/sk/usermanager/
    │   ├── UsermanagerApplication.java
    │   ├── user/      User, UserDto, UserForm, UserRepository, UserService, UserNotFoundException,
    │   │              UserController (REST), UserPageController (HTML)
    │   ├── external/  CountryRestClient, CountrySoapClient, CountryInfo, ExternalProperties,
    │   │              RestClientConfig, SoapClientConfig, ExternalController, ExternalPageController
    │   ├── security/  SecurityConfig, AppSecurityProperties, LoginAttemptService, LoginAttemptListener, LoginController
    │   └── common/    GlobalExceptionHandler, BadRequestException, NotFoundException, UpstreamServiceException
    ├── main/resources/
    │   ├── application.yml, messages.properties
    │   ├── db/migration/V1__create_users.sql
    │   ├── wsdl/CountryInfoService.wsdl      # JAXB classes are generated from it at build time
    │   ├── templates/  fragments/layout.html, login.html, users/list.html, users/form.html, external.html
    │   └── static/     css/app.css, js/app.js, js/external.js
    └── test/java/com/sk/usermanager/         # see TESTING.md
```

## 10. Build & run
```
cp .env.example .env            # first time only; then set APP_PASSWORD (12+ characters) in .env
docker compose up -d db         # start PostgreSQL
./mvnw spring-boot:run          # http://localhost:8080 (sign in with APP_USERNAME / APP_PASSWORD)
./mvnw verify                   # tests + coverage check; Docker must be running (Testcontainers)
```

## 11. Delivery plan (all done; see the progress tracker in IMPLEMENTATION.md)
1. Bring up PostgreSQL with Docker Compose and verify the connection
2. Scaffold project, Flyway migration, `User` entity + repository
3. Service + REST controller + validation + error handling
4. Thymeleaf UI (list, create, edit, delete)
5. REST client + demo endpoint/page
6. SOAP client (WSDL → JAXB) + demo endpoint/page
7. Tests (unit, MockMvc, Testcontainers, WireMock), README
8. Security: Spring Security login, CSRF, lockout, headers, tests (added afterwards; see section 13)
9. Source control: Git repository, pushed to GitHub over SSH
10. Deployment on a second machine (Mac mini): JDK, PostgreSQL, build, run (section 15)
11. Private remote access over Tailscale with HTTPS and a Secure session cookie (section 14)

## 12. Decisions and open questions
The app was built with the defaults below. Say so if you want any of them changed.

| # | Question | Used in the build |
|---|---|---|
| 1 | Front end | Thymeleaf (server-rendered), no separate JS app |
| 2 | Build tool | Maven (wrapper) |
| 3 | Java version | Installed Java 25 (21 or newer works) |
| 4 | Public services | World Bank country API (REST) and CountryInfoService (SOAP), both keyless; not tied to the user form |
| 5 | Address | One text field |
| 6 | Scope extras | Paging and search included; the app itself is not Dockerized. The login was added in a second round (section 13) |
| 7 | Package / group id | `com.sk.usermanager` / `com.sk` |
| 8 | pgAdmin in the compose file | No |
| 9 | Login | One shared account from configuration (`APP_USERNAME`, `APP_PASSWORD`); the owner chose their own username and password, kept only in `.env` |
| 10 | Where it runs besides the laptop | A Mac mini on the home network (always on): PostgreSQL from Homebrew instead of Docker, app started by hand |
| 11 | Remote access | Tailscale private network with HTTPS (Tailscale Serve); no public exposure, no router port forwarding |

Decided earlier: database = PostgreSQL in Docker (on the development laptop).

Known limitation: concurrent edits of the same user are last-write-wins (no version column).

## 13. Security
Added after the first working version, because the app was going to be reachable from other machines. Spring Security 7 protects **every page and every `/api` endpoint**. Only the login page and the CSS/JS files are public.

### How a request is handled
- **Browser:** an anonymous visitor is redirected to `/login`. After signing in they get a session cookie and return to the page they asked for. Every form carries a CSRF token (Thymeleaf adds it automatically), and "Sign out" is a POST with a token.
- **Script or curl:** `/api/**` accepts HTTP Basic credentials (`curl -u admin:...`). Without credentials the answer is a plain 401. CSRF is skipped only for `/api` requests that carry an `Authorization: Basic` header.
- **Fetch calls from the pages** (the external-calls demo) use the browser session; a 401 sends the page back to `/login`.

### Controls
| Concern | Control |
|---|---|
| Who may use the app | One account: `APP_USERNAME` (default `admin`) and `APP_PASSWORD`. The password is hashed with BCrypt in memory at startup and never stored in clear text |
| Weak or missing password | There is **no default password**. The app refuses to start unless `APP_PASSWORD` is set to at least 12 characters, with a message saying so |
| Password guessing | After 5 wrong passwords in a row the account is locked for 5 minutes (counted from the last attempt); a correct login clears the counter. Only the real account name is counted, so guessing other names does not lock anyone. The answer is the same generic message in every failure case |
| Cross-site request forgery | CSRF tokens on every state-changing request from a browser session, including `/api` calls made with a session cookie |
| Basic credentials in browsers | The 401 for `/api` has **no `WWW-Authenticate` header**, so browsers never show a prompt or cache credentials, which would otherwise re-open the CSRF door for the Basic exemption |
| Session | `HttpOnly` and `SameSite=Lax` cookie, 30-minute idle timeout, new session id at login, session destroyed at sign-out |
| Script and framing attacks | Content-Security-Policy (`default-src 'self'`, no inline scripts or styles), `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: same-origin`, `Cache-Control: no-store` on signed-in pages |
| Secrets in the repository | None. Credentials come from environment variables or the git-ignored `.env` file; `.env.example` has an empty `APP_PASSWORD` |
| Data input | Unchanged: validation on every field, parameterized queries, output escaped by Thymeleaf |

### Decisions
- **One account from the environment, not a user table.** It is the smallest design that closes the hole. The app has no user-management screens, so roles or a user table would be unused code. A database-backed account table with roles is the natural next step if more people need access.
- **Form login and Basic together,** because the app has both a browser UI and a JSON API that people will call from scripts.
- **Non-browser clients get status codes, browsers get redirects.** Spring Security decides by the `Accept` header: a request that asks for HTML is redirected to `/login`; one that does not (curl, scripts) gets 401.

### Known limits
- **The app itself speaks plain HTTP** on port 8080. The password and session cookie are encrypted only if you reach it through the HTTPS front door described in section 14 (or another HTTPS proxy). Over a direct `http://` address they cross the network unencrypted. By default the cookie is not marked `Secure`, so local development over `http://localhost` works; the deployment on the Mac mini turns `Secure` on (section 14).
- **Single shared account:** no roles, no password-change or reset screen, no multi-factor login, no audit trail of who changed what.
- **Lockout is in memory.** It resets when the app restarts, and someone who knows the account name can keep the real owner locked out by failing on purpose (a trade-off of lockout schemes). There is no per-IP limit.
- Credentials typed into a `curl -u` command can end up in shell history.

## 14. Remote access over HTTPS (Tailscale), as deployed on the Mac mini
The app is reachable from the laptop and the phone through Tailscale, a private network (VPN) that joins only the owner's own devices. Nothing is open to the public internet: no router port is forwarded and Tailscale "Funnel" is not used.

```
Browser / phone ──HTTPS──▶ Tailscale on the mini ──HTTP, inside the mini──▶ app on localhost:8080 ──▶ PostgreSQL on localhost:5432
   https://<machine>.<tailnet>.ts.net   (tailnet only)
```

- **Name and certificate:** Tailscale gives each device a name under the tailnet (`<device>.<tailnet>.ts.net`) and gets a free, browser-trusted Let's Encrypt certificate for it, renewed automatically. Browsers show the padlock.
- **Front door:** `tailscale serve --bg --https=443 http://localhost:8080` runs on the mini and passes requests to the app. The app code does not change. Switch it off with `tailscale serve --https=443 off`.
- **One-time setup in the Tailscale admin console:** enable "HTTPS Certificates" (DNS page) and "Serve". The device names then appear in Let's Encrypt's public certificate log, which is normal and reveals only names.
- **Secure cookie:** the mini's git-ignored `.env` contains `server.servlet.session.cookie.secure=true`, so the browser sends the session cookie only over HTTPS. A direct `http://` address still answers, but signing in there no longer sticks. Always use the `https://` name.
- **Two locks:** Tailscale decides which devices can reach the mini; the app login decides which person can use the app.
- **Stay awake:** a sleeping Mac mini does not answer, and Tailscale cannot wake it. The mini runs `caffeinate` to prevent sleep (it ends at reboot), or set System Settings > Energy > "Prevent automatic sleeping when the display is off".
- **Limits:** only devices signed in to the owner's Tailscale account can connect; the Mac mini app is started by hand (not a service), so it does not return after a reboot.

## 15. Deployment and operations
Two places run the app. Both read their settings from their own git-ignored `.env`.

| | Development laptop | Mac mini (home server) |
|---|---|---|
| Purpose | Building, testing, trying changes | Always-on copy reached from the laptop and a phone |
| PostgreSQL | Docker (`docker compose up -d db`) | Homebrew `postgresql@17`, a background service, listening on localhost only |
| Java | JDK 25 | Homebrew `openjdk@25` (not on the default PATH) |
| Start | `./mvnw spring-boot:run` | `java -jar target/usermanager-0.0.1-SNAPSHOT.jar` in the project folder, started with `nohup`; pid in `~/Documents/coding/usermanager-app.pid`, log in `~/Documents/coding/usermanager-app.log` |
| Address | `http://localhost:8080` | `https://<machine>.<tailnet>.ts.net` (Tailscale Serve, section 14) |
| `.env` | `DB_*`, `APP_*` | `DB_*`, `APP_*`, and `server.servlet.session.cookie.secure=true` |

### Redeploying a new version to the Mac mini
1. On the laptop: `./mvnw verify`, then commit and `git push`.
2. On the mini: `git pull`, then `./mvnw -q -DskipTests package` (with `JAVA_HOME` set to the Homebrew JDK).
3. Stop the old process (`kill $(cat ~/Documents/coding/usermanager-app.pid)`), start the new one, and check `/login` answers 200.
4. Everyone is signed out by the restart (sessions and the login-lockout counter are in memory). Database data is untouched; Flyway applies any new migration at startup.

### Settings reference
| Setting | Where | Default | Purpose |
|---|---|---|---|
| `DB_USER`, `DB_PASSWORD` | `.env` / environment | local placeholder | PostgreSQL login (also read by `docker-compose.yml`) |
| `APP_USERNAME` | `.env` / environment | `admin` | Login name |
| `APP_PASSWORD` | `.env` / environment | **none, 12+ characters required** | Login password; the app refuses to start without it |
| `app.security.max-failed-attempts`, `lock-duration` | `application.yml` | 5, 5m | Lockout |
| `server.servlet.session.cookie.secure` | `.env` | off | Set to `true` when the app is reached only through HTTPS |
| `external.rest.*`, `external.soap.*` | `application.yml` | public services, 5 s connect, 10 s read | Demo calls |

### Things that need attention
- **The mini must stay awake.** A sleeping Mac does not answer, and Tailscale cannot wake it; pages then time out. The mini runs `caffeinate` to prevent sleep, but that ends at reboot. The lasting fix is System Settings > Energy > "Prevent automatic sleeping when the display is off".
- **The app is not a service.** After a reboot of the mini, PostgreSQL and Tailscale come back by themselves, but the app has to be started again.
- **No backups.** The database lives only on that machine. Use `pg_dump` before risky changes.
- **Secrets live in `.env` on each machine** (file permissions 600). Rotating the password means editing that line and restarting.
- **Data limits:** one shared account, no audit trail, concurrent edits of one user are last-write-wins.
