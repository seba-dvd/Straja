# ADR 0013: Keycloak keeps its data

- **Status:** accepted, extends ADR 0012
- **Date:** 2026-12-25

## Context
Keycloak ran in development mode and saved nothing outside its container. Every update created the container again, which
threw away changed passwords and new users. MySQL creates schemas only while its data volume is empty, so an existing
installation would never get a schema for Keycloak.

## Decision
- Keycloak stores its data in its own schema `keycloak_db`, with its own user, in the MySQL that already runs. It starts in
  production mode from an image that is prepared for MySQL (`infra/keycloak/Dockerfile`).
- **`setup-databases` runs at every start** before Keycloak and the services, then ends. It creates missing schemas and users
  and sets the database passwords from `.env`. It replaces the script that ran only on an empty volume, so new and existing
  installations take the same way.
- **`straja-realm.json` is imported once**, into an empty database. From then on Keycloak's own data counts: users and
  passwords are changed in Straja, not in `.env`.
- **`setup-keycloak` runs at every start** after Keycloak, then ends. It applies what may still change in `.env`: the public
  address and the secrets of the machine clients. It uses `kcadm`, Keycloak's own tool, with a service account of its own.
  So `kcadmin`, the account for people, may get a new password or be replaced, as Keycloak itself advises.
- The redirect address of `straja-web` is relative (`/*`), so it always follows the public address of the realm.
- People change their password with a button in the dashboard. It opens Keycloak's own page, which nginx already passes on.

## Alternatives
- **A volume for the development database:** it keeps the data, but Keycloak does not support that database in production.
- **PostgreSQL only for Keycloak:** a second database to run, update and back up.
- **Importing the realm again at every start:** it replaces the realm, including its users.
- **Writing the settings into Keycloak's tables with SQL:** faster, but it depends on tables that may change with any update.
- **`kcadmin` for the setup as well:** Keycloak marks it as temporary and advises to delete it. Whoever does that would break
  the next start.

## Consequences
- An existing installation needs no manual step. Its users start with the passwords from `.env`, as after every update before.
- `KEYCLOAK_ADMIN_PASSWORD` counts at the first start only and stays the same in `.env` after that, because the setup account
  uses it too. If someone changes it there, the next start stops and says so. The password of `kcadmin` is changed on
  Keycloak's admin page. The password of Keycloak's schema follows the setting, unless `KEYCLOAK_DB_PASSWORD` is set.
- A later version that adds clients or roles has to apply them in `setup-keycloak` as well, because existing installations do
  not read `straja-realm.json` again.
- Two containers that have ended (`exited (0)`) are normal.
- Starting takes a few seconds longer, and the first start creates Keycloak's tables.
