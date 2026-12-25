# Plan: Straja at home, and Straja for everyone

- **Status:** approved on 2026-12-25, work in progress. Built so far: one address for everything (issue 8),
  saved passwords (issue 9) and daily backups (issue 10)
- **Work list:** the [issues](https://github.com/seba-dvd/Straja/issues), grouped by
  [milestones](https://github.com/seba-dvd/Straja/milestones)

Two goals, kept apart on purpose:

| | 1. At home | 2. For everyone |
|---|---|---|
| What | Straja watches its owner's devices, first on a PC, later on its own server | A public demo, and a version other people can install |
| Data | Real devices | Made up in the demo; everyone who installs Straja keeps their own |
| Who gets in | Only the owner, through a private network (Tailscale) | Anyone |

**Rule:** the computer at home is never the public website. Visitors never get a path into the home network.

**Order:** a part of Phase 5 (one address, saved passwords, the first release) comes before Phases 3 and 4. Real use at
home gives the real data that Phases 1 and 2 still need.

| Goal | Result |
|---|---|
| Mid-January 2027 | Straja watches real devices on the PC |
| End of January | It opens on a phone, keeps its passwords and has a backup. The public demo is online |
| End of February | Release v0.1.0, which other people can install |

The server can join at any time. Nothing waits for it.

## What stands in the way today

Found in the code on 2026-12-24 and 2026-12-25. Issues 8, 9 and 10 are solved since then:

| Problem | Where | Issue |
|---|---|---|
| Sign-in works only on the PC that runs Straja, because `localhost` is fixed | Compose file, realm file, `oidc.ts`, `nginx.conf` | [8](https://github.com/seba-dvd/Straja/issues/8) |
| Keycloak saves nothing outside its container, so changed passwords are lost when the container is created again | `infra/docker-compose.yml` | [9](https://github.com/seba-dvd/Straja/issues/9) |
| No backup | nothing exists | [10](https://github.com/seba-dvd/Straja/issues/10) |
| No license, so nobody else may legally reuse the code | repository | [14](https://github.com/seba-dvd/Straja/issues/14) |
| Everyone has to build the images from source | no published images | [15](https://github.com/seba-dvd/Straja/issues/15) |

## Part 1: at home

### Step 1. On the PC
1. Follow the [home setup guide](home-setup.md) with 3 to 5 own devices and a Telegram bot.
2. Start Straja with `start-straja.cmd`, add the devices and unplug one. The message must reach the phone
   ([issue 2](https://github.com/seba-dvd/Straja/issues/2), [issue 3](https://github.com/seba-dvd/Straja/issues/3)).
3. Let Docker Desktop start with Windows, and keep the PC from sleeping while Straja should watch.

Limit for now: nobody is watching while the PC is off.

### Step 2. What has to be built
One pull request each, in this order:

| Issue | Result | How |
|---|---|---|
| [8](https://github.com/seba-dvd/Straja/issues/8) | One address for everything, set by `STRAJA_URL`. Without it, everything works as today | Dashboard at `/`, API at `/api`, sign-in at `/auth`. Keycloak's admin page is not reachable through this address. A new ADR extends [ADR 0002](adr/0002-keycloak-issuer-and-backchannel.md) |
| [9](https://github.com/seba-dvd/Straja/issues/9) | Passwords and users survive updates | Keycloak gets its own database in the MySQL that already runs, and starts in production mode. Existing installations need one extra step, because `infra/mysql/init/01-schemas.sh` runs only on an empty database |
| [10](https://github.com/seba-dvd/Straja/issues/10) | A daily backup and one command to restore it | `scripts/backup.py` and `scripts/restore.py`. This is also how Straja moves from the PC to the server |
| [5](https://github.com/seba-dvd/Straja/issues/5) | The example settings are complete | Every setting that the Compose files read, with a short explanation |

**Watch out:** Keycloak remembers the allowed address once it saves its data. It has to be updated at every start,
otherwise sign-in breaks when the address changes.

### Step 3. Open it on a phone
Follow [Open it on your phone](home-setup.md#open-it-on-your-phone) in the home setup guide. It uses Tailscale, which lets
only the owner's own devices in and adds HTTPS.

### Step 4. Move to a server
- **Computer:** an Intel or AMD processor, 16 GB of memory, a 256 GB SSD and a network cable to the router. Straja uses
  about 3 GB of memory today. Low power matters more than speed, because the server runs all day.
- **Install:** Ubuntu Server LTS with automatic security updates, SSH with a key only, Docker and Tailscale. Open **no**
  ports on the router. [Issue 12](https://github.com/seba-dvd/Straja/issues/12) turns this into a guide.
- **Move:** follow [Move to another computer](home-setup.md#move-to-another-computer), then give the server the name `straja`
  in Tailscale. The address on the phone stays the same.
- **Outside alarm:** something outside the house has to notice when the server itself is off
  ([issue 11](https://github.com/seba-dvd/Straja/issues/11)).

**Part 1 is done when** Straja opens on a phone over mobile data, a real outage sent a message, and two weeks passed
without repairs ([issue 13](https://github.com/seba-dvd/Straja/issues/13)).

## Part 2: for everyone

1. **Public demo** ([issue 7](https://github.com/seba-dvd/Straja/issues/7)): the dashboard as a static page on GitHub
   Pages, with made-up data and a label that says so. There is no sign-in and no server to attack. Visitors can cause an
   outage and play the practice attack in their own browser. It is a separate build, so no demo code reaches the real
   dashboard ([ADR 0015](adr/0015-public-demo-in-the-browser.md)).
2. **License: AGPL 3.0** ([issue 14](https://github.com/seba-dvd/Straja/issues/14)). Anyone may use Straja. Whoever changes
   it and offers it to others has to share the changes.
3. **Easy to install:** ready-made images for Intel/AMD and ARM ([issue 15](https://github.com/seba-dvd/Straja/issues/15)), a
   setup script that creates random passwords ([issue 16](https://github.com/seba-dvd/Straja/issues/16)), security scans and
   `SECURITY.md` ([issue 17](https://github.com/seba-dvd/Straja/issues/17)).
4. **Email alerts** ([issue 18](https://github.com/seba-dvd/Straja/issues/18)), because not everybody uses Telegram.
5. **Install guide and release v0.1.0** ([issue 21](https://github.com/seba-dvd/Straja/issues/21)), announced openly as an
   early version. Before that, check that the name is still free.

**Part 2 is done when** someone who does not know the project installs Straja with only the guide and sees their first
device within 15 minutes.

## How it is checked

- **Every pull request:** `./mvnw verify`, the lint, tests and build of the dashboard, the tests of the shipper, and the four
  checks that `main` requires.
- **At home:** a second copy with another address (`docker compose -p straja-b`):
  - sign in, stay signed in until the token renews, sign out
  - change a password, create the Keycloak container again, sign in with the new password
  - restore a backup into an empty copy and see the same devices, incidents and audit log
  - `python scripts/dod-phase1.py` passes, and `/auth/admin` is refused through the public address
- **For everyone:** a clean computer, only the guide, and a person who is new to Straja. The demo is tried on a phone.

## Later
- A honeypot on a rented server, which finishes Phase 2 ([issue 6](https://github.com/seba-dvd/Straja/issues/6)). It never
  runs on a home network.
- Phases 3 and 4 of the [roadmap](roadmap.md).
- A live server on the internet ([issue 32](https://github.com/seba-dvd/Straja/issues/32)), after the threat model
  ([issue 29](https://github.com/seba-dvd/Straja/issues/29)) and the hardening
  ([issue 31](https://github.com/seba-dvd/Straja/issues/31)).
- An optional online service for what a computer at home cannot do alone, such as noticing that the house is offline. It is
  built only if enough people want it.

## Not planned
- **Running other people's whole Straja on one website.** It would need separate data per user, an agent in each home, and
  legal care for other people's network data. With their own installation, people get the same result and keep their data.
- **Anything public from the home network.**

## Open decisions
1. Allow new devices from the dashboard? ([issue 19](https://github.com/seba-dvd/Straja/issues/19)) Proposal: yes, for the
   admin and private addresses only. Editing `.env` is the hardest step for a beginner.
2. A Romanian interface? ([issue 20](https://github.com/seba-dvd/Straja/issues/20)) Proposal: after the first release.
