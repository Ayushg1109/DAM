# ADR 0001: Phase 1 App-Managed Identity and Session Authentication

## Status

Accepted.

## Context

Phase 1 uses application-managed principals. Every authorization decision keys off rows in `app_user`, `app_group`, and `user_group`. The React SPA is served by the same Spring Boot origin as the API, so browser requests authenticate with the stateful `JSESSIONID` cookie. There is no JWT or token API.

## Decision

- Users are stored in `app_user`.
- Groups are stored in `app_group`.
- User memberships are stored in `user_group`.
- Local passwords are stored only in `app_user.password_hash` using Spring Security `PasswordEncoder` salted hashes.
- Local form login posts to `POST /login` and creates a server-side HTTP session.
- Logout posts to `POST /logout`, invalidates the HTTP session, clears `JSESSIONID`, and returns `204`.
- CSRF protection stays enabled for state-changing endpoints.
- The SPA obtains a CSRF token from `GET /api/csrf` and sends the returned header name and token on `POST`, `PUT`, `PATCH`, and `DELETE` requests.
- Built React assets should be served from `src/main/resources/static` so the SPA and API share one origin and the browser sends the session cookie automatically.

A same-origin SPA request helper should follow this shape:

```javascript
async function csrfFetch(path, options = {}) {
  const csrf = await fetch('/api/csrf', { credentials: 'same-origin' }).then((response) => response.json());
  const headers = new Headers(options.headers || {});
  headers.set(csrf.headerName, csrf.token);
  if (options.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  return fetch(path, {
    ...options,
    headers,
    credentials: 'same-origin'
  });
}
```

Form login should use `application/x-www-form-urlencoded` with `username` and `password`, plus the CSRF header returned by `/api/csrf`.

## Admin API

All admin endpoints require `ROLE_ADMIN` from an enabled `app_group` membership.

- `GET /api/admin/users` lists users.
- `POST /api/admin/users` creates a user and hashes any supplied password.
- `GET /api/admin/users/{id}` reads one user.
- `PUT /api/admin/users/{id}` updates profile, local-login flags, password, and group memberships.
- `POST /api/admin/users/{id}/deactivate` disables login for that user.
- `GET /api/admin/groups` lists groups.
- `POST /api/admin/groups` creates a group.
- `GET /api/admin/groups/{id}` reads one group.
- `PUT /api/admin/groups/{id}` updates group metadata and enabled state.
- `POST /api/admin/groups/{id}/deactivate` disables that group so it no longer grants authorities.

API responses never include password hashes.

## Phase 2 SSO Extension Points

Phase 2 SAML/OIDC will not replace the permission model. External identities attach to existing application principals:

1. Validate the SAML assertion or OIDC ID token with Spring Security.
2. Resolve the external user by `(provider, subject)` in `app_user_identity`.
3. Load the linked `app_user` row and build the authenticated principal from its enabled `app_group` memberships.
4. Keep permission checks keyed to `app_user.id` and `app_group.id`; do not authorize directly from IdP groups or claims.
5. For SSO-only users, set `local_login_enabled = false` and leave `password_hash` null.
6. Provisioning or account linking should create or attach `app_user_identity` rows, then manage `user_group` membership through the app admin workflow or a controlled sync process.

The existing `app_user_identity` table is the binding point for SAML NameID or OIDC `sub` values. It preserves stable application user IDs while allowing authentication providers to change in Phase 2.

## Consequences

The backend can support local credentials now and enterprise SSO later without changing permission checks, database ownership of groups, or the session-based SPA contract.
