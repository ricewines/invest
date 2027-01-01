# invest-auth Unified Authentication Service

## 1. Purpose

`invest-auth` is the independent unified authentication center of the invest project, handling registration, login, authentication, token issuance and validation. It supports **email + verification code login**, **account password login (username or email + password)** and **LDAP (OpenLDAP) login**; registration supports **account password registration** (optionally setting an email verified by code) and **email + verification code registration**. The architecture supports multi-application access and can evolve to OAuth2 / SSO.

- **Independent deployment**: runs standalone on port 6013 without modifying existing login code in `invest-macro` / `invest-accounting`.
- **Multi-application isolation**: tokens carry `clientId`; each application registers in `AUTH_CLIENT`, and validation can check that the token matches the caller.
- **Portable**: core code does not depend on private invest common libraries (JWT uses Hutool already in the project).

## 2. Tech Stack

| Capability | Choice | Notes |
|---|---|---|
| Framework | Spring Boot 4.2.0 / Java 25 | Same as parent project |
| Web | spring-boot-starter-webmvc | Declarative `@HttpExchange` interfaces |
| Storage | H2 + Flyway + jOOQ | Consistent with other modules; MySQL supported in production |
| Verification code | Redis (StringRedisTemplate) | TTL, rate limit, attempts, one-time consumption |
| Email | Spring JavaMailSender | 163 SMTP; secret injected via environment variable |
| JWT | Hutool JWT (HMAC-SHA256) | No new dependency; access/refresh token pair |
| Password hash | OpenLDAP SSHA / Hutool BCrypt | With LDAP enabled, passwords are stored as `{SSHA}` digests in OpenLDAP `userPassword`; BCrypt is the local fallback |
| LDAP | OpenLDAP 2.6.15 (JNDI bind + admin read/write) | OpenLDAP is the authoritative store for email, username and password: `uid={username},ou=user,dc=ricewines,dc=github,dc=io`, entries use `inetOrgPerson` |

## 3. Core Flow

```
1. Send code       POST /auth/send-code   {clientId, scene=EMAIL, target=email}
       |  Redis stores code (TTL) + rate limit + routes to email/SMS/dev channel
       v
2a. Email code register POST /auth/register/email   {clientId, email, code} -> auto login, returns profileCompleted=false
2b. Complete profile    POST /auth/user/set-password {username, password} (Bearer) -> writes email + username + password to OpenLDAP
2c. Password register   POST /auth/register/password {clientId, username, password, email?, emailCode?}
2d. Password login      POST /auth/login/password   {clientId, account(username or email), password} -> OpenLDAP bind check
2e. LDAP login          POST /auth/login/ldap       {clientId, username, password} -> bind & provision local mapping
2f. Email code login    POST /auth/login            {clientId, scene=EMAIL, target, code} (legacy compatible)
2g. Bind email          POST /auth/user/bind-email  {userId, email, code} (code required)
       v
3. Business calls   Authorization: Bearer <accessToken>
       |  Systems call POST /auth/validate to get {userId, clientId}
       v
4. Refresh          POST /auth/refresh      {refreshToken}
5. Logout           POST /auth/logout       Authorization: Bearer <accessToken> (jti blacklisted)
```

## 4. API Overview

Base path: `http://localhost:6013/invest/auth/api`

| Endpoint | Method | Description |
|---|---|---|
| `/auth/send-code` | POST | Send verification code (`scene=EMAIL/PHONE`) |
| `/auth/register/password` | POST | Account password registration (optional `email` + `emailCode`) |
| `/auth/register/email` | POST | Email + code registration (optional `username` + `password`); without them returns `profileCompleted=false` so the frontend routes to the profile completion page |
| `/auth/login` | POST | Email/phone code login (legacy compatible) |
| `/auth/login/password` | POST | Password login (`account` supports username or bound email; with LDAP enabled, OpenLDAP bind is the authoritative check) |
| `/auth/login/ldap` | POST | LDAP (OpenLDAP) login |
| `/auth/refresh` | POST | Refresh token |
| `/auth/logout` | POST | Logout (token blacklisted) |
| `/auth/validate` | POST | Validate token and return identity (for backend systems) |
| `/auth/user/bind-email` | POST | Set/bind email (email code required) |
| `/auth/user/set-password` | POST | Complete profile / set or change account password (Bearer token; first call requires `username` + `password`, written to OpenLDAP) |
| `/auth/user/modify-email` | POST | Modify email (close old version + insert new version) |
| `/auth/user/modify-phone` | POST | Modify phone (close old version + insert new version) |
| `/auth/user/identity-history` | GET | Full identity version history (email + phone) |
| `/auth/user/identity-as-of?userId=&point=` | GET | As-of identity query (point omitted = current) |
| `/auth/client/register` | POST | Register client application (⚠️ protect in production) |
| `/auth/client/status` | POST | Enable/disable application |
| `/auth/client/list` | GET | List applications |

