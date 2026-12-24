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
to delete things. The passwords are in `.env`. Run the same file again after every change to `.env`.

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

## If something looks wrong

- **"The address of Straja is not set correctly"**: compare `STRAJA_URL` in `.env` with the example in
  [Open it on your phone](#open-it-on-your-phone).
- **The page does not open on the phone**: Tailscale must be switched on, on the phone and on the PC.
- **"Straja is not allowed to check..."**: the address is missing from `.env`, or Straja was not started again.
- **A device is offline but works for you**: choose another check. Test a port from Windows with
  `Test-NetConnection 192.168.1.1 -Port 80`.
- **Everything goes offline at once**: the PC probably lost its own network connection.

## Optional

- **Messages on your phone**: create a Telegram bot with @BotFather, then set `TELEGRAM_BOT_TOKEN` and
  `TELEGRAM_CHAT_ID` in `.env`.
- **IP lookup**: the IP lookup page lists the free accounts and the names of their keys.
- **A real honeypot**: it needs a rented server, see [honeypot-setup.md](honeypot-setup.md).
