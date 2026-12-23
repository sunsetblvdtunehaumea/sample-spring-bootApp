# User Manager – Testing Guide (v0.4 – implemented, including security and deployment; status in section 8)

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
| Security | Login, CSRF, lockout, headers, startup rules | `@SpringBootTest` + MockMvc with Spring Security, unit tests | Yes (except the two unit-test classes) |
| Real server | The actual session cookie and redirects over a real HTTP connection, with and without the HTTPS proxy setting | `@SpringBootTest(RANDOM_PORT)`, `java.net.http.HttpClient`, Testcontainers | Yes |
| Deployment | The running copy on the second machine, over HTTPS | curl, Chrome, phone | n/a |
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

### 3.6b Security (`SecurityTest`, plus two unit-test classes)
`SecurityTest` builds its own MockMvc with Spring Security and **no** automatic CSRF token and nobody signed in, so the protections are exercised for real. All the other integration tests run as a signed-in user with a CSRF token added automatically (`IntegrationTestBase`, `TestSecurityConfiguration`), so they test features, not login.

| ID | Case | Expected |
|---|---|---|
| X1 | Anonymous browser request (`Accept: text/html`) to `/`, `/users`, `/users/new`, `/users/1/edit`, `/external`, an unknown URL | 302 to `/login` |
| X2 | Anonymous GET of `/api/users`, `/api/users/1`, both external endpoints | 401, **no** `WWW-Authenticate` header |
| X3 | Anonymous POST to `/api/users` (no token, no credentials) | 403; nothing saved |
| X4 | `/login`, `/css/app.css`, `/js/app.js`, `/js/external.js` | 200 without login; login page has no "Sign out" |
| X5 | Form login with the correct password | 302 to `/users`, signed in |
| X6 | Wrong password; unknown user; empty fields | 302 to `/login?error`, not signed in; same message for all; page says "Invalid username or password" |
| X7 | Visit `/users/new` anonymously, then sign in | Lands back on `/users/new` |
| X8 | Signed-in `/users` page | 200, has "Sign out" and a hidden `_csrf` field; `/login` while signed in redirects to `/users` |
| X9 | Sign out (POST `/logout` with token) | 302 to `/login?logout`, session invalid, `/users` redirects to login again |
| X10 | Form POST from a session without a CSRF token (create, delete, logout) | 403; nothing changed |
| X11 | Same POST with a token | Works |
| X12 | `/api` POST from a session without a token | 403; nothing saved |
| X13 | HTTP Basic with the correct password: GET and POST on `/api/users` with no token | 200 and 201 |
| X14 | Basic with a wrong password or unknown user | 401, no challenge header |
| X15 | Basic credentials on an HTML form POST without a token | 403 (the CSRF exemption covers only `/api`) |
| X16 | Five wrong passwords, then the correct one | Still refused (API and form login) |
| X17 | Four wrong passwords, a success, four more wrong, then correct | Works: success resets the counter |
| X18 | Ten wrong passwords for other usernames, then the real login | Works: other names never lock the real account |
| X19 | Headers on `/login` | `X-Content-Type-Options`, `X-Frame-Options: DENY`, `Referrer-Policy: same-origin`, a CSP with `default-src 'self'`, `frame-ancestors 'none'`, and no `unsafe-inline` |
| X20 | Signed-in page | `Cache-Control` contains `no-store` |
| X21 | Login page | Never contains the real password; password box has `type="password"` and `autocomplete="current-password"` |
| L1–L6 | `LoginAttemptServiceTest` with a movable clock: lock at the configured count, unlock after the duration, another failure while locked extends the lock, success clears, names are case-insensitive and independent, counting restarts after the lock expires | As described |
| C1–C5 | `AppSecurityPropertiesTest`: no password, blank password, 11-character password, 12-character password with defaults, blank username | The first, second, third and fifth stop startup (the message names `APP_PASSWORD` or "at least 12 characters"); the fourth starts with `admin`, 5 attempts and 5 minutes |

### 3.6c Session cookie and proxy behaviour (real server)
MockMvc never starts a web server, so it cannot show the real `Set-Cookie` header or how redirects look behind a proxy. These tests start the embedded server on a random port and talk to it with a plain HTTP client, doing the real sign-in (fetch `/login`, read the CSRF token, post the form). `SessionCookieDefaultTest` runs with default settings (local development); `SessionCookieSecureTest` runs with `server.servlet.session.cookie.secure=true`, as on the Mac mini.

| ID | Case | Expected |
|---|---|---|
| K1 | Default settings: session cookie after sign-in | `HttpOnly` and `SameSite=Lax`, **no** `Secure` (so `http://localhost` development keeps working) |
| K2 | Session id before and after sign-in | Different (protection against session fixation) |
| K3 | Anonymous request for a page, default settings | 302 with `Location: /login`, a **relative** address |
| K4 | Secure setting on: session cookie after sign-in | `Secure`, `HttpOnly` and `SameSite=Lax` |
| K5 | Secure setting on, request arrives through the HTTPS proxy (`X-Forwarded-Proto: https` and a forwarded host) | Redirect is still the relative `/login`, so the browser stays on `https://` (an absolute `http://` address would drop it out of HTTPS) |
| K6 | Same proxy headers, anonymous call to `/api/users` | 401, not a redirect |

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

### Deployment checks (the Mac mini copy, over Tailscale and HTTPS)
`[x]` = checked on 2026-12-22 with curl, by Claude from the laptop, or by the project owner where noted; `[ ]` = still to do by a person.

