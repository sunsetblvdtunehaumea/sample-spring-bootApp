# User Manager – Architecture (v0.3 – built; see IMPLEMENTATION.md for status)

A sample Spring Boot app: add/view/edit/delete users (Name, Age, Address, Salary), persist them in a local database, and demonstrate one outbound **REST** call and one outbound **SOAP** call to free public services.

Items marked **[ASSUMPTION]** are defaults that were used when building; see "Decisions and open questions" at the bottom.

## 1. Goals / non-goals
- Goals: simple CRUD for users, clear layering, runs locally with one command, shows REST + SOAP client integration.
- Non-goals: authentication, multi-tenant, production deployment, high availability.

## 2. High-level architecture

```
┌──────────────┐   HTTP    ┌────────────────────────────────────────────┐
│   Browser    │ ────────▶ │              Spring Boot app               │
│ (Thymeleaf   │ ◀──────── │                                            │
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

Errors are JSON, produced by one `@RestControllerAdvice`: validation or malformed input → 400 (validation errors carry a field→message map), missing user or unknown country → 404, upstream REST/SOAP failure → 502 ("Service unavailable, please try again"). Entities are never exposed directly: the API uses `UserDto`, and the HTML pages use a mutable `UserForm` (same validation rules) that is converted to a `UserDto`.

## 7. UI pages (Thymeleaf)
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
├── .env.example, .env            # local DB credentials (.env is git-ignored)
├── docs/ui/                      # SVG mockups
└── src/
    ├── main/java/com/sk/usermanager/
    │   ├── UsermanagerApplication.java
    │   ├── user/      User, UserDto, UserForm, UserRepository, UserService, UserNotFoundException,
    │   │              UserController (REST), UserPageController (HTML)
    │   ├── external/  CountryRestClient, CountrySoapClient, CountryInfo, ExternalProperties,
    │   │              RestClientConfig, SoapClientConfig, ExternalController, ExternalPageController
    │   └── common/    GlobalExceptionHandler, BadRequestException, NotFoundException, UpstreamServiceException
    ├── main/resources/
    │   ├── application.yml, messages.properties
    │   ├── db/migration/V1__create_users.sql
    │   ├── wsdl/CountryInfoService.wsdl      # JAXB classes are generated from it at build time
    │   ├── templates/  fragments/layout.html, users/list.html, users/form.html, external.html
    │   └── static/     css/app.css, js/app.js, js/external.js
    └── test/java/com/sk/usermanager/         # see TESTING.md
```

## 10. Build & run
```
cp .env.example .env            # first time only
docker compose up -d db         # start PostgreSQL
./mvnw spring-boot:run          # http://localhost:8080/users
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

## 12. Decisions and open questions
The app was built with the defaults below. Say so if you want any of them changed.

| # | Question | Used in the build |
|---|---|---|
| 1 | Front end | Thymeleaf (server-rendered), no separate JS app |
| 2 | Build tool | Maven (wrapper) |
| 3 | Java version | Installed Java 25 (21 or newer works) |
| 4 | Public services | World Bank country API (REST) and CountryInfoService (SOAP), both keyless; not tied to the user form |
| 5 | Address | One text field |
| 6 | Scope extras | No login; paging and search included; the app itself is not Dockerized |
| 7 | Package / group id | `com.sk.usermanager` / `com.sk` |
| 8 | pgAdmin in the compose file | No |

Decided earlier: database = PostgreSQL in Docker.

Known limitation: concurrent edits of the same user are last-write-wins (no version column).
