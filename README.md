# evcharger-auth-service

Authentication and authorization server for the EV charger platform. It uses
[`evcharger-model`](../evcharger-model) (auth entities: `Organization`, `UserAccount`, `OrgMember`,
`OrgMemberRole`, `AuthCredential`, `UserVehicle`) as a library jar and issues RS256-signed JWTs that the
Hub service, web UI and other services validate.

Stack: Java 17, Spring Boot 4.1, Spring Security (JWT), Spring Data JPA, Flyway, PostgreSQL, Gradle, CODE-APIDoc.

## Build and run

```powershell
# 1. publish the model library jar (once, and after every model change)
cd ..\evcharger-model
.\gradlew.bat publishToMavenLocal

# 2. run the auth service (needs PostgreSQL, see DB_* below)
cd ..\evcharger-auth-service
.\gradlew.bat bootRun
.\gradlew.bat test        # H2-based integration tests, no database needed
```

| Environment variable | Default | Purpose |
|---|---|---|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | `jdbc:postgresql://localhost:5432/evcharger_auth` / `postgres` / `postgres` | database |
| `AUTH_JWT_PRIVATE_KEY` / `AUTH_JWT_PUBLIC_KEY` | empty (ephemeral key) | PKCS#8 / X.509 PEM text or `file:` path. **Set in any shared environment.** |
| `AUTH_JWT_ISSUER`, `AUTH_ACCESS_TOKEN_TTL`, `AUTH_REFRESH_TOKEN_TTL` | `evcharger-auth`, `15m`, `14d` | token settings |
| `AUTH_PLATFORM_ORG_CODE`, `AUTH_PLATFORM_ADMIN_EMAIL`, `AUTH_PLATFORM_ADMIN_PASSWORD` | `EVPLATFORM`, `admin@evcharger.local`, generated and logged once | bootstrap platform admin |
| `AUTH_CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173` | browser origins for the UI |
| `LOG_DIR`, `LOG_LEVEL`, `LOG_LEVEL_ROOT` | `logs`, `INFO`, `INFO` | log file directory, level of `evcharger.auth`, root level |
| `LOG_MAX_FILE_SIZE`, `LOG_MAX_HISTORY`, `LOG_TOTAL_SIZE_CAP` | `10MB`, `30`, `1GB` | file rotation: size per file, days kept, total cap |

Logs go to the console and to `<LOG_DIR>/evcharger-auth-service.log` (`logback-spring.xml`). The file rolls daily and
by size into gzipped `evcharger-auth-service.<date>.<n>.log.gz` files. The generated platform admin password is
written to the console only, never to the file. Tests log to the console only.

Generate a key pair: `openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem`.

## Concepts

* **Platform admin** – an `ADMIN` member of the platform organization (`EVPLATFORM`, created on first start).
  Gets the synthetic role `PLATFORM_ADMIN`. Only platform admins onboard organizations and register clients.
* **Organization** – tenant. Its `ADMIN` members manage its members. Roles come from `UserRole`
  (`ADMIN`, `HUB_OWNER`, `HUB_GROUP_MANAGER`, `HUB_MANAGER`); a user belongs to at most one organization.
  Org-scoped roles are only meaningful together with the token's `org_id`.
* **Driver** – a self-registered user without an organization (role `DRIVER`) who manages their vehicles.
* **Client** – an application registered with the auth server: `SERVICE` (back-end such as the Hub service,
  has a secret, gets service tokens) or `WEB_APP` (UI, public, users log in through it; its id becomes the token `aud`).

## Typical flow

1. Platform admin logs in: `POST /api/v1/auth/login`.
2. Register applications: `POST /api/v1/clients` (`SERVICE` returns the `clientSecret` once).
3. Onboard an organization with its first admin: `POST /api/v1/organizations`.
4. Org admin adds staff: `POST /api/v1/organizations/{orgId}/members` (omit `password` to get a one-time `temporaryPassword`).
5. Users log in through the UI (`clientId` = the UI client) and call the Hub service with `Authorization: Bearer <accessToken>`.
6. The Hub service validates the token (below) and uses `org_id` / `roles` to authorize.

## API