Reachability and speed:
- [x] The app answers on the mini itself, and from the laptop on the home-network address and the Tailscale address
- [x] Tailscale shows laptop, phone and mini connected under the same account; a ping between laptop and mini is a direct connection
- [x] Page loads in well under a second (about 0.04 s) while the mini is awake. **Found:** with the mini asleep, requests time out (Chrome: `ERR_CONNECTION_TIMED_OUT`); fixed by `caffeinate` (see `ARCHITECTURE.md` section 15). Confirmed fast again by the project owner
- [x] Chrome blocked the LAN address (`ERR_ADDRESS_UNREACHABLE`) until Chrome was allowed under macOS Local Network privacy; Safari worked throughout (confirmed by the project owner)

HTTPS:
- [x] `https://<machine>.<tailnet>.ts.net/login` returns 200 with a trusted Let's Encrypt certificate (verify result 0, valid to March 2027)
- [x] `tailscale serve status` shows the proxy and "tailnet only" (not public)
- [x] Sign-in over HTTPS lands on `/users`; the session cookie has `Secure; HttpOnly; SameSite=Lax`
- [x] Anonymous page request redirects to `/login`; anonymous `/api/users` gives 401
- [x] The external-calls API works through the HTTPS address (SOAP "IN" returns New Delhi)
- [ ] In Chrome on the laptop, the address bar shows the padlock (not "Not Secure") and you can sign in and use all three pages
- [ ] On the phone with the Tailscale switch on, the same `https://` address loads and you can sign in
- [ ] With the Tailscale switch **off** on the phone, the address does not load (private by design)
- [ ] On the phone with mobile data (Wi-Fi off) and Tailscale on, the address still loads

Operations (after a change or restart):
- [x] After redeploying, `/login` returns 200 and the old version's process is gone
- [x] The old login name is refused after the owner changed `APP_USERNAME` (checked on both machines), and the new one works for form login and `curl -u`
- [x] The repository history and the public `.env.example` contain no real username or password
- [ ] After a reboot of the mini: PostgreSQL and Tailscale come back by themselves; the app and `caffeinate` need starting again (documented in `ARCHITECTURE.md` section 15)
- [ ] Restarting the app signs everyone out and clears the lockout; the data is still there
- [ ] Certificate check: `tailscale cert` renewal is automatic; open the address in about 60 days and confirm it is still trusted

## 5. Running the tests
```
./mvnw test                         # all 139 tests (Docker must be running)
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
Performance and load testing, penetration testing and dependency vulnerability scanning (the login, CSRF, lockout and header behaviour *is* tested; see 3.6b and 3.6c), browser-automation (Selenium/Playwright) tests, and accessibility audits. Browser automation could be added later if the UI grows. Also not automated: the Tailscale network itself and the HTTPS certificate (checked by hand, section 4).

## 8. Status (2026-12-22)

Automated: **139 tests, all passing** (`./mvnw verify`), 98.4% line coverage (floor 80%). Every case ID in section 3 has a test, plus a second round of negative and edge cases, the security tests and the real-server cookie tests. (History: 62 tests at first delivery, 101 after the negative tests, 133 with the login, 139 with the cookie tests.)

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
| `SecurityTest` | 21 | X1–X21 |
| `LoginAttemptServiceTest` | 6 | L1–L6 |
| `AppSecurityPropertiesTest` | 5 | C1–C5 |
| `SessionCookieDefaultTest` | 3 | K1–K3 |
| `SessionCookieSecureTest` | 3 | K4–K6 |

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

### Security: checked against the real running server (with curl)
On 2026-12-22, with the app started on a spare port and the real PostgreSQL, using a generated password: anonymous page request redirected to `/login`; anonymous `/api/users` gave 401 with no challenge header; the login page, CSS and JS were public; a wrong password went to `/login?error`; a login **without** a CSRF token gave 403; the correct password went to `/users` and set a cookie marked `HttpOnly; SameSite=Lax`; the page and the external API worked with the session; `curl -u` created a user without a token; Basic with a wrong password gave 401; a session POST without a token gave 403; sign-out went to `/login?logout` and pages redirected to login afterwards. Starting the app without `APP_PASSWORD` failed with a message naming the variable. The login page was screenshotted in headless Chrome and matches `docs/ui/04-login.svg`.

**Found while doing this:** the first run of the curl checks silently hit the older copy of the app that was already running on port 8080 (it had no login), because the new one could not bind the port. The numbers looked plausible but were from the wrong program. The checks were redone on port 8089. A reminder to confirm which process answers.

### Security: still to check by a person, in a browser
- [ ] Sign in with the right password, add a user, sign out; the Back button does not show the user list again without signing in.
- [ ] A wrong password shows the red message on the login page; five wrong ones in a row lock the account for five minutes (the right password is refused during that time and accepted afterwards).
- [ ] The "Sign out" button looks right in the top bar on all three pages, and the external-calls page still works (Call REST, Call SOAP).
- [ ] Open `/external` in a signed-in tab, sign out in another tab, click "Call REST": the page returns to the login screen.

### Deployment and security follow-ups found during real use
- **Mini asleep gave timeouts.** Not an app bug, but easy to mistake for one. Documented in `ARCHITECTURE.md` section 15; the check is in the deployment list above.
- **Relative redirects are what make HTTPS work.** The first version of tests K3 and K5 expected an absolute address; the real server sends a relative `/login`, which is the safer behaviour behind a proxy. The tests now pin it, so a future change to absolute redirects (which would break HTTPS) fails a test.
- **A wrong-server mistake worth remembering:** an earlier curl run was answered by an older copy still running on port 8080. When a check passes suspiciously easily, confirm which process answered (`lsof -iTCP:8080 -sTCP:LISTEN`).
- **Still not covered by any test:** real behaviour of the Tailscale proxy itself, certificate renewal, the lockout across a restart (it resets by design), and the phone's browser.
