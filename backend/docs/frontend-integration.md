# Frontend authentication integration

Reviewed against frontend commit `b3b9d08` pulled from `origin/main`. That commit refactors the authentication components and hashes prototype account passwords in the browser. It adds no HTTP endpoints or API calls. Web and mobile services still use their local demonstration accounts/data; they require a separate client integration change before they use this backend.

## Backend session contract

`GET /api/v1/auth/config` is public and also works when a verified, unassigned account supplies its bearer token. It returns the issuer, web/mobile client IDs, Authorization Code flow, PKCE `S256` and staff authentication level `2`.

`GET /api/v1/auth/me` requires a verified access token. It now includes the frontend's identity field names and explicit onboarding/MFA state:

```json
{
  "id": "keycloak-subject",
  "firstName": "Karim",
  "lastName": "Bennani",
  "email": "coach@example.test",
  "phone": "+212612345678",
  "role": "coach",
  "roles": ["coach"],
  "teamIds": ["11111111-1111-4111-8111-111111111111"],
  "playerIds": [],
  "academyId": "22222222-2222-4222-8222-222222222222",
  "requiresTwoFactor": false,
  "staffMfaRequired": true,
  "mfaVerified": true,
  "requiresAcademyAssignment": false,
  "accessReady": true
}
```

Existing OIDC response keys such as `sub`, `given_name`, `family_name`, `team_ids`, `academy_id`, `realm_access` and `acr` remain available. `id` corresponds to `sub`. Profile names and contact fields come from the verified token; names default to empty strings and optional contacts may be null. Passwords, prototype password hashes and bearer tokens are not included in this response.

`requiresTwoFactor` indicates **staff MFA still pending**. It is false after verified OTP/MFA, even though `staffMfaRequired` remains true. This prevents an authenticated staff member from being sent through verification again merely because of their role. An account without a valid academy claim has `requiresAcademyAssignment: true` and `accessReady: false`. An account with no recognized application role also has `accessReady: false`. These fields guide the UI; business endpoints independently enforce role, team, family, academy and MFA permissions.

The primary role follows this precedence: `super_admin`, `admin`, `technical_director`, `coach`, `medical`, `analyst`, `parent`, `player`, `scout`. `roles` preserves every recognized assigned role in that order. An unknown/unassigned role is null. The current frontend enum covers only `admin`, `coach`, `parent`, `player`; extend it when supporting the additional staff roles. Technical directors and medical staff retain their distinct roles.

Team/player scope values are UUIDs. Prototype IDs such as `u15` and `p1` need to be replaced with API data. The displayed user role and scope derive from Spring's verified authentication and JWT claims; request parameters, headers and local browser session objects do not grant permissions.

## Client flow

1. Load `/api/v1/auth/config` and initialize the Keycloak/OIDC client for the selected web/mobile client ID.
2. Complete Authorization Code + PKCE, including the provider's staff OTP flow. Registration, password recovery, OTP enrollment and sessions are managed in Keycloak. The development realm's password policy requires 12 characters, upper/lower case, a digit and a special character; the prototype's eight-character validation does not represent that policy.
3. Supply the access token as `Authorization: Bearer ...` and load `/api/v1/auth/me`.
4. Use `requiresAcademyAssignment` for pending invitation/academy onboarding, and complete provider MFA when `requiresTwoFactor` is true. Create the authenticated application session only when `accessReady` is true.
5. Load the player's/team's actual domain data from the paginated APIs. Follow the issuer's refresh/logout flow for session renewal and logout.

The browser-only SHA-256 password representation introduced by the frontend commit is prototype storage. The backend continues to use Keycloak password handling; there is no hash-login or locally simulated OTP-verification endpoint. The existing prototype's six-digit check is not server OTP verification. Frontend wiring should use the provider flow above, with the backend enforcing the resulting token assurance.

## Backend changes made during this sync

- Added the user/session projection while preserving the prior OIDC claim keys.
- Kept public authentication configuration accessible to unassigned authenticated accounts.
- Shared the MFA-claim interpretation between the session projection and service authorization filter.
- Verified invoice player references before creating invoices or installment plans; plans perform one authoritative lookup.
- Enabled local, tenant-scoped team lookup for the embedded player module, reusing its existing transaction connection. Standalone mode retains authenticated HTTP validation.
- Added LF rules for backend shell scripts/Maven wrapper on Windows.

The colleague's frontend source is preserved as pulled. No new frontend or mobile implementation changes accompany these backend fixes.