| Endpoint | Auth | Description |
|---|---|---|
| `POST /api/v1/auth/login` `{identifier, password, clientId?}` | public | email or phone + password → `accessToken`, `refreshToken` |
| `POST /api/v1/auth/refresh` / `logout` `{refreshToken}` | public | rotate / revoke a refresh token (replay of a used token revokes all sessions) |
| `POST /api/v1/auth/register` | public | driver self-registration |
| `POST /api/v1/auth/client-token` `{clientId, clientSecret}` | public | service token for a `SERVICE` client |
| `POST /api/v1/auth/validate` `{token, audience?}` | public | **authentication**: `active` + subject, org, roles (live state, so suspensions apply at once) |
| `POST /api/v1/auth/authorize` `{token, organizationId?, requiredRoles?}` | public | **authorization**: `allowed` if the token's org matches and it holds any required role (`PLATFORM_ADMIN` bypasses) |
| `POST /api/v1/auth/hub-access` `{token, organizationId}` | public | live hub and group scopes for a user token |
| `GET /.well-known/jwks.json` | public | signing public keys |
| `POST/GET /api/v1/organizations`, `GET/PATCH /{orgId}`, `PUT /{orgId}/status` | platform admin / org member / org admin | organizations |
| `POST/GET /api/v1/organizations/{orgId}/members`, `GET/PATCH/DELETE /{memberId}`, `POST /{memberId}/reset-password` | org admin (read: org members, services) | members and roles |
| `GET/PUT /api/v1/organizations/{orgId}/members/{memberId}/hub-scope` | org admin | read or replace assigned hub and group IDs |
| `GET/PATCH /api/v1/users/me`, `POST /api/v1/users/me/password` | user | profile |
| `GET/POST /api/v1/users/me/vehicles`, `GET/PUT/DELETE /{vehicleId}` | user | vehicles |
| `POST/GET /api/v1/clients`, `POST /{clientId}/rotate-secret`, `PUT /{clientId}/status` | platform admin | application registration |

API responses with a body use `{"payload": ..., "responseStatus": {"statusCode": "200",
"statusDesc": "Success", "statusDetails": []}}`. HTTP status codes are unchanged. Lists, including
paginated ones, are under a singular resource key inside `payload`, alongside `totalCount` (the
full matching count); `page`/`size` request parameters are accepted but not echoed back. Errors omit `payload` and
include messages, field names for validation errors, and the existing error code, where
available, in `responseStatus.statusDetails`. HTTP 204 responses remain empty, and the JWKS,
documentation and actuator endpoints retain their standard formats.
The response schemas in CODE-APIDoc describe the contents of `payload`.

Credentials lock after
`auth.login.max-failed-attempts` (5) failures until an admin resets the password.
Hub assignments require `HUB_MANAGER` or `HUB_OWNER`; group assignments require
`HUB_GROUP_MANAGER`. IDs are logical references and are not checked against the
hub service. Removing these roles or removing the member clears corresponding
assignments; granting a role again does not restore them.

## How the Hub service validates tokens

**Offline (recommended, no call per request)** – the Hub is a Spring resource server using the JWKS:

```yaml
spring.security.oauth2.resourceserver.jwt.jwk-set-uri: http://auth-service:8081/.well-known/jwks.json
```

Also check `iss` (`evcharger-auth`), `aud` (the client id), and that `token_use` is `access`; map the `roles`
claim to authorities and use `org_id` for tenant checks.

**Online** – `POST /api/v1/auth/validate` or `/authorize` for checks that must reflect the current state
(suspended user, removed member, deactivated organization) before the access token expires.

Access token claims: `iss`, `sub` (user id, or client id for service tokens), `aud`, `exp`, `iat`, `jti`,
`token_use=access`, `token_type` (`USER`/`SERVICE`), `name`, `email`, `client_id`, `org_id`, `org_code`,
`roles`, `scope` (service tokens).

## Notes

* **API reference** – the controllers are documented with the CODE-APIDoc library (`@APIDoc` on endpoints, `@Doc` on
  DTO fields). With the service running, open `http://localhost:8081/docs` (APIs), `/docs/model` (auth data model and
  enums, from `evcharger-model`) and `/docs/download/pdf`. The pages are public; the log viewer under `/docs/logs`
  is blocked. Switch it off with `API_DOC_ENABLED=false`. Wiring: `config/ApiDocConfig`.
  The CODE jars are local files, not published: point the `codeApidocLibPath` Gradle property at the directory
  holding `CODE-APIDoc-1.0.0.jar` and `CODE-APIDocFramework-1.0.0.jar` (`gradle.properties` is git-ignored).
  New endpoints and DTO fields need their annotations to show up.

* Only the auth entities of the model jar are mapped (`@EntityScan`); the service adds `auth_client` and
  `auth_refresh_token` tables (Flyway `V1__auth_schema.sql`). Hibernate runs with `ddl-auto=validate`.
* Soft-deleted rows keep their unique values (email, vehicle registration), so those cannot be reused.
* Tests run on H2 (PostgreSQL mode); the migration has not been exercised against a real PostgreSQL here.
