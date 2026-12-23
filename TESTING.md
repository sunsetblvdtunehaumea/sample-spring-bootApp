# User Manager – Testing Guide (v0.2 – implemented; status in section 8)

Test strategy for the app in `ARCHITECTURE.md`, built as described in `IMPLEMENTATION.md`. Screens are in `docs/ui/`.

## 1. Approach
- Most tests are fast and automatic. A few run against a real PostgreSQL started by Testcontainers, so no mocks stand in for the database.
- Automated tests never call the real public REST or SOAP services. WireMock stands in for them, so tests are deterministic and work offline.
- A short manual checklist covers what is hard to automate: how the pages look and feel, and a live smoke test against the real public services.

Layers, from bottom to top:

| Layer | What it checks | Tools | Needs Docker |
|---|---|---|---|
| Unit | Service logic, validation rules | JUnit 5, Mockito, AssertJ, Bean Validation | No |
| Repository | Queries, constraints, Flyway migration | `@SpringBootTest`, Testcontainers PostgreSQL | Yes |
| Web (controller) | Routes, status codes, JSON, validation errors, HTML forms | `@SpringBootTest` + MockMvc | Yes |
| Client | REST and SOAP clients, timeouts, error mapping (through the full stack) | `@SpringBootTest` + MockMvc + WireMock | Yes |
| Integration | Whole app, real DB, stubbed externals | `@SpringBootTest`, Testcontainers, WireMock | Yes |
| Manual / smoke | Look and feel, live public services | Browser, curl | Yes |

## 2. Setup
As built, the web, client and integration layers are all `@SpringBootTest` + `MockMvc` tests that extend one base class (`IntegrationTestBase`). They share a single Spring context, one PostgreSQL container and one WireMock server, which keeps the suite fast. The base class sets 1-second read timeouts so the "slow server" cases finish quickly.

- Docker must be running for repository and integration tests.
- One shared Postgres container for all tests (`TestcontainersConfiguration`, `postgres:17`, wired with `@ServiceConnection`).
- Flyway runs against the test container, so the real migration is tested too. Keep `ddl-auto: validate`.
- Test data comes from small helper methods in the base class (`aUser(name, age, address, salary)` and `anyUser()`), not from shared SQL files.
- The base class empties the `users` table and resets WireMock before every test so tests don't depend on each other.

## 3. Test cases

### 3.1 Unit – `UserService`
| ID | Case | Expected |
|---|---|---|
| U1 | Create with valid DTO | Repository save called; returned DTO has the generated id |
| U2 | Get unknown id | `UserNotFoundException` |
| U3 | Update existing user | Fields changed; id unchanged |
| U4 | Update unknown id | `UserNotFoundException` |
| U5 | Delete unknown id | `UserNotFoundException` |
| U6 | Salary keeps two decimals | `72500` maps to `72500.00` without precision loss |

### 3.2 Validation (DTO)
| ID | Input | Expected |
|---|---|---|
| V1 | Blank name | Violation on `name` |
| V2 | Name of 101 characters | Violation on `name` |
| V3 | Age -1, and age 151 | Violation on `age` for each |
| V4 | Age 0 and age 150 | Valid (boundaries) |
| V5 | Blank address, and address of 256 characters | Violation on `address` for each |
| V6 | Salary -0.01 | Violation on `salary` |
| V7 | Salary 0.00 | Valid |
| V8 | Salary with 3 decimals (10.001) | Violation on `salary` |
| V9 | Null for any field | Violation on that field |

### 3.3 Repository (real PostgreSQL)
| ID | Case | Expected |
|---|---|---|
| R1 | Migration applies on an empty database | `users` table exists with the expected columns |
| R2 | Save and find by id | All four fields round-trip, salary exactly equal |
| R3 | Search "ash" | Finds "Asha Raman" (case-insensitive, partial) |
| R4 | Search with no match | Empty page |
| R5 | Insert age 200 directly with SQL | Rejected by the CHECK constraint |
| R6 | Insert negative salary directly with SQL | Rejected by the CHECK constraint |
| R7 | Paging and sorting | Page size and order respected |

