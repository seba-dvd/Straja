# Use Straja at home

Straja runs on your PC and checks your own devices. It works only while the PC is on and Docker Desktop is running.

## 1. Find the addresses

Open your router's page (often <http://192.168.1.1>) and look for "connected devices". Write down the address of each
device you want to watch. If the router allows it, reserve the address, so it does not change later.

## 2. Allow them

Straja refuses any address that is not on its allowlist. Open `.env` and add yours after the demo targets, separated by
commas and without spaces:

```
MONITOR_ALLOWED_TARGETS=demo-nginx,demo-ssh,192.168.1.1,192.168.1.20
```

A range such as `192.168.1.0/24` also works. Use it only on a network where every device is yours.

## 3. Start Straja

Double-click `start-straja.cmd`. It opens <http://localhost:5173>. Sign in as `analyst`, or as `admin` if you also want
to delete things. Run the same file again after every change to `.env`.

The first passwords are in `.env`. Change yours with the key button under your name. From then on the new one counts, also
after updates, and the one in `.env` no longer does.

## 4. Add your devices

Click **Add device**, fill in the name and address, and say what it is. Straja suggests how to check it:

| Device | Good first check |
|---|---|
| Router, Raspberry Pi, TV, NAS, smart device | It is switched on (ping) |
| Windows PC | File sharing (port 445): Windows usually ignores ping |
| Website | Its web page (https) |

Phones stop answering when they sleep, so they can look offline while they are fine. A PC with a strict firewall may
answer nothing at all.

## 5. Try it

Unplug a device you added. After about a minute and a half it turns red and an incident opens. Plug it back in, and the
incident closes by itself.

To see an attack without any risk, open **Attacks** and click **Play a practice attack**. Remove it with one click when
you are done.

## Open it on your phone

So far Straja opens only on the PC. With [Tailscale](https://tailscale.com) (free for home use) your own phone reaches it
from anywhere, and nobody else does. Nothing is opened on your router.

> **Not tried with a real phone yet.** The address, the HTTPS and the signing in were tested on one computer.

1. Install Tailscale on the PC and on the phone. Sign in with the same account on both, and turn on two-step sign-in for
   that account.
2. On the Tailscale website, open **Machines** and change the name of the PC to `straja`. The name appears in a public list
   of certificates, so use nothing private.
3. On the PC, run the command below. The first time it shows a link where you allow HTTPS. Then it prints your address, such
   as `https://straja.example.ts.net/`. Never use `tailscale funnel`: it makes the page public.

   ```powershell
   tailscale serve --bg 5173
   ```

4. Put that address in `.env`, **without the slash at the end**:

   ```
   STRAJA_URL=https://straja.example.ts.net
   ```

5. Double-click `start-straja.cmd` again, then open the address on the phone.

From now on Straja has this one address, on the PC too: <http://localhost:5173> takes you there. To go back, remove the line
from `.env`, start Straja again and run `tailscale serve --https=443 off`.

## People and passwords

Everyone changes their own password with the key button. For the rest, open <http://localhost:8180/admin> on the PC. It cannot
be reached from anywhere else. Sign in as `kcadmin` with `KEYCLOAK_ADMIN_PASSWORD` from `.env`, then open **Manage realms**,
**straja** and **Users**.

- **Forgotten password:** open the user, then **Credentials**, and click **Reset password**.
- **New person:** click **Add user** and give a username. Click **Set password** under **Credentials**. Then open
  **Role mapping**, **Assign role**, **Realm roles**, and choose one:
  - `VIEWER` sees everything and changes nothing.
  - `ANALYST` also adds devices and handles incidents.
  - `ADMIN` can also delete.

At the first sign-in the new person chooses a password and is asked for a name and an email address. Straja uses neither.

A yellow line there advises to replace `kcadmin` with an account of your own. You may; Straja does not need it. Leave
`KEYCLOAK_ADMIN_PASSWORD` in `.env` as it is, because Straja still uses it when it starts.

## Backups

Once a day Straja writes all its data into one file in the folder `backups`, and keeps the newest 14. There is nothing to set
up. If the PC was off, the backup is made as soon as it is on again.

- **Keep a copy somewhere else.** If the disk breaks, the folder is gone too. Now and then copy the newest file **and `.env`**
  to a USB stick. Or let Straja write to another disk, with a line like this in `.env`:

  ```
  BACKUP_DIR=E:/straja-backups
  ```

- **Keep both private.** They hold your users, your devices and the secrets of Straja.

The commands below need [Python 3](https://www.python.org/downloads/). Run them in the folder of Straja, while Straja is
running.

**Make a backup now**, for example before an update. Straja never deletes these:

```powershell
python scripts/backup.py
```

**Go back to a backup.** This takes the newest one, says from when it is, and asks before it replaces anything. What is there
now is saved first, so you can undo it. For an older one, add the name of the file:

```powershell
python scripts/restore.py
```

After that everyone signs in with the password they had on the day of the backup. Only use files you made yourself: a backup
can change everything in the databases.

### Move to another computer

1. On the old computer, make a backup with `python scripts/backup.py`, then double-click `stop-straja.cmd`.
2. On the new one, install Docker and Python, download Straja, and copy `.env` from the old computer into its folder.
3. Start Straja there once, copy the backup file into its folder `backups`, and run `python scripts/restore.py`.

Never use a backup in a version of Straja that is older than the one that made it.

## If something looks wrong

- **"The address of Straja is not set correctly"**: compare `STRAJA_URL` in `.env` with the example in
  [Open it on your phone](#open-it-on-your-phone).
- **The page does not open on the phone**: Tailscale must be switched on, on the phone and on the PC.
- **"Straja is not allowed to check..."**: the address is missing from `.env`, or Straja was not started again.
- **A device is offline but works for you**: choose another check. Test a port from Windows with
  `Test-NetConnection 192.168.1.1 -Port 80`.
- **Everything goes offline at once**: the PC probably lost its own network connection.
- **You forgot your password**: see [People and passwords](#people-and-passwords).
- **`setup-databases` and `setup-keycloak` have stopped**: that is normal. They run for a moment at every start.
- **`backup` is unhealthy**: there is no backup from the last 26 hours. The reason is in its log:
  `docker compose -p straja logs --tail 5 backup`. On Linux the folder has to belong to the user in `BACKUP_USER`, which is
  `1000:1000` unless you set another one.

## Optional

- **Messages on your phone**: create a Telegram bot with @BotFather, then set `TELEGRAM_BOT_TOKEN` and
  `TELEGRAM_CHAT_ID` in `.env`.
- **IP lookup**: the IP lookup page lists the free accounts and the names of their keys.
- **A real honeypot**: it needs a rented server, see [honeypot-setup.md](honeypot-setup.md).
