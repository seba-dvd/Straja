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
| Router | Its settings page (port 80). If that fails, another port: 443 or 53 |
| Raspberry Pi, Linux | Remote login, SSH |
| Windows PC, NAS | File sharing (port 445) |
| Website | Its web page (https) |

A check needs something on the device that answers. Phones, TVs and PCs with a strict firewall often answer nothing,
so Straja cannot watch them yet.

## 5. Try it

Unplug a device you added. After about a minute and a half it turns red and an incident opens. Plug it back in, and the
incident closes by itself.

## If something looks wrong

- **"Straja is not allowed to check..."**: the address is missing from `.env`, or Straja was not started again.
- **A device is offline but works for you**: choose another check. Test a port from Windows with
  `Test-NetConnection 192.168.1.1 -Port 80`.
- **Everything goes offline at once**: the PC probably lost its own network connection.

## Optional

- **Messages on your phone**: create a Telegram bot with @BotFather, then set `TELEGRAM_BOT_TOKEN` and
  `TELEGRAM_CHAT_ID` in `.env`.
- **IP lookup**: the IP lookup page lists the free accounts and the names of their keys.