### 3.4 REST API (`MockMvc`)
| ID | Request | Expected |
|---|---|---|
| A1 | `POST /api/users` valid | 201, `Location` header, body with id |
| A2 | `POST /api/users` invalid | 400, body lists each failing field |
| A3 | `GET /api/users/{id}` existing | 200 with the user |
| A4 | `GET /api/users/{id}` missing | 404 |
| A5 | `GET /api/users?search=ash` | 200, filtered, paged |
| A6 | `PUT /api/users/{id}` valid | 200 with updated values |
| A7 | `PUT /api/users/{id}` missing | 404 |
| A8 | `DELETE /api/users/{id}` existing, then GET | 204, then 404 |
| A9 | Malformed JSON body | 400, no stack trace in the response |

### 3.5 Pages (`MockMvc` HTML)
| ID | Case | Expected |
|---|---|---|
| P1 | `GET /users` with data | Table rows show name, age, address, salary with two decimals |
| P2 | `GET /users` empty | Shows "No users yet. Add the first one." |
| P3 | `GET /users/new` | Form with four empty fields, title "Add user" |
| P4 | `GET /users/{id}/edit` | Fields pre-filled, title "Edit user" |
| P5 | Submit valid form | Redirect to `/users`, "User saved" message, row visible |
| P6 | Submit age 200 | Form re-rendered with "Age must be between 0 and 150" under the field; nothing saved |
| P7 | Delete a user | Redirect to `/users`; user gone |
| P8 | A name like `<script>alert(1)</script>` | Output is HTML-escaped on the list page |

### 3.6 External clients (WireMock)
REST:
| ID | Stub | Expected |
|---|---|---|
| E1 | 200 with a country JSON | Parsed ISO code, name, capital, region, income level |
| E2 | 200 with the API's "invalid value" message (what an unknown code returns) | "Country not found" error (404), not a 500 |
| E3 | 500 | `UpstreamServiceException`, endpoint returns 502 |
| E4 | Response delayed past the read timeout | `UpstreamServiceException` within the timeout |
| E5 | Missing or invalid `code` parameter | 400, and no outbound call made |

SOAP:
| ID | Stub | Expected |
|---|---|---|
| S1 | POST returns a valid `CapitalCityResponse` envelope | Returns "New Delhi" |
| S2 | Request sent | Body contains `<sCountryISOCode>IN</sCountryISOCode>` and a correct SOAPAction |
| S3 | SOAP Fault response | `UpstreamServiceException`, endpoint returns 502 |
| S4 | HTTP 503 | `UpstreamServiceException`, endpoint returns 502 |
| S5 | Response delayed past the timeout | `UpstreamServiceException` |
| S6 | Code "INDIA" or "1" | 400, and no outbound call made |

### 3.7 Integration (full app, real DB, stubbed externals)
| ID | Flow | Expected |
|---|---|---|
| I1 | Create via API, then fetch it on the `/users` page | Same data in both |
| I2 | Create, update, delete through the API | Final state matches; table is empty again |
| I3 | `/api/external/rest/country?code=IN` with a stub | JSON returned through the full stack |
| I4 | `/api/external/soap/country?code=IN` with a stub | Capital returned through the full stack |
| I5 | App starts on a clean database | Context loads, migration runs, no errors |

## 4. Manual checklist
`[x]` = checked on 2026-12-22 (with curl, a headless-Chrome screenshot, Chrome driven by Claude, or by the project owner where noted); `[ ]` = still to do by a person.

Run before calling a version done. Start with `docker compose up -d db` and `./mvnw spring-boot:run`.

Users:
- [x] Add a user with all four fields; it appears in the list with salary like `72,500.00`
- [x] Add with an empty name, age 200, and negative salary; each shows an error under the field and nothing is saved
- [x] Edit a user; the form is pre-filled and the change shows in the list
- [x] Delete asks for confirmation; Cancel keeps the row, OK removes it
- [x] Search by part of a name; the list filters
- [x] Click a column header; the list sorts
- [x] Restart the app and run `docker compose restart db`; users are still there (confirmed by the project owner)
- [x] The pages look like `docs/ui/01-users-list.svg` and `02-user-form.svg`

External calls (needs internet):
- [x] REST: "IN" returns India, New Delhi, South Asia
- [x] REST: an unknown code such as ZZ shows "Country not found: ZZ"
- [x] SOAP: "IN" returns New Delhi
- [x] Turn off Wi-Fi and call each; a red "Service unavailable" banner appears, with no stack trace
- [x] The page looks like `docs/ui/03-external-calls.svg`

Other:
- [x] A name such as `<b>x</b>` shows as plain text, not bold
- [x] `docker compose down -v` then start again; the app recreates the table through Flyway

