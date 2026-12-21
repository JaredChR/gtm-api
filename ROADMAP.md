# GTM roadmap

GTM is an academic study planner built from two repositories:
[gtm-api](https://github.com/JaredChR/gtm-api) (Spring Boot, MySQL) and
[gtm-frontend](https://github.com/JaredChR/gtm-frontend) (Next.js). Both repos
share this roadmap. It describes direction, not commitments or dates. Items
move when they are verified, not when they are merged.

Last reviewed: 2026-12-21.

## Available now

- Accounts with email and password, optional Google/GitHub OAuth, password
  recovery through a local mailbox (Mailpit) and account deletion.
- Web session API v2 with HttpOnly cookies and CSRF protection. API v1 (Bearer)
  stays available during its migration window.
- Tasks with subtasks, subjects/labels, priorities, due dates, search, combined
  filters, private attachments (up to 8 MB per file) and in-app reminders.
- Optimistic concurrency: a stale edit returns `409 CONCURRENT_MODIFICATION`
  instead of overwriting newer changes.
- Stable error codes (`codigo`) in API errors, translated by the frontend.
- "Study planner" interface: Today view, task list, task detail, weekly and
  monthly calendar, subjects. Light and dark themes, Spanish and English.
- Reproducible local demo with Docker Compose (frontend, API, MySQL 8.4,
  Mailpit) and official Turnstile test keys.
- CI on every pull request: tests, E2E with automated WCAG 2.2 AA checks,
  CodeQL, Trivy, dependency review and SBOMs.

## Next

- [x] Manual accessibility verification: NVDA, 200 % zoom, keyboard-only use
      and a real mobile device (`GTM-QA-006`, gtm-frontend#88). Done on 2026-12-21 with no issues found.
- [x] Release notes and versioning for the first public release of both
      repositories (`GTM-QA-008`): gtm-api v2.0.0 and gtm-frontend v1.0.0.
- [x] Error bodies with `codigo` for rejections raised by the security filter
      chain (missing session, CSRF, role), keeping v1 `WWW-Authenticate`
      behaviour.
- [x] Remove unused template assets from the frontend `public/` folder.
- [x] Announce the API v1 retirement calendar and migration guide (gtm-api#79).
- [ ] Retire API v1 on 2027-04-20 in release 3.0.0 (ADR-0010).

## Later

- Production deployment reference with HTTPS, secure cookies and real
  Turnstile keys. The hosting provider is still to be decided (gtm-api#80).
- Session lifetime, revocation and data-retention policies documented as ADRs (gtm-api#81).
- Contract types for the frontend generated from the reviewed OpenAPI document (gtm-frontend#89).

## Out of scope for now

Payments or premium features, AI features, email reminders, native mobile apps,
paid public hosting, microservices and Kubernetes. Proposals in these areas are
welcome as discussions, but they are not planned.

## How to propose changes

Open an issue in the repository the change belongs to. Use the feature request
template, describe the student problem first and link related issues in the
other repository when both are affected. See `CONTRIBUTING.md`.
