# Changelog

## Unreleased — Platform (OEM) hierarchy

Introduces a real three-tier hierarchy above organizations: **Application Super User** →
**Platform** (OEM) + its admins/users → **Organization** + its admins/users. This replaces the
previous design where "platform admin" meant "an `ADMIN` member of one specially-flagged
organization (`EVPLATFORM`)".

### Added

* **`Platform` entity** (`evcharger-model`, package `evcharger.model.auth.platform`) — an OEM
  tenant: `platformCode` (unique), `legalName`, `displayName`, `status`, `supportEmail`,
  `supportPhone`, `billingEmail`. Mirrors `Organization`.
* **`PlatformMember`** / **`PlatformMemberRole`** — platform staff and their roles
  (`PlatformRole.ADMIN` / `PlatformRole.USER`), mirroring `OrgMember` / `OrgMemberRole`.
* New enums: `PlatformStatus` (`ACTIVE`, `SUSPENDED`, `INACTIVE`), `PlatformMembershipStatus`
  (`ACTIVE`, `SUSPENDED`, `REMOVED`), `PlatformRole` (`ADMIN`, `USER`).
* **`UserAccount.superAdmin`** (boolean) — marks the application super user: the root of the
  hierarchy, outside and above every platform and organization. Modeled as a flag rather than a
  membership, since the super user has no bounded scope.
* **`Organization.platform`** — every organization now belongs to exactly one platform
  (required `platform_id` FK).
* **`PlatformController`** / **`PlatformService`** / **`PlatformMemberService`** — new
  `/api/v1/platforms` API (`PLAT-001`..`PLAT-011`): onboard a platform with its first admin, list,
  get, update, set status, and manage platform members (add / list / get / update / remove /
  reset password). See `README.md` for the full table.
* New JWT claims `platform_id`, `platform_code`, emitted when the token subject belongs to a
  platform.
* New synthetic role `SUPER_ADMIN`; `PLATFORM_USER` added alongside the existing `PLATFORM_ADMIN`.
* `PlatformBootstrap` creates the one application super-user account on first start
  (`auth.super-admin.*`), replacing the old bootstrap that created the `EVPLATFORM` organization.
* Flyway `V3__platform_hierarchy.sql` — creates `platform`, `platform_member`,
  `platform_member_role`; backfills existing organizations into a `DEFAULT` platform; adds
  `user_account.super_admin`.

### Changed

* **`OnboardOrganizationRequest`** now requires `platformId` — an organization is always onboarded
  under a specific platform, by a member (admin or user) of that platform, or the super admin.
* **`CurrentUser`** gained `platformId` and platform-aware predicates (`isSuperAdmin()`,
  `isPlatformAdmin()`, `isPlatformUser()`, `isPlatformMemberOf(platformId)`,
  `isPlatformAdminOf(platformId)`, …). `requireOrgAdmin` / `requireOrgReader` now take the
  organization's owning `platformId` as a second argument, since platform-admin access is scoped
  to one platform rather than global.
* **Client/service registration** (`POST /api/v1/clients` and friends) now requires
  `SUPER_ADMIN`, not a platform admin — registered clients (e.g. the Hub service) span every
  platform.
* **Platform `list()`** and **`setStatus()`** are `SUPER_ADMIN`-only. Listing all platforms or
  suspending/activating one is not delegated to platform admins — there is no tier between a
  platform admin and the super user to check a suspension against.
* **`AuthService.authorize()`** (the generic token-authorization endpoint `AuthClient`s such as
  the Hub service call) now only bypasses its org/role check for `SUPER_ADMIN`, not for
  `PLATFORM_ADMIN`. That endpoint has no database access to compare a target organization's
  owning platform against the caller's platform id, so a platform-scoped bypass can only be
  honored where the organization is actually loaded (`OrganizationService`, `MemberService`).
  One concrete effect: hub-scope assignment (`PUT /organizations/{orgId}/members/{memberId}/hub-scope`,
  which goes through `authorize()`) is now limited to that organization's own admin or the super
  admin — a platform admin of the owning platform no longer bypasses it. `HubAccess` (used to
  compute `allHubs`) still grants blanket access to any `PLATFORM_ADMIN` via a direct role check,
  independent of `authorize()`.

### Fixed

* `OrganizationService.get/update/setStatus` and the matching `MemberService` methods were loading
  the entity from the database *before* checking authorization — necessary because platform-scoped
  checks need the organization's owning platform id, which isn't in the caller's claims. That made
  an unrelated/non-existent organization id 404 instead of 403 for a caller with no claim to it,
  leaking whether it exists. Fixed by adding a cheap, claims-only rejection first in every one of
  these methods; the database is only consulted once the caller could plausibly have a claim
  (same organization per their token, a platform member, a service, or the super admin).

### Notes for integrators

* **Hub service** needs no changes: it still reads a bare `PLATFORM_ADMIN` string out of the
  `roles` claim/response (see `AuthClient`); it has no awareness of `platform_id` or the `Platform`
  entity, and that contract is preserved deliberately.
* Existing organizations are backfilled into a synthetic `DEFAULT` platform on migration; create a
  real platform and reassign organizations as needed via `PATCH`/data migration if that default
  isn't wanted long-term.