## 5. Database Design (Temporal Tables / SCD Type 2)

Identity data uses zipper temporal tables; all history lives in the table itself:

| Table | Purpose | Key Columns |
|---|---|---|
| `AUTH_CLIENT` | Registered client applications | `CLIENT_ID` PK, status |
| `AUTH_USER` | Identity principal (ID + status only) | `USER_ID` PK |
| `AUTH_USER_EMAIL` | Email temporal table | `EMAIL`, `VALID_FROM`, `VALID_TO`, `IS_CURRENT`, `CHANGE_TYPE` |
| `AUTH_USER_PHONE` | Phone temporal table | `PHONE`, `VALID_FROM`, `VALID_TO`, `IS_CURRENT`, `CHANGE_TYPE` |
| `AUTH_USER_CREDENTIAL` | Login credentials (added in V3) | `USER_ID`, `USERNAME` (unique), `PASSWORD_HASH` (BCrypt), `AUTH_TYPE` (PASSWORD/LDAP), `LDAP_DN` |

**Version chain** (email and phone are independent):
- First bind inserts one `IS_CURRENT=TRUE` version (`CHANGE_TYPE=BIND`).
- Modification = close old version (`IS_CURRENT=FALSE`, `VALID_TO=change time`) + insert new version (`CHANGE_TYPE=MODIFY`) in one transaction. Old values are never deleted.
- A released value bound to someone else is marked `REBIND`.
- `AUTH_USER_EMAIL.UQ_EMAIL` / `AUTH_USER_PHONE.UQ_PHONE` are generated columns: `CASE WHEN IS_CURRENT THEN value ELSE NULL END`, so only the current version participates in the uniqueness constraint; old values can be reused.
- Time intervals are left-closed right-open `[VALID_FROM, VALID_TO)`; current version uses `VALID_TO=9999-12-31`.

**Queries**:
- Login: look up `IS_CURRENT=TRUE`.
- History: `GET /auth/user/identity-history` returns all email+phone versions.
- As-of: `GET /auth/user/identity-as-of?userId=&point=` restores identity where `VALID_FROM <= t < VALID_TO`.

### Identity Modification and History

- Email and phone are modified through separate endpoints (`modify-email` / `modify-phone`) with independent version chains.
- History is stored as `IS_CURRENT=FALSE` rows in the same temporal table.
- ⚠️ Modification endpoints currently act directly by `userId`; in production add verification of ownership (code confirmation) or admin authentication.

1. Register the application via `/auth/client/register` to get `clientId` / `clientSecret`.
2. Frontend calls `/auth/login` with `clientId`.
3. Backend systems validate tokens with `RemoteAuthClient` (declarative HTTP Client):
   ```java
   @ImportHttpServices(group = "auth", basePackageClasses = RemoteAuthClient.class)
   ```
   ```yaml
   spring:
     http:
       serviceclient:
         auth:
           base-url: http://localhost:6013/invest/auth/api
   ```
4. Pass `X-Auth-Client-Id` during validation; mismatched `clientId` is rejected.

## 6. Security and Production Recommendations

