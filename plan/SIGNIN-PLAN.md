# P2.1 Stay signed in: plan (approved and built 2026-12-27)

## Goal
Closing the tab or the browser no longer signs a student out. Coming back shows the last numbers at once (P1.5) and the app
refreshes them. A student can still end the login on every device.

## Today
- The token is in `sessionStorage`, so it is gone when the tab closes. It lasts 24 hours.
- A token cannot be cancelled: "Sign out" only forgets it in that browser.

## What we build
| Topic | Rule |
|---|---|
| Checkbox on log in and sign up | "Keep me signed in on this device", on by default, with "Turn this off on a shared computer" |
| Ticked | Token in `localStorage`, valid 30 days, renewed while the app is used. After 180 days a password is needed again |
| Not ticked | As today: `sessionStorage`, at most 24 hours, gone when the tab closes |
| Guest (sample data) | Never kept: guest accounts are deleted after 24 hours |
| Sign out | This device only. Wipes the token and the saved numbers. Other open tabs sign out too |
| Sign out on all devices (new) | In "Your data". Every token of that student stops working at once |

## How it works
1. **Migration `V4__token_version.sql`:** `users.token_version INT NOT NULL DEFAULT 0`. Only adds a column.
2. **Token:** gets three more values: `ver` (the user's token version), `rem` (kept or not) and `start` (when the password was
   last used). `JwtAuthFilter` compares `ver` with the database on every request, so a cancelled token or a deleted account is
   refused. Cost: one lookup by id per request. A token without `ver` counts as version 0, so nobody is signed out by the deploy.
3. **API (contract first):** `remember` (optional, default false) on `/auth/login` and `/auth/register`;
   `POST /auth/renew` gives a new token (same `rem` and `start`, never past 180 days; not for guests);
   `POST /auth/logout-all` adds 1 to `token_version`. The last two need a valid login, although `/auth/**` is open today, so
   `SecurityConfig` must list the open routes one by one. The user id comes only from the token.
4. **Frontend:** `loginStorage` in `client.ts` becomes a choice between the two storages; `lastKnown.ts` follows it. The app renews
   at most once a day when it opens; if that fails (server asleep, no internet) the old token stays. A `storage` listener
   keeps tabs in step.

## Risk we accept, and why
`localStorage` can be read by any script running on our page, as `sessionStorage` can today, but the token now lives longer.
What limits it: our security header allows only our own scripts, we never insert imported text as HTML, and all tokens can be
cancelled. An HttpOnly cookie would hide the token from scripts, but needs CSRF protection and different handling in local
development. Look at it again if we ever load outside scripts (Google sign-in in P2.2 is one: decide there).

## Not in this task
Forgot or change password (P2.3; it will also cancel all tokens), Google sign-in (P2.2), a list of signed-in devices.

## Tests
- Unit: 24 h / 30 d / 180 d limits with a fixed clock; a token without `ver`; renew keeps `start`.
- API: old token refused after "sign out on all devices" while another student stays signed in; renew refused without a token, for
  a guest and after 180 days; login, register and sample data stay open; CORS check covers the new routes.
- Browser (headless Chrome, 390 and 1280 px): close and reopen with the box ticked and not ticked; sign out in one tab; numbers
  shown at once after reopening; everything wiped after sign-out.
- **Tests run on a throwaway Postgres, not Neon,** so the laptop does not apply V4 to the live database before the new backend.
- security-reviewer before the push.

## Order
Contract, migration and token rules with tests, API with tests, frontend, browser check, security review, commit, push, live check.