## 5. Running the tests
```
./mvnw test                         # all 101 tests (Docker must be running)
./mvnw verify                       # same, plus the coverage report and the 80% check
./mvnw test -Dtest=UserServiceTest  # a single class
```
- Docker must be running. If it isn't, the repository and integration tests fail at startup, not on assertions.
- Optional live smoke test of the real public services (**not written yet**): a separate test class tagged `@Tag("live")`, excluded by default and run with `./mvnw test -Dgroups=live`. Expect occasional failures because those servers are outside our control.

## 6. Quality targets
- All automated tests pass on a fresh clone, with only Docker required.
- Line coverage of at least 80% for the whole application (generated SOAP classes excluded), measured with JaCoCo; `verify` fails below this. Treat it as a floor, not a goal.
- No test depends on the network, on test order, or on the clock.
- Every bug fixed later gets a test that fails without the fix.

## 7. Out of scope (for this sample)
Performance and load testing, security testing beyond HTML-escaping and input validation, browser-automation (Selenium/Playwright) tests, and accessibility audits. Browser automation could be added later if the UI grows.

## 8. Status (2026-12-22)

Automated: **101 tests, all passing** (`./mvnw verify`), 97.8% line coverage (floor 80%). Every case ID in section 3 has a test, plus a second round of negative and edge cases.

| Test class | Tests | Covers |
|---|---|---|
| `UserServiceTest` | 6 | U1–U6 |
| `UserDtoValidationTest` | 10 | V1–V9 |
| `UserRepositoryTest` | 7 | R1–R7 |
| `UserApiTest` | 11 | A1–A9 |
| `UserPagesTest` | 13 | P1–P8 |
| `CountryRestClientTest` | 5 | E1–E5 |
| `CountrySoapClientTest` | 7 | S1–S6 |
| `UsermanagerApplicationTests` | 3 | I1, I2, I5 (I3 and I4 are covered by the two client test classes) |
| `UserApiNegativeTest` | 14 | See below |
| `UserPagesNegativeTest` | 11 | See below |
| `ExternalNegativeTest` | 14 | See below |

Negative and edge cases added in the second round:
- **API:** invalid PUT body (old values kept), delete of a missing user, non-numeric id or page, text in number fields, salary with too many digits, largest allowed salary, name length boundary (100 and 101), empty body and `{}`, wrong content type (415) and wrong method (405), `%` and `_` searched as plain characters, SQL-injection-style search text, negative page and oversized page size, unknown sort direction, Unicode names and trimmed spaces.
- **Pages:** an invalid edit stays an edit and never creates a new user; update or delete of a missing user (404); letters in number fields show "Age must be a whole number" / "Salary must be a number"; whitespace-only name and address; too-long name and huge salary; HTML in address, edit form and search text is escaped; bad page and sort parameters; unknown URL (404).
- **External services:** REST upstream returning HTML, broken JSON, an empty body, JSON of the wrong shape, 404 or 429, connection reset, empty response and a garbled chunk; missing fields in an otherwise valid country; SOAP upstream returning non-XML, an HTML error page, an empty SOAP body, an unexpected element, an empty capital (reported as not found), connection faults and a 404. All of these end as a friendly 502 (or 404 for "not found"), never a stack trace.

**Bug found by these tests and fixed:** typing letters into the Age or Salary box and pressing Save crashed the form page with a 500 error. The HTML pages now bind to a mutable `UserForm` class (same validation rules as `UserDto`), and a `messages.properties` file supplies the readable messages.

Known behavior, not covered by a test: two people editing the same user at once is last-write-wins (there is no version column or optimistic locking). Adding one would need a new Flyway migration.

Not yet written: the optional `@Tag("live")` smoke test against the real public services, and automated tests for the JavaScript on the external-calls page (that would need a browser test tool such as Playwright).

Manual checklist, checked by hand so far (curl, a headless-Chrome screenshot, and Chrome driven by Claude):
- Done: add, edit and delete users; validation messages; search; HTML escaping; list and form pages look like the SVG mockups; the external page returns data for IN on both cards and shows the red banner for an unknown code (ZZ); live calls to both public services worked.
- Confirmed by the project owner: data survives an app restart and `docker compose restart db`; the Delete confirmation dialog works; column-header sorting works; with Wi-Fi off, both external calls show the red error banner; a fresh start after `docker compose down -v` recreates the table.
- Everything on the manual checklist is now checked. The only open item is the optional `@Tag("live")` smoke test, which is not written.
