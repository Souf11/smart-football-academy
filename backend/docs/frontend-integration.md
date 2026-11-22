# Frontend authentication integration

The web and mobile clients use this contract to authenticate through Keycloak. The [project README](../../README.md) describes local startup and first-account setup.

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

The primary role follows this precedence: `super_admin`, `admin`, `technical_director`, `coach`, `medical`, `analyst`, `parent`, `player`, `scout`. `roles` preserves every recognized assigned role in that order. An unknown or unassigned role is null.

Team and player scope values are UUIDs. The displayed role and scope come from Spring's verified authentication and JWT claims. The API enforces permissions at each endpoint.

## Client flow

1. Load `/api/v1/auth/config` and initialize the Keycloak/OIDC client for the selected web/mobile client ID.
2. Complete Authorization Code + PKCE, including the provider's staff OTP flow. Keycloak manages registration, password recovery, OTP enrollment and sessions. The development realm's password policy requires 12 characters, upper and lower case, a digit and a special character.
3. Supply the access token as `Authorization: Bearer ...` and load `/api/v1/auth/me`.
4. Use `requiresAcademyAssignment` for pending invitation/academy onboarding, and complete provider MFA when `requiresTwoFactor` is true. Create the authenticated application session only when `accessReady` is true.
5. Load the player's/team's actual domain data from the paginated APIs. Follow the issuer's refresh/logout flow for session renewal and logout.

The web and Ionic browser builds use same-origin API requests. Native Capacitor builds use the configured public gateway and a system-browser callback. Set the corresponding client redirect URIs and origins in Keycloak whenever the deployment URLs change.
