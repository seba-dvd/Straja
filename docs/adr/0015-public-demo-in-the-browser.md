# ADR 0015: The public demo runs in the visitor's browser

- **Status:** accepted
- **Date:** 2026-12-25

## Context
People should see Straja work without installing it (issue 7). A real copy on the internet would need a server, accounts and
somebody who looks after it, and it would be a target.

## Decision
- The demo is the real dashboard with another start page, `dashboard/demo/`. It is built by `npm run build:demo` and published
  on GitHub Pages after each merge into `main` that touches the dashboard or the rules.
- `demo/server.ts` takes the place of `fetch` and answers like the gateway. It keeps devices, checks and incidents in memory
  and applies the same rules as the services: failures in a row, one incident per device, repeats after 5 minutes. A reload
  starts again.
- Results of checks are computed from the time, not stored: 30 days of history cost nothing and stay the same between two
  looks.
- `demo/auth.ts` takes the place of signing in. The visitor has every role, because nothing leaves the page.
- A bar at the bottom always says that the data is made up. It offers one thing to try at a time.
- Addresses of attackers are from the ranges reserved for documentation. The demo refuses to judge any other address, since
  it may belong to someone.
- The detection rules are read from `rules/` while building, so the demo shows the real ones.
- The page forbids itself every connection (`connect-src 'none'`).

## Alternatives
- **A real Straja on a server, with reset every hour:** costs money and time, and is the first thing an attacker tries.
- **A video:** shows Straja, but nobody can touch it.
- **A mock library such as MSW:** a new dependency and a service worker, for what one small class does.
- **A demo switch inside the dashboard:** demo code would be part of every real installation.

## Consequences
- No demo code reaches the real dashboard: nothing in `src/` imports it, and `.dockerignore` keeps the folder out of the
  image, so such an import would break the build.
- When an endpoint or a type changes, the demo has to follow. The compiler and `demo/*.test.*` notice most of it, but not a
  changed rule inside a service.
- GitHub Pages cannot send headers, so the policy is a `<meta>` element, which cannot forbid framing. There is nothing to
  steal in the page.
- An address inside the demo, such as `/Straja/incidents`, is answered with `404.html`. It is the same page, so it works, but
  search engines see only the start page.