- **JWT secret**: inject via `INVEST_AUTH_JWT_SECRET` (>= 32 bytes) in production; never use the default.
- **dev mode disabled by default**: `auth.code.dev-mode` defaults to `false` (real email/SMS channels); the local `chixuehui` profile explicitly enables `dev-mode: true` (fixed code 123456, no real sending), and `INVEST_AUTH_CODE_DEV_MODE=true` can override temporarily.
- **SMS channel**: `SmsCodeSender` is a placeholder; integrate Aliyun/Tencent SMS SDK and inject secrets via environment variables.
- **Client registration auth**: protect `/auth/client/**` with gateway whitelist or admin authentication.
- **Code anti-abuse**: send interval (60s) + max attempts (5) + one-time consumption.
- **CORS whitelist**: built-in allowed origins are `https://ricewines.github.io` and local `localhost/127.0.0.1/[::1]` on any port; frontend sites deployed on self-hosted servers (e.g. `http://47.102.222.192:7080`) are appended via the `auth.cors.allowed-origins` config (comma-separated), consistent across all three backend modules; unregistered origins are rejected with 403 by the CorsFilter.
- **Token blacklist**: logout adds `jti` to Redis blacklist until token expiry.
- **Database**: H2 for dev; for MySQL production, adapt H2-specific Flyway syntax (`MERGE` -> `ON DUPLICATE KEY UPDATE`; generated columns `GENERATED ALWAYS AS ... UNIQUE` work on both).
- **V1 changes require local DB reset**: V1 / V2 are historical scripts; new schema changes must go through new Flyway migrations such as `V3__add_password_and_ldap_auth.sql`. Never edit applied scripts.

## 7. OpenLDAP Integration

- Container: `openldap` (`osixia/openldap:2.6.15`, ports `389:389`, `636:636`), suffix `dc=ricewines,dc=github,dc=io`, demo user `uid=onkel,ou=user,dc=ricewines,dc=github,dc=io`.
- Configuration (`auth.ldap.*`):

| Property | Default | Description |
|---|---|---|
| `enabled` | `true` | LDAP login switch |
| `url` | `ldap://localhost:389` | Comma-separated URLs; docker profile uses `ldap://openldap:389` |
| `base-dn` | `dc=ricewines,dc=github,dc=io` | Directory suffix |
| `user-dn-pattern` | `uid={0},ou=user,dc=ricewines,dc=github,dc=io` | User DN template, supports `{0}` / `{username}` |
| `user-base-dn` | `ou=user,dc=ricewines,dc=github,dc=io` | Parent node for user entries (used by search) |
| `admin-dn` / `admin-password` | `cn=admin,dc=ricewines,dc=github,dc=io` / `poolpool` | Directory admin for search, create, modify and delete; inject via `INVEST_AUTH_LDAP_ADMIN_DN` / `INVEST_AUTH_LDAP_ADMIN_PASSWORD` in production |
| `connect-timeout-millis` / `read-timeout-millis` | `3000` / `5000` | Timeouts (ms) |

- **Directory as authoritative store**: registration / profile completion creates an `inetOrgPerson` entry under `ou=user` with `uid` (username), `mail` (email) and `userPassword` (`{SSHA}` digest); local H2 only keeps the `userId` mapping, email temporal history and the token blacklist.
- **Authentication**: password login first locates the entry by username or `mail`, then binds with the user DN + password; blank passwords are rejected to avoid anonymous bind false positives.
- **Registration closed loop**: email code registration returns `profileCompleted=false`; the frontend routes to the profile completion page where username + password are submitted and written to OpenLDAP together with the email. Afterwards both username/email + password and email code login work. If the user logs out before completing the profile, the next login routes back to the profile completion page.
- **Updates**: `/auth/user/set-password` updates `userPassword` in the directory; `/auth/user/bind-email` updates `mail` (legacy entries are upgraded with the `inetOrgPerson` object class automatically).
- **Consistency compensation**: if the local unique constraint fails after the directory entry is created, the transaction rolls back and the new directory entry is deleted. With LDAP enabled the username is the DN `uid`, so it cannot be renamed after creation.
- First LDAP login automatically creates a local mapping (`AUTH_USER` + `AUTH_USER_CREDENTIAL`, `AUTH_TYPE=LDAP`, no password stored locally).
- **Dual-mode unification**: after LDAP login, call `/auth/user/bind-email` (code verified) to bind an email and `/auth/user/set-password` (Bearer token) to add a local password; `AUTH_TYPE=LDAP` and `LDAP_DN` are preserved, so one account supports **LDAP login**, **email code login**, and **password login** (username or email + password).
- Email code registration may include `username` + `password` to set credentials in one step; otherwise log in by email code and call `/auth/user/set-password` later.
- Frontend uses `/auth/login/password` uniformly: with LDAP enabled it binds against OpenLDAP first (by username or email lookup), so directory users log in with their OpenLDAP credentials while legacy local-only accounts still fall back to local BCrypt verification.

---

池老师出品
