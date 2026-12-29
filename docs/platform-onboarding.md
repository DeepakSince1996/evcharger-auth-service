# Platform onboarding — API sequence

Walks through a fresh setup from zero: the application super user bootstraps a **Platform**
(OEM), the platform admin onboards an **Organization**, the org admin adds staff, and a
**driver** registers through the mobile/web driver app. Every response below is unwrapped from
the standard `{"payload": ..., "responseStatus": {...}}` envelope for readability; `payload` is
what's shown.

All requests go to the auth-service base URL, e.g. `http://localhost:8081`.

## 0. Super user login

The super user account is created automatically on first start (`PlatformBootstrap`), from
`auth.super-admin.*` (`AUTH_SUPER_ADMIN_EMAIL` / `AUTH_SUPER_ADMIN_PASSWORD`). If no password is
configured, a random one is generated and logged once to the console on that first start — grab
it from the logs before continuing.

```http
POST /api/v1/auth/login
{"identifier": "admin@evcharger.local", "password": "<super-admin-password>"}
```

```json
{"accessToken": "<jwt>", "tokenType": "Bearer", "expiresIn": 900, "refreshToken": "<jwt>"}
```

Everything below uses `Authorization: Bearer <accessToken>` from whichever login most recently
happened.

## 1. Onboard a platform (OEM)

Only the super user can create a platform. One call creates the platform and its first
`PLATFORM_ADMIN` member together.

```http
POST /api/v1/platforms
Authorization: Bearer <super-admin-token>
{
  "platformCode": "ACME-OEM",
  "legalName": "Acme Mobility Inc",
  "displayName": "Acme Mobility",
  "supportEmail": "support@acme-oem.test",
  "admin": {
    "fullName": "Priya Platform",
    "email": "priya@acme-oem.test",
    "password": "AcmePlatform1"
  }
}
```

```json
{
  "platform": {"id": "<platformId>", "platformCode": "ACME-OEM", "displayName": "Acme Mobility", "status": "ACTIVE"},
  "admin": {"id": "<platformMemberId>", "userId": "<userId>", "fullName": "Priya Platform", "email": "priya@acme-oem.test"}
}
```

Omit `admin.password` to get a one-time `temporaryPassword` back instead of setting it yourself.

## 2. Platform admin logs in

```http
POST /api/v1/auth/login
{"identifier": "priya@acme-oem.test", "password": "AcmePlatform1"}
```

The access token now carries `platform_id` / `platform_code` claims and the role
`PLATFORM_ADMIN`, scoped to this one platform.

*(Optional)* Add a second platform member with the `USER` role — a Platform **USER** can also
onboard organizations, just not change the platform's own profile or manage platform members:

```http
POST /api/v1/platforms/{platformId}/members
Authorization: Bearer <platform-admin-token>
{"fullName": "Raj Platform", "email": "raj@acme-oem.test", "password": "AcmePlatformUser1", "roles": ["USER"]}
```

## 3. Onboard an organization under this platform

Either the platform admin or a platform user can do this — the request names the platform
explicitly via `platformId`.

```http
POST /api/v1/organizations
Authorization: Bearer <platform-admin-token>
{
  "platformId": "<platformId>",
  "orgCode": "ACME-OPS",
  "legalName": "Acme Charging Operations Pvt Ltd",
  "displayName": "Acme Charging",
  "supportEmail": "support@acme-charging.test",
  "admin": {
    "fullName": "Alice Admin",
    "email": "alice@acme-charging.test",
    "password": "AcmeOrgAdmin1"
  }
}
```

```json
{
  "organization": {"id": "<orgId>", "platformId": "<platformId>", "orgCode": "ACME-OPS", "status": "ACTIVE"},
  "admin": {"id": "<memberId>", "userId": "<userId>", "fullName": "Alice Admin", "email": "alice@acme-charging.test"}
}
```

## 4. Org admin logs in and adds staff

```http
POST /api/v1/auth/login
{"identifier": "alice@acme-charging.test", "password": "AcmeOrgAdmin1"}
```

```http
POST /api/v1/organizations/{orgId}/members
Authorization: Bearer <org-admin-token>
{
  "fullName": "Mohan Manager",
  "email": "mohan@acme-charging.test",
  "roles": ["HUB_MANAGER"]
}
```

Omitting `password` here, too, returns a one-time `temporaryPassword` in the response instead of
requiring one up front.

Assign the hubs/hub-groups this manager can act on (required before they can do anything
hub-scoped; hub/hub-group IDs come from the Hub service and aren't checked against it):

```http
PUT /api/v1/organizations/{orgId}/members/{memberId}/hub-scope
Authorization: Bearer <org-admin-token>
{"hubIds": ["<hubId>"], "hubGroupIds": []}
```

## 5. Register the client apps (super user only)

The Hub service (a `SERVICE` client) and any web/driver UI (a `WEB_APP` client) are registered
once, globally, by the super user — not by any platform or org admin, since a registered client
serves every platform:

```http
POST /api/v1/clients
Authorization: Bearer <super-admin-token>
{"clientId": "hub-service", "type": "SERVICE", "displayName": "Hub Service"}
```

```json
{"clientId": "hub-service", "clientSecret": "<shown once>", "type": "SERVICE"}
```

```http
POST /api/v1/clients
Authorization: Bearer <super-admin-token>
{"clientId": "driver-app", "type": "WEB_APP", "displayName": "Driver App"}
```

## 6. Driver app: self-registration, login, vehicles

A driver is a self-registered user with no organization and no platform — role `DRIVER`.

```http
POST /api/v1/auth/register
{
  "fullName": "Dev Driver",
  "email": "dev@example.test",
  "phone": "+919876543210",
  "password": "DriverPass1"
}
```

```http
POST /api/v1/auth/login
{"identifier": "dev@example.test", "password": "DriverPass1", "clientId": "driver-app"}
```

```json
{"accessToken": "<jwt>", "tokenType": "Bearer", "expiresIn": 900, "refreshToken": "<jwt>"}
```

The driver app then calls the rest of the user API with `Authorization: Bearer <accessToken>`:

```http
GET /api/v1/users/me
Authorization: Bearer <driver-token>
```

```http
POST /api/v1/users/me/vehicles
Authorization: Bearer <driver-token>
{
  "registrationNumber": "KA01AB1234",
  "make": "Tata",
  "model": "Nexon EV",
  "batteryCapacityKwh": 40.5,
  "isDefault": true
}
```

```http
GET /api/v1/users/me/vehicles
Authorization: Bearer <driver-token>
```

When the access token expires, rotate it rather than logging in again:

```http
POST /api/v1/auth/refresh
{"refreshToken": "<refreshToken>"}
```

## Summary of who can do what

| Actor | Can do |
|---|---|
| Application super user | Onboard/list/suspend platforms, register clients, do anything (bypasses platform/org scoping) |
| Platform `ADMIN` | Onboard organizations under their platform, update their platform's profile, manage platform members |
| Platform `USER` | Onboard organizations under their platform only — cannot update the platform or manage platform members |
| Org `ADMIN` | Manage their organization's profile, members, roles, hub scope |
| Org `HUB_OWNER` / `HUB_GROUP_MANAGER` / `HUB_MANAGER` | Operate within their assigned hub/hub-group scope (Hub service) |
| Driver | Manage their own profile and vehicles only |

See `README.md` for the full endpoint table and response envelope shape, and `/docs` (served by
the running service) for the generated API reference.
